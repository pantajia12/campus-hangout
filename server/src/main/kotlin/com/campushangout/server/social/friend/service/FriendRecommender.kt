package com.campushangout.server.social.friend.service

import com.campushangout.server.contract.user.MatchProfile
import kotlin.math.roundToInt

/**
 * Our own scoring for friend recommendations (no outside service): a number from 0 to 1.
 *
 * - 60%: shared interests, as the Jaccard index (shared / all distinct interests of both).
 * - 30%: shared languages, also as a Jaccard index, so two people can actually talk.
 * - 10%: a different nationality, because the app is for meeting students from other countries.
 *
 * Pure function, so the rules are easy to test and to tune.
 */
object FriendRecommender {

    private const val INTEREST_WEIGHT = 0.6
    private const val LANGUAGE_WEIGHT = 0.3
    private const val NATIONALITY_WEIGHT = 0.1

    data class Match(val profile: MatchProfile, val sharedInterestIds: List<Long>, val sharedLanguageIds: List<Long>, val score: Double)

    fun score(me: MatchProfile, other: MatchProfile): Match {
        val sharedInterests = me.interestIds intersect other.interestIds
        val sharedLanguages = me.languageIds intersect other.languageIds
        val myCountry = me.summary.nationality
        val theirCountry = other.summary.nationality
        val differentCountry = myCountry != null && theirCountry != null && !myCountry.equals(theirCountry, ignoreCase = true)
        val raw = INTEREST_WEIGHT * jaccard(sharedInterests.size, me.interestIds, other.interestIds) +
            LANGUAGE_WEIGHT * jaccard(sharedLanguages.size, me.languageIds, other.languageIds) +
            (if (differentCountry) NATIONALITY_WEIGHT else 0.0)
        return Match(
            profile = other,
            sharedInterestIds = sharedInterests.sorted(),
            sharedLanguageIds = sharedLanguages.sorted(),
            score = (raw * 100).roundToInt() / 100.0,
        )
    }

    /** Best match first; among equal scores, newer users first. */
    fun rank(me: MatchProfile, candidates: List<MatchProfile>, size: Int): List<Match> =
        candidates.asSequence()
            .filter { it.summary.userId != me.summary.userId }
            .map { score(me, it) }
            .sortedWith(compareByDescending<Match> { it.score }.thenByDescending { it.profile.summary.userId })
            .take(size)
            .toList()

    private fun jaccard(shared: Int, a: Set<Long>, b: Set<Long>): Double {
        val union = (a union b).size
        return if (union == 0) 0.0 else shared.toDouble() / union
    }
}
