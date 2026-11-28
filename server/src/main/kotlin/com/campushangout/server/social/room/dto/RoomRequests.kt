package com.campushangout.server.social.room.dto

import com.campushangout.server.social.room.RoomRules
import com.campushangout.server.social.room.entity.JoinPolicy
import com.campushangout.server.social.room.entity.RoomMode
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import java.time.Instant

/*
 * Fields are nullable so that a missing field becomes a 400 INVALID_INPUT with details
 * (from the validation annotations) instead of an unreadable-body error.
 */

data class CreateRoomRequest(
    @field:NotBlank
    @field:Size(max = RoomRules.TITLE_MAX)
    val title: String?,

    @field:Size(max = RoomRules.DESCRIPTION_MAX)
    val description: String? = null,

    @field:NotNull
    val categoryId: Long?,

    @field:NotNull
    val startsAt: Instant?,

    @field:NotBlank
    @field:Size(max = RoomRules.LOCATION_MAX)
    val location: String?,

    @field:NotNull
    @field:Min(RoomRules.MIN_MEMBERS.toLong())
    @field:Max(RoomRules.MAX_MEMBERS.toLong())
    val maxMembers: Int?,

    @field:NotNull
    val mode: RoomMode?,

    @field:NotNull
    val joinPolicy: JoinPolicy?,

    @field:Size(max = RoomRules.NICKNAME_MAX)
    val hostNickname: String? = null,
)

/** Only the fields that are sent are changed. */
data class UpdateRoomRequest(
    @field:Size(max = RoomRules.TITLE_MAX)
    val title: String? = null,

    @field:Size(max = RoomRules.DESCRIPTION_MAX)
    val description: String? = null,

    val startsAt: Instant? = null,

    @field:Size(max = RoomRules.LOCATION_MAX)
    val location: String? = null,

    @field:Min(RoomRules.MIN_MEMBERS.toLong())
    @field:Max(RoomRules.MAX_MEMBERS.toLong())
    val maxMembers: Int? = null,

    val joinPolicy: JoinPolicy? = null,
)

data class JoinRoomRequest(
    @field:Size(max = RoomRules.NICKNAME_MAX)
    val nickname: String? = null,
)
