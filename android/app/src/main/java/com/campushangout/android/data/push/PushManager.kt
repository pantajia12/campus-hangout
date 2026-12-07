package com.campushangout.android.data.push

import android.content.Context
import com.campushangout.android.core.model.DeviceTokenBody
import com.campushangout.android.core.network.ApiResult
import com.campushangout.android.core.network.apiCallUnit
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlin.coroutines.resume

/**
 * Connects this phone's Firebase push token to the signed-in account.
 *
 * Pushes work only when the app was built with android/app/google-services.json; without it every call
 * here does nothing, so the rest of the app is unaffected.
 */
class PushManager(
    private val context: Context,
    private val api: DeviceApi,
    private val json: Json,
    private val scope: CoroutineScope,
    private val isSignedIn: () -> Boolean,
) {
    private val mutex = Mutex()

    @Volatile
    private var registeredToken: String? = null

    /** True when Firebase was set up at build time. */
    val available: Boolean
        get() = runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)

    /** Signed in and on the main screen: from now on this phone gets pushes for this account. */
    suspend fun register() {
        if (!available) return
        val token = currentToken() ?: return
        send(token)
    }

    /** Firebase gave this phone a new token (it can change at any time). */
    fun onNewToken(token: String) {
        if (!available || !isSignedIn()) return
        scope.launch { send(token) }
    }

    /**
     * Signing out, while the access token still works: the server forgets this phone, and the phone throws
     * its token away so an old token can never receive pushes for the account.
     */
    suspend fun unregister() {
        if (!available) return
        val token = registeredToken ?: currentToken()
        if (token != null) {
            withTimeoutOrNull(UNREGISTER_TIMEOUT_MS) { apiCallUnit(json) { api.unregister(DeviceTokenBody(token)) } }
        }
        registeredToken = null
        forgetToken()
    }

    /** The access token no longer works (expired or account deleted): only throw the phone's token away. */
    fun forgetInBackground() {
        if (!available) return
        registeredToken = null
        scope.launch { forgetToken() }
    }

    private suspend fun send(token: String) {
        mutex.withLock {
            if (registeredToken != token) {
                val result = apiCallUnit(json) { api.register(DeviceTokenBody(token)) }
                if (result is ApiResult.Success) registeredToken = token
            }
        }
    }

    private suspend fun currentToken(): String? =
        runCatching { FirebaseMessaging.getInstance().token.awaitOrNull() }.getOrNull()

    private suspend fun forgetToken() {
        runCatching { FirebaseMessaging.getInstance().deleteToken().awaitOrNull() }
    }

    private companion object {
        const val UNREGISTER_TIMEOUT_MS = 3_000L
    }
}

/** Waits for a Play services task; null when it failed (no extra coroutines library needed). */
private suspend fun <T> Task<T>.awaitOrNull(): T? = suspendCancellableCoroutine { continuation ->
    addOnCompleteListener { task ->
        continuation.resume(if (task.isSuccessful) task.result else null)
    }
}
