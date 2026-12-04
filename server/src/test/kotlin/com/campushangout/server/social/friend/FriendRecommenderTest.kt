package com.campushangout.server.social.friend

import com.campushangout.server.contract.user.MatchProfile
import com.campushangout.server.contract.user.UserSummary
import com.campushangout.server.social.friend.service.FriendRecommender
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class FriendRecommenderTest {

    private fun person(id: Long, country: String?, languages: Set<Long>, interests: Set<Long>) = MatchProfile(
        summary = UserSummary(userId = id, displayName = "User $id", nationality = country, major = null, avatarColor = 1),
        languageIds = languages,
        interestIds = interests,
    )

    private val me = person(1, "KR", languages = setOf(1, 2), interests = setOf(10, 11, 12))

    @Test
    fun `shared interests weigh most, then languages, then a different country`() {
        val same = person(2, "NO", languages = setOf(1, 2), interests = setOf(10, 11, 12))
        assertThat(FriendRecommender.score(me, same).score).isEqualTo(1.0)

        // 1 of 4 distinct interests (0.6 x 0.25), 1 of 2 languages (0.3 x 0.5), other country (0.1).
        val some = person(3, "NO", languages = setOf(1), interests = setOf(10, 99))
        val match = FriendRecommender.score(me, some)
        assertThat(match.score).isEqualTo(0.4)
        assertThat(match.sharedInterestIds).containsExactly(10L)
        assertThat(match.sharedLanguageIds).containsExactly(1L)

        val nothing = person(4, "KR", languages = emptySet(), interests = emptySet())
        assertThat(FriendRecommender.score(me, nothing).score).isEqualTo(0.0)
        // Unknown nationality gives no bonus.
        assertThat(FriendRecommender.score(me, person(5, null, emptySet(), emptySet())).score).isEqualTo(0.0)
    }

    @Test
    fun `ranking puts the best match first, newer users first on a tie, and leaves me out`() {
        val best = person(2, "NO", setOf(1, 2), setOf(10, 11, 12))
        val tieOld = person(3, "KR", emptySet(), emptySet())
        val tieNew = person(4, "KR", emptySet(), emptySet())

        val ranked = FriendRecommender.rank(me, listOf(tieOld, me, tieNew, best), size = 10)

        assertThat(ranked.map { it.profile.summary.userId }).containsExactly(2L, 4L, 3L)
        assertThat(FriendRecommender.rank(me, listOf(tieOld, tieNew, best), size = 1)).hasSize(1)
    }
}
