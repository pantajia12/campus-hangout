package com.campushangout.server.social.room.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table

/** Meetup categories. Rows come from the migration; adding one needs no code change. */
@Entity
@Table(name = "room_categories")
class RoomCategory(

    @Id
    @Column(name = "category_id")
    val categoryId: Long,

    @Column(name = "code", nullable = false, unique = true, length = 40)
    val code: String,

    @Column(name = "name_en", nullable = false, length = 60)
    val nameEn: String,

    @Column(name = "name_ko", nullable = false, length = 60)
    val nameKo: String,

    @Column(name = "sort_order", nullable = false)
    val sortOrder: Int,
)
