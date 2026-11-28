package com.campushangout.android.core.model

import kotlinx.serialization.Serializable

/* Meetup room models, shaped like docs/api/social.md. */

@Serializable
data class Category(
    val id: Long,
    val code: String,
    val name: String,
    val nameKo: String,
)

@Serializable
data class RoomSummary(
    val id: Long,
    val title: String,
    val category: Category,
    val startsAt: String? = null,
    val location: String = "",
    val maxMembers: Int,
    val memberCount: Int,
    /** REAL_NAME or ANONYMOUS */
    val mode: String,
    /** OPEN or APPROVAL */
    val joinPolicy: String,
    /** OPEN, FULL, ENDED or CANCELED */
    val status: String,
    /** NONE, PENDING, MEMBER or HOST */
    val myStatus: String,
)

@Serializable
data class Page<T>(
    val items: List<T> = emptyList(),
    val page: Int = 0,
    val size: Int = 0,
    val hasNext: Boolean = false,
)
