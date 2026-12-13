package com.campushangout.android.core.session

import com.campushangout.android.core.model.Me
import com.campushangout.android.core.network.ApiResult
import com.campushangout.android.core.network.ServerConfig
import com.campushangout.android.core.network.normalizeServerUrl
import com.campushangout.android.data.auth.AuthRepository
import com.campushangout.android.data.push.PushManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.HttpUrl

/** Where the user is in the sign-up journey. The app shows a different screen for each state. */
sealed interface SessionState {
    data object Loading : SessionState

    /** First start: the intro pages (Figma A02, A03), then login. */
    data object Onboarding : SessionState
    data object SignedOut : SessionState

    /** The token was rejected while using the app (Figma A19 "Please sign in again"). */
    data object Expired : SessionState
    data class Offline(val serverUrl: String) : SessionState
    data class NeedsProfile(val me: Me) : SessionState
    data class NeedsStudentId(val me: Me, val rejectionReason: String?, val rejected: Boolean) : SessionState
    data class PendingApproval(val me: Me) : SessionState
    data class Active(val me: Me) : SessionState
}

/** The token as plain memory, so network code can read it synchronously on every request. */
class TokenHolder {
    @Volatile
    var token: String? = null
}

/** Owns the login state: token, current server, and which step of sign-up the user is in. */
class SessionManager(
    private val store: SessionStore,
    private val serverConfig: ServerConfig,
    private val tokenHolder: TokenHolder,
    private val authRepository: AuthRepository,
    private val pushManager: PushManager,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow<SessionState>(SessionState.Loading)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    val currentServerUrl: String get() = serverConfig.baseUrl.toString()

    private val _serverUrl = MutableStateFlow(currentServerUrl)

    /** The server address, for screens that show it and must update when it changes. */
    val serverUrl: StateFlow<String> = _serverUrl.asStateFlow()

    /** Called once when the app starts. The splash (Figma A01) stays at least [SPLASH_MILLIS]. */
    fun start() {
        scope.launch {
            val startedAt = System.currentTimeMillis()
            val saved = store.serverUrl()
            if (serverConfig.switchable) {
                saved?.let(::normalizeServerUrl)?.let(serverConfig::use)
            } else if (saved != null) {
                // A release build installed over a debug build that had another server saved.
                store.saveServerUrl(null)
            }
            _serverUrl.value = currentServerUrl
            tokenHolder.token = store.token()
            val next = if (tokenHolder.token == null && !store.onboardingDone()) SessionState.Onboarding else resolve()
            val waited = System.currentTimeMillis() - startedAt
            if (waited < SPLASH_MILLIS) delay(SPLASH_MILLIS - waited)
            _state.value = next
        }
    }

    /** Intro finished or skipped. */
    fun finishOnboarding() {
        scope.launch {
            store.saveOnboardingDone()
            _state.value = SessionState.SignedOut
        }
    }

    /** The in-app guide (three pages) was already shown on this phone. */
    suspend fun guideDone(): Boolean = store.guideDone()

    fun markGuideDone() {
        scope.launch { store.saveGuideDone() }
    }

    /** Asks the server again where the user is (after login, profile, student ID, or "Refresh"). */
    suspend fun reload() {
        _state.value = resolve()
    }

    fun reloadInBackground() {
        scope.launch { reload() }
    }

    suspend fun onLoggedIn(token: String) {
        store.saveToken(token)
        tokenHolder.token = token
        reload()
    }

    fun signOut() {
        scope.launch {
            // While the token still works: this phone stops getting pushes for the account.
            pushManager.unregister()
            clearLocalSession()
            _state.value = SessionState.SignedOut
        }
    }

    /** The account was deleted on the server (with its push tokens): only local data is left to clear. */
    fun onAccountDeleted() {
        scope.launch {
            pushManager.forgetInBackground()
            clearLocalSession()
            _state.value = SessionState.SignedOut
        }
    }

    /** The server rejected our token (expired after 24 hours, or the account changed). */
    fun onUnauthorized() {
        if (tokenHolder.token == null) return
        scope.launch {
            pushManager.forgetInBackground()
            clearLocalSession()
            _state.value = SessionState.Expired
        }
    }

    /** From "Please sign in again" or "Back to login". */
    fun showLogin() {
        _state.value = SessionState.SignedOut
    }

    /** `null` goes back to the default server of this build. */
    suspend fun changeServer(url: HttpUrl?) {
        if (url == null) {
            serverConfig.reset()
            store.saveServerUrl(null)
        } else {
            serverConfig.use(url)
            store.saveServerUrl(url.toString())
        }
        _serverUrl.value = currentServerUrl
        reload()
    }

    /** For dialogs that close right away: runs on the app scope so closing does not cancel it. */
    fun changeServerInBackground(url: HttpUrl?) {
        scope.launch { changeServer(url) }
    }

    private suspend fun clearLocalSession() {
        tokenHolder.token = null
        store.clearToken()
    }

    private suspend fun resolve(): SessionState {
        if (tokenHolder.token == null) return SessionState.SignedOut
        return when (val me = authRepository.me()) {
            is ApiResult.Success -> stateFor(me.data)
            is ApiResult.Failure -> if (me.httpStatus == 401) {
                clearLocalSession()
                SessionState.SignedOut
            } else {
                SessionState.Offline(currentServerUrl)
            }
            is ApiResult.NetworkError -> SessionState.Offline(currentServerUrl)
        }
    }

    private suspend fun stateFor(me: Me): SessionState {
        if (me.verified) return SessionState.Active(me)
        if (me.profile == null) return SessionState.NeedsProfile(me)
        return when (val status = authRepository.studentIdStatus()) {
            is ApiResult.Success -> when (status.data.status) {
                "APPROVED" -> SessionState.Active(me)
                "PENDING" -> SessionState.PendingApproval(me)
                "REJECTED" -> SessionState.NeedsStudentId(me, status.data.rejectionReason, rejected = true)
                else -> SessionState.NeedsStudentId(me, rejectionReason = null, rejected = false)
            }
            else -> SessionState.Offline(currentServerUrl)
        }
    }

    private companion object {
        const val SPLASH_MILLIS = 800L
    }
}
