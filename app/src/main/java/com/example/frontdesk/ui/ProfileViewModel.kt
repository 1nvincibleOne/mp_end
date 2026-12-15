package com.example.frontdesk.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.frontdesk.FrontDeskApplication
import com.example.frontdesk.data.AuthRepository
import com.example.frontdesk.data.HotelRepository
import com.example.frontdesk.data.local.PaymentTotals
import com.example.frontdesk.model.UserProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProfileUiState(
    val loading: Boolean = true,
    val profile: UserProfile? = null,
    val error: String? = null,
    val saving: Boolean = false,
    val formError: String? = null,
    val totals: PaymentTotals = PaymentTotals(0, 0),
    val message: String? = null,
)

class ProfileViewModel(
    private val authRepository: AuthRepository,
    hotelRepository: HotelRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ProfileUiState())
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    init {
        load()
        // Payments this staff member received, counted in the local database
        authRepository.currentUser?.let { user ->
            viewModelScope.launch {
                hotelRepository.paymentTotalsFor(user.uid).collect { totals ->
                    _uiState.update { it.copy(totals = totals) }
                }
            }
        }
    }

    fun load() {
        _uiState.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val profile = authRepository.loadProfile()
                _uiState.update { it.copy(loading = false, profile = profile) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(loading = false, error = profileErrorMessage(e)) }
            }
        }
    }

    fun save(name: String, position: String, onSaved: () -> Unit) {
        val state = _uiState.value
        val profile = state.profile ?: return
        if (state.saving) return
        val cleanName = name.trim()
        val error = when {
            cleanName.isEmpty() -> "Enter your name"
            cleanName.none { it.isLetter() } -> "The name must have letters"
            else -> null
        }
        if (error != null) {
            _uiState.update { it.copy(formError = error) }
            return
        }
        _uiState.update { it.copy(saving = true, formError = null) }
        viewModelScope.launch {
            try {
                val uploaded = authRepository.updateProfile(cleanName, position)
                val message = if (uploaded) "Profile saved" else "No connection. Saved on this phone, it uploads when you're online"
                _uiState.update {
                    it.copy(saving = false, profile = profile.copy(name = cleanName, position = position), message = message)
                }
                onSaved()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(saving = false, formError = profileErrorMessage(e)) }
            }
        }
    }

    fun clearFormError() {
        _uiState.update { it.copy(formError = null) }
    }

    fun messageShown() {
        _uiState.update { it.copy(message = null) }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as FrontDeskApplication
                ProfileViewModel(app.authRepository, app.hotelRepository)
            }
        }
    }
}
