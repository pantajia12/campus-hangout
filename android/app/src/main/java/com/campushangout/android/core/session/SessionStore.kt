package com.campushangout.android.core.session

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first

private val Context.sessionDataStore: DataStore<Preferences> by preferencesDataStore(name = "session")

/** Keeps the access token and the chosen server address across app restarts. */
class SessionStore(private val context: Context) {

    private val tokenKey = stringPreferencesKey("access_token")
    private val serverUrlKey = stringPreferencesKey("server_url")
    private val onboardingKey = booleanPreferencesKey("onboarding_done")
    private val guideKey = booleanPreferencesKey("app_guide_done")

    private suspend fun read(): Preferences =
        context.sessionDataStore.data.catch { emit(emptyPreferences()) }.first()

    suspend fun token(): String? = read()[tokenKey]

    suspend fun saveToken(token: String) {
        context.sessionDataStore.edit { it[tokenKey] = token }
    }

    suspend fun clearToken() {
        context.sessionDataStore.edit { it.remove(tokenKey) }
    }

    suspend fun serverUrl(): String? = read()[serverUrlKey]

    /** The two intro pages (Figma A02, A03) are shown only on the first start. */
    suspend fun onboardingDone(): Boolean = read()[onboardingKey] ?: false

    suspend fun saveOnboardingDone() {
        context.sessionDataStore.edit { it[onboardingKey] = true }
    }

    /** The three "how it works" pages, shown once after the first approval on this phone. */
    suspend fun guideDone(): Boolean = read()[guideKey] ?: false

    suspend fun saveGuideDone() {
        context.sessionDataStore.edit { it[guideKey] = true }
    }

    suspend fun saveServerUrl(url: String?) {
        context.sessionDataStore.edit { prefs ->
            if (url == null) {
                prefs.remove(serverUrlKey)
            } else {
                prefs[serverUrlKey] = url
            }
        }
    }
}
