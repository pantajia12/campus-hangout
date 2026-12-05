package com.campushangout.android.data.room

import com.campushangout.android.core.model.JoinRequest
import com.campushangout.android.core.model.RoomSummary
import com.campushangout.android.core.model.RoomValues
import com.campushangout.android.core.network.ApiResult
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One person waiting to join one of my rooms. */
data class HostRequest(
    val roomId: Long,
    val roomTitle: String,
    val request: JoinRequest,
    /** No free seat: Accept would fail until the host raises the capacity. */
    val roomFull: Boolean,
)

/**
 * Every pending join request over all the rooms I host, for the Chats tab and its badge.
 * A request stays here until the host accepts or declines it (or the person cancels).
 *
 * The server has no "all my requests" endpoint, so this asks each open room I host. Hosts have
 * only a few rooms, so that is a handful of small calls. Rooms that were switched to open join are
 * asked too, because the server keeps the requests that were already waiting.
 */
class HostRequests(private val rooms: RoomRepository) {

    private val _items = MutableStateFlow<List<HostRequest>>(emptyList())
    val items: StateFlow<List<HostRequest>> = _items.asStateFlow()

    private val lock = Mutex()

    /** Reloads the list. Failures keep the last known list. Returns false if anything failed. */
    suspend fun refresh(): Boolean = lock.withLock {
        val hosted = when (val result = rooms.myRooms(role = RoomValues.ROLE_HOST)) {
            is ApiResult.Success -> result.data.items
            else -> return@withLock false
        }
        val open = hosted.filter { it.status != RoomValues.STATUS_ENDED && it.status != RoomValues.STATUS_CANCELED }
        val results = coroutineScope {
            open.map { room -> async { room to rooms.joinRequests(room.id) } }.awaitAll()
        }
        val items = results.flatMap { (room, result) ->
            (result as? ApiResult.Success)?.data.orEmpty().map { request -> room.toHostRequest(request) }
        }.sortedBy { it.request.requestedAt }
        _items.value = items
        results.all { it.second is ApiResult.Success }
    }

    suspend fun accept(item: HostRequest): ApiResult<Unit> =
        decide(item) { rooms.acceptRequest(item.roomId, item.request.requestId) }

    suspend fun decline(item: HostRequest): ApiResult<Unit> =
        decide(item) { rooms.declineRequest(item.roomId, item.request.requestId) }

    /** Signed out: nothing is waiting for the next account. */
    fun clear() {
        _items.value = emptyList()
    }

    private suspend fun decide(item: HostRequest, call: suspend () -> ApiResult<Unit>): ApiResult<Unit> {
        val result = call()
        val gone = result is ApiResult.Success || (result as? ApiResult.Failure)?.code == "ROOM_REQUEST_NOT_FOUND"
        if (gone) {
            _items.update { list -> list.filterNot { it.request.requestId == item.request.requestId } }
            // Accepting takes a seat, which can make the room's other requests unacceptable.
            refresh()
        }
        return if (gone) ApiResult.Success(Unit) else result
    }

    private fun RoomSummary.toHostRequest(request: JoinRequest) = HostRequest(
        roomId = id,
        roomTitle = title,
        request = request,
        roomFull = memberCount >= maxMembers,
    )
}
