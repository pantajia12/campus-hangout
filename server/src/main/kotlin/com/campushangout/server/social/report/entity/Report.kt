package com.campushangout.server.social.report.entity

import com.campushangout.server.common.persistence.UtcInstantConverter
import jakarta.persistence.Column
import jakarta.persistence.Convert
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.time.Instant

enum class ReportTargetType { ROOM, MESSAGE, USER }

enum class ReportReason { SPAM, HARASSMENT, INAPPROPRIATE, OTHER }

/**
 * A report from a user (docs/api/social.md section 7). Kept for the admin review that comes later.
 * `reportedUserId` is who the report is really about (message sender, room host, the user), so an admin can
 * see it even in anonymous rooms, where the reporter only saw a nickname.
 */
@Entity
@Table(
    name = "reports",
    uniqueConstraints = [UniqueConstraint(name = "ux_reports_once", columnNames = ["reporter_id", "target_type", "target_id"])],
)
class Report(

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "report_id")
    val reportId: Long? = null,

    @Column(name = "reporter_id", nullable = false)
    val reporterId: Long,

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false, length = 10)
    val targetType: ReportTargetType,

    @Column(name = "target_id", nullable = false)
    val targetId: Long,

    @Column(name = "reported_user_id")
    val reportedUserId: Long?,

    @Enumerated(EnumType.STRING)
    @Column(name = "reason", nullable = false, length = 20)
    val reason: ReportReason,

    @Column(name = "detail", length = 500)
    val detail: String?,

    @Convert(converter = UtcInstantConverter::class)
    @Column(name = "created_at", nullable = false)
    val createdAt: Instant,
)
