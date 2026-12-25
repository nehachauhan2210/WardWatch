package com.ward.watch.data.auth

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "user_preferences")

class UserPreferences(private val context: Context) {

    companion object {
        private val USER_SESSION_KEY = stringPreferencesKey("user_session")
    }

    val userSession: Flow<String?> = context.dataStore.data
        .map { preferences ->
            preferences[USER_SESSION_KEY]
        }

    suspend fun saveSession(username: String) {
        context.dataStore.edit { preferences ->
            preferences[USER_SESSION_KEY] = username
        }
    }

    suspend fun clearSession() {
        context.dataStore.edit { preferences ->
            preferences.remove(USER_SESSION_KEY)
        }
    }
}
