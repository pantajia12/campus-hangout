package com.campushangout.server.account.repository

import com.campushangout.server.account.entity.StudentVerification
import com.campushangout.server.account.entity.StudentVerificationStatus
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param

interface StudentVerificationRepository :
    JpaRepository<StudentVerification, Long> {

    fun findTopByUserUserIdOrderBySubmittedAtDescVerificationIdDesc(
        userId: Long
    ): StudentVerification?

    @EntityGraph(attributePaths = ["user"])
    fun findAllByOrderBySubmittedAtDescVerificationIdDesc():
        List<StudentVerification>

    @EntityGraph(attributePaths = ["user"])
    fun findAllByStatusOrderBySubmittedAtDescVerificationIdDesc(
        status: StudentVerificationStatus
    ): List<StudentVerification>

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
        """
        SELECT v FROM StudentVerification v
        WHERE v.verificationId = :verificationId
        """
    )
    fun findByIdForUpdate(
        @Param("verificationId") verificationId: Long
    ): StudentVerification?
}
