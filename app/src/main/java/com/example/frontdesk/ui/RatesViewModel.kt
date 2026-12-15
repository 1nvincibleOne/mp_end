package com.example.frontdesk.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.frontdesk.FrontDeskApplication
import com.example.frontdesk.data.RatesRepository
import com.example.frontdesk.model.ExchangeRates
import com.example.frontdesk.work.BackgroundWork
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

// rates: the copy saved in Room (null if never downloaded). error: why the last refresh failed
data class RatesUiState(
    val rates: ExchangeRates? = null,
    val cacheLoaded: Boolean = false,
    val refreshing: Boolean = false,
    val error: String? = null,
    val syncWhenOnline: Boolean = false,
)

class RatesViewModel(
    private val repository: RatesRepository,
    private val work: BackgroundWork,
) : ViewModel() {
    private val _uiState = MutableStateFlow(RatesUiState())
    val uiState: StateFlow<RatesUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.rates.collect { rates ->
                _uiState.update { state ->
                    // Newer rates arrived (for example from the background sync), so the old error is solved
                    val newer = state.cacheLoaded && rates != null && rates.fetchedAt > (state.rates?.fetchedAt ?: 0)
                    state.copy(
                        rates = rates,
                        cacheLoaded = true,
                        error = if (newer) null else state.error,
                        syncWhenOnline = if (newer) false else state.syncWhenOnline,
                    )
                }
            }
        }
        refresh(force = false)
    }

    // force = false is the automatic refresh on opening the screen: skipped if the saved rates are recent
    fun refresh(force: Boolean = true) {
        if (_uiState.value.refreshing) return
        _uiState.update { it.copy(refreshing = true, error = null) }
        viewModelScope.launch {
            try {
                if (force) repository.refresh() else repository.refreshIfOlderThan(RatesRepository.MAX_AGE_MILLIS)
                _uiState.update { it.copy(refreshing = false, syncWhenOnline = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                // Offline: WorkManager downloads the rates once the phone is back online
                work.syncRatesWhenOnline()
                _uiState.update { it.copy(refreshing = false, error = ratesErrorMessage(e), syncWhenOnline = true) }
            } catch (e: Exception) {
                _uiState.update { it.copy(refreshing = false, error = ratesErrorMessage(e)) }
            }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as FrontDeskApplication
                RatesViewModel(app.ratesRepository, app.backgroundWork)
            }
        }
    }
}
