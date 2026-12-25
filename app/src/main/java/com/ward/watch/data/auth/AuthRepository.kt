package com.ward.watch.data.auth

import com.ward.watch.data.repository.WardWatchRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepository @Inject constructor(
    private val userPreferences: UserPreferences,
    private val wardWatchRepository: WardWatchRepository
) {
    val currentUserSession: Flow<String?> = userPreferences.userSession

    suspend fun login(username: String, pin: String): Result<Boolean> {
        val validUser = username.trim().lowercase() == "inspector@wardwatch.gov"
        val validPassword = pin == "John@123" // mock demo account, listed in the README
        return if (validUser && validPassword) {
            userPreferences.saveSession(username)
            Result.success(true)
        } else {
            Result.failure(IllegalArgumentException("Wrong email or password. The demo account is in the README."))
        }
    }

    /** Logout removes this inspector's data from the device as well as the session. */
    suspend fun logout() {
        wardWatchRepository.clearLocalData()
        userPreferences.clearSession()
    }
}
