package com.campushangout.android.core.session

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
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
