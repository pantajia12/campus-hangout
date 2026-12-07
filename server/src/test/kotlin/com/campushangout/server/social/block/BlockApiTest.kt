package com.campushangout.server.social.block

import com.campushangout.server.account.config.JwtTokenProvider
import com.campushangout.server.account.entity.User
import com.campushangout.server.account.repository.UserRepository
import com.campushangout.server.profile.entity.UserProfile
import com.campushangout.server.profile.repository.UserProfileRepository
import com.campushangout.server.social.room.entity.RoomCategory
import com.campushangout.server.social.room.repository.RoomCategoryRepository
import com.jayway.jsonpath.JsonPath
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.MediaType
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActionsDsl
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.put
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

/** Blocking (docs/api/social.md section 8), nicknames outside real-name rooms, and push device tokens. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class BlockApiTest {

    @Autowired lateinit var mockMvc: MockMvc
    @Autowired lateinit var userRepository: UserRepository
    @Autowired lateinit var userProfileRepository: UserProfileRepository
    @Autowired lateinit var jwtTokenProvider: JwtTokenProvider
    @Autowired lateinit var categoryRepository: RoomCategoryRepository

    private data class TestUser(val userId: Long, val token: String)

    @BeforeEach
    fun seedCategories() {
        if (categoryRepository.count() == 0L) {
            categoryRepository.save(RoomCategory(1, "FOOD_CAFE", "Food & Cafe", "food", 1))
        }
    }

    private fun user(name: String, nickname: String? = null): TestUser {
        val userId = userRepository.save(
            User(email = "block-${UUID.randomUUID()}@test.com", password = "encoded", verified = true),
        ).userId!!
        userProfileRepository.save(
            UserProfile(
                userId = userId, name = name, nationality = "KR", major = "Software", bio = null,
                color = 1.toShort(), nickname = nickname,
            ),
        )
        return TestUser(userId, jwtTokenProvider.generateToken(userId))
    }

    private fun json(user: TestUser, method: String, url: String, body: String): ResultActionsDsl {
        val auth = "Bearer ${user.token}"
        return when (method) {
            "POST" -> mockMvc.post(url) { header("Authorization", auth); contentType = MediaType.APPLICATION_JSON; content = body }
            "PUT" -> mockMvc.put(url) { header("Authorization", auth); contentType = MediaType.APPLICATION_JSON; content = body }
            else -> mockMvc.delete(url) { header("Authorization", auth); contentType = MediaType.APPLICATION_JSON; content = body }
        }
    }

    private fun getAs(user: TestUser, url: String): ResultActionsDsl =
        mockMvc.get(url) { header("Authorization", "Bearer ${user.token}") }

    private fun block(by: TestUser, target: TestUser): ResultActionsDsl =
        json(by, "POST", "/api/v1/blocks", """{"userId":${target.userId}}""")

    private fun knock(from: TestUser, to: TestUser): ResultActionsDsl =
        json(from, "POST", "/api/v1/knocks", """{"toUserId":${to.userId},"message":"Hi there"}""")

    private fun createRoom(host: TestUser): Long {
        val startsAt = Instant.now().plus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS).toString()
        val body = json(
            host, "POST", "/api/v1/rooms",
            """{"title":"Coffee walk","description":"","categoryId":1,"startsAt":"$startsAt","location":"Main gate",
               "maxMembers":6,"mode":"REAL_NAME","joinPolicy":"OPEN","hostNickname":null}""",
        ).andExpect { status { isCreated() } }.andReturn().response.contentAsString
        return JsonPath.read<Number>(body, "$.data.id").toLong()
    }

    @Test
    fun `Knocks show the nickname and real-name rooms show the real name`() {
        val mina = user("Mina Park", nickname = "Minnie")
        val hakon = user("Hakon M")

        knock(mina, hakon).andExpect {
            status { isCreated() }
            jsonPath("$.data.from.displayName") { value("Minnie") }
            // No nickname: the real name is shown.
            jsonPath("$.data.to.displayName") { value("Hakon M") }
        }
        val roomId = createRoom(mina)
        getAs(mina, "/api/v1/rooms/$roomId").andExpect { jsonPath("$.data.host.displayName") { value("Mina Park") } }
    }

    @Test
    fun `blocking ends the friendship and stops Knocks both ways until unblocked`() {
        val mina = user("Mina Park")
        val hakon = user("Hakon M")
        val knockBody = knock(mina, hakon).andExpect { status { isCreated() } }.andReturn().response.contentAsString
        val knockId = JsonPath.read<Number>(knockBody, "$.data.id").toLong()
        json(hakon, "POST", "/api/v1/knocks/$knockId/accept", "{}").andExpect { status { isOk() } }

        block(hakon, mina).andExpect {
            status { isCreated() }
            jsonPath("$.data.userId") { value(mina.userId) }
        }
        getAs(hakon, "/api/v1/blocks").andExpect { jsonPath("$.data[0].user.userId") { value(mina.userId) } }
        // The friendship and the 1:1 chat are gone for both.
        getAs(mina, "/api/v1/friends").andExpect { jsonPath("$.data.length()") { value(0) } }
        getAs(mina, "/api/v1/me/chats").andExpect { jsonPath("$.data.length()") { value(0) } }
        // A block is never revealed: it looks like "no such user", either way.
        knock(mina, hakon).andExpect { jsonPath("$.error.code") { value("KNOCK_TARGET_NOT_FOUND") } }
        knock(hakon, mina).andExpect { jsonPath("$.error.code") { value("KNOCK_TARGET_NOT_FOUND") } }

        json(hakon, "DELETE", "/api/v1/blocks/${mina.userId}", "{}").andExpect { status { isOk() } }
        knock(mina, hakon).andExpect { status { isCreated() } }
    }

    @Test
    fun `messages from a blocked person are hidden and not counted as unread`() {
        val host = user("Jamie Lee")
        val mina = user("Mina Park")
        val roomId = createRoom(host)
        json(mina, "POST", "/api/v1/rooms/$roomId/join", "{}").andExpect { status { isCreated() } }
        block(host, mina).andExpect { status { isCreated() } }

        json(mina, "POST", "/api/v1/rooms/$roomId/messages", """{"content":"Hello?"}""").andExpect { status { isCreated() } }

        getAs(host, "/api/v1/me/chats").andExpect { jsonPath("$.data[0].unreadCount") { value(0) } }
        getAs(host, "/api/v1/rooms/$roomId/messages").andExpect {
            jsonPath("$.data.items[?(@.content == 'Hello?')]") { isEmpty() }
        }
    }

    @Test
    fun `nobody blocks themselves`() {
        val mina = user("Mina Park")
        block(mina, mina).andExpect {
            status { isBadRequest() }
            jsonPath("$.error.code") { value("BLOCK_SELF") }
        }
    }

    @Test
    fun `a phone registers for pushes and unregisters on sign-out`() {
        val mina = user("Mina Park")
        json(mina, "PUT", "/api/v1/me/devices", """{"token":"test-token-1"}""").andExpect { status { isOk() } }
        // Registering again (a new app start) is fine.
        json(mina, "PUT", "/api/v1/me/devices", """{"token":"test-token-1"}""").andExpect { status { isOk() } }
        json(mina, "DELETE", "/api/v1/me/devices", """{"token":"test-token-1"}""").andExpect { status { isOk() } }
    }
}
