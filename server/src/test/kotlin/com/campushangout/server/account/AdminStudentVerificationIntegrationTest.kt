package com.campushangout.server.account

import com.campushangout.server.account.config.JwtTokenProvider
import com.campushangout.server.account.entity.StudentVerificationStatus
import com.campushangout.server.account.entity.User
import com.campushangout.server.account.entity.UserRole
import com.campushangout.server.account.repository.StudentVerificationRepository
import com.campushangout.server.account.repository.UserRepository
import com.campushangout.server.account.service.StudentVerificationService
import com.campushangout.server.profile.entity.UserProfile
import com.campushangout.server.profile.repository.UserProfileRepository
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.MediaType
import org.springframework.mock.web.MockMultipartFile
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.multipart
import org.springframework.transaction.annotation.Transactional
import java.util.Base64
import java.util.UUID

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(
    properties = ["student-verification.auto-approve=false"]
)
@Transactional
class AdminStudentVerificationIntegrationTest {

    @Autowired
    lateinit var mockMvc: MockMvc

    @Autowired
    lateinit var jwtTokenProvider: JwtTokenProvider

    @Autowired
    lateinit var userRepository: UserRepository

    @Autowired
    lateinit var userProfileRepository: UserProfileRepository

    @Autowired
    lateinit var verificationRepository: StudentVerificationRepository

    @Autowired
    lateinit var verificationService: StudentVerificationService

    private val baseUrl = "/api/v1/admin/student-verifications"

    private val imageBytes = Base64.getDecoder().decode(
        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jRZkAAAAASUVORK5CYII="
    )

    private fun createUser(
        role: UserRole = UserRole.USER,
        verified: Boolean = false,
        withProfile: Boolean = true
    ): User {
        val user = userRepository.save(
            User(
                email = "admin-test-${UUID.randomUUID()}@test.com",
                password = "encoded-password",
                verified = verified,
                role = role
            )
        )

        if (withProfile) {
            userProfileRepository.save(
                UserProfile(
                    userId = user.userId!!,
                    name = "Alex",
                    nationality = "Korea",
                    major = "Computer Science",
                    bio = null,
                    color = 1.toShort()
                )
            )
        }

        return user
    }

    private fun createAdmin(): User =
        createUser(
            role = UserRole.ADMIN,
            verified = false,
            withProfile = false
        )

    private fun token(user: User): String =
        jwtTokenProvider.generateToken(user.userId!!)

    private fun createImage() = MockMultipartFile(
        "file",
        "student-id.png",
        "image/png",
        imageBytes
    )

    private fun submitVerification(user: User): Long {
        verificationService.submit(
            user.userId!!,
            createImage()
        )

        return verificationRepository
            .findTopByUserUserIdOrderBySubmittedAtDescVerificationIdDesc(
                user.userId!!
            )!!
            .verificationId!!
    }

    @Test
    fun `admin API requires authentication`() {
        mockMvc.get(baseUrl)
            .andExpect {
                status { isUnauthorized() }
                jsonPath("$.success") { value(false) }
                jsonPath("$.error.code") {
                    value("UNAUTHORIZED")
                }
            }
    }

    @Test
    fun `invalid JWT cannot access admin API`() {
        mockMvc.get(baseUrl) {
            header("Authorization", "Bearer invalid-token")
        }.andExpect {
            status { isUnauthorized() }
        }
    }

    @Test
    fun `verified regular user cannot access admin API`() {
        val user = createUser(verified = true)

        mockMvc.get(baseUrl) {
            header("Authorization", "Bearer ${token(user)}")
        }.andExpect {
            status { isForbidden() }
            jsonPath("$.error.code") {
                value("FORBIDDEN")
            }
        }
    }

    @Test
    fun `unverified regular user cannot access admin API`() {
        val user = createUser()

        mockMvc.get(baseUrl) {
            header("Authorization", "Bearer ${token(user)}")
        }.andExpect {
            status { isForbidden() }
        }
    }

