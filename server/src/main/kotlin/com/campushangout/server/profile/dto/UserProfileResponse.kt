package com.campushangout.server.profile.dto

data class UserProfileResponse(
    val userId: Long,
    val email: String,
    val verified: Boolean,
    val profile: ProfileDetail?
)

data class ProfileDetail(
    val name: String,
    val nationality: String?,
    val major: String?,
    val bio: String?,
    val color: Int,
    val languageIds: List<Long>,
    val interestIds: List<Long>,
    /** Shown instead of [name] outside real-name rooms; null when not set. */
    val nickname: String? = null,
    /** Server-relative photo URL (GET with the token), or null. */
    val photoUrl: String? = null
)
