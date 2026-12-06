package com.campushangout.server.social.notification.service

import io.jsonwebtoken.Jwts
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import tools.jackson.databind.json.JsonMapper
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Paths
import java.security.KeyFactory
import java.security.PrivateKey
import java.security.spec.PKCS8EncodedKeySpec
import java.time.Duration
import java.time.Instant
import java.util.Base64
import java.util.Date

/**
 * Firebase Cloud Messaging (HTTP v1) with a service account key file, without the Firebase Admin SDK:
 * a signed JWT is exchanged for an access token (Google OAuth), then each push is one HTTPS request.
 * Without the key file ([credentialsPath] empty or missing) pushes are off and the rest works as before.
 */
@Component
class FcmPushSender(
    @Value("\${push.fcm.credentials:}") private val credentialsPath: String,
    private val jsonMapper: JsonMapper,
) : PushSender {

    private data class ServiceAccount(val projectId: String, val clientEmail: String, val tokenUri: String, val key: PrivateKey)

    private val log = LoggerFactory.getLogger(javaClass)
    private val http: HttpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(TIMEOUT_SECONDS)).build()
    private val account: ServiceAccount? = load()

    @Volatile private var accessToken: String? = null
    @Volatile private var accessTokenExpiresAt: Instant = Instant.EPOCH

    override val enabled: Boolean get() = account != null

    override fun send(tokens: List<String>, message: PushMessage): List<String> {
        val account = account ?: return emptyList()
        val bearer = token(account) ?: return emptyList()
        val invalid = mutableListOf<String>()
        tokens.forEach { token ->
            val body = jsonMapper.writeValueAsString(
                mapOf(
                    "message" to mapOf(
                        "token" to token,
                        "data" to message.data,
                        "android" to mapOf("priority" to "HIGH"),
                    ),
                ),
            )
            val request = HttpRequest.newBuilder(URI.create("https://fcm.googleapis.com/v1/projects/${account.projectId}/messages:send"))
                .timeout(Duration.ofSeconds(TIMEOUT_SECONDS))
                .header("Authorization", "Bearer $bearer")
                .header("Content-Type", "application/json; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build()
            runCatching { http.send(request, HttpResponse.BodyHandlers.ofString()) }
                .onSuccess { response ->
                    when {
                        response.statusCode() in 200..299 -> Unit
                        // The app was removed or its data cleared: this token will never work again.
                        response.statusCode() == 404 || response.body().contains("UNREGISTERED") -> invalid += token
                        else -> log.warn("FCM answered {}: {}", response.statusCode(), response.body().take(LOG_BODY_MAX))
                    }
                }
                .onFailure { log.warn("Could not reach FCM: {}", it.message) }
        }
        return invalid
    }

    /** A cached OAuth access token, renewed a few minutes before it expires. */
    @Synchronized
    private fun token(account: ServiceAccount): String? {
        val now = Instant.now()
        accessToken?.let { if (now.isBefore(accessTokenExpiresAt.minusSeconds(RENEW_EARLY_SECONDS))) return it }
        val assertion = Jwts.builder()
            .issuer(account.clientEmail)
            .claim("scope", FCM_SCOPE)
            .audience().add(account.tokenUri).and()
            .issuedAt(Date.from(now))
            .expiration(Date.from(now.plusSeconds(ASSERTION_SECONDS)))
            .signWith(account.key, Jwts.SIG.RS256)
            .compact()
        val form = "grant_type=" + URLEncoder.encode(JWT_GRANT, StandardCharsets.UTF_8) +
            "&assertion=" + URLEncoder.encode(assertion, StandardCharsets.UTF_8)
        val request = HttpRequest.newBuilder(URI.create(account.tokenUri))
            .timeout(Duration.ofSeconds(TIMEOUT_SECONDS))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(form))
            .build()
        return runCatching {
            val response = http.send(request, HttpResponse.BodyHandlers.ofString())
            if (response.statusCode() !in 200..299) {
                log.warn("Google OAuth answered {}: {}", response.statusCode(), response.body().take(LOG_BODY_MAX))
                return null
            }
            val json = jsonMapper.readTree(response.body())
            val token = json.get("access_token").asText()
            accessToken = token
            accessTokenExpiresAt = now.plusSeconds(json.get("expires_in").asLong(ASSERTION_SECONDS))
            token
        }.onFailure { log.warn("Could not get an FCM access token: {}", it.message) }.getOrNull()
    }

    private fun load(): ServiceAccount? {
        if (credentialsPath.isBlank()) {
            log.info("Push notifications are off (push.fcm.credentials is not set).")
            return null
        }
        val path = Paths.get(credentialsPath)
        if (!Files.isRegularFile(path)) {
            log.info("Push notifications are off ({} not found).", credentialsPath)
            return null
        }
        return runCatching {
            val json = jsonMapper.readTree(Files.readString(path))
            val pem = json.get("private_key").asText()
                .replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .replace("\\s".toRegex(), "")
            val key = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(Base64.getDecoder().decode(pem)))
            ServiceAccount(
                projectId = json.get("project_id").asText(),
                clientEmail = json.get("client_email").asText(),
                tokenUri = json.get("token_uri")?.asText()?.takeIf { it.isNotBlank() } ?: DEFAULT_TOKEN_URI,
                key = key,
            ).also { log.info("Push notifications are on (Firebase project {}).", it.projectId) }
        }.onFailure { log.warn("Push notifications are off: could not read {}: {}", credentialsPath, it.message) }.getOrNull()
    }

    private companion object {
        const val FCM_SCOPE = "https://www.googleapis.com/auth/firebase.messaging"
        const val JWT_GRANT = "urn:ietf:params:oauth:grant-type:jwt-bearer"
        const val DEFAULT_TOKEN_URI = "https://oauth2.googleapis.com/token"
        const val TIMEOUT_SECONDS = 10L
        const val ASSERTION_SECONDS = 3600L
        const val RENEW_EARLY_SECONDS = 300L
        const val LOG_BODY_MAX = 300
    }
}
