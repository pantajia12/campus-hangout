package com.campushangout.android.core.network

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Which server the app talks to. In debug builds it can change while the app runs (emulator, a PC on
 * the same Wi-Fi, or the deployed server), so requests read it on every call. Release builds pass
 * [switchable] = false: they always use the default, the cloud server.
 */
class ServerConfig(defaultUrl: String, val switchable: Boolean = true) {

    val defaultBaseUrl: HttpUrl = normalizeServerUrl(defaultUrl) ?: EMULATOR_URL.toHttpUrl()

    @Volatile
    var baseUrl: HttpUrl = defaultBaseUrl
        private set

    fun use(url: HttpUrl) {
        if (switchable) baseUrl = url
    }

    fun reset() {
        baseUrl = defaultBaseUrl
    }

    companion object {
        /** The host PC as seen from the Android emulator. */
        const val EMULATOR_URL = "http://10.0.2.2:8080/"

        /** A phone on a USB cable after `adb reverse tcp:8080 tcp:8080` (the PC needs no Wi-Fi). */
        const val USB_URL = "http://127.0.0.1:8080/"
    }
}

/**
 * Turns what a person types into a server address, or null if it is not one.
 * Accepts "192.168.0.12:8080", "http://192.168.0.12:8080" and "https://example.onrender.com".
 */
fun normalizeServerUrl(input: String): HttpUrl? {
    val trimmed = input.trim()
    if (trimmed.isEmpty()) return null
    val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) trimmed else "http://$trimmed"
    val url = withScheme.toHttpUrlOrNull() ?: return null
    return url.newBuilder().encodedPath("/").query(null).fragment(null).build()
}
