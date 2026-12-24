package com.legomanager.app.ui.detail

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.legomanager.app.data.LegoRepository
import com.legomanager.app.data.catalog.SetSummary
import com.legomanager.app.domain.SetPart
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class PartFilter { ALL, MISSING, COMPLETE }

enum class PartSort { NAME, QUANTITY, COLOR }

data class SetDetailUiState(
    val setNum: String,
    val loading: Boolean = true,
    val error: Boolean = false,
    val notFound: Boolean = false,
    val set: SetSummary? = null,
    val tracked: Boolean = false,
    val parts: List<SetPart> = emptyList(),
    val filter: PartFilter = PartFilter.ALL,
    val sort: PartSort = PartSort.NAME,
    val persistError: Boolean = false,
)

class SetDetailViewModel(
    private val repository: LegoRepository,
    private val setNum: String,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SetDetailUiState(setNum = setNum))
    val uiState: StateFlow<SetDetailUiState> = _uiState.asStateFlow()

    private val writeMutex = Mutex()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = false, notFound = false) }
            try {
                val detail = repository.getSetDetail(setNum)
                if (detail == null) {
                    _uiState.update { it.copy(loading = false, notFound = true) }
                } else {
                    _uiState.update {
                        it.copy(
                            loading = false,
                            set = detail.set,
                            tracked = detail.tracked,
                            parts = detail.parts,
                            error = false,
                            notFound = false,
                        )
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                Log.e(TAG, "Could not load set $setNum", exception)
                _uiState.update { it.copy(loading = false, error = true) }
            }
        }
    }

    fun setFilter(filter: PartFilter) {
        _uiState.update { it.copy(filter = filter) }
    }

    fun setSort(sort: PartSort) {
        _uiState.update { it.copy(sort = sort) }
    }

    fun increment(part: SetPart) {
        val current = currentPart(part)
        onFoundChange(current.partNum, current.colorId, current.found + 1)
    }

    fun incrementByTen(part: SetPart, delta: Int) {
        require(delta > 0) { "delta must be positive" }
        val current = currentPart(part)
        onFoundChange(current.partNum, current.colorId, current.found + delta)
    }

    fun decrement(part: SetPart) {
        val current = currentPart(part)
        onFoundChange(current.partNum, current.colorId, current.found - 1)
    }

    fun toggleComplete(part: SetPart) {
        val current = currentPart(part)
        onFoundChange(current.partNum, current.colorId, if (current.complete) 0 else current.required)
    }

    private fun currentPart(fallback: SetPart): SetPart =
        _uiState.value.parts.firstOrNull {
            it.partNum == fallback.partNum && it.colorId == fallback.colorId
        } ?: fallback

    fun onFoundChange(partNum: String, colorId: Int, newFound: Int) {
        val current = _uiState.value
        val part = current.parts.firstOrNull { it.partNum == partNum && it.colorId == colorId } ?: return
        val clamped = newFound.coerceIn(0, part.required)

        _uiState.update { state ->
            state.copy(
                tracked = true,
                parts = state.parts.map {
                    if (it.partNum == partNum && it.colorId == colorId) {
                        it.copy(found = clamped)
                    } else {
                        it
                    }
                },
            )
        }

        enqueueWrite { repository.setFound(setNum, partNum, colorId, clamped) }
    }

    fun setTracked(tracked: Boolean) {
        _uiState.update { state ->
            if (tracked) {
                state.copy(tracked = true)
            } else {
                state.copy(
                    tracked = false,
                    parts = state.parts.map { it.copy(found = 0) },
                )
            }
        }
        enqueueWrite { repository.setTracked(setNum, tracked) }
    }

    fun markAllFound() {
        _uiState.update { state ->
            state.copy(
                tracked = true,
                parts = state.parts.map { it.copy(found = it.required) },
            )
        }
        enqueueWrite { repository.markAllFound(setNum) }
    }

    fun resolvePersistError(retry: Boolean) {
        _uiState.update { it.copy(persistError = false) }
        if (retry) {
            load()
        }
    }

    private fun enqueueWrite(block: suspend () -> Unit) {
        viewModelScope.launch {
            writeMutex.withLock {
                try {
                    block()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (exception: Exception) {
                    Log.e(TAG, "Could not persist progress for $setNum", exception)
                    _uiState.update { it.copy(persistError = true) }
                }
            }
        }
    }

    companion object {
        private const val TAG = "SetDetail"
    }
}

class SetDetailViewModelFactory(
    private val repository: LegoRepository,
    private val setNum: String,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(SetDetailViewModel::class.java)) {
            return SetDetailViewModel(repository, setNum) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
