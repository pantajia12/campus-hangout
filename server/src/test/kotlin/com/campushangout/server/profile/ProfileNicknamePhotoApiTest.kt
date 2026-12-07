package com.campushangout.server.profile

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
import org.springframework.mock.web.MockMultipartFile
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActionsDsl
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.multipart
import org.springframework.test.web.servlet.patch
import org.springframework.transaction.annotation.Transactional
import java.util.Base64
import java.util.UUID

/** 닉네임과 프로필 사진 (PATCH nickname, 사진 올리기/보기/지우기). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ProfileNicknamePhotoApiTest {

    @Autowired lateinit var mockMvc: MockMvc
    @Autowired lateinit var userRepository: UserRepository
    @Autowired lateinit var userProfileRepository: UserProfileRepository
    @Autowired lateinit var jwtTokenProvider: JwtTokenProvider

    private data class TestUser(val userId: Long, val token: String)

    private fun user(name: String, verified: Boolean = true): TestUser {
        val userId = userRepository.save(
            User(email = "photo-${UUID.randomUUID()}@test.com", password = "encoded", verified = verified),
        ).userId!!
        userProfileRepository.save(
            UserProfile(userId = userId, name = name, nationality = "KR", major = "Software", bio = null, color = 1.toShort()),
        )
        return TestUser(userId, jwtTokenProvider.generateToken(userId))
    }

    private fun patchNickname(user: TestUser, json: String): ResultActionsDsl =
        mockMvc.patch("/api/v1/users/me/profile") {
            header("Authorization", "Bearer ${user.token}")
            contentType = MediaType.APPLICATION_JSON
            content = json
        }

    private fun upload(user: TestUser, bytes: ByteArray, type: String = "image/png"): ResultActionsDsl =
        mockMvc.multipart("/api/v1/users/me/profile/photo") {
            file(MockMultipartFile("file", "me.png", type, bytes))
            header("Authorization", "Bearer ${user.token}")
        }

    @Test
    fun `닉네임을 바꾸고 지울 수 있다`() {
        val mina = user("Mina Park")

        patchNickname(mina, """{"nickname":"  Minnie  "}""").andExpect {
            status { isOk() }
            jsonPath("$.data.profile.nickname") { value("Minnie") }
            // 실명은 그대로 남는다
            jsonPath("$.data.profile.name") { value("Mina Park") }
        }
        patchNickname(mina, """{"nickname":"M"}""").andExpect {
            status { isBadRequest() }
            jsonPath("$.error.code") { value("PROFILE_INVALID_NICKNAME") }
        }
        patchNickname(mina, """{"nickname":""}""").andExpect {
            status { isOk() }
            jsonPath("$.data.profile.nickname") { doesNotExist() }
        }
    }

    @Test
    fun `사진을 올리면 다른 사람도 볼 수 있고 지우면 사라진다`() {
        val mina = user("Mina Park")
        val hakon = user("Hakon M")

        val body = upload(mina, PNG).andExpect {
            status { isOk() }
            jsonPath("$.data.profile.photoUrl") { exists() }
        }.andReturn().response.contentAsString
        val photoUrl = JsonPath.read<String>(body, "$.data.profile.photoUrl")

        mockMvc.get(photoUrl) { header("Authorization", "Bearer ${hakon.token}") }.andExpect {
            status { isOk() }
            content { contentType(MediaType.IMAGE_PNG) }
        }

        mockMvc.delete("/api/v1/users/me/profile/photo") { header("Authorization", "Bearer ${mina.token}") }.andExpect {
            status { isOk() }
            jsonPath("$.data.profile.photoUrl") { doesNotExist() }
        }
        mockMvc.get("/api/v1/users/${mina.userId}/photo") { header("Authorization", "Bearer ${hakon.token}") }.andExpect {
            status { isNotFound() }
            jsonPath("$.error.code") { value("PROFILE_PHOTO_NOT_FOUND") }
        }
    }

    @Test
    fun `사진이 아닌 파일은 거절한다`() {
        val mina = user("Mina Park")
        upload(mina, "not an image".toByteArray()).andExpect {
            status { isBadRequest() }
            jsonPath("$.error.code") { value("PROFILE_PHOTO_INVALID") }
        }
    }

    @Test
    fun `승인 전에는 사진을 올릴 수 없다`() {
        val waiting = user("Waiting Kim", verified = false)
        upload(waiting, PNG).andExpect {
            status { isForbidden() }
            jsonPath("$.error.code") { value("VERIFY_NOT_APPROVED") }
        }
    }

    private companion object {
        // 48x30 PNG (the same tiny image the API test scripts use)
        val PNG: ByteArray = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAADAAAAAeCAIAAADlxgqWAAAAMklEQVR42u3OMQ0AAAgDsPlXgwh0oAUTHBxNKqCpnlciJCQkJCQkJCQkJCQkJCQkdGkBIKUOBPcwkrQAAAAASUVORK5CYII=",
        )
    }
}
