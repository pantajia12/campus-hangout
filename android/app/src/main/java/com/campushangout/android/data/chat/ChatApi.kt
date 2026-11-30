package com.campushangout.android.data.chat

import com.campushangout.android.core.model.ChatMessage
import com.campushangout.android.core.model.ChatSummary
import com.campushangout.android.core.model.MarkReadBody
import com.campushangout.android.core.model.MessagePage
import com.campushangout.android.core.model.SendMessageBody
import com.campushangout.android.core.network.ApiEnvelope
import kotlinx.serialization.json.JsonElement
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/** Group chat endpoints (docs/api/social.md, section 4). */
interface ChatApi {
    @GET("api/v1/rooms/{roomId}/messages")
    suspend fun messages(
        @Path("roomId") roomId: Long,
        @Query("before") before: Long?,
        @Query("size") size: Int,
    ): Response<ApiEnvelope<MessagePage>>

    @POST("api/v1/rooms/{roomId}/messages")
    suspend fun send(@Path("roomId") roomId: Long, @Body body: SendMessageBody): Response<ApiEnvelope<ChatMessage>>

    @POST("api/v1/rooms/{roomId}/read")
    suspend fun markRead(@Path("roomId") roomId: Long, @Body body: MarkReadBody): Response<ApiEnvelope<JsonElement>>

    @GET("api/v1/me/chats")
    suspend fun chats(): Response<ApiEnvelope<List<ChatSummary>>>
}
