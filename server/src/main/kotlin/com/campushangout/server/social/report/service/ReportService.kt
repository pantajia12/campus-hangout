package com.campushangout.server.social.report.service

import com.campushangout.server.common.error.BusinessException
import com.campushangout.server.contract.user.UserDirectory
import com.campushangout.server.social.chat.repository.ChatMessageRepository
import com.campushangout.server.social.common.SocialErrorCode
import com.campushangout.server.social.report.dto.ReportResponse
import com.campushangout.server.social.report.entity.Report
import com.campushangout.server.social.report.entity.ReportReason
import com.campushangout.server.social.report.entity.ReportTargetType
import com.campushangout.server.social.report.repository.ReportRepository
import com.campushangout.server.social.room.entity.RoomType
import com.campushangout.server.social.room.repository.ChatRoomRepository
import com.campushangout.server.social.room.repository.RoomMemberRepository
import com.campushangout.server.social.room.service.RoomLoader
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

/**
 * Reports of a meetup room, a chat message or a user. You can only report what you can see:
 * a message only as a member of its room, a user only while they are visible.
 */
@Service
@Transactional
class ReportService(
    private val reportRepository: ReportRepository,
    private val roomRepository: ChatRoomRepository,
    private val messageRepository: ChatMessageRepository,
    private val memberRepository: RoomMemberRepository,
    private val roomLoader: RoomLoader,
    private val userDirectory: UserDirectory,
    private val clock: Clock,
) {

    fun report(userId: Long, targetType: ReportTargetType, targetId: Long, reason: ReportReason, detail: String?): ReportResponse {
        val reportedUserId = reportedUserOf(userId, targetType, targetId)
        if (reportedUserId == userId) throw BusinessException(SocialErrorCode.REPORT_SELF)
        if (reportRepository.existsByReporterIdAndTargetTypeAndTargetId(userId, targetType, targetId)) {
            throw BusinessException(SocialErrorCode.REPORT_DUPLICATE)
        }
        val saved = try {
            reportRepository.saveAndFlush(
                Report(
                    reporterId = userId,
                    targetType = targetType,
                    targetId = targetId,
                    reportedUserId = reportedUserId,
                    reason = reason,
                    detail = detail?.trim()?.takeIf { it.isNotEmpty() },
                    createdAt = clock.instant(),
                ),
            )
        } catch (e: DataIntegrityViolationException) {
            // The same report sent twice at the same moment.
            throw BusinessException(SocialErrorCode.REPORT_DUPLICATE)
        }
        return ReportResponse(saved.reportId!!)
    }

    /** Who the report is about, or REPORT_TARGET_NOT_FOUND when the target does not exist or is not visible. */
    private fun reportedUserOf(userId: Long, targetType: ReportTargetType, targetId: Long): Long? = when (targetType) {
        ReportTargetType.ROOM -> {
            val room = roomRepository.findById(targetId).orElse(null)
            if (room == null || room.type != RoomType.GROUP) notFound()
            room.hostUserId
        }
        ReportTargetType.MESSAGE -> {
            val message = messageRepository.findById(targetId).orElse(null) ?: notFound()
            roomLoader.activeMember(message.roomId, userId) ?: notFound()
            // System messages ("joined", "canceled") have no sender.
            val senderMemberId = message.memberId ?: notFound()
            memberRepository.findById(senderMemberId).orElse(null)?.userId
        }
        ReportTargetType.USER -> {
            userDirectory.getSummary(targetId) ?: notFound()
            targetId
        }
    }

    private fun notFound(): Nothing = throw BusinessException(SocialErrorCode.REPORT_TARGET_NOT_FOUND)
}
