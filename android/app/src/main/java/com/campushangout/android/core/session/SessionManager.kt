package com.campushangout.android.core.session

import com.campushangout.android.core.model.Me
import com.campushangout.android.core.network.ApiResult
import com.campushangout.android.core.network.ServerConfig
import com.campushangout.android.core.network.normalizeServerUrl
import com.campushangout.android.data.auth.AuthRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.HttpUrl

/** Where the user is in the sign-up journey. The app shows a different screen for each state. */
sealed interface SessionState {
    data object Loading : SessionState
    data object SignedOut : SessionState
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
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow<SessionState>(SessionState.Loading)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    val currentServerUrl: String get() = serverConfig.baseUrl.toString()

    private val _serverUrl = MutableStateFlow(currentServerUrl)

    /** The server address, for screens that show it and must update when it changes. */
    val serverUrl: StateFlow<String> = _serverUrl.asStateFlow()

    /** Called once when the app starts. */
    fun start() {
        scope.launch {
            store.serverUrl()?.let(::normalizeServerUrl)?.let(serverConfig::use)
            _serverUrl.value = currentServerUrl
            tokenHolder.token = store.token()
            reload()
        }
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
            clearLocalSession()
            _state.value = SessionState.SignedOut
        }
    }

    /** The server rejected our token (expired after 24 hours, or the account changed). */
    fun onUnauthorized() {
        if (tokenHolder.token != null) signOut()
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
}
