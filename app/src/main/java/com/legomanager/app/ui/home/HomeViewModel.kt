package com.legomanager.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.legomanager.app.data.LegoRepository
import com.legomanager.app.data.catalog.SetSummary
import com.legomanager.app.data.settings.AppSettings
import com.legomanager.app.domain.TrackedSet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class TrackedSetSort { ADDED, YEAR, PROGRESS, PROGRESS_LEAST_FIRST }

data class HomeUiState(
    val query: String = "",
    val results: List<SetSummary> = emptyList(),
    val trackedSets: List<TrackedSet> = emptyList(),
    val trackedSort: TrackedSetSort = TrackedSetSort.ADDED,
    val hideCompleteSets: Boolean = false,
    val trackedError: Boolean = false,
    val searching: Boolean = false,
    val error: Boolean = false,
)

class HomeViewModel(
    private val repository: LegoRepository,
    private val settings: AppSettings,
) : ViewModel() {

    private val initialSort = TrackedSetSort.entries.firstOrNull {
        it.name == settings.getHomeSort()
    } ?: TrackedSetSort.ADDED

    private val _uiState = MutableStateFlow(
        HomeUiState(
            trackedSort = initialSort,
            hideCompleteSets = settings.getHideCompleteSets(),
        ),
    )
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private var trackedJob: Job? = null

    init {
        startTrackedObservation()
    }

    fun retryTrackedSets() {
        trackedJob?.cancel()
        startTrackedObservation()
    }

    private fun startTrackedObservation() {
        _uiState.update { it.copy(trackedError = false) }
        trackedJob = viewModelScope.launch {
            try {
                repository.observeTrackedSets().collect { trackedSets ->
                    _uiState.update { it.copy(trackedSets = trackedSets, trackedError = false) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _uiState.update { it.copy(trackedError = true) }
            }
        }
    }

    fun onSortChange(sort: TrackedSetSort) {
        _uiState.update { it.copy(trackedSort = sort) }
        settings.setHomeSort(sort.name)
    }

    fun onHideCompleteSetsChange(hide: Boolean) {
        _uiState.update { it.copy(hideCompleteSets = hide) }
        settings.setHideCompleteSets(hide)
    }

    fun onQueryChange(newQuery: String) {
        if (_uiState.value.query == newQuery) return
        _uiState.update { it.copy(query = newQuery, error = false) }
        searchJob?.cancel()

        if (newQuery.isBlank()) {
            _uiState.update { it.copy(results = emptyList(), searching = false, error = false) }
            return
        }

        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            _uiState.update { current ->
                if (current.query == newQuery) current.copy(searching = true, error = false) else current
            }
            try {
                val results = repository.searchSets(newQuery)
                ensureActive()
                _uiState.update { current ->
                    if (current.query == newQuery) {
                        current.copy(results = results, searching = false, error = false)
                    } else {
                        current
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _uiState.update { current ->
                    if (current.query == newQuery) {
                        current.copy(results = emptyList(), searching = false, error = true)
                    } else {
                        current
                    }
                }
            }
        }
    }

    companion object {
        private const val SEARCH_DEBOUNCE_MS = 250L
    }
}

class HomeViewModelFactory(
    private val repository: LegoRepository,
    private val settings: AppSettings,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(HomeViewModel::class.java)) {
            return HomeViewModel(repository, settings) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
