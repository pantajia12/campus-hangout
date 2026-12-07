package com.campushangout.server.account

import com.campushangout.server.account.repository.UserConsentRepository
import com.campushangout.server.account.repository.UserRepository
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.MediaType
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.post
import org.springframework.transaction.annotation.Transactional

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SignupControllerTest {

    @Autowired
    lateinit var mockMvc: MockMvc

    @Autowired
    lateinit var userRepository: UserRepository

    @Autowired
    lateinit var userConsentRepository: UserConsentRepository

    @Test
    fun `회원가입 API 요청이 성공한다`() {
        val requestJson = """
            {
                "email": "api-test@cau.ac.kr",
                "password": "example1234",
                "termsAgreed": true,
                "privacyAgreed": true,
                "ageConfirmed": true
            }
        """.trimIndent()

        mockMvc.post("/api/v1/auth/signup") {
            contentType = MediaType.APPLICATION_JSON
            content = requestJson
        }.andExpect {
            status { isCreated() }
            jsonPath("$.success") { value(true) }
            jsonPath("$.data.userId") { exists() }
        }

        val savedUser = userRepository.findByEmail("api-test@cau.ac.kr")

        assertNotNull(savedUser)
        assertFalse(savedUser!!.verified)

        // 동의한 문서 버전과 만 14세 이상 확인이 남는다
        val consent = userConsentRepository.findById(savedUser.userId!!).orElse(null)
        assertNotNull(consent)
        assertTrue(consent!!.ageConfirmed)
    }

    @Test
    fun `필수 동의가 없으면 400을 반환한다`() {
        val requestJson = """
            {
                "email": "no-consent@cau.ac.kr",
                "password": "example1234",
                "termsAgreed": true,
                "privacyAgreed": false
            }
        """.trimIndent()

        mockMvc.post("/api/v1/auth/signup") {
            contentType = MediaType.APPLICATION_JSON
            content = requestJson
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.error.code") { value("INVALID_INPUT") }
        }

        assertNull(userRepository.findByEmail("no-consent@cau.ac.kr"))
    }

    @Test
    fun `잘못된 이메일로 회원가입하면 400을 반환한다`() {
        val requestJson = """
            {
                "email": "invalid-email",
                "password": "example1234"
            }
        """.trimIndent()

        mockMvc.post("/api/v1/auth/signup") {
            contentType = MediaType.APPLICATION_JSON
            content = requestJson
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.success") { value(false) }
            jsonPath("$.error.code") { value("INVALID_INPUT") }
        }
    }

    @Test
    fun `비밀번호가 8자 미만이면 400을 반환한다`() {
        val requestJson = """
            {
                "email": "student@cau.ac.kr",
                "password": "1234"
            }
        """.trimIndent()

        mockMvc.post("/api/v1/auth/signup") {
            contentType = MediaType.APPLICATION_JSON
            content = requestJson
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.success") { value(false) }
            jsonPath("$.error.code") { value("INVALID_INPUT") }
        }
    }

    @Test
    fun `중복 이메일로 회원가입하면 409를 반환한다`() {
        val requestJson = """
            {
                "email": "duplicate-api@cau.ac.kr",
                "password": "example1234",
                "termsAgreed": true,
                "privacyAgreed": true,
                "ageConfirmed": true
            }
        """.trimIndent()

        mockMvc.post("/api/v1/auth/signup") {
            contentType = MediaType.APPLICATION_JSON
            content = requestJson
        }.andExpect {
            status { isCreated() }
        }

        mockMvc.post("/api/v1/auth/signup") {
            contentType = MediaType.APPLICATION_JSON
            content = requestJson
        }.andExpect {
            status { isConflict() }
            jsonPath("$.success") { value(false) }
            jsonPath("$.error.code") { value("AUTH_DUPLICATE_EMAIL") }
            jsonPath("$.error.message") {
                value("이미 가입된 이메일입니다.")
            }
        }
    }
}
