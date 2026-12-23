package com.legomanager.app.ui.missing

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.legomanager.app.data.LegoRepository
import com.legomanager.app.data.shopping.BrickOwlCartResult
import com.legomanager.app.data.shopping.ExportResult
import com.legomanager.app.domain.MissingPart
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MissingUiState(
    val loading: Boolean = true,
    val error: Boolean = false,
    val parts: List<MissingPart> = emptyList(),
    val trackedSetCount: Int = 0,
)

class MissingViewModel(private val repository: LegoRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(MissingUiState())
    val uiState: StateFlow<MissingUiState> = _uiState.asStateFlow()

    private var observeJob: Job? = null

    init {
        startObservation()
    }

    fun retry() {
        observeJob?.cancel()
        startObservation()
    }

    suspend fun exportBrickLinkXml(): ExportResult =
        repository.exportBrickLinkXml(_uiState.value.parts)

    suspend fun exportPickABrickCsv(): ExportResult =
        repository.exportPickABrickCsv(_uiState.value.parts)

    suspend fun estimateBrickOwl(apiKey: String, country: String): BrickOwlCartResult =
        repository.estimateBrickOwl(_uiState.value.parts, apiKey, country)

    private fun startObservation() {
        _uiState.update { it.copy(loading = true, error = false) }
        observeJob = viewModelScope.launch {
            combine(
                repository.observeMissingParts(),
                repository.observeTrackedSetCount(),
            ) { parts, trackedCount ->
                parts to trackedCount
            }.catch { exception ->
                if (exception is CancellationException) throw exception
                Log.e(TAG, "Could not observe missing parts", exception)
                _uiState.update { it.copy(loading = false, error = true) }
            }.collect { (parts, trackedCount) ->
                _uiState.update {
                    it.copy(
                        loading = false,
                        error = false,
                        parts = parts,
                        trackedSetCount = trackedCount,
                    )
                }
            }
        }
    }

    companion object {
        private const val TAG = "MissingViewModel"
    }
}

class MissingViewModelFactory(private val repository: LegoRepository) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(MissingViewModel::class.java)) {
            return MissingViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
