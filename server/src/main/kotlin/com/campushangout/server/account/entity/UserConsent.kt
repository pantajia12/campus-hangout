package com.campushangout.server.account.entity

import com.campushangout.server.common.persistence.UtcInstantConverter
import jakarta.persistence.Column
import jakarta.persistence.Convert
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant

/**
 * What a user agreed to at sign-up (terms, privacy policy, age 14 or older) and when.
 * Kept apart from [User] so the users table only holds the login. Deleted with the account.
 */
@Entity
@Table(name = "user_consents")
class UserConsent(

    @Id
    @Column(name = "user_id")
    val userId: Long,

    @Column(name = "terms_version", nullable = false, length = 20)
    val termsVersion: String,

    @Column(name = "privacy_version", nullable = false, length = 20)
    val privacyVersion: String,

    @Column(name = "age_confirmed", nullable = false)
    val ageConfirmed: Boolean,

    @Convert(converter = UtcInstantConverter::class)
    @Column(name = "agreed_at", nullable = false)
    val agreedAt: Instant,
)
