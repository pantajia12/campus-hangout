package com.campushangout.server.social.room.entity

/** GROUP = meetup room, DIRECT = 1:1 chat created by an accepted knock. Both use the same chat. */
enum class RoomType { GROUP, DIRECT }

enum class RoomMode { REAL_NAME, ANONYMOUS }

enum class JoinPolicy { OPEN, APPROVAL }

enum class MemberRole { HOST, MEMBER }

enum class JoinRequestStatus { PENDING, ACCEPTED, DECLINED, CANCELED }

/** Computed from the room's data and the current time. Never stored. */
enum class RoomStatus { OPEN, FULL, ENDED, CANCELED }
