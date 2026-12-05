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
import com.campushangout.android.core.network.ApiEnvelope
import kotlinx.serialization.json.JsonElement
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/** Meetup room endpoints (docs/api/social.md). */
interface RoomApi {
    @GET("api/v1/room-categories")
    suspend fun categories(): Response<ApiEnvelope<List<Category>>>

    @GET("api/v1/rooms")
    suspend fun explore(
        @Query("categoryId") categoryId: Long?,
        @Query("q") query: String?,
        @Query("page") page: Int,
        @Query("size") size: Int,
    ): Response<ApiEnvelope<Page<RoomSummary>>>

    @POST("api/v1/rooms")
    suspend fun create(@Body body: CreateRoomBody): Response<ApiEnvelope<RoomDetail>>

    @GET("api/v1/rooms/{roomId}")
    suspend fun detail(@Path("roomId") roomId: Long): Response<ApiEnvelope<RoomDetail>>

    @PATCH("api/v1/rooms/{roomId}")
    suspend fun update(@Path("roomId") roomId: Long, @Body body: UpdateRoomBody): Response<ApiEnvelope<RoomDetail>>

    @DELETE("api/v1/rooms/{roomId}")
    suspend fun cancel(@Path("roomId") roomId: Long): Response<ApiEnvelope<JsonElement>>

    @GET("api/v1/me/rooms")
    suspend fun myRooms(
        @Query("role") role: String?,
        @Query("page") page: Int,
        @Query("size") size: Int,
    ): Response<ApiEnvelope<Page<RoomSummary>>>

    @POST("api/v1/rooms/{roomId}/join")
    suspend fun join(@Path("roomId") roomId: Long, @Body body: JoinRoomBody): Response<ApiEnvelope<JoinResult>>

    @DELETE("api/v1/rooms/{roomId}/join-request")
    suspend fun cancelJoinRequest(@Path("roomId") roomId: Long): Response<ApiEnvelope<JsonElement>>

    @POST("api/v1/rooms/{roomId}/leave")
    suspend fun leave(@Path("roomId") roomId: Long): Response<ApiEnvelope<JsonElement>>

    @GET("api/v1/rooms/{roomId}/members")
    suspend fun members(@Path("roomId") roomId: Long): Response<ApiEnvelope<List<MemberView>>>

    /** Pending requests, oldest first. Host only. */
    @GET("api/v1/rooms/{roomId}/join-requests")
    suspend fun joinRequests(@Path("roomId") roomId: Long): Response<ApiEnvelope<List<JoinRequest>>>

    @POST("api/v1/rooms/{roomId}/join-requests/{requestId}/accept")
    suspend fun acceptRequest(
        @Path("roomId") roomId: Long,
        @Path("requestId") requestId: Long,
    ): Response<ApiEnvelope<JsonElement>>

    @POST("api/v1/rooms/{roomId}/join-requests/{requestId}/decline")
    suspend fun declineRequest(
        @Path("roomId") roomId: Long,
        @Path("requestId") requestId: Long,
    ): Response<ApiEnvelope<JsonElement>>
}
