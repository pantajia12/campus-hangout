package com.campushangout.android.data.friend

import com.campushangout.android.core.model.Friend
import com.campushangout.android.core.model.FriendValues
import com.campushangout.android.core.model.Knock
import com.campushangout.android.core.model.Recommendation
import com.campushangout.android.core.model.SendKnockBody
import com.campushangout.android.core.network.ApiResult
import com.campushangout.android.core.network.apiCall
import com.campushangout.android.core.network.apiCallUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json

class FriendRepository(
    private val api: FriendApi,
    private val json: Json,
) {
    private val _newKnocks = MutableStateFlow(0)

    /** Knocks waiting for my answer, for the badge on the Friends tab. */
    val newKnocks: StateFlow<Int> = _newKnocks.asStateFlow()

    suspend fun recommendations(size: Int = RECOMMENDATION_SIZE): ApiResult<List<Recommendation>> =
        apiCall(json) { api.recommendations(size) }

    suspend fun friends(): ApiResult<List<Friend>> = apiCall(json) { api.friends() }

    /** Pending knocks I received. Also updates [newKnocks]. */
    suspend fun received(): ApiResult<List<Knock>> {
        val result = apiCall(json) { api.knocks(FriendValues.BOX_RECEIVED) }
        if (result is ApiResult.Success) _newKnocks.value = result.data.size
        return result
    }

    suspend fun sent(): ApiResult<List<Knock>> = apiCall(json) { api.knocks(FriendValues.BOX_SENT) }

    suspend fun send(toUserId: Long, message: String): ApiResult<Knock> =
        apiCall(json) { api.send(SendKnockBody(toUserId, message.trim())) }

    /** Returns the new 1:1 chat. */
    suspend fun accept(knockId: Long): ApiResult<Long> {
        val result = apiCall(json) { api.accept(knockId) }
        refreshNewKnocks()
        return when (result) {
            is ApiResult.Success -> ApiResult.Success(result.data.roomId)
            is ApiResult.Failure -> result
            is ApiResult.NetworkError -> result
        }
    }

    suspend fun decline(knockId: Long): ApiResult<Unit> {
        val result = apiCallUnit(json) { api.decline(knockId) }
        refreshNewKnocks()
        return result
    }

    suspend fun cancel(knockId: Long): ApiResult<Unit> = apiCallUnit(json) { api.cancel(knockId) }

    /** Failures keep the last known count. */
    suspend fun refreshNewKnocks() {
        received()
    }

    /** Signed out: nothing is waiting for the next account. */
    fun clear() {
        _newKnocks.value = 0
    }

    private companion object {
        const val RECOMMENDATION_SIZE = 30
    }
}
