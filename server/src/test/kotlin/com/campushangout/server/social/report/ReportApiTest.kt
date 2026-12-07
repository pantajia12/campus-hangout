package com.campushangout.server.social.report

import com.campushangout.server.account.config.JwtTokenProvider
import com.campushangout.server.account.entity.User
import com.campushangout.server.account.repository.UserRepository
import com.campushangout.server.profile.entity.UserProfile
import com.campushangout.server.profile.repository.UserProfileRepository
import com.campushangout.server.social.report.repository.ReportRepository
import com.campushangout.server.social.room.entity.RoomCategory
import com.campushangout.server.social.room.repository.RoomCategoryRepository
import com.jayway.jsonpath.JsonPath
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.MediaType
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActionsDsl
import org.springframework.test.web.servlet.post
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

/** Reports of rooms, messages and users through HTTP (docs/api/social.md section 7). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ReportApiTest {

    @Autowired lateinit var mockMvc: MockMvc
    @Autowired lateinit var userRepository: UserRepository
    @Autowired lateinit var userProfileRepository: UserProfileRepository
    @Autowired lateinit var jwtTokenProvider: JwtTokenProvider
    @Autowired lateinit var categoryRepository: RoomCategoryRepository
    @Autowired lateinit var reportRepository: ReportRepository

    private data class TestUser(val userId: Long, val token: String)

    @BeforeEach
    fun categories() {
        if (categoryRepository.count() == 0L) {
            categoryRepository.save(RoomCategory(1, "FOOD_CAFE", "Food & Cafe", "food", 1))
        }
    }

    private fun approvedUser(name: String): TestUser {
        val userId = userRepository.save(
            User(email = "report-${UUID.randomUUID()}@test.com", password = "encoded", verified = true),
        ).userId!!
        userProfileRepository.save(UserProfile(userId = userId, name = name, nationality = "KR", major = "Design", bio = null, color = 1))
        return TestUser(userId, jwtTokenProvider.generateToken(userId))
    }

    private fun createRoom(host: TestUser): Long {
        val startsAt = Instant.now().plus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS).toString()
        val body = mockMvc.post("/api/v1/rooms") {
            header("Authorization", "Bearer ${host.token}")
            contentType = MediaType.APPLICATION_JSON
            content = """
                {"title":"Coffee walk","description":"","categoryId":1,"startsAt":"$startsAt",
                 "location":"Main gate","maxMembers":6,"mode":"REAL_NAME","joinPolicy":"OPEN","hostNickname":null}
            """.trimIndent()
        }.andExpect { status { isCreated() } }.andReturn().response.contentAsString
        return JsonPath.read<Number>(body, "$.data.id").toLong()
    }

    private fun join(user: TestUser, roomId: Long) {
        mockMvc.post("/api/v1/rooms/$roomId/join") { header("Authorization", "Bearer ${user.token}") }
            .andExpect { status { isCreated() } }
    }

    private fun send(user: TestUser, roomId: Long, text: String): Long {
        val body = mockMvc.post("/api/v1/rooms/$roomId/messages") {
            header("Authorization", "Bearer ${user.token}")
            contentType = MediaType.APPLICATION_JSON
            content = """{"content":"$text"}"""
        }.andExpect { status { isCreated() } }.andReturn().response.contentAsString
        return JsonPath.read<Number>(body, "$.data.id").toLong()
    }

    private fun report(user: TestUser, type: String, id: Long, reason: String = "HARASSMENT", detail: String? = null): ResultActionsDsl =
        mockMvc.post("/api/v1/reports") {
            header("Authorization", "Bearer ${user.token}")
            contentType = MediaType.APPLICATION_JSON
            content = """{"targetType":"$type","targetId":$id,"reason":"$reason","detail":${detail?.let { "\"$it\"" } ?: "null"}}"""
        }

    @Test
    fun `a member reports a message once and the sender is recorded`() {
        val host = approvedUser("Mina")
        val member = approvedUser("Leo")
        val roomId = createRoom(host)
        join(member, roomId)
        val messageId = send(host, roomId, "rude words")

        report(member, "MESSAGE", messageId, detail = "  Not nice  ").andExpect {
            status { isCreated() }
            jsonPath("$.data.reportId") { exists() }
        }
        val saved = reportRepository.findAll().single { it.targetId == messageId }
        assertThat(saved.reportedUserId).isEqualTo(host.userId)
        assertThat(saved.detail).isEqualTo("Not nice")

        report(member, "MESSAGE", messageId).andExpect {
            status { isConflict() }
            jsonPath("$.error.code") { value("REPORT_DUPLICATE") }
        }
    }

    @Test
    fun `you can only report what you can see, and not yourself`() {
        val host = approvedUser("Mina")
        val outsider = approvedUser("Sara")
        val roomId = createRoom(host)
        val messageId = send(host, roomId, "hello")

        report(outsider, "MESSAGE", messageId).andExpect {
            status { isNotFound() }
            jsonPath("$.error.code") { value("REPORT_TARGET_NOT_FOUND") }
        }
        report(outsider, "ROOM", 999_999L).andExpect { jsonPath("$.error.code") { value("REPORT_TARGET_NOT_FOUND") } }
        report(outsider, "USER", 999_999L).andExpect { jsonPath("$.error.code") { value("REPORT_TARGET_NOT_FOUND") } }
        report(host, "USER", host.userId).andExpect {
            status { isBadRequest() }
            jsonPath("$.error.code") { value("REPORT_SELF") }
        }
        report(host, "ROOM", roomId).andExpect { jsonPath("$.error.code") { value("REPORT_SELF") } }
    }

    @Test
    fun `rooms and users can be reported, with a reason from the list`() {
        val host = approvedUser("Mina")
        val other = approvedUser("Leo")
        val roomId = createRoom(host)

        report(other, "ROOM", roomId, reason = "SPAM").andExpect { status { isCreated() } }
        report(other, "USER", host.userId, reason = "OTHER", detail = "Asked for money").andExpect { status { isCreated() } }
        report(other, "USER", host.userId, reason = "RUDE").andExpect { status { isBadRequest() } }
        assertThat(reportRepository.findAll().filter { it.reporterId == other.userId }.map { it.reportedUserId })
            .containsOnly(host.userId)
    }
}
