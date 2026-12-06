package com.campushangout.android.data.block

import com.campushangout.android.core.model.BlockBody
import com.campushangout.android.core.model.BlockedUser
import com.campushangout.android.core.model.Person
import com.campushangout.android.core.network.ApiResult
import com.campushangout.android.core.network.apiCall
import com.campushangout.android.core.network.apiCallUnit
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.serialization.json.Json

/**
 * Blocking someone ends the friendship and the 1:1 chat, hides their messages and stops Knocks both ways.
 * [changes] tells open screens (friends, chats) to reload.
 */
class BlockRepository(
    private val api: BlockApi,
    private val json: Json,
) {
    private val _changes = MutableSharedFlow<Long>(extraBufferCapacity = 8)
    val changes: SharedFlow<Long> = _changes.asSharedFlow()

    suspend fun blocked(): ApiResult<List<BlockedUser>> = apiCall(json) { api.blocked() }

    suspend fun block(userId: Long): ApiResult<Person> {
        val result = apiCall(json) { api.block(BlockBody(userId)) }
        if (result is ApiResult.Success) _changes.tryEmit(userId)
        return result
    }

    suspend fun unblock(userId: Long): ApiResult<Unit> {
        val result = apiCallUnit(json) { api.unblock(userId) }
        if (result is ApiResult.Success) _changes.tryEmit(userId)
        return result
    }
}
