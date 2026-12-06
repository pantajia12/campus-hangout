package com.campushangout.server.social.friend.service

import com.campushangout.server.common.error.BusinessException
import com.campushangout.server.contract.user.UserDirectory
import com.campushangout.server.contract.user.UserSummary
import com.campushangout.server.social.block.service.Blocks
import com.campushangout.server.social.chat.dto.SocketEvent
import com.campushangout.server.social.chat.socket.ChatSocketHub
import com.campushangout.server.social.common.SocialErrorCode
import com.campushangout.server.social.friend.FriendRules
import com.campushangout.server.social.friend.dto.AcceptKnockResponse
import com.campushangout.server.social.friend.dto.KnockResponse
import com.campushangout.server.social.friend.dto.PersonResponse
import com.campushangout.server.social.friend.entity.Friendship
import com.campushangout.server.social.friend.entity.Knock
import com.campushangout.server.social.friend.entity.KnockStatus
import com.campushangout.server.social.friend.repository.FriendshipRepository
import com.campushangout.server.social.friend.repository.KnockRepository
import com.campushangout.server.social.notification.service.PushMessage
import com.campushangout.server.social.notification.service.PushNotifier
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

/** Knocks: send, list, accept (friends + 1:1 chat), decline, cancel. People show their nickname (else the real name). */
@Service
@Transactional
class KnockService(
    private val knockRepository: KnockRepository,
    private val friendshipRepository: FriendshipRepository,
    private val directChats: DirectChats,
    private val userDirectory: UserDirectory,
    private val hub: ChatSocketHub,
    private val clock: Clock,
    private val blocks: Blocks,
    private val push: PushNotifier,
) {

    fun send(userId: Long, toUserId: Long, message: String): KnockResponse {
        if (toUserId == userId) throw BusinessException(SocialErrorCode.KNOCK_SELF)
        val users = userDirectory.getSummaries(listOf(userId, toUserId))
        // Blocked either way looks like "no such user", so a block is never revealed.
        if (users[toUserId] == null || blocks.between(userId, toUserId)) {
            throw BusinessException(SocialErrorCode.KNOCK_TARGET_NOT_FOUND)
        }
        if (friendshipOf(userId, toUserId) != null) throw BusinessException(SocialErrorCode.KNOCK_ALREADY_FRIENDS)
        if (knockRepository.existsByPendingPair(Knock.pairKey(userId, toUserId))) {
            throw BusinessException(SocialErrorCode.KNOCK_ALREADY_PENDING)
        }
        val knock = try {
            knockRepository.saveAndFlush(
                Knock(fromUserId = userId, toUserId = toUserId, message = message.trim(), createdAt = clock.instant()),
            )
        } catch (e: DataIntegrityViolationException) {
            // The other person knocked at the same moment; the unique pending pair stopped the second knock.
            throw BusinessException(SocialErrorCode.KNOCK_ALREADY_PENDING)
        }
        val knockId = knock.knockId!!
        hub.publishAfterCommit(listOf(toUserId)) { SocketEvent(SocketEvent.KNOCK_RECEIVED, knockId = knockId) }
        push.notifyAfterCommit(
            listOf(toUserId),
            PushMessage.knockReceived(knockId = knockId, from = users[userId]?.publicName().orEmpty(), text = knock.message),
        )
        return view(knock, users)
    }

    /** Pending knocks I received (default) or sent, newest first. */
    @Transactional(readOnly = true)
    fun list(userId: Long, box: String): List<KnockResponse> {
        val page = PageRequest.of(0, FriendRules.MAX_LIST_SIZE)
        val knocks = if (box.equals(BOX_SENT, ignoreCase = true)) {
            knockRepository.findAllByFromUserIdAndStatusOrderByKnockIdDesc(userId, KnockStatus.PENDING, page)
        } else {
            knockRepository.findAllByToUserIdAndStatusOrderByKnockIdDesc(userId, KnockStatus.PENDING, page)
        }
        val hidden = blocks.eitherWay(userId)
        val visible = knocks.filter { it.fromUserId !in hidden && it.toUserId !in hidden }
        val users = userDirectory.getSummaries(visible.flatMap { listOf(it.fromUserId, it.toUserId) })
        return visible.map { view(it, users) }
    }

    /** Receiver only. Both become friends and get a 1:1 chat that starts with the knock message. */
    fun accept(userId: Long, knockId: Long): AcceptKnockResponse {
        val knock = pendingKnock(knockId)
        if (knock.toUserId != userId) throw BusinessException(SocialErrorCode.KNOCK_NOT_RECEIVER)
        val now = clock.instant()
        val roomId = friendshipOf(knock.fromUserId, knock.toUserId)?.roomId ?: run {
            val opened = directChats.open(knock, now)
            friendshipRepository.save(Friendship.of(knock.fromUserId, knock.toUserId, opened, now))
            opened
        }
        knock.roomId = roomId
        knock.close(KnockStatus.ACCEPTED, now)
        hub.publishAfterCommit(listOf(knock.fromUserId)) {
            SocketEvent(SocketEvent.KNOCK_ACCEPTED, roomId = roomId, knockId = knockId)
        }
        val accepter = userDirectory.getSummary(userId)?.publicName().orEmpty()
        push.notifyAfterCommit(listOf(knock.fromUserId), PushMessage.knockAccepted(roomId = roomId, by = accepter))
        return AcceptKnockResponse(roomId)
    }

    /** Receiver only. The sender is not told; the knock just leaves their sent list. */
    fun decline(userId: Long, knockId: Long) {
        val knock = pendingKnock(knockId)
        if (knock.toUserId != userId) throw BusinessException(SocialErrorCode.KNOCK_NOT_RECEIVER)
        knock.close(KnockStatus.DECLINED, clock.instant())
    }

    /** Sender only. */
    fun cancel(userId: Long, knockId: Long) {
        val knock = pendingKnock(knockId)
        if (knock.fromUserId != userId) throw BusinessException(SocialErrorCode.KNOCK_NOT_SENDER)
        knock.close(KnockStatus.CANCELED, clock.instant())
    }

    private fun pendingKnock(knockId: Long): Knock {
        val knock = knockRepository.findByIdForUpdate(knockId)
        if (knock == null || knock.status != KnockStatus.PENDING) throw BusinessException(SocialErrorCode.KNOCK_NOT_FOUND)
        return knock
    }

    private fun friendshipOf(a: Long, b: Long): Friendship? =
        friendshipRepository.findByUserLowIdAndUserHighId(minOf(a, b), maxOf(a, b))

    private fun view(knock: Knock, users: Map<Long, UserSummary>) = KnockResponse(
        id = knock.knockId!!,
        from = users[knock.fromUserId]?.let(PersonResponse::from) ?: PersonResponse.unknown(knock.fromUserId),
        to = users[knock.toUserId]?.let(PersonResponse::from) ?: PersonResponse.unknown(knock.toUserId),
        message = knock.message,
        status = knock.status,
        roomId = knock.roomId,
        createdAt = knock.createdAt,
    )

    private companion object {
        const val BOX_SENT = "sent"
    }
}
