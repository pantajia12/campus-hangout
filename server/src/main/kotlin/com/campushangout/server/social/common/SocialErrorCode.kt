package com.campushangout.server.social.common

import com.campushangout.server.common.error.ApiErrorCode
import org.springframework.http.HttpStatus

/** Error codes of the social area (rooms, chat, knocks, friends, reports). See docs/api/social.md. */
enum class SocialErrorCode(
    override val status: HttpStatus,
    override val message: String,
) : ApiErrorCode {

    ROOM_NOT_FOUND(HttpStatus.NOT_FOUND, "Room not found."),
    ROOM_CATEGORY_NOT_FOUND(HttpStatus.BAD_REQUEST, "Unknown room category."),
    ROOM_START_IN_PAST(HttpStatus.BAD_REQUEST, "The meetup must start in the future."),
    ROOM_NICKNAME_REQUIRED(HttpStatus.BAD_REQUEST, "A nickname (2-20 characters) is required in anonymous rooms."),
    ROOM_NOT_HOST(HttpStatus.FORBIDDEN, "Only the host can do this."),
    ROOM_NOT_MEMBER(HttpStatus.FORBIDDEN, "Only members of this room can do this."),
    ROOM_CAPACITY_TOO_SMALL(HttpStatus.CONFLICT, "Capacity cannot be lower than the current number of members."),
    ROOM_CLOSED(HttpStatus.CONFLICT, "The meetup has ended or was canceled."),
    ROOM_FULL(HttpStatus.CONFLICT, "The room is full."),
    ROOM_ALREADY_MEMBER(HttpStatus.CONFLICT, "You are already a member of this room."),
    ROOM_REQUEST_ALREADY_PENDING(HttpStatus.CONFLICT, "You already asked to join this room."),
    ROOM_NICKNAME_TAKEN(HttpStatus.CONFLICT, "Another member of this room uses this nickname."),
    ROOM_HOST_CANNOT_LEAVE(HttpStatus.CONFLICT, "The host cannot leave. Cancel the meetup instead."),
    ROOM_REQUEST_NOT_FOUND(HttpStatus.NOT_FOUND, "Join request not found."),
    CHAT_ROOM_READ_ONLY(HttpStatus.CONFLICT, "The meetup was canceled, so this chat is read-only."),
    ;

    override val code: String get() = name
}
