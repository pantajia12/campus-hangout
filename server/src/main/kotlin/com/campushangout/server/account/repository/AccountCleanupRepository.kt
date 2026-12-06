package com.campushangout.server.account.repository

import com.campushangout.server.account.entity.StudentVerification
import org.springframework.data.repository.Repository

/** Queries used only when an account is deleted. */
interface AccountCleanupRepository : Repository<StudentVerification, Long> {

    fun findAllByUserUserId(userId: Long): List<StudentVerification>

    fun deleteAll(entities: Iterable<StudentVerification>)
}
