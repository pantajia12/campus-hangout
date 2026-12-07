package com.campushangout.android.data.block

import com.campushangout.android.core.model.BlockBody
import com.campushangout.android.core.model.BlockedUser
import com.campushangout.android.core.model.Person
import com.campushangout.android.core.network.ApiEnvelope
import kotlinx.serialization.json.JsonElement
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

/** Blocking (docs/api/social.md, section 8). */
interface BlockApi {
    @GET("api/v1/blocks")
    suspend fun blocked(): Response<ApiEnvelope<List<BlockedUser>>>

    @POST("api/v1/blocks")
    suspend fun block(@Body body: BlockBody): Response<ApiEnvelope<Person>>

    @DELETE("api/v1/blocks/{userId}")
    suspend fun unblock(@Path("userId") userId: Long): Response<ApiEnvelope<JsonElement>>
}
