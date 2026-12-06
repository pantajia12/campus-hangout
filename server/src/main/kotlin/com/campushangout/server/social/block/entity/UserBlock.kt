package com.campushangout.server.social.block.entity

import com.campushangout.server.common.persistence.UtcInstantConverter
import jakarta.persistence.Column
import jakarta.persistence.Convert
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.time.Instant

/** [blockerId] does not want to see or hear from [blockedId] (docs/api/social.md section 8). */
@Entity
@Table(
    name = "user_blocks",
    uniqueConstraints = [UniqueConstraint(name = "ux_user_blocks_pair", columnNames = ["blocker_id", "blocked_id"])],
)
class UserBlock(

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "block_id")
    val blockId: Long? = null,

    @Column(name = "blocker_id", nullable = false)
    val blockerId: Long,

    @Column(name = "blocked_id", nullable = false)
    val blockedId: Long,

    @Convert(converter = UtcInstantConverter::class)
    @Column(name = "created_at", nullable = false)
    val createdAt: Instant,
)