    @Test
    fun `regular user cannot view student ID image`() {
        val student = createUser()
        val verificationId = submitVerification(student)
        val regularUser = createUser(verified = true)

        mockMvc.get("$baseUrl/$verificationId/image") {
            header(
                "Authorization",
                "Bearer ${token(regularUser)}"
            )
        }.andExpect {
            status { isForbidden() }
        }
    }

    @Test
    fun `regular user cannot approve or reject applications`() {
        val student = createUser()
        val verificationId = submitVerification(student)
        val regularUser = createUser(verified = true)
        val accessToken = token(regularUser)

        mockMvc.post("$baseUrl/$verificationId/approve") {
            header("Authorization", "Bearer $accessToken")
        }.andExpect {
            status { isForbidden() }
        }

        mockMvc.post("$baseUrl/$verificationId/reject") {
            header("Authorization", "Bearer $accessToken")
            contentType = MediaType.APPLICATION_JSON
            content = """{"reason":"Invalid student ID"}"""
        }.andExpect {
            status { isForbidden() }
        }

        val saved = verificationRepository
            .findById(verificationId)
            .orElseThrow()

        assertEquals(
            StudentVerificationStatus.PENDING,
            saved.status
        )
        assertFalse(student.verified)
    }

    @Test
    fun `admin can list pending applications without student approval`() {
        val admin = createAdmin()
        val student = createUser()
        val verificationId = submitVerification(student)

        mockMvc.get(baseUrl) {
            header("Authorization", "Bearer ${token(admin)}")
            param("status", "PENDING")
        }.andExpect {
            status { isOk() }
            jsonPath("$.success") { value(true) }
            jsonPath("$.data[0].verificationId") {
                value(verificationId.toInt())
            }
            jsonPath("$.data[0].email") {
                value(student.email)
            }
            jsonPath("$.data[0].status") {
                value("PENDING")
            }
            jsonPath("$.data[0].imageUrl") {
                doesNotExist()
            }
        }
    }

    @Test
    fun `admin can view student ID image securely`() {
        val admin = createAdmin()
        val student = createUser()
        val verificationId = submitVerification(student)

        mockMvc.get("$baseUrl/$verificationId/image") {
            header("Authorization", "Bearer ${token(admin)}")
        }.andExpect {
            status { isOk() }
            content {
                contentType(MediaType.IMAGE_PNG)
                bytes(imageBytes)
            }
            header {
                string("Cache-Control", "no-store")
                string("X-Content-Type-Options", "nosniff")
            }
        }
    }

    @Test
    fun `admin can approve pending application`() {
        val admin = createAdmin()
        val student = createUser()
        val verificationId = submitVerification(student)

        mockMvc.post("$baseUrl/$verificationId/approve") {
            header("Authorization", "Bearer ${token(admin)}")
        }.andExpect {
            status { isOk() }
            jsonPath("$.data.status") {
                value("APPROVED")
            }
        }

        verificationRepository.flush()

        val saved = verificationRepository
            .findById(verificationId)
            .orElseThrow()

        assertEquals(
            StudentVerificationStatus.APPROVED,
            saved.status
        )
        assertNotNull(saved.reviewedAt)
        assertNull(saved.rejectionReason)

        assertTrue(
            userRepository.findById(student.userId!!)
                .orElseThrow()
                .verified
        )
    }

    @Test
    fun `admin can reject pending application with reason`() {
        val admin = createAdmin()
        val student = createUser()
        val verificationId = submitVerification(student)
        val reason = "Please submit a valid student ID card."

        mockMvc.post("$baseUrl/$verificationId/reject") {
            header("Authorization", "Bearer ${token(admin)}")
            contentType = MediaType.APPLICATION_JSON
            content = """{"reason":"$reason"}"""
        }.andExpect {
            status { isOk() }
            jsonPath("$.data.status") {
                value("REJECTED")
            }
            jsonPath("$.data.rejectionReason") {
                value(reason)
            }
        }

        mockMvc.get("/api/v1/student-verifications/me") {
            header("Authorization", "Bearer ${token(student)}")
        }.andExpect {
            status { isOk() }
            jsonPath("$.data.status") {
                value("REJECTED")
            }
            jsonPath("$.data.rejectionReason") {
                value(reason)
            }
        }

        assertFalse(student.verified)
    }

