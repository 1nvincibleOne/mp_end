package com.example.frontdesk.ui

import android.util.Patterns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.frontdesk.FrontDeskApplication
import com.example.frontdesk.data.AuthRepository
import com.example.frontdesk.model.StaffUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AuthFormState(val loading: Boolean = false, val error: String? = null)

class AuthViewModel(private val repository: AuthRepository) : ViewModel() {
    // null means a guest (signed out). Starts with the session Firebase saved on the phone
    val user: StateFlow<StaffUser?> = repository.user
        .stateIn(viewModelScope, SharingStarted.Eagerly, repository.currentUser)

    private val _form = MutableStateFlow(AuthFormState())
    val form: StateFlow<AuthFormState> = _form.asStateFlow()

    fun signIn(email: String, password: String, onSuccess: () -> Unit) {
        val error = emailError(email) ?: if (password.isEmpty()) "Enter your password" else null
        submit(error, onSuccess) { repository.signIn(email.trim(), password) }
    }

    fun signUp(name: String, email: String, password: String, confirm: String, onSuccess: () -> Unit) {
        val cleanName = name.trim()
        val error = when {
            cleanName.isEmpty() -> "Enter your name"
            cleanName.none { it.isLetter() } -> "The name must have letters"
            else -> emailError(email) ?: when {
                password.length < 6 -> "The password needs at least 6 characters"
                password != confirm -> "The passwords don't match"
                else -> null
            }
        }
        submit(error, onSuccess) { repository.signUp(cleanName, email.trim(), password) }
    }

    private fun emailError(email: String): String? = when {
        email.isBlank() -> "Enter your email"
        !Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches() -> "This doesn't look like an email address"
        else -> null
    }

    private fun submit(error: String?, onSuccess: () -> Unit, action: suspend () -> Unit) {
        if (_form.value.loading) return // ignore a second tap
        if (error != null) {
            _form.value = AuthFormState(error = error)
            return
        }
        _form.value = AuthFormState(loading = true)
        viewModelScope.launch {
            try {
                action()
                _form.value = AuthFormState()
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _form.value = AuthFormState(error = authErrorMessage(e))
            }
        }
    }

    fun clearForm() {
        _form.value = AuthFormState()
    }

    fun signOut() = repository.signOut()

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as FrontDeskApplication
                AuthViewModel(app.authRepository)
            }
        }
    }
}
