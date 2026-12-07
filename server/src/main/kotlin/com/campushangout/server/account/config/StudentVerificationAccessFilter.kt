package com.campushangout.server.account.config

import com.campushangout.server.account.repository.UserRepository
import com.campushangout.server.account.exception.AccountErrorCode
import com.campushangout.server.common.response.ApiResponse
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.MediaType
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import tools.jackson.databind.ObjectMapper

@Component
class StudentVerificationAccessFilter(
    private val userRepository: UserRepository,
    private val objectMapper: ObjectMapper
) : OncePerRequestFilter() {

    private val allowedBeforeApproval = setOf(
        "POST" to "/api/v1/auth/signup",
        "POST" to "/api/v1/auth/login",
        "GET" to "/api/v1/users/me",
        // 승인 전에도 탈퇴할 수 있어야 한다 (개인정보 보호법, Google Play 계정 삭제 정책)
        "DELETE" to "/api/v1/users/me",
        "POST" to "/api/v1/users/me/profile",
        "POST" to "/api/v1/student-verifications",
        "GET" to "/api/v1/student-verifications/me",
        "GET" to "/api/v1/languages",
        "GET" to "/api/v1/interests",
        "GET" to "/api/v1/ping",
        "GET" to "/actuator/health"
    )

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain
    ) {
        val path = request.requestURI
            .removePrefix(request.contextPath)
            .trimEnd('/')
            .ifEmpty { "/" }

        val method = request.method.uppercase()

        if ((method to path) in allowedBeforeApproval) {
            filterChain.doFilter(request, response)
            return
        }

        val authentication =
            SecurityContextHolder.getContext().authentication

        // 관리자는 학생증 승인 여부와 관계없이 관리자 API 이용 가능
        val isAdmin = authentication?.authorities?.any {
            it.authority == "ROLE_ADMIN"
        } == true

        if (
            isAdmin &&
            (path == "/api/v1/admin" ||
                path.startsWith("/api/v1/admin/"))
        ) {
            filterChain.doFilter(request, response)
            return
        }

        val userId = authentication
            ?.principal
            ?.toString()
            ?.toLongOrNull()

        if (userId == null) {
            filterChain.doFilter(request, response)
            return
        }

        val user = userRepository.findById(userId).orElse(null)

        if (user != null && !user.verified) {
            response.status = HttpServletResponse.SC_FORBIDDEN
            response.contentType = MediaType.APPLICATION_JSON_VALUE
            response.characterEncoding = "UTF-8"

            objectMapper.writeValue(
                response.outputStream,
                ApiResponse.fail(
                    AccountErrorCode.VERIFY_NOT_APPROVED
                )
            )
            return
        }

        filterChain.doFilter(request, response)
    }
}