    @Test
    fun `blank rejection reason is rejected`() {
        val admin = createAdmin()
        val student = createUser()
        val verificationId = submitVerification(student)

        mockMvc.post("$baseUrl/$verificationId/reject") {
            header("Authorization", "Bearer ${token(admin)}")
            contentType = MediaType.APPLICATION_JSON
            content = """{"reason":"   "}"""
        }.andExpect {
            status { isBadRequest() }
        }
    }

    @Test
    fun `reviewed application cannot be reviewed again`() {
        val admin = createAdmin()
        val student = createUser()
        val verificationId = submitVerification(student)
        val accessToken = token(admin)

        mockMvc.post("$baseUrl/$verificationId/approve") {
            header("Authorization", "Bearer $accessToken")
        }.andExpect {
            status { isOk() }
        }

        mockMvc.post("$baseUrl/$verificationId/approve") {
            header("Authorization", "Bearer $accessToken")
        }.andExpect {
            status { isConflict() }
            jsonPath("$.error.code") {
                value("VERIFY_ALREADY_REVIEWED")
            }
        }
    }

    @Test
    fun `pending application cannot be submitted again`() {
        val student = createUser()
        submitVerification(student)

        mockMvc.multipart("/api/v1/student-verifications") {
            file(createImage())
            header("Authorization", "Bearer ${token(student)}")
        }.andExpect {
            status { isConflict() }
            jsonPath("$.error.code") {
                value("VERIFY_ALREADY_SUBMITTED")
            }
        }
    }

    @Test
    fun `rejected student can resubmit and preserve review history`() {
        val admin = createAdmin()
        val student = createUser()
        val firstId = submitVerification(student)
        val adminToken = token(admin)
        val studentToken = token(student)

        mockMvc.post("$baseUrl/$firstId/reject") {
            header("Authorization", "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = """{"reason":"Invalid student ID"}"""
        }.andExpect {
            status { isOk() }
        }

        mockMvc.multipart("/api/v1/student-verifications") {
            file(createImage())
            header("Authorization", "Bearer $studentToken")
        }.andExpect {
            status { isCreated() }
            jsonPath("$.data.status") {
                value("PENDING")
            }
        }

        val latest = verificationRepository
            .findTopByUserUserIdOrderBySubmittedAtDescVerificationIdDesc(
                student.userId!!
            )!!

        val secondId = latest.verificationId!!

        assertNotEquals(firstId, secondId)

        val previous = verificationRepository
            .findById(firstId)
            .orElseThrow()

        assertEquals(
            StudentVerificationStatus.REJECTED,
            previous.status
        )
        assertEquals(
            "Invalid student ID",
            previous.rejectionReason
        )

        mockMvc.post("$baseUrl/$secondId/approve") {
            header("Authorization", "Bearer $adminToken")
        }.andExpect {
            status { isOk() }
        }

        mockMvc.get("/api/v1/student-verifications/me") {
            header("Authorization", "Bearer $studentToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.data.status") {
                value("APPROVED")
            }
        }

        assertTrue(
            userRepository.findById(student.userId!!)
                .orElseThrow()
                .verified
        )

        assertEquals(
            StudentVerificationStatus.REJECTED,
            previous.status
        )
    }

    @Test
    fun `admin role revocation invalidates admin access`() {
        val admin = createAdmin()
        val accessToken = token(admin)

        mockMvc.get(baseUrl) {
            header("Authorization", "Bearer $accessToken")
        }.andExpect {
            status { isOk() }
        }

        admin.role = UserRole.USER
        admin.verified = true
        userRepository.saveAndFlush(admin)

        mockMvc.get(baseUrl) {
            header("Authorization", "Bearer $accessToken")
        }.andExpect {
            status { isForbidden() }
        }
    }

    @Test
    fun `nonexistent application returns not found`() {
        val admin = createAdmin()

        mockMvc.get("$baseUrl/${Long.MAX_VALUE}/image") {
            header("Authorization", "Bearer ${token(admin)}")
        }.andExpect {
            status { isNotFound() }
            jsonPath("$.error.code") {
                value("VERIFY_NOT_FOUND")
            }
        }
    }
}
