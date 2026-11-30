package com.campushangout.server.social.friend

import com.campushangout.server.account.config.JwtTokenProvider
import com.campushangout.server.account.entity.User
import com.campushangout.server.account.repository.UserRepository
import com.campushangout.server.profile.entity.UserInterest
import com.campushangout.server.profile.entity.UserInterestId
import com.campushangout.server.profile.entity.UserLanguage
import com.campushangout.server.profile.entity.UserLanguageId
import com.campushangout.server.profile.entity.UserProfile
import com.campushangout.server.profile.repository.UserInterestRepository
import com.campushangout.server.profile.repository.UserLanguageRepository
import com.campushangout.server.profile.repository.UserProfileRepository
import com.jayway.jsonpath.JsonPath
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.MediaType
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/** Find friends -> Recommended, through HTTP: profile data comes in through the contract, scoring happens in social. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class RecommendationApiTest {

    @Autowired lateinit var mockMvc: MockMvc
    @Autowired lateinit var userRepository: UserRepository
    @Autowired lateinit var userProfileRepository: UserProfileRepository
    @Autowired lateinit var userLanguageRepository: UserLanguageRepository
    @Autowired lateinit var userInterestRepository: UserInterestRepository
    @Autowired lateinit var jwtTokenProvider: JwtTokenProvider

    private data class TestUser(val userId: Long, val token: String)

    private fun user(name: String, country: String, languages: List<Long>, interests: List<Long>, verified: Boolean = true): TestUser {
        val userId = userRepository.save(
            User(email = "rec-${UUID.randomUUID()}@test.com", password = "encoded", verified = verified),
        ).userId!!
        userProfileRepository.save(UserProfile(userId = userId, name = name, nationality = country, major = "Design", bio = null, color = 2))
        languages.forEach { userLanguageRepository.save(UserLanguage(UserLanguageId(userId, it))) }
        interests.forEach { userInterestRepository.save(UserInterest(UserInterestId(userId, it))) }
        return TestUser(userId, jwtTokenProvider.generateToken(userId))
    }

    private fun recommendations(user: TestUser) = mockMvc.get("/api/v1/friends/recommendations?size=50") {
        header("Authorization", "Bearer ${user.token}")
    }

    private fun idsOf(user: TestUser): List<Long> =
        JsonPath.read<List<Number>>(recommendations(user).andReturn().response.contentAsString, "$.data[*].user.userId").map { it.toLong() }

    @Test
    fun `the best match comes first with the shared interests and languages`() {
        val me = user("Mina", "KR", languages = listOf(1, 2), interests = listOf(10, 11, 12))
        val close = user("Hakon", "NO", languages = listOf(1, 2), interests = listOf(10, 11))
        val far = user("Leo", "KR", languages = listOf(3), interests = listOf(99))

        recommendations(me).andExpect {
            status { isOk() }
            jsonPath("$.data[0].user.userId") { value(close.userId) }
            jsonPath("$.data[0].user.displayName") { value("Hakon") }
            jsonPath("$.data[0].sharedInterestIds.length()") { value(2) }
            jsonPath("$.data[0].sharedLanguageIds.length()") { value(2) }
            jsonPath("$.data[0].score") { value(0.8) }
        }
        val ids = idsOf(me)
        assertThat(ids.indexOf(close.userId)).isGreaterThanOrEqualTo(0).isLessThan(ids.indexOf(far.userId))
    }

    @Test
    fun `me, friends, pending knocks and unapproved users are left out`() {
        val me = user("Mina", "KR", listOf(1), listOf(10))
        val friend = user("Sara", "US", listOf(1), listOf(10))
        val knocked = user("Leo", "JP", listOf(1), listOf(10))
        val hidden = user("Ghost", "FR", listOf(1), listOf(10), verified = false)
        val stranger = user("Hakon", "NO", listOf(1), listOf(10))

        val knockToFriend = knock(me, friend.userId)
        mockMvc.post("/api/v1/knocks/$knockToFriend/accept") { header("Authorization", "Bearer ${friend.token}") }
            .andExpect { status { isOk() } }
        knock(knocked, me.userId)

        assertThat(idsOf(me)).contains(stranger.userId).doesNotContain(me.userId, friend.userId, knocked.userId, hidden.userId)
        // The other side of the pending knock does not see me either.
        assertThat(idsOf(knocked)).doesNotContain(me.userId)
    }

    @Test
    fun `someone without a profile gets an empty list`() {
        val bare = userRepository.save(User(email = "rec-${UUID.randomUUID()}@test.com", password = "encoded", verified = true)).userId!!
        user("Hakon", "NO", listOf(1), listOf(10))
        mockMvc.get("/api/v1/friends/recommendations") { header("Authorization", "Bearer ${jwtTokenProvider.generateToken(bare)}") }
            .andExpect {
                status { isOk() }
                jsonPath("$.data.length()") { value(0) }
            }
    }

    private fun knock(from: TestUser, toUserId: Long): Long {
        val body = mockMvc.post("/api/v1/knocks") {
            header("Authorization", "Bearer ${from.token}")
            contentType = MediaType.APPLICATION_JSON
            content = """{"toUserId":$toUserId,"message":"Hi"}"""
        }.andExpect { status { isCreated() } }.andReturn().response.contentAsString
        return JsonPath.read<Number>(body, "$.data.id").toLong()
    }
}
