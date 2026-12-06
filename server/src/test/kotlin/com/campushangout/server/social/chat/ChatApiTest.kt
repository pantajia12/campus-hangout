package com.campushangout.server.social.chat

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
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

/** Group chat through HTTP with real JWT authentication. The WebSocket only pushes what these endpoints save. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ChatApiTest {

    @Autowired lateinit var mockMvc: MockMvc
    @Autowired lateinit var userRepository: UserRepository
    @Autowired lateinit var userProfileRepository: UserProfileRepository
    @Autowired lateinit var jwtTokenProvider: JwtTokenProvider
    @Autowired lateinit var categoryRepository: RoomCategoryRepository

    private data class TestUser(val userId: Long, val token: String)

    @BeforeEach
    fun seedCategories() {
        if (categoryRepository.count() == 0L) {
            categoryRepository.saveAll(
                listOf(
                    RoomCategory(1, "FOOD_CAFE", "Food & Cafe", "food", 1),
                    RoomCategory(2, "STUDY_LANGUAGE", "Study & Language", "study", 2),
                    RoomCategory(3, "HOBBY_CULTURE", "Hobbies & Culture", "hobby", 3),
                    RoomCategory(4, "SPORTS_OUTDOOR", "Sports & Outdoors", "sports", 4),
                    RoomCategory(5, "TRAVEL_EXPLORE", "Travel & Explore", "travel", 5),
                    RoomCategory(6, "CAMPUS_LIFE", "Campus Life", "campus", 6),
                ),
            )
        }
    }

    private fun approvedUser(name: String): TestUser {
        val userId = userRepository.save(
            User(email = "chat-${UUID.randomUUID()}@test.com", password = "encoded", verified = true),
        ).userId!!
        userProfileRepository.save(
            UserProfile(userId = userId, name = name, nationality = "KR", major = "Software", bio = null, color = 2.toShort()),
        )
        return TestUser(userId, jwtTokenProvider.generateToken(userId))
    }

    private fun createRoom(host: TestUser, mode: String = "REAL_NAME", nickname: String? = null): Long {
        val startsAt = Instant.now().plus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS).toString()
        val nicknameJson = if (nickname == null) "null" else "\"$nickname\""
        val body = mockMvc.post("/api/v1/rooms") {
            header("Authorization", "Bearer ${host.token}")
            contentType = MediaType.APPLICATION_JSON
            content = """
                {"title":"Coffee walk","description":"","categoryId":1,"startsAt":"$startsAt",
                 "location":"Main gate","maxMembers":6,"mode":"$mode","joinPolicy":"OPEN","hostNickname":$nicknameJson}
            """.trimIndent()
        }.andExpect { status { isCreated() } }.andReturn().response.contentAsString
        return JsonPath.read<Number>(body, "$.data.id").toLong()
    }

    private fun join(user: TestUser, roomId: Long, nickname: String? = null) {
        mockMvc.post("/api/v1/rooms/$roomId/join") {
            header("Authorization", "Bearer ${user.token}")
            if (nickname != null) {
                contentType = MediaType.APPLICATION_JSON
                content = """{"nickname":"$nickname"}"""
            }
        }.andExpect { status { isCreated() } }
    }

    private fun send(user: TestUser, roomId: Long, text: String): ResultActionsDsl =
        mockMvc.post("/api/v1/rooms/$roomId/messages") {
            header("Authorization", "Bearer ${user.token}")
            contentType = MediaType.APPLICATION_JSON
            content = """{"content":"$text"}"""
        }

    private fun getAs(user: TestUser, url: String): ResultActionsDsl =
        mockMvc.get(url) { header("Authorization", "Bearer ${user.token}") }

    @Test
    fun `members send messages and read them newest first with a joined message`() {
        val host = approvedUser("Jamie Lee")
        val mina = approvedUser("Mina Park")
        val roomId = createRoom(host)
        join(mina, roomId)

        send(mina, roomId, "  Hello everyone  ").andExpect {
            status { isCreated() }
            jsonPath("$.data.type") { value("TEXT") }
            jsonPath("$.data.content") { value("Hello everyone") }
            jsonPath("$.data.sender.displayName") { value("Mina Park") }
            jsonPath("$.data.sender.isMe") { value(true) }
        }
        send(host, roomId, "Welcome!").andExpect { status { isCreated() } }

        getAs(host, "/api/v1/rooms/$roomId/messages").andExpect {
            status { isOk() }
            jsonPath("$.data.items.length()") { value(3) }
            jsonPath("$.data.items[0].content") { value("Welcome!") }
            jsonPath("$.data.items[0].sender.isMe") { value(true) }
            jsonPath("$.data.items[1].content") { value("Hello everyone") }
            jsonPath("$.data.items[1].sender.isMe") { value(false) }
            jsonPath("$.data.items[2].type") { value("SYSTEM") }
            jsonPath("$.data.items[2].systemEvent") { value("MEMBER_JOINED") }
            jsonPath("$.data.items[2].content") { value("Mina Park") }
            jsonPath("$.data.items[2].sender") { doesNotExist() }
            jsonPath("$.data.hasNext") { value(false) }
        }
    }

    @Test
    fun `older pages come with before and hasNext`() {
        val host = approvedUser("Jamie Lee")
        val roomId = createRoom(host)
        repeat(5) { send(host, roomId, "Message $it").andExpect { status { isCreated() } } }

        val first = getAs(host, "/api/v1/rooms/$roomId/messages?size=2").andExpect {
            jsonPath("$.data.items.length()") { value(2) }
            jsonPath("$.data.items[0].content") { value("Message 4") }
            jsonPath("$.data.items[1].content") { value("Message 3") }
            jsonPath("$.data.hasNext") { value(true) }
        }.andReturn().response.contentAsString
        val oldestId = JsonPath.read<Number>(first, "$.data.items[1].id").toLong()

        getAs(host, "/api/v1/rooms/$roomId/messages?size=2&before=$oldestId").andExpect {
            jsonPath("$.data.items[0].content") { value("Message 2") }
            jsonPath("$.data.items[1].content") { value("Message 1") }
        }
    }

    @Test
    fun `only members can read or write`() {
        val host = approvedUser("Jamie Lee")
        val stranger = approvedUser("Bora Kim")
        val roomId = createRoom(host)

        send(stranger, roomId, "Hi").andExpect {
            status { isForbidden() }
            jsonPath("$.error.code") { value("ROOM_NOT_MEMBER") }
        }
        getAs(stranger, "/api/v1/rooms/$roomId/messages").andExpect { status { isForbidden() } }
    }

    @Test
    fun `blank messages are rejected`() {
        val host = approvedUser("Jamie Lee")
        val roomId = createRoom(host)

        send(host, roomId, "   ").andExpect { status { isBadRequest() } }
    }

    @Test
    fun `a canceled room becomes read-only`() {
        val host = approvedUser("Jamie Lee")
        val roomId = createRoom(host)
        mockMvc.delete("/api/v1/rooms/$roomId") { header("Authorization", "Bearer ${host.token}") }
            .andExpect { status { is2xxSuccessful() } }

        send(host, roomId, "Still there?").andExpect {
            status { isConflict() }
            jsonPath("$.error.code") { value("CHAT_ROOM_READ_ONLY") }
        }
        getAs(host, "/api/v1/rooms/$roomId/messages").andExpect {
            jsonPath("$.data.items[0].systemEvent") { value("ROOM_CANCELED") }
        }
    }

    @Test
    fun `anonymous rooms show nicknames only`() {
        val host = approvedUser("Jamie Lee")
        val mina = approvedUser("Mina Park")
        val roomId = createRoom(host, mode = "ANONYMOUS", nickname = "Moon")
        join(mina, roomId, nickname = "Peach")
        send(mina, roomId, "Hi").andExpect { status { isCreated() } }

        getAs(host, "/api/v1/rooms/$roomId/messages").andExpect {
            jsonPath("$.data.items[0].sender.displayName") { value("Peach") }
            jsonPath("$.data.items[0].sender.userId") { doesNotExist() }
            jsonPath("$.data.items[1].content") { value("Peach") }
        }
    }

    @Test
    fun `the chat list shows the last message and unread count`() {
        val host = approvedUser("Jamie Lee")
        val mina = approvedUser("Mina Park")
        val roomId = createRoom(host)
        join(mina, roomId)
        send(host, roomId, "See you at 3").andExpect { status { isCreated() } }

        getAs(mina, "/api/v1/me/chats").andExpect {
            status { isOk() }
            jsonPath("$.data[0].roomId") { value(roomId) }
            jsonPath("$.data[0].title") { value("Coffee walk") }
            jsonPath("$.data[0].lastMessage.content") { value("See you at 3") }
            // Mina's own "joined" line is not unread for her; the host's message is.
            jsonPath("$.data[0].unreadCount") { value(1) }
        }
        // Opening the chat marks everything as read.
        getAs(mina, "/api/v1/rooms/$roomId/messages").andExpect { status { isOk() } }
        getAs(mina, "/api/v1/me/chats").andExpect { jsonPath("$.data[0].unreadCount") { value(0) } }
    }

    @Test
    fun `only messages from other people after my read marker are unread`() {
        val host = approvedUser("Jamie Lee")
        val mina = approvedUser("Mina Park")
        val roomId = createRoom(host)
        // Mina joining adds a "joined" line. It is not a message, so the host has nothing unread.
        join(mina, roomId)
        getAs(host, "/api/v1/me/chats").andExpect { jsonPath("$.data[0].unreadCount") { value(0) } }

        send(host, roomId, "Welcome").andExpect { status { isCreated() } }
        val first = send(mina, roomId, "Thanks").andReturn().response.contentAsString
        send(mina, roomId, "See you").andExpect { status { isCreated() } }
        // The host's own message never counts; Mina's two do.
        getAs(host, "/api/v1/me/chats").andExpect { jsonPath("$.data[0].unreadCount") { value(2) } }

        // Read up to the first of them: one is left.
        val firstId = JsonPath.read<Number>(first, "$.data.id").toLong()
        mockMvc.post("/api/v1/rooms/$roomId/read") {
            header("Authorization", "Bearer ${host.token}")
            contentType = MediaType.APPLICATION_JSON
            content = """{"lastReadMessageId":$firstId}"""
        }.andExpect { status { isOk() } }
        getAs(host, "/api/v1/me/chats").andExpect { jsonPath("$.data[0].unreadCount") { value(1) } }

        // Opening the chat tells where reading stopped (for the "read up to here" line), then reads everything.
        getAs(host, "/api/v1/rooms/$roomId/messages").andExpect { jsonPath("$.data.lastReadMessageId") { value(firstId) } }
        getAs(host, "/api/v1/me/chats").andExpect { jsonPath("$.data[0].unreadCount") { value(0) } }
    }
}
