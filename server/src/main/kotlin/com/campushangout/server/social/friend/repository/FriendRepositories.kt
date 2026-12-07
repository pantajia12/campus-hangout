package com.campushangout.server.social.friend.repository

import com.campushangout.server.social.friend.entity.Friendship
import com.campushangout.server.social.friend.entity.Knock
import com.campushangout.server.social.friend.entity.KnockStatus
import jakarta.persistence.LockModeType
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param

interface KnockRepository : JpaRepository<Knock, Long> {

    /** Locks the knock, so accepting and canceling at the same moment cannot both win. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select k from Knock k where k.knockId = :knockId")
    fun findByIdForUpdate(@Param("knockId") knockId: Long): Knock?

    fun existsByPendingPair(pendingPair: String): Boolean

    fun findByPendingPair(pendingPair: String): Knock?

    /** Account deletion: every knock the user sent or received. */
    fun deleteAllByFromUserIdOrToUserId(fromUserId: Long, toUserId: Long)

    fun findAllByToUserIdAndStatusOrderByKnockIdDesc(toUserId: Long, status: KnockStatus, pageable: Pageable): List<Knock>

    fun findAllByFromUserIdAndStatusOrderByKnockIdDesc(fromUserId: Long, status: KnockStatus, pageable: Pageable): List<Knock>
}

interface FriendshipRepository : JpaRepository<Friendship, Long> {

    fun findByUserLowIdAndUserHighId(userLowId: Long, userHighId: Long): Friendship?

    @Query(
        """
        select f from Friendship f
        where f.userLowId = :userId or f.userHighId = :userId
        order by f.friendshipId desc
        """
    )
    fun findAllOf(@Param("userId") userId: Long, pageable: Pageable): List<Friendship>

    fun findByRoomId(roomId: Long): Friendship?
}
