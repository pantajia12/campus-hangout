package com.campushangout.server.account

import com.campushangout.server.account.config.JwtTokenProvider
import com.campushangout.server.account.entity.User
import com.campushangout.server.account.repository.UserRepository
import com.campushangout.server.profile.entity.UserProfile
import com.campushangout.server.profile.repository.UserProfileRepository
import com.campushangout.server.social.room.entity.RoomCategory
import com.campushangout.server.social.room.repository.RoomCategoryRepository
import com.jayway.jsonpath.JsonPath
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.MediaType
import org.springframework.security.crypto.password.PasswordEncoder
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

/** 회원 탈퇴: 비밀번호 확인, 모든 영역의 데이터 삭제, 내가 연 예정 모임 취소. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AccountDeletionApiTest {

    @Autowired lateinit var mockMvc: MockMvc
    @Autowired lateinit var userRepository: UserRepository
    @Autowired lateinit var userProfileRepository: UserProfileRepository
    @Autowired lateinit var jwtTokenProvider: JwtTokenProvider
    @Autowired lateinit var passwordEncoder: PasswordEncoder
    @Autowired lateinit var categoryRepository: RoomCategoryRepository

    private data class TestUser(val userId: Long, val token: String)

    @BeforeEach
    fun seedCategories() {
        if (categoryRepository.count() == 0L) {
            categoryRepository.save(RoomCategory(1, "FOOD_CAFE", "Food & Cafe", "food", 1))
        }
    }

    private fun user(name: String): TestUser {
        val userId = userRepository.save(
            User(email = "bye-${UUID.randomUUID()}@test.com", password = passwordEncoder.encode(PASSWORD)!!, verified = true),
        ).userId!!
        userProfileRepository.save(
            UserProfile(userId = userId, name = name, nationality = "KR", major = "Software", bio = null, color = 1.toShort()),
        )
        return TestUser(userId, jwtTokenProvider.generateToken(userId))
    }

    private fun deleteAccount(user: TestUser, password: String): ResultActionsDsl =
        mockMvc.delete("/api/v1/users/me") {
            header("Authorization", "Bearer ${user.token}")
            contentType = MediaType.APPLICATION_JSON
            content = """{"password":"$password"}"""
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

    @Test
    fun `비밀번호가 틀리면 탈퇴하지 않는다`() {
        val mina = user("Mina Park")
        deleteAccount(mina, "wrong-password").andExpect {
            status { isBadRequest() }
            jsonPath("$.error.code") { value("ACCOUNT_PASSWORD_MISMATCH") }
        }
        assertTrue(userRepository.existsById(mina.userId))
    }

    @Test
    fun `탈퇴하면 계정과 프로필이 지워지고 내가 연 모임은 취소된다`() {
        val host = user("Jamie Lee")
        val guest = user("Mina Park")
        val roomId = createRoom(host)
        mockMvc.post("/api/v1/rooms/$roomId/join") { header("Authorization", "Bearer ${guest.token}") }
            .andExpect { status { isCreated() } }

        deleteAccount(host, PASSWORD).andExpect { status { isOk() } }

        assertFalse(userRepository.existsById(host.userId))
        assertFalse(userProfileRepository.existsById(host.userId))
        mockMvc.get("/api/v1/rooms/$roomId") { header("Authorization", "Bearer ${guest.token}") }.andExpect {
            status { isOk() }
            jsonPath("$.data.status") { value("CANCELED") }
        }
    }

    private companion object {
        const val PASSWORD = "example1234"
    }
}
