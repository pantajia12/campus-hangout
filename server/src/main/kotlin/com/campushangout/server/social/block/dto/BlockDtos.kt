package com.campushangout.server.social.block.dto

import com.campushangout.server.social.friend.dto.PersonResponse
import jakarta.validation.constraints.NotNull
import java.time.Instant

data class BlockRequest(
    @field:NotNull
    val userId: Long?,
)

data class BlockedUserResponse(
    val user: PersonResponse,
    val blockedAt: Instant,
)
