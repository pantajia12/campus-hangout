package com.campushangout.android.data.room

import com.campushangout.android.core.model.Category
import com.campushangout.android.core.model.CreateRoomBody
import com.campushangout.android.core.model.JoinRequest
import com.campushangout.android.core.model.JoinResult
import com.campushangout.android.core.model.JoinRoomBody
import com.campushangout.android.core.model.MemberView
import com.campushangout.android.core.model.Page
import com.campushangout.android.core.model.RoomDetail
import com.campushangout.android.core.model.RoomSummary
import com.campushangout.android.core.model.UpdateRoomBody
import com.campushangout.android.core.network.ApiResult
import com.campushangout.android.core.network.apiCall
import com.campushangout.android.core.network.apiCallUnit
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json

class RoomRepository(
    private val api: RoomApi,
    private val json: Json,
) {
    private val categoryLock = Mutex()
    private var cachedCategories: List<Category>? = null

    /** Categories rarely change, so they are loaded once per app run. */
    suspend fun categories(): ApiResult<List<Category>> = categoryLock.withLock {
        cachedCategories?.let { return@withLock ApiResult.Success(it) }
        val result = apiCall(json) { api.categories() }
        if (result is ApiResult.Success) cachedCategories = result.data
        result
    }

    suspend fun explore(
        categoryId: Long? = null,
        query: String? = null,
        page: Int = 0,
        size: Int = 20,
    ): ApiResult<Page<RoomSummary>> =
        apiCall(json) { api.explore(categoryId, query?.trim()?.takeIf { it.isNotEmpty() }, page, size) }

    suspend fun detail(roomId: Long): ApiResult<RoomDetail> = apiCall(json) { api.detail(roomId) }

    suspend fun create(body: CreateRoomBody): ApiResult<RoomDetail> = apiCall(json) { api.create(body) }

    suspend fun update(roomId: Long, body: UpdateRoomBody): ApiResult<RoomDetail> =
        apiCall(json) { api.update(roomId, body) }

    suspend fun cancel(roomId: Long): ApiResult<Unit> = apiCallUnit(json) { api.cancel(roomId) }

    /** Rooms I host or joined. [role] is "HOST", "MEMBER" or null for both. */
    suspend fun myRooms(role: String? = null, page: Int = 0, size: Int = 50): ApiResult<Page<RoomSummary>> =
        apiCall(json) { api.myRooms(role, page, size) }

    suspend fun join(roomId: Long, nickname: String? = null): ApiResult<JoinResult> =
        apiCall(json) { api.join(roomId, JoinRoomBody(nickname?.trim()?.takeIf { it.isNotEmpty() })) }

    suspend fun cancelJoinRequest(roomId: Long): ApiResult<Unit> = apiCallUnit(json) { api.cancelJoinRequest(roomId) }

    suspend fun leave(roomId: Long): ApiResult<Unit> = apiCallUnit(json) { api.leave(roomId) }

    suspend fun members(roomId: Long): ApiResult<List<MemberView>> = apiCall(json) { api.members(roomId) }

    /** Host only: who is waiting to join. */
    suspend fun joinRequests(roomId: Long): ApiResult<List<JoinRequest>> = apiCall(json) { api.joinRequests(roomId) }

    /** Host only: adds the person to the room (a "joined" line appears in the chat). */
    suspend fun acceptRequest(roomId: Long, requestId: Long): ApiResult<Unit> =
        apiCallUnit(json) { api.acceptRequest(roomId, requestId) }

    /** Host only: the person can ask again later. */
    suspend fun declineRequest(roomId: Long, requestId: Long): ApiResult<Unit> =
        apiCallUnit(json) { api.declineRequest(roomId, requestId) }
}
