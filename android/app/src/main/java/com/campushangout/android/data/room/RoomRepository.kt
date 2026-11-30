package com.campushangout.android.data.room

import com.campushangout.android.core.model.Category
import com.campushangout.android.core.model.Page
import com.campushangout.android.core.model.RoomSummary
import com.campushangout.android.core.network.ApiResult
import com.campushangout.android.core.network.apiCall
import kotlinx.serialization.json.Json

class RoomRepository(
    private val api: RoomApi,
    private val json: Json,
) {
    suspend fun categories(): ApiResult<List<Category>> = apiCall(json) { api.categories() }

    suspend fun explore(
        categoryId: Long? = null,
        query: String? = null,
        page: Int = 0,
        size: Int = 20,
    ): ApiResult<Page<RoomSummary>> =
        apiCall(json) { api.explore(categoryId, query?.takeIf { it.isNotBlank() }, page, size) }
}
