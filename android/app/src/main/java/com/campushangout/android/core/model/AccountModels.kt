package com.campushangout.android.core.model

import kotlinx.serialization.Serializable

/*
 * Account and profile models, shaped like the server's JSON (docs/api/account.md, profile.md).
 * Enum-like values stay Strings so a new value from the server never crashes the app.
 */

@Serializable
data class Me(
    val userId: Long,
    val email: String,
    val verified: Boolean,
    val profile: Profile? = null,
)

@Serializable
data class Profile(
    val name: String,
    val nationality: String? = null,
    val major: String? = null,
    val bio: String? = null,
    val color: Int = 1,
    val languageIds: List<Long> = emptyList(),
    val interestIds: List<Long> = emptyList(),
)

@Serializable
data class Option(
    val id: Long,
    val name: String,
)

@Serializable
data class StudentVerification(
    /** NOT_SUBMITTED, PENDING, APPROVED or REJECTED */
    val status: String,
    val rejectionReason: String? = null,
)

@Serializable
data class Credentials(
    val email: String,
    val password: String,
)

@Serializable
data class LoginResult(val accessToken: String)

@Serializable
data class SignupResult(val userId: Long)

@Serializable
data class CreateProfileBody(
    val name: String,
    val nationality: String,
    val major: String,
    val languageIds: List<Long>,
)

/** Edit profile. Fields left null are not sent, so they keep their value on the server. */
@Serializable
data class PatchProfileBody(
    val bio: String? = null,
    val color: Int? = null,
    val interestIds: List<Long>? = null,
)
