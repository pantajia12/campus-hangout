package com.campushangout.server.account.repository

import com.campushangout.server.account.entity.User
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param

interface UserRepository : JpaRepository<User, Long> {

    fun findByEmail(email: String): User?

    fun existsByEmail(email: String): Boolean

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
        """
        SELECT u FROM User u
        WHERE u.userId = :userId
        """
    )
    fun findByIdForUpdate(
        @Param("userId") userId: Long
    ): User?
}
