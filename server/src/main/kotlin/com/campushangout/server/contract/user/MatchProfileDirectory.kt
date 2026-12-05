package com.campushangout.server.contract.user

/**
 * Data for friend recommendations: the languages and interests of users, for the social area.
 * Implemented by the profile area. Changing this interface needs approval from both backend owners.
 *
 * Same visibility rule as [UserDirectory]: only approved users with a profile.
 * The profile area only hands out candidates; how they are scored stays in the social area.
 */
interface MatchProfileDirectory {

    /** `null` if the user does not exist, is not approved, or has no profile yet. */
    fun getMatchProfile(userId: Long): MatchProfile?

    /** Visible users except [excludeUserIds], newest first, at most [limit]. */
    fun findCandidates(excludeUserIds: Collection<Long>, limit: Int): List<MatchProfile>
}

data class MatchProfile(
    val summary: UserSummary,
    /** Ids from `GET /api/v1/languages`. */
    val languageIds: Set<Long>,
    /** Ids from `GET /api/v1/interests`. */
    val interestIds: Set<Long>,
)
