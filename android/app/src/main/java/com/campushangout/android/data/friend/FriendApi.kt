package com.campushangout.android.data.friend

import com.campushangout.android.core.model.AcceptKnockResult
import com.campushangout.android.core.model.Friend
import com.campushangout.android.core.model.Knock
import com.campushangout.android.core.model.Recommendation
import com.campushangout.android.core.model.SendKnockBody
import com.campushangout.android.core.network.ApiEnvelope
import kotlinx.serialization.json.JsonElement
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/** Knocks, friends and recommendations (docs/api/social.md, section 6). */
interface FriendApi {
    @GET("api/v1/friends/recommendations")
    suspend fun recommendations(@Query("size") size: Int): Response<ApiEnvelope<List<Recommendation>>>

    @GET("api/v1/friends")
    suspend fun friends(): Response<ApiEnvelope<List<Friend>>>

    @GET("api/v1/knocks")
    suspend fun knocks(@Query("box") box: String): Response<ApiEnvelope<List<Knock>>>

    @POST("api/v1/knocks")
    suspend fun send(@Body body: SendKnockBody): Response<ApiEnvelope<Knock>>

    @POST("api/v1/knocks/{knockId}/accept")
    suspend fun accept(@Path("knockId") knockId: Long): Response<ApiEnvelope<AcceptKnockResult>>

    @POST("api/v1/knocks/{knockId}/decline")
    suspend fun decline(@Path("knockId") knockId: Long): Response<ApiEnvelope<JsonElement>>

    @DELETE("api/v1/knocks/{knockId}")
    suspend fun cancel(@Path("knockId") knockId: Long): Response<ApiEnvelope<JsonElement>>
}
