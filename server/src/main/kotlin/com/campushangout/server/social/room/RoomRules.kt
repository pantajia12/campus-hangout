package com.campushangout.server.social.room

import java.time.Duration

/** Every room limit in one place. Keep docs/api/social.md in sync when changing a value. */
object RoomRules {
    const val TITLE_MAX = 40
    const val DESCRIPTION_MAX = 1000
    const val LOCATION_MAX = 100
    const val MIN_MEMBERS = 2
    const val MAX_MEMBERS = 30
    const val NICKNAME_MIN = 2
    const val NICKNAME_MAX = 20

    /** A meetup counts as ended this long after it starts. Members can still chat; nobody can join. */
    val ENDED_AFTER: Duration = Duration.ofHours(12)

    const val DEFAULT_PAGE_SIZE = 20
    const val MAX_PAGE_SIZE = 100

    /** Anonymous members get one of the app's avatar colors (1..N) based on their member id. */
    const val AVATAR_COLOR_COUNT = 4

    /** Members shown on a room card or in the room header. */
    const val MEMBER_PREVIEW_SIZE = 3
}
