package com.campushangout.server.social.friend

import com.campushangout.server.account.config.JwtTokenProvider
import com.campushangout.server.account.entity.User
import com.campushangout.server.account.repository.UserRepository
import com.campushangout.server.profile.entity.UserProfile
import com.campushangout.server.profile.repository.UserProfileRepository
import com.jayway.jsonpath.JsonPath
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
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/** Knocks, friends and the 1:1 chat through HTTP with real JWT authentication. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class KnockApiTest {

    @Autowired lateinit var mockMvc: MockMvc
    @Autowired lateinit var userRepository: UserRepository
    @Autowired lateinit var userProfileRepository: UserProfileRepository
    @Autowired lateinit var jwtTokenProvider: JwtTokenProvider

    private data class TestUser(val userId: Long, val token: String)

    private fun approvedUser(name: String, color: Int = 2): TestUser {
        val userId = userRepository.save(
            User(email = "knock-${UUID.randomUUID()}@test.com", password = "encoded", verified = true),
        ).userId!!
        userProfileRepository.save(
            UserProfile(userId = userId, name = name, nationality = "NO", major = "Design", bio = null, color = color.toShort()),
        )
        return TestUser(userId, jwtTokenProvider.generateToken(userId))
    }

    private fun knock(from: TestUser, toUserId: Long, message: String = "Hi! I saw you like hiking too"): ResultActionsDsl =
        mockMvc.post("/api/v1/knocks") {
            header("Authorization", "Bearer ${from.token}")
            contentType = MediaType.APPLICATION_JSON
            content = """{"toUserId":$toUserId,"message":"$message"}"""
        }

    private fun knockId(from: TestUser, to: TestUser): Long {
        val body = knock(from, to.userId).andExpect { status { isCreated() } }.andReturn().response.contentAsString
        return JsonPath.read<Number>(body, "$.data.id").toLong()
    }

    private fun postAs(user: TestUser, url: String): ResultActionsDsl =
        mockMvc.post(url) { header("Authorization", "Bearer ${user.token}") }

    private fun getAs(user: TestUser, url: String): ResultActionsDsl =
        mockMvc.get(url) { header("Authorization", "Bearer ${user.token}") }

    @Test
    fun `a knock shows up for both sides and accepting opens a 1-1 chat that starts with the knock message`() {
        val mina = approvedUser("Mina Park", color = 3)
        val hakon = approvedUser("Hakon M", color = 2)

        knock(mina, hakon.userId, "  Hi! I saw you like hiking too  ").andExpect {
            status { isCreated() }
            jsonPath("$.data.from.displayName") { value("Mina Park") }
            jsonPath("$.data.to.displayName") { value("Hakon M") }
            jsonPath("$.data.message") { value("Hi! I saw you like hiking too") }
            jsonPath("$.data.status") { value("PENDING") }
        }
        getAs(hakon, "/api/v1/knocks").andExpect {
            jsonPath("$.data.length()") { value(1) }
            jsonPath("$.data[0].from.userId") { value(mina.userId) }
        }
        getAs(mina, "/api/v1/knocks?box=sent").andExpect { jsonPath("$.data.length()") { value(1) } }
        getAs(mina, "/api/v1/knocks").andExpect { jsonPath("$.data.length()") { value(0) } }

        val knockId = JsonPath.read<Number>(getAs(hakon, "/api/v1/knocks").andReturn().response.contentAsString, "$.data[0].id").toLong()
        val accepted = postAs(hakon, "/api/v1/knocks/$knockId/accept").andExpect {
            status { isOk() }
            jsonPath("$.data.roomId") { exists() }
        }.andReturn().response.contentAsString
        val roomId = JsonPath.read<Number>(accepted, "$.data.roomId").toLong()

        getAs(hakon, "/api/v1/knocks").andExpect { jsonPath("$.data.length()") { value(0) } }
        getAs(mina, "/api/v1/knocks?box=sent").andExpect { jsonPath("$.data.length()") { value(0) } }
        getAs(mina, "/api/v1/friends").andExpect {
            jsonPath("$.data.length()") { value(1) }
            jsonPath("$.data[0].user.displayName") { value("Hakon M") }
            jsonPath("$.data[0].roomId") { value(roomId) }
        }
        getAs(hakon, "/api/v1/friends").andExpect { jsonPath("$.data[0].user.displayName") { value("Mina Park") } }

        // The 1:1 chat uses the same chat endpoints and shows the other person's name and color.
        getAs(hakon, "/api/v1/rooms/$roomId/messages").andExpect {
            status { isOk() }
            jsonPath("$.data.items.length()") { value(1) }
            jsonPath("$.data.items[0].content") { value("Hi! I saw you like hiking too") }
            jsonPath("$.data.items[0].sender.displayName") { value("Mina Park") }
            jsonPath("$.data.items[0].sender.isMe") { value(false) }
        }
        mockMvc.post("/api/v1/rooms/$roomId/messages") {
            header("Authorization", "Bearer ${hakon.token}")
            contentType = MediaType.APPLICATION_JSON
            content = """{"content":"Sure, let's go this weekend"}"""
        }.andExpect { status { isCreated() } }
        getAs(mina, "/api/v1/me/chats").andExpect {
            jsonPath("$.data[0].roomId") { value(roomId) }
            jsonPath("$.data[0].type") { value("DIRECT") }
            jsonPath("$.data[0].title") { value("Hakon M") }
            jsonPath("$.data[0].avatarColor") { value(2) }
            jsonPath("$.data[0].status") { value("OPEN") }
            jsonPath("$.data[0].lastMessage.content") { value("Sure, let's go this weekend") }
            jsonPath("$.data[0].unreadCount") { value(1) }
        }

        // A 1:1 chat is not a meetup room.
        getAs(mina, "/api/v1/rooms/$roomId").andExpect { status { isNotFound() } }
    }

    @Test
    fun `knocks are refused for yourself, unknown people, a pending pair and friends`() {
        val mina = approvedUser("Mina Park")
        val leo = approvedUser("Leo Kim")

        knock(mina, mina.userId).andExpect {
            status { isBadRequest() }
            jsonPath("$.error.code") { value("KNOCK_SELF") }
        }
        knock(mina, 999_999L).andExpect {
            status { isNotFound() }
            jsonPath("$.error.code") { value("KNOCK_TARGET_NOT_FOUND") }
        }
        knock(mina, leo.userId, "").andExpect { status { isBadRequest() } }

        val knockId = knockId(mina, leo)
        knock(mina, leo.userId).andExpect { jsonPath("$.error.code") { value("KNOCK_ALREADY_PENDING") } }
        // Either direction counts.
        knock(leo, mina.userId).andExpect {
            status { isConflict() }
            jsonPath("$.error.code") { value("KNOCK_ALREADY_PENDING") }
        }

        postAs(leo, "/api/v1/knocks/$knockId/accept").andExpect { status { isOk() } }
        knock(leo, mina.userId).andExpect {
            status { isConflict() }
            jsonPath("$.error.code") { value("KNOCK_ALREADY_FRIENDS") }
        }
    }

    @Test
    fun `only the receiver answers, only the sender cancels, and an answered knock is gone`() {
        val mina = approvedUser("Mina Park")
        val leo = approvedUser("Leo Kim")
        val other = approvedUser("Sara Lee")

        val first = knockId(mina, leo)
        postAs(mina, "/api/v1/knocks/$first/accept").andExpect {
            status { isForbidden() }
            jsonPath("$.error.code") { value("KNOCK_NOT_RECEIVER") }
        }
        postAs(other, "/api/v1/knocks/$first/decline").andExpect { jsonPath("$.error.code") { value("KNOCK_NOT_RECEIVER") } }
        mockMvc.delete("/api/v1/knocks/$first") { header("Authorization", "Bearer ${leo.token}") }.andExpect {
            status { isForbidden() }
            jsonPath("$.error.code") { value("KNOCK_NOT_SENDER") }
        }

        postAs(leo, "/api/v1/knocks/$first/decline").andExpect { status { isOk() } }
        postAs(leo, "/api/v1/knocks/$first/accept").andExpect {
            status { isNotFound() }
            jsonPath("$.error.code") { value("KNOCK_NOT_FOUND") }
        }
        getAs(mina, "/api/v1/friends").andExpect { jsonPath("$.data.length()") { value(0) } }

        // After a decline you can knock again, and the sender can take it back.
        val second = knockId(mina, leo)
        mockMvc.delete("/api/v1/knocks/$second") { header("Authorization", "Bearer ${mina.token}") }.andExpect { status { isOk() } }
        getAs(leo, "/api/v1/knocks").andExpect { jsonPath("$.data.length()") { value(0) } }
        postAs(leo, "/api/v1/knocks/$second/accept").andExpect { jsonPath("$.error.code") { value("KNOCK_NOT_FOUND") } }
    }

    @Test
    fun `someone outside a 1-1 chat cannot read it`() {
        val mina = approvedUser("Mina Park")
        val leo = approvedUser("Leo Kim")
        val other = approvedUser("Sara Lee")
        val knockId = knockId(mina, leo)
        val roomId = JsonPath.read<Number>(
            postAs(leo, "/api/v1/knocks/$knockId/accept").andReturn().response.contentAsString,
            "$.data.roomId",
        ).toLong()

        getAs(other, "/api/v1/rooms/$roomId/messages").andExpect {
            status { isForbidden() }
            jsonPath("$.error.code") { value("ROOM_NOT_MEMBER") }
        }
    }
}
