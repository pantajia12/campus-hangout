package com.campushangout.server.account.repository

import com.campushangout.server.account.entity.UserConsent
import org.springframework.data.jpa.repository.JpaRepository

interface UserConsentRepository : JpaRepository<UserConsent, Long>
