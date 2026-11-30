package com.campushangout.server.social.friend.service

import com.campushangout.server.contract.user.UserDirectory
import com.campushangout.server.social.friend.FriendRules
import com.campushangout.server.social.friend.dto.FriendResponse
import com.campushangout.server.social.friend.repository.FriendshipRepository
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
@Transactional(readOnly = true)
class FriendService(
    private val friendshipRepository: FriendshipRepository,
    private val userDirectory: UserDirectory,
) {

    /** My friends, newest friendship first. Friends who are no longer visible are left out. */
    fun friends(userId: Long): List<FriendResponse> {
        val rows = friendshipRepository.findAllOf(userId, PageRequest.of(0, FriendRules.MAX_LIST_SIZE))
        val users = userDirectory.getSummaries(rows.map { it.otherThan(userId) })
        return rows.mapNotNull { friendship ->
            users[friendship.otherThan(userId)]?.let { FriendResponse(user = it, roomId = friendship.roomId, since = friendship.createdAt) }
        }
    }
}
