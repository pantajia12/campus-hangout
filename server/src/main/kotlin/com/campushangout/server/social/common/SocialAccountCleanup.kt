package com.campushangout.server.social.common

import com.campushangout.server.contract.user.UserDeletingEvent
import com.campushangout.server.social.block.repository.UserBlockRepository
import com.campushangout.server.social.friend.repository.FriendshipRepository
import com.campushangout.server.social.friend.repository.KnockRepository
import com.campushangout.server.social.notification.repository.DeviceTokenRepository
import com.campushangout.server.social.report.repository.ReportRepository
import com.campushangout.server.social.room.entity.MemberRole
import com.campushangout.server.social.room.entity.RoomStatus
import com.campushangout.server.social.room.entity.RoomType
import com.campushangout.server.social.room.repository.ChatRoomRepository
import com.campushangout.server.social.room.repository.RoomJoinRequestRepository
import com.campushangout.server.social.room.repository.RoomMemberRepository
import com.campushangout.server.social.room.service.RoomMembershipService
import com.campushangout.server.social.room.service.RoomService
import org.springframework.context.event.EventListener
import org.springframework.data.domain.Pageable
import org.springframework.stereotype.Component
import java.time.Clock

/**
 * Account deletion, social side. The user leaves every room (a meetup they host that has not happened yet
 * is canceled, so members are told), and their Knocks, friendships, blocks, reports, join requests and
 * push tokens are deleted. Messages they wrote stay in the other members' history; with the account gone
 * the writer shows as "Unknown".
 */
@Component
class SocialAccountCleanup(
    private val memberRepository: RoomMemberRepository,
    private val roomRepository: ChatRoomRepository,
    private val joinRequestRepository: RoomJoinRequestRepository,
    private val roomService: RoomService,
    private val membershipService: RoomMembershipService,
    private val knockRepository: KnockRepository,
    private val friendshipRepository: FriendshipRepository,
    private val blockRepository: UserBlockRepository,
    private val reportRepository: ReportRepository,
    private val deviceTokenRepository: DeviceTokenRepository,
    private val clock: Clock,
) {

    @EventListener
    fun on(event: UserDeletingEvent) {
        val userId = event.userId
        val now = clock.instant()
        memberRepository.findAllByUserIdAndLeftAtIsNull(userId).forEach { member ->
            val room = roomRepository.findById(member.roomId).orElse(null)
            when {
                room == null || room.type == RoomType.DIRECT -> member.leftAt = now
                member.role == MemberRole.HOST -> {
                    val status = room.statusAt(now)
                    if (status != RoomStatus.CANCELED && status != RoomStatus.ENDED) roomService.cancel(userId, member.roomId)
                    member.leftAt = now
                }
                else -> membershipService.leave(userId, member.roomId)
            }
        }
        joinRequestRepository.deleteAllByUserId(userId)
        knockRepository.deleteAllByFromUserIdOrToUserId(userId, userId)
        friendshipRepository.deleteAll(friendshipRepository.findAllOf(userId, Pageable.unpaged()))
        blockRepository.deleteAllInvolving(userId)
        reportRepository.deleteAllByReporterIdOrReportedUserId(userId, userId)
        deviceTokenRepository.deleteAllByUserId(userId)
    }
}
