package com.campushangout.server.social.block.repository

import com.campushangout.server.social.block.entity.UserBlock
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param

interface UserBlockRepository : JpaRepository<UserBlock, Long> {

    fun existsByBlockerIdAndBlockedId(blockerId: Long, blockedId: Long): Boolean

    fun findByBlockerIdAndBlockedId(blockerId: Long, blockedId: Long): UserBlock?

    fun findAllByBlockerIdOrderByBlockIdDesc(blockerId: Long): List<UserBlock>

    fun findAllByBlockedId(blockedId: Long): List<UserBlock>

    @Modifying
    @Query("delete from UserBlock b where b.blockerId = :userId or b.blockedId = :userId")
    fun deleteAllInvolving(@Param("userId") userId: Long)
}
