package com.campushangout.android.data.room

import com.campushangout.android.core.model.Category
import com.campushangout.android.core.model.Page
import com.campushangout.android.core.model.RoomSummary
import com.campushangout.android.core.network.ApiEnvelope
import retrofit2.Response
import retrofit2.http.GET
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
}
