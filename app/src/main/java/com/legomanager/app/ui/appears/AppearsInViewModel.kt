package com.legomanager.app.ui.appears

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.legomanager.app.data.LegoRepository
import com.legomanager.app.data.catalog.CatalogPart
import com.legomanager.app.data.catalog.PartSearchResult
import com.legomanager.app.domain.TrackedSet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppearsScope { ALL, FAVORITE_CATEGORIES, TRACKED }

data class AppearsInUiState(
    val partNum: String,
    val colorId: Int,
    val loading: Boolean = true,
    val error: Boolean = false,
    val partInfo: CatalogPart? = null,
    val scope: AppearsScope = AppearsScope.ALL,
    val allColors: Boolean = false,
    val result: PartSearchResult = PartSearchResult(0, emptyList()),
    val trackedBySetNum: Map<String, TrackedSet> = emptyMap(),
)

class AppearsInViewModel(
    private val repository: LegoRepository,
    private val partNum: String,
    private val colorId: Int,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AppearsInUiState(partNum = partNum, colorId = colorId),
    )
    val uiState: StateFlow<AppearsInUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null

    init {
        loadPartInfo()
        observeTrackedSets()
        refresh()
    }

    private fun loadPartInfo() {
        viewModelScope.launch {
            try {
                val info = repository.getPartInfo(partNum, colorId)
                _uiState.update { it.copy(partInfo = info) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                Log.e(TAG, "Could not load part info", exception)
            }
        }
    }

    private fun observeTrackedSets() {
        viewModelScope.launch {
            try {
                repository.observeTrackedSets().collect { trackedSets ->
                    _uiState.update { state ->
                        state.copy(trackedBySetNum = trackedSets.associateBy { it.set.setNum })
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Progress badges are optional; search still works.
            }
        }
    }

    fun setScope(scope: AppearsScope) {
        if (_uiState.value.scope == scope) return
        _uiState.update { it.copy(scope = scope) }
        refresh()
    }

    fun setAllColors(allColors: Boolean) {
        if (_uiState.value.allColors == allColors) return
        _uiState.update { it.copy(allColors = allColors) }
        refresh()
    }

    fun retry() = refresh()

    private fun refresh() {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = false) }
            try {
                val current = _uiState.value
                val themeIds = if (current.scope == AppearsScope.FAVORITE_CATEGORIES) {
                    repository.getCategoryFavoriteThemeIds()
                } else {
                    null
                }
                val setNums = if (current.scope == AppearsScope.TRACKED) {
                    repository.getTrackedSetNums()
                } else {
                    null
                }
                val result = repository.findSetsContainingPart(
                    partNum = partNum,
                    colorId = if (current.allColors) null else colorId,
                    themeIds = themeIds,
                    setNums = setNums,
                )
                _uiState.update {
                    it.copy(
                        loading = false,
                        error = false,
                        result = result,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                Log.e(TAG, "Could not search part appearances", exception)
                _uiState.update { it.copy(loading = false, error = true) }
            }
        }
    }

    companion object {
        private const val TAG = "AppearsInViewModel"
    }
}

class AppearsInViewModelFactory(
    private val repository: LegoRepository,
    private val partNum: String,
    private val colorId: Int,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(AppearsInViewModel::class.java)) {
            return AppearsInViewModel(repository, partNum, colorId) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
