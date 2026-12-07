package com.campushangout.server.social.friend.service

import com.campushangout.server.contract.user.MatchProfileDirectory
import com.campushangout.server.social.block.service.Blocks
import com.campushangout.server.contract.user.UserDirectory
import com.campushangout.server.social.friend.FriendRules
import com.campushangout.server.social.friend.dto.FriendResponse
import com.campushangout.server.social.friend.dto.PersonResponse
import com.campushangout.server.social.friend.dto.RecommendationResponse
import com.campushangout.server.social.friend.entity.KnockStatus
import com.campushangout.server.social.friend.repository.FriendshipRepository
import com.campushangout.server.social.friend.repository.KnockRepository
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Pageable
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
@Transactional(readOnly = true)
class FriendService(
    private val friendshipRepository: FriendshipRepository,
    private val knockRepository: KnockRepository,
    private val userDirectory: UserDirectory,
    private val matchProfiles: MatchProfileDirectory,
    private val blocks: Blocks,
) {

    /** My friends, newest friendship first. Friends who are no longer visible are left out. */
    fun friends(userId: Long): List<FriendResponse> {
        val rows = friendshipRepository.findAllOf(userId, PageRequest.of(0, FriendRules.MAX_LIST_SIZE))
        val users = userDirectory.getSummaries(rows.map { it.otherThan(userId) })
        return rows.mapNotNull { friendship ->
            users[friendship.otherThan(userId)]?.let {
                FriendResponse(user = PersonResponse.from(it), roomId = friendship.roomId, since = friendship.createdAt)
            }
        }
    }

    /**
     * People I am not friends with and have no pending knock with, best match first.
     * Empty when I have no visible profile yet.
     */
    fun recommendations(userId: Long, size: Int): List<RecommendationResponse> {
        val me = matchProfiles.getMatchProfile(userId) ?: return emptyList()
        val all = Pageable.unpaged()
        val excluded = buildSet {
            add(userId)
            friendshipRepository.findAllOf(userId, all).forEach { add(it.otherThan(userId)) }
            knockRepository.findAllByFromUserIdAndStatusOrderByKnockIdDesc(userId, KnockStatus.PENDING, all).forEach { add(it.toUserId) }
            knockRepository.findAllByToUserIdAndStatusOrderByKnockIdDesc(userId, KnockStatus.PENDING, all).forEach { add(it.fromUserId) }
            addAll(blocks.eitherWay(userId))
        }
        val candidates = matchProfiles.findCandidates(excluded, FriendRules.RECOMMENDATION_POOL)
        val limit = size.coerceIn(1, FriendRules.RECOMMENDATION_MAX_SIZE)
        return FriendRecommender.rank(me, candidates, limit).map {
            RecommendationResponse(
                user = PersonResponse.from(it.profile.summary),
                sharedInterestIds = it.sharedInterestIds,
                sharedLanguageIds = it.sharedLanguageIds,
                score = it.score,
            )
        }
    }
}
