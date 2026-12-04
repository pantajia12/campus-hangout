package com.campushangout.android.data.friend

import com.campushangout.android.core.model.Friend
import com.campushangout.android.core.model.Knock
import com.campushangout.android.core.model.KnockValues
import com.campushangout.android.core.model.SendKnockBody
import com.campushangout.android.core.network.ApiResult
import com.campushangout.android.core.network.apiCall
import com.campushangout.android.core.network.apiCallUnit
import com.campushangout.android.core.network.map
import kotlinx.serialization.json.Json

class FriendRepository(
    private val api: FriendApi,
    private val json: Json,
) {
    suspend fun sendKnock(toUserId: Long, message: String): ApiResult<Knock> =
        apiCall(json) { api.sendKnock(SendKnockBody(toUserId, message.trim())) }

    suspend fun received(): ApiResult<List<Knock>> = apiCall(json) { api.knocks(KnockValues.BOX_RECEIVED) }

    suspend fun sent(): ApiResult<List<Knock>> = apiCall(json) { api.knocks(KnockValues.BOX_SENT) }

    /** Accepting makes us friends and opens a 1:1 chat. Returns that chat's room id. */
    suspend fun accept(knockId: Long): ApiResult<Long> = apiCall(json) { api.accept(knockId) }.map { it.roomId }

    suspend fun decline(knockId: Long): ApiResult<Unit> = apiCallUnit(json) { api.decline(knockId) }

    suspend fun cancel(knockId: Long): ApiResult<Unit> = apiCallUnit(json) { api.cancel(knockId) }

    suspend fun friends(): ApiResult<List<Friend>> = apiCall(json) { api.friends() }
}
