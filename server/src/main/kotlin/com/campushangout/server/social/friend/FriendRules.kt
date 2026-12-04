package com.campushangout.server.social.friend

/** Limits of knocks and friends. Keep in sync with docs/api/social.md section 6. */
object FriendRules {
    const val KNOCK_MESSAGE_MAX = 200
    const val MAX_LIST_SIZE = 100
    /** Text, because it is used as a request parameter default. */
    const val RECOMMENDATION_DEFAULT_SIZE = "20"
    const val RECOMMENDATION_MAX_SIZE = 50
    /** How many visible users are scored per request. Enough for one campus; raise it or pre-filter when it grows. */
    const val RECOMMENDATION_POOL = 300
}
