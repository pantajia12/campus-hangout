package com.campushangout.server.common.response

/** Page-style list (see docs/api/conventions.md, "Paging"). */
data class PageResponse<T>(
    val items: List<T>,
    val page: Int,
    val size: Int,
    val hasNext: Boolean,
)
