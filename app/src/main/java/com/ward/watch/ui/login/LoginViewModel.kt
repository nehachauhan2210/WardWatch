package com.ward.watch.ui.login

import android.util.Patterns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ward.watch.data.auth.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LoginUiState(
    val isLoading: Boolean = false,
    val emailError: String? = null,
    val passwordError: String? = null,
    val generalError: String? = null,
    val isSessionLoaded: Boolean = false, // false until the saved session has been read
    val isLoggedIn: Boolean = false,
    val currentUser: String? = null
)

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            authRepository.currentUserSession.collect { user ->
                _uiState.update { state ->
                    state.copy(
                        isSessionLoaded = true,
                        isLoggedIn = !user.isNullOrEmpty(),
                        currentUser = user
                    )
                }
            }
        }
    }

    fun login(username: String, pin: String) {
        val trimmedEmail = username.trim()
        val emailErr = when {
            trimmedEmail.isBlank() -> "Email cannot be empty"
            !Patterns.EMAIL_ADDRESS.matcher(trimmedEmail).matches() -> "Please enter a valid email address"
            else -> null
        }

        val passErr = if (pin.isBlank()) {
            "Password cannot be empty"
        } else {
            val hasUppercase = pin.any { it.isUpperCase() }
            val hasLowercase = pin.any { it.isLowerCase() }
            val hasDigit = pin.any { it.isDigit() }
            val hasSpecial = pin.any { !it.isLetterOrDigit() }

            if (!hasUppercase || !hasLowercase || !hasDigit || !hasSpecial || pin.length < 8) {
                "Must be min 8 chars with capital, small, number & symbol"
            } else {
                null
            }
        }

        if (emailErr != null || passErr != null) {
            _uiState.update { it.copy(emailError = emailErr, passwordError = passErr, generalError = null) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, emailError = null, passwordError = null, generalError = null) }
            val result = authRepository.login(trimmedEmail, pin)
            result.fold(
                onSuccess = {
                    _uiState.update { state ->
                        state.copy(isLoading = false, emailError = null, passwordError = null, generalError = null)
                    }
                },
                onFailure = { error ->
                    _uiState.update { state ->
                        state.copy(isLoading = false, generalError = error.localizedMessage ?: "Login failed")
                    }
                }
            )
        }
    }

    fun clearErrors() {
        _uiState.update { it.copy(emailError = null, passwordError = null, generalError = null) }
    }

    fun logout() {
        viewModelScope.launch {
            authRepository.logout()
        }
    }
}
