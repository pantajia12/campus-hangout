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
    /** Shown instead of [name] everywhere except real-name rooms; null when not set. */
    val nickname: String? = null,
    /** Server-relative photo address (loaded with the token), or null. */
    val photoUrl: String? = null,
) {
    /** What other people see outside real-name rooms. */
    val publicName: String get() = nickname?.takeIf { it.isNotBlank() } ?: name
}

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

/** Sign-up: the three agreements are required by the server (terms, privacy, 14 or older). */
@Serializable
data class SignupBody(
    val email: String,
    val password: String,
    val termsAgreed: Boolean,
    val privacyAgreed: Boolean,
    val ageConfirmed: Boolean,
)

@Serializable
data class DeleteAccountBody(val password: String)

/** A phone's push token (Firebase), registered while signed in. */
@Serializable
data class DeviceTokenBody(val token: String)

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
    /** An empty string removes the nickname. */
    val nickname: String? = null,
)

object ProfileValues {
    const val NICKNAME_MIN = 2
    const val NICKNAME_MAX = 20

    const val ERROR_INVALID_NICKNAME = "PROFILE_INVALID_NICKNAME"
    const val ERROR_PHOTO_INVALID = "PROFILE_PHOTO_INVALID"
    const val ERROR_PHOTO_TOO_LARGE = "PROFILE_PHOTO_TOO_LARGE"
    const val ERROR_PASSWORD_MISMATCH = "ACCOUNT_PASSWORD_MISMATCH"
}
