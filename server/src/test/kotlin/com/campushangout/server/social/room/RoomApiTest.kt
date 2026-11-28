package com.campushangout.server.social.room

import com.campushangout.server.account.config.JwtTokenProvider
import com.campushangout.server.account.entity.User
import com.campushangout.server.account.repository.UserRepository
import com.campushangout.server.profile.entity.UserProfile
import com.campushangout.server.profile.repository.UserProfileRepository
import com.campushangout.server.social.room.entity.RoomCategory
import com.campushangout.server.social.room.repository.ChatRoomRepository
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
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import org.springframework.transaction.annotation.Transactional
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

/** End-to-end tests of the rooms API through HTTP, with real JWT authentication. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class RoomApiTest {

    @Autowired lateinit var mockMvc: MockMvc
    @Autowired lateinit var userRepository: UserRepository
    @Autowired lateinit var userProfileRepository: UserProfileRepository
    @Autowired lateinit var jwtTokenProvider: JwtTokenProvider
    @Autowired lateinit var categoryRepository: RoomCategoryRepository
    @Autowired lateinit var chatRoomRepository: ChatRoomRepository

    private data class TestUser(val userId: Long, val token: String)

    /** Flyway is off in tests, so the categories from the migration are inserted here. */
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
                )
            )
        }
    }

    private fun approvedUser(name: String, verified: Boolean = true): TestUser {
        val userId = userRepository.save(
            User(email = "room-${UUID.randomUUID()}@test.com", password = "encoded", verified = verified)
        ).userId!!
        userProfileRepository.save(
            UserProfile(userId = userId, name = name, nationality = "KR", major = "Software", bio = null, color = 2.toShort())
        )
        return TestUser(userId, jwtTokenProvider.generateToken(userId))
    }

    private fun inDays(days: Long): String =
        Instant.now().plus(days, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS).toString()

    private fun roomJson(
        title: String = "Korean BBQ near campus",
        categoryId: Long = 1,
        startsAt: String = inDays(2),
        maxMembers: Int = 6,
        mode: String = "REAL_NAME",
        joinPolicy: String = "OPEN",
        hostNickname: String? = null,
        description: String = "Let's eat together",
    ): String {
        val nickname = if (hostNickname == null) "null" else "\"$hostNickname\""
        return """
            {"title":"$title","description":"$description","categoryId":$categoryId,"startsAt":"$startsAt",
             "location":"Heukseok station exit 4","maxMembers":$maxMembers,"mode":"$mode",
             "joinPolicy":"$joinPolicy","hostNickname":$nickname}
        """.trimIndent()
    }

    private fun postRoom(user: TestUser, json: String): ResultActionsDsl =
        mockMvc.post("/api/v1/rooms") {
            header("Authorization", "Bearer ${user.token}")
            contentType = MediaType.APPLICATION_JSON
            content = json
        }

    private fun createRoom(host: TestUser, json: String = roomJson()): Long {
        val body = postRoom(host, json).andExpect { status { isCreated() } }.andReturn().response.contentAsString
        return JsonPath.read<Number>(body, "$.data.id").toLong()
    }

    private fun join(user: TestUser, roomId: Long, nickname: String? = null): ResultActionsDsl =
        mockMvc.post("/api/v1/rooms/$roomId/join") {
            header("Authorization", "Bearer ${user.token}")
            if (nickname != null) {
                contentType = MediaType.APPLICATION_JSON
                content = """{"nickname":"$nickname"}"""
            }
        }

    private fun getAs(user: TestUser, url: String): ResultActionsDsl =
        mockMvc.get(url) { header("Authorization", "Bearer ${user.token}") }

    private fun postAs(user: TestUser, url: String): ResultActionsDsl =
        mockMvc.post(url) { header("Authorization", "Bearer ${user.token}") }

    @Test
    fun `categories are listed in display order`() {
        val user = approvedUser("Alex")

        getAs(user, "/api/v1/room-categories").andExpect {
            status { isOk() }
            jsonPath("$.data.length()") { value(6) }
            jsonPath("$.data[0].code") { value("FOOD_CAFE") }
            jsonPath("$.data[5].code") { value("CAMPUS_LIFE") }
        }
    }

    @Test
    fun `host creates a room and becomes its first member`() {
        val host = approvedUser("Alex")

        postRoom(host, roomJson()).andExpect {
            status { isCreated() }
            jsonPath("$.data.title") { value("Korean BBQ near campus") }
            jsonPath("$.data.category.code") { value("FOOD_CAFE") }
            jsonPath("$.data.memberCount") { value(1) }
            jsonPath("$.data.status") { value("OPEN") }
            jsonPath("$.data.myStatus") { value("HOST") }
            jsonPath("$.data.host.displayName") { value("Alex") }
            jsonPath("$.data.host.isMe") { value(true) }
            jsonPath("$.data.pendingRequestCount") { value(0) }
        }
    }

    @Test
    fun `invalid rooms are rejected with specific error codes`() {
        val host = approvedUser("Alex")

        postRoom(host, roomJson(startsAt = inDays(-1))).andExpect {
            status { isBadRequest() }
            jsonPath("$.error.code") { value("ROOM_START_IN_PAST") }
        }
        postRoom(host, roomJson(categoryId = 99)).andExpect {
            status { isBadRequest() }
            jsonPath("$.error.code") { value("ROOM_CATEGORY_NOT_FOUND") }
        }
        postRoom(host, roomJson(mode = "ANONYMOUS")).andExpect {
            status { isBadRequest() }
            jsonPath("$.error.code") { value("ROOM_NICKNAME_REQUIRED") }
        }
        postRoom(host, roomJson(title = "   ")).andExpect {
            status { isBadRequest() }
            jsonPath("$.error.code") { value("INVALID_INPUT") }
        }
        postRoom(host, roomJson(maxMembers = 31)).andExpect {
            status { isBadRequest() }
            jsonPath("$.error.code") { value("INVALID_INPUT") }
            jsonPath("$.error.details[0].field") { value("maxMembers") }
        }
    }

    @Test
    fun `explore shows upcoming rooms filtered by category and search text`() {
        val host = approvedUser("Alex")
        val viewer = approvedUser("Bora")
        val bbq = createRoom(host, roomJson(title = "Korean BBQ", categoryId = 1, startsAt = inDays(1)))
        val hiking = createRoom(host, roomJson(title = "Hiking Gwanaksan", categoryId = 4, startsAt = inDays(2)))
        val canceled = createRoom(host, roomJson(title = "Canceled BBQ", categoryId = 1, startsAt = inDays(3)))
        mockMvc.delete("/api/v1/rooms/$canceled") { header("Authorization", "Bearer ${host.token}") }
            .andExpect { status { isOk() } }
        val ended = createRoom(host, roomJson(title = "Old BBQ", categoryId = 1))
        chatRoomRepository.findById(ended).get().startsAt = Instant.now().minus(Duration.ofDays(2))

        getAs(viewer, "/api/v1/rooms").andExpect {
            status { isOk() }
            jsonPath("$.data.items.length()") { value(2) }
            jsonPath("$.data.items[0].id") { value(bbq) }
            jsonPath("$.data.items[0].myStatus") { value("NONE") }
            jsonPath("$.data.items[1].id") { value(hiking) }
            jsonPath("$.data.hasNext") { value(false) }
        }
        getAs(viewer, "/api/v1/rooms?categoryId=4").andExpect {
            jsonPath("$.data.items.length()") { value(1) }
            jsonPath("$.data.items[0].id") { value(hiking) }
        }
        getAs(viewer, "/api/v1/rooms?q=bbq").andExpect {
            jsonPath("$.data.items.length()") { value(1) }
            jsonPath("$.data.items[0].id") { value(bbq) }
        }
        getAs(viewer, "/api/v1/rooms?size=1").andExpect {
            jsonPath("$.data.items.length()") { value(1) }
            jsonPath("$.data.hasNext") { value(true) }
        }
        getAs(viewer, "/api/v1/rooms?categoryId=abc").andExpect {
            status { isBadRequest() }
            jsonPath("$.error.code") { value("INVALID_INPUT") }
        }
    }

    @Test
    fun `room cards show the host and a member preview, with initials for non-members`() {
        val host = approvedUser("Jamie Lee")
        val member = approvedUser("Mina Patel")
        val viewer = approvedUser("Bora Kim")
        val roomId = createRoom(host)
        join(member, roomId).andExpect { status { isCreated() } }

        getAs(viewer, "/api/v1/rooms").andExpect {
            status { isOk() }
            jsonPath("$.data.items[0].host.displayName") { value("Jamie Lee") }
            jsonPath("$.data.items[0].memberPreview.length()") { value(2) }
            jsonPath("$.data.items[0].memberPreview[0].role") { value("HOST") }
            jsonPath("$.data.items[0].memberPreview[1].displayName") { value("M P") }
            jsonPath("$.data.items[0].memberPreview[1].userId") { doesNotExist() }
        }
        getAs(member, "/api/v1/rooms/$roomId").andExpect {
            status { isOk() }
            jsonPath("$.data.memberPreview.length()") { value(2) }
            jsonPath("$.data.memberPreview[1].displayName") { value("Mina Patel") }
            jsonPath("$.data.memberPreview[1].isMe") { value(true) }
        }
    }

    @Test
    fun `joining an open room adds the member right away`() {
        val host = approvedUser("Alex")
        val guest = approvedUser("Bora")
        val roomId = createRoom(host)

        join(guest, roomId).andExpect {
            status { isCreated() }
            jsonPath("$.data.myStatus") { value("MEMBER") }
        }
        getAs(guest, "/api/v1/rooms/$roomId").andExpect {
            jsonPath("$.data.memberCount") { value(2) }
            jsonPath("$.data.myStatus") { value("MEMBER") }
            jsonPath("$.data.pendingRequestCount") { doesNotExist() }
        }
        join(guest, roomId).andExpect {
            status { isConflict() }
            jsonPath("$.error.code") { value("ROOM_ALREADY_MEMBER") }
        }
        getAs(guest, "/api/v1/rooms/$roomId/members").andExpect {
            status { isOk() }
            jsonPath("$.data.length()") { value(2) }
            jsonPath("$.data[0].role") { value("HOST") }
            jsonPath("$.data[0].displayName") { value("Alex") }
            jsonPath("$.data[1].displayName") { value("Bora") }
            jsonPath("$.data[1].isMe") { value(true) }
        }
    }

    @Test
    fun `approval rooms go through the host`() {
        val host = approvedUser("Alex")
        val guest = approvedUser("Bora")
        val other = approvedUser("Chris")
        val roomId = createRoom(host, roomJson(joinPolicy = "APPROVAL"))

        val body = join(guest, roomId).andExpect {
            status { isAccepted() }
            jsonPath("$.data.myStatus") { value("PENDING") }
        }.andReturn().response.contentAsString
        val requestId = JsonPath.read<Number>(body, "$.data.requestId").toLong()

        join(guest, roomId).andExpect { jsonPath("$.error.code") { value("ROOM_REQUEST_ALREADY_PENDING") } }
        getAs(guest, "/api/v1/rooms/$roomId").andExpect { jsonPath("$.data.myStatus") { value("PENDING") } }
        getAs(guest, "/api/v1/rooms/$roomId/join-requests").andExpect {
            status { isForbidden() }
            jsonPath("$.error.code") { value("ROOM_NOT_HOST") }
        }
        getAs(host, "/api/v1/rooms/$roomId/join-requests").andExpect {
            status { isOk() }
            jsonPath("$.data.length()") { value(1) }
            jsonPath("$.data[0].requestId") { value(requestId) }
            jsonPath("$.data[0].applicant.displayName") { value("Bora") }
        }

        postAs(host, "/api/v1/rooms/$roomId/join-requests/$requestId/accept").andExpect { status { isOk() } }
        getAs(guest, "/api/v1/rooms/$roomId").andExpect {
            jsonPath("$.data.myStatus") { value("MEMBER") }
            jsonPath("$.data.memberCount") { value(2) }
        }
        postAs(host, "/api/v1/rooms/$roomId/join-requests/$requestId/accept").andExpect {
            status { isNotFound() }
            jsonPath("$.error.code") { value("ROOM_REQUEST_NOT_FOUND") }
        }

        val otherBody = join(other, roomId).andReturn().response.contentAsString
        val otherRequest = JsonPath.read<Number>(otherBody, "$.data.requestId").toLong()
        postAs(host, "/api/v1/rooms/$roomId/join-requests/$otherRequest/decline").andExpect { status { isOk() } }
        getAs(other, "/api/v1/rooms/$roomId").andExpect { jsonPath("$.data.myStatus") { value("NONE") } }
    }

    @Test
    fun `a pending request can be canceled by the applicant`() {
        val host = approvedUser("Alex")
        val guest = approvedUser("Bora")
        val roomId = createRoom(host, roomJson(joinPolicy = "APPROVAL"))
        join(guest, roomId).andExpect { status { isAccepted() } }

        mockMvc.delete("/api/v1/rooms/$roomId/join-request") { header("Authorization", "Bearer ${guest.token}") }
            .andExpect { status { isOk() } }
        getAs(guest, "/api/v1/rooms/$roomId").andExpect { jsonPath("$.data.myStatus") { value("NONE") } }
        mockMvc.delete("/api/v1/rooms/$roomId/join-request") { header("Authorization", "Bearer ${guest.token}") }
            .andExpect { jsonPath("$.error.code") { value("ROOM_REQUEST_NOT_FOUND") } }
    }

    @Test
    fun `a full room rejects new members`() {
        val host = approvedUser("Alex")
        val roomId = createRoom(host, roomJson(maxMembers = 2))
        join(approvedUser("Bora"), roomId).andExpect { status { isCreated() } }

        getAs(host, "/api/v1/rooms/$roomId").andExpect { jsonPath("$.data.status") { value("FULL") } }
        join(approvedUser("Chris"), roomId).andExpect {
            status { isConflict() }
            jsonPath("$.error.code") { value("ROOM_FULL") }
        }
    }

    @Test
    fun `anonymous rooms need unique nicknames and hide real identities`() {
        val host = approvedUser("Alex")
        val guest = approvedUser("Bora")
        val roomId = createRoom(host, roomJson(mode = "ANONYMOUS", hostNickname = "Kimchi Lover"))

        join(guest, roomId).andExpect { jsonPath("$.error.code") { value("ROOM_NICKNAME_REQUIRED") } }
        join(guest, roomId, nickname = "kimchi lover").andExpect { jsonPath("$.error.code") { value("ROOM_NICKNAME_TAKEN") } }
        join(guest, roomId, nickname = "Night Owl").andExpect { status { isCreated() } }

        getAs(guest, "/api/v1/rooms/$roomId/members").andExpect {
            jsonPath("$.data[0].displayName") { value("Kimchi Lover") }
            jsonPath("$.data[0].userId") { value(null) }
            jsonPath("$.data[1].displayName") { value("Night Owl") }
            jsonPath("$.data[1].userId") { value(guest.userId) }
        }
        getAs(guest, "/api/v1/rooms/$roomId").andExpect {
            jsonPath("$.data.host.displayName") { value("Kimchi Lover") }
            jsonPath("$.data.host.userId") { value(null) }
            jsonPath("$.data.myNickname") { value("Night Owl") }
        }
    }

    @Test
    fun `members can leave but the host cannot`() {
        val host = approvedUser("Alex")
        val guest = approvedUser("Bora")
        val roomId = createRoom(host)
        join(guest, roomId).andExpect { status { isCreated() } }

        postAs(guest, "/api/v1/rooms/$roomId/leave").andExpect { status { isOk() } }
        getAs(host, "/api/v1/rooms/$roomId").andExpect { jsonPath("$.data.memberCount") { value(1) } }
        getAs(guest, "/api/v1/rooms/$roomId/members").andExpect { jsonPath("$.error.code") { value("ROOM_NOT_MEMBER") } }
        postAs(host, "/api/v1/rooms/$roomId/leave").andExpect {
            status { isConflict() }
            jsonPath("$.error.code") { value("ROOM_HOST_CANNOT_LEAVE") }
        }
        join(guest, roomId).andExpect { status { isCreated() } }
    }

    @Test
    fun `only the host can edit a room`() {
        val host = approvedUser("Alex")
        val guest = approvedUser("Bora")
        val roomId = createRoom(host, roomJson(maxMembers = 4))
        join(guest, roomId).andExpect { status { isCreated() } }

        mockMvc.patch("/api/v1/rooms/$roomId") {
            header("Authorization", "Bearer ${guest.token}")
            contentType = MediaType.APPLICATION_JSON
            content = """{"title":"Hacked"}"""
        }.andExpect {
            status { isForbidden() }
            jsonPath("$.error.code") { value("ROOM_NOT_HOST") }
        }

        mockMvc.patch("/api/v1/rooms/$roomId") {
            header("Authorization", "Bearer ${host.token}")
            contentType = MediaType.APPLICATION_JSON
            content = """{"title":"Samgyeopsal night","location":"Sangdo","maxMembers":2}"""
        }.andExpect {
            status { isOk() }
            jsonPath("$.data.title") { value("Samgyeopsal night") }
            jsonPath("$.data.location") { value("Sangdo") }
            jsonPath("$.data.maxMembers") { value(2) }
            jsonPath("$.data.status") { value("FULL") }
        }
    }

    @Test
    fun `capacity below member count is rejected`() {
        val host = approvedUser("Alex")
        val roomId = createRoom(host, roomJson(maxMembers = 5))
        join(approvedUser("Bora"), roomId).andExpect { status { isCreated() } }
        join(approvedUser("Chris"), roomId).andExpect { status { isCreated() } }

        mockMvc.patch("/api/v1/rooms/$roomId") {
            header("Authorization", "Bearer ${host.token}")
            contentType = MediaType.APPLICATION_JSON
            content = """{"maxMembers":2}"""
        }.andExpect {
            status { isConflict() }
            jsonPath("$.error.code") { value("ROOM_CAPACITY_TOO_SMALL") }
        }
    }

    @Test
    fun `canceled rooms are closed and hidden from non-members`() {
        val host = approvedUser("Alex")
        val member = approvedUser("Bora")
        val stranger = approvedUser("Chris")
        val roomId = createRoom(host)
        join(member, roomId).andExpect { status { isCreated() } }

        mockMvc.delete("/api/v1/rooms/$roomId") { header("Authorization", "Bearer ${member.token}") }
            .andExpect { jsonPath("$.error.code") { value("ROOM_NOT_HOST") } }
        mockMvc.delete("/api/v1/rooms/$roomId") { header("Authorization", "Bearer ${host.token}") }
            .andExpect { status { isOk() } }

        getAs(member, "/api/v1/rooms/$roomId").andExpect { jsonPath("$.data.status") { value("CANCELED") } }
        getAs(stranger, "/api/v1/rooms/$roomId").andExpect {
            status { isNotFound() }
            jsonPath("$.error.code") { value("ROOM_NOT_FOUND") }
        }
        join(stranger, roomId).andExpect {
            status { isConflict() }
            jsonPath("$.error.code") { value("ROOM_CLOSED") }
        }
    }

    @Test
    fun `my rooms can be filtered by role`() {
        val alex = approvedUser("Alex")
        val bora = approvedUser("Bora")
        val hosted = createRoom(alex, roomJson(title = "Alex hosts", startsAt = inDays(1)))
        val joined = createRoom(bora, roomJson(title = "Bora hosts", startsAt = inDays(2)))
        join(alex, joined).andExpect { status { isCreated() } }

        getAs(alex, "/api/v1/me/rooms").andExpect {
            jsonPath("$.data.items.length()") { value(2) }
            jsonPath("$.data.items[0].id") { value(joined) }
        }
        getAs(alex, "/api/v1/me/rooms?role=HOST").andExpect {
            jsonPath("$.data.items.length()") { value(1) }
            jsonPath("$.data.items[0].id") { value(hosted) }
            jsonPath("$.data.items[0].myStatus") { value("HOST") }
        }
        getAs(alex, "/api/v1/me/rooms?role=MEMBER").andExpect {
            jsonPath("$.data.items.length()") { value(1) }
            jsonPath("$.data.items[0].id") { value(joined) }
        }
    }

    @Test
    fun `rooms need a logged-in, approved user`() {
        mockMvc.get("/api/v1/rooms").andExpect {
            status { isUnauthorized() }
        }
        val notApproved = approvedUser("Dana", verified = false)
        getAs(notApproved, "/api/v1/rooms").andExpect {
            status { isForbidden() }
        }
    }
}
