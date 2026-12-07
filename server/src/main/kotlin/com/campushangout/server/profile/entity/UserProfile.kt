package com.campushangout.server.profile.entity

import jakarta.persistence.*

@Entity
@Table(name = "user_profiles")
class UserProfile(

    @Id
    @Column(name = "user_id")
    val userId: Long,

    @Column(name = "name", nullable = false, length = 100)
    var name: String,

    @Column(name = "nationality", length = 100)
    var nationality: String? = null,

    @Column(name = "major", length = 100)
    var major: String? = null,

    @Column(name = "bio", columnDefinition = "TEXT")
    var bio: String? = null,

    @Column(name = "color", nullable = false)
    var color: Short = 1,

    /** Shown instead of the real name outside real-name rooms. Null: not set. */
    @Column(name = "nickname", length = 20)
    var nickname: String? = null,

    /** File name of the profile photo in the photo folder, or null. Changes on every upload. */
    @Column(name = "photo_key", length = 64)
    var photoKey: String? = null
)
