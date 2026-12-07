package com.campushangout.server.social.room.repository

import com.campushangout.server.social.room.entity.ChatRoom
import com.campushangout.server.social.room.entity.JoinRequestStatus
import com.campushangout.server.social.room.entity.MemberRole
import com.campushangout.server.social.room.entity.RoomCategory
import com.campushangout.server.social.room.entity.RoomJoinRequest
import com.campushangout.server.social.room.entity.RoomMember
import com.campushangout.server.social.room.entity.RoomType
import jakarta.persistence.LockModeType
import org.springframework.data.domain.Pageable
import org.springframework.data.domain.Slice
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param

interface RoomCategoryRepository : JpaRepository<RoomCategory, Long> {

    fun findAllByOrderBySortOrderAsc(): List<RoomCategory>
}

interface ChatRoomRepository : JpaRepository<ChatRoom, Long> {

    /** Locks the room row, so two people cannot take the last seat at the same time. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ChatRoom r where r.roomId = :roomId")
    fun findByIdForUpdate(@Param("roomId") roomId: Long): ChatRoom?

    @Query(
        """
        select r from ChatRoom r, RoomMember m
        where m.roomId = r.roomId and m.userId = :userId and m.leftAt is null and r.type = :type
        order by r.startsAt desc, r.roomId desc
        """
    )
    fun findJoinedRooms(
        @Param("userId") userId: Long,
        @Param("type") type: RoomType,
        pageable: Pageable,
    ): Slice<ChatRoom>

    @Query(
        """
        select r from ChatRoom r, RoomMember m
        where m.roomId = r.roomId and m.userId = :userId and m.leftAt is null and r.type = :type
          and m.role = :role
        order by r.startsAt desc, r.roomId desc
        """
    )
    fun findJoinedRoomsWithRole(
        @Param("userId") userId: Long,
        @Param("type") type: RoomType,
        @Param("role") role: MemberRole,
        pageable: Pageable,
    ): Slice<ChatRoom>
}

interface RoomMemberRepository : JpaRepository<RoomMember, Long> {

    fun findByRoomIdAndUserIdAndLeftAtIsNull(roomId: Long, userId: Long): RoomMember?

    fun findAllByRoomIdAndLeftAtIsNullOrderByMemberIdAsc(roomId: Long): List<RoomMember>

    fun findAllByRoomIdInAndLeftAtIsNullOrderByMemberIdAsc(roomIds: Collection<Long>): List<RoomMember>

    fun findAllByUserIdAndLeftAtIsNullAndRoomIdIn(userId: Long, roomIds: Collection<Long>): List<RoomMember>

    fun findFirstByRoomIdAndRoleAndLeftAtIsNull(roomId: Long, role: MemberRole): RoomMember?

    fun existsByRoomIdAndNicknameIgnoreCaseAndLeftAtIsNull(roomId: Long, nickname: String): Boolean

    /** Members (past and present) of a room who are these users, to hide what blocked people wrote. */
    fun findAllByRoomIdAndUserIdIn(roomId: Long, userIds: Collection<Long>): List<RoomMember>

    /** Account deletion: every room the user is still in. */
    fun findAllByUserIdAndLeftAtIsNull(userId: Long): List<RoomMember>
}

interface RoomJoinRequestRepository : JpaRepository<RoomJoinRequest, Long> {

    fun findByRoomIdAndUserIdAndStatus(roomId: Long, userId: Long, status: JoinRequestStatus): RoomJoinRequest?

    fun findAllByRoomIdAndStatusOrderByCreatedAtAsc(roomId: Long, status: JoinRequestStatus): List<RoomJoinRequest>

    fun findAllByUserIdAndStatusAndRoomIdIn(
        userId: Long,
        status: JoinRequestStatus,
        roomIds: Collection<Long>,
    ): List<RoomJoinRequest>

    fun countByRoomIdAndStatus(roomId: Long, status: JoinRequestStatus): Long

    /** Account deletion. */
    fun deleteAllByUserId(userId: Long)
}
