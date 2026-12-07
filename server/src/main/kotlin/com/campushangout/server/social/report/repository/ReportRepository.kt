package com.campushangout.server.social.report.repository

import com.campushangout.server.social.report.entity.Report
import com.campushangout.server.social.report.entity.ReportTargetType
import org.springframework.data.jpa.repository.JpaRepository

interface ReportRepository : JpaRepository<Report, Long> {

    fun existsByReporterIdAndTargetTypeAndTargetId(reporterId: Long, targetType: ReportTargetType, targetId: Long): Boolean

    /** Account deletion: reports by the user and about the user. */
    fun deleteAllByReporterIdOrReportedUserId(reporterId: Long, reportedUserId: Long)
}
