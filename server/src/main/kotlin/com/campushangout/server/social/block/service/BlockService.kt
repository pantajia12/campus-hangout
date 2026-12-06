package com.campushangout.server.social.block.service

import com.campushangout.server.common.error.BusinessException
import com.campushangout.server.contract.user.UserDirectory
import com.campushangout.server.social.block.dto.BlockedUserResponse
import com.campushangout.server.social.block.entity.UserBlock
import com.campushangout.server.social.block.repository.UserBlockRepository
import com.campushangout.server.social.common.SocialErrorCode
import com.campushangout.server.social.friend.dto.PersonResponse
import com.campushangout.server.social.friend.entity.Knock
import com.campushangout.server.social.friend.entity.KnockStatus
import com.campushangout.server.social.friend.repository.FriendshipRepository
import com.campushangout.server.social.friend.repository.KnockRepository
import com.campushangout.server.social.room.repository.RoomMemberRepository
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

/**
 * Block and unblock. Blocking also ends what connects the two: a waiting Knock is closed, a friendship
 * ends and the 1:1 chat closes for both. Unblocking does not bring those back (Knock again).
 */
@Service
@Transactional
class BlockService(
    private val repository: UserBlockRepository,
    private val userDirectory: UserDirectory,
    private val knockRepository: KnockRepository,
    private val friendshipRepository: FriendshipRepository,
    private val memberRepository: RoomMemberRepository,
    private val clock: Clock,
) {

    fun block(userId: Long, targetId: Long): PersonResponse {
        if (targetId == userId) throw BusinessException(SocialErrorCode.BLOCK_SELF)
        val target = userDirectory.getSummary(targetId) ?: throw BusinessException(SocialErrorCode.BLOCK_TARGET_NOT_FOUND)
        val now = clock.instant()
        if (!repository.existsByBlockerIdAndBlockedId(userId, targetId)) {
            try {
                repository.saveAndFlush(UserBlock(blockerId = userId, blockedId = targetId, createdAt = now))
            } catch (e: DataIntegrityViolationException) {
                // Blocked twice at the same moment: the unique pair kept one row, which is what we want.
            }
        }
        knockRepository.findByPendingPair(Knock.pairKey(userId, targetId))?.close(KnockStatus.CANCELED, now)
        friendshipRepository.findByUserLowIdAndUserHighId(minOf(userId, targetId), maxOf(userId, targetId))?.let { friendship ->
            memberRepository.findAllByRoomIdAndLeftAtIsNullOrderByMemberIdAsc(friendship.roomId).forEach { it.leftAt = now }
            friendshipRepository.delete(friendship)
        }
        return PersonResponse.from(target)
    }

    /** Unblocking someone who is not blocked is fine. */
    fun unblock(userId: Long, targetId: Long) {
        repository.findByBlockerIdAndBlockedId(userId, targetId)?.let(repository::delete)
    }

    @Transactional(readOnly = true)
    fun list(userId: Long): List<BlockedUserResponse> {
        val rows = repository.findAllByBlockerIdOrderByBlockIdDesc(userId)
        val users = userDirectory.getSummaries(rows.map { it.blockedId })
        return rows.map { row ->
            BlockedUserResponse(
                user = users[row.blockedId]?.let(PersonResponse::from) ?: PersonResponse.unknown(row.blockedId),
                blockedAt = row.createdAt,
            )
        }
    }
}
