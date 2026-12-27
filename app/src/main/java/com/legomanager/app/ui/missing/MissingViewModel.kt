package com.legomanager.app.ui.missing

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.legomanager.app.data.LegoRepository
import com.legomanager.app.data.shopping.BrickOwlCartResult
import com.legomanager.app.data.shopping.ExportResult
import com.legomanager.app.domain.MissingMinifig
import com.legomanager.app.domain.MissingMinifigOccurrence
import com.legomanager.app.domain.MissingOccurrence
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class MissingUiState(
    val loading: Boolean = true,
    val error: Boolean = false,
    val parts: List<MissingPart> = emptyList(),
    val minifigs: List<MissingMinifig> = emptyList(),
    val trackedSetCount: Int = 0,
    val query: String = "",
)

class MissingViewModel(private val repository: LegoRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(MissingUiState())
    val uiState: StateFlow<MissingUiState> = _uiState.asStateFlow()

    private var observeJob: Job? = null
    private val writeMutex = Mutex()

    init {
        startObservation()
    }

    fun retry() {
        observeJob?.cancel()
        startObservation()
    }

    fun onQueryChange(query: String) {
        _uiState.update { it.copy(query = query) }
    }

    suspend fun exportBrickLinkXml(): ExportResult =
        repository.exportBrickLinkXml(_uiState.value.parts)

    suspend fun exportPickABrickCsv(): ExportResult =
        repository.exportPickABrickCsv(_uiState.value.parts)

    suspend fun estimateBrickOwl(apiKey: String, country: String): BrickOwlCartResult =
        repository.estimateBrickOwl(_uiState.value.parts, apiKey, country)

    fun incrementOccurrence(setNum: String, partNum: String, colorId: Int) {
        val occurrence = findOccurrence(setNum, partNum, colorId) ?: return
        applyOccurrenceFound(
            setNum = setNum,
            partNum = partNum,
            colorId = colorId,
            newFound = occurrence.found + 1,
            required = occurrence.required,
        )
    }

    fun decrementOccurrence(setNum: String, partNum: String, colorId: Int) {
        val occurrence = findOccurrence(setNum, partNum, colorId) ?: return
        applyOccurrenceFound(
            setNum = setNum,
            partNum = partNum,
            colorId = colorId,
            newFound = occurrence.found - 1,
            required = occurrence.required,
        )
    }

    fun toggleOccurrenceComplete(setNum: String, partNum: String, colorId: Int) {
        val occurrence = findOccurrence(setNum, partNum, colorId) ?: return
        val newFound = if (occurrence.found >= occurrence.required) 0 else occurrence.required
        applyOccurrenceFound(
            setNum = setNum,
            partNum = partNum,
            colorId = colorId,
            newFound = newFound,
            required = occurrence.required,
        )
    }

    fun incrementMinifigOccurrence(setNum: String, figNum: String) {
        val occurrence = findMinifigOccurrence(setNum, figNum) ?: return
        applyMinifigOccurrenceFound(
            setNum = setNum,
            figNum = figNum,
            newFound = occurrence.found + 1,
            required = occurrence.required,
        )
    }

    fun decrementMinifigOccurrence(setNum: String, figNum: String) {
        val occurrence = findMinifigOccurrence(setNum, figNum) ?: return
        applyMinifigOccurrenceFound(
            setNum = setNum,
            figNum = figNum,
            newFound = occurrence.found - 1,
            required = occurrence.required,
        )
    }

    fun toggleMinifigOccurrenceComplete(setNum: String, figNum: String) {
        val occurrence = findMinifigOccurrence(setNum, figNum) ?: return
        val newFound = if (occurrence.found >= occurrence.required) 0 else occurrence.required
        applyMinifigOccurrenceFound(
            setNum = setNum,
            figNum = figNum,
            newFound = newFound,
            required = occurrence.required,
        )
    }

    private fun findOccurrence(
        setNum: String,
        partNum: String,
        colorId: Int,
    ): MissingOccurrence? {
        val part = _uiState.value.parts.firstOrNull {
            it.partNum == partNum && it.colorId == colorId
        } ?: return null
        return part.occurrences.firstOrNull { it.setNum == setNum }
    }

    private fun findMinifigOccurrence(
        setNum: String,
        figNum: String,
    ): MissingMinifigOccurrence? {
        val minifig = _uiState.value.minifigs.firstOrNull { it.figNum == figNum } ?: return null
        return minifig.occurrences.firstOrNull { it.setNum == setNum }
    }

    private fun applyOccurrenceFound(
        setNum: String,
        partNum: String,
        colorId: Int,
        newFound: Int,
        required: Int,
    ) {
        val clamped = newFound.coerceIn(0, required.coerceAtLeast(0))
        val current = _uiState.value.parts.firstOrNull {
            it.partNum == partNum && it.colorId == colorId
        }?.occurrences?.firstOrNull { it.setNum == setNum } ?: return
        if (clamped == current.found) return

        _uiState.update { state ->
            state.copy(
                parts = state.parts.mapNotNull { part ->
                    if (part.partNum != partNum || part.colorId != colorId) {
                        part
                    } else {
                        val newOccurrences = part.occurrences.mapNotNull { occurrence ->
                            if (occurrence.setNum != setNum) {
                                occurrence
                            } else {
                                val missing = (occurrence.required - clamped).coerceAtLeast(0)
                                if (missing == 0) {
                                    null
                                } else {
                                    occurrence.copy(found = clamped, missingQty = missing)
                                }
                            }
                        }
                        if (newOccurrences.isEmpty()) {
                            null
                        } else {
                            part.copy(
                                missingQty = newOccurrences.sumOf { it.missingQty },
                                occurrences = newOccurrences,
                            )
                        }
                    }
                },
            )
        }
        enqueueWrite { repository.setFound(setNum, partNum, colorId, clamped) }
    }

    private fun applyMinifigOccurrenceFound(
        setNum: String,
        figNum: String,
        newFound: Int,
        required: Int,
    ) {
        val clamped = newFound.coerceIn(0, required.coerceAtLeast(0))
        val current = _uiState.value.minifigs.firstOrNull { it.figNum == figNum }
            ?.occurrences?.firstOrNull { it.setNum == setNum } ?: return
        if (clamped == current.found) return

        _uiState.update { state ->
            state.copy(
                minifigs = state.minifigs.mapNotNull { minifig ->
                    if (minifig.figNum != figNum) {
                        minifig
                    } else {
                        val newOccurrences = minifig.occurrences.mapNotNull { occurrence ->
                            if (occurrence.setNum != setNum) {
                                occurrence
                            } else {
                                val missing = (occurrence.required - clamped).coerceAtLeast(0)
                                if (missing == 0) {
                                    null
                                } else {
                                    occurrence.copy(found = clamped, missingQty = missing)
                                }
                            }
                        }
                        if (newOccurrences.isEmpty()) {
                            null
                        } else {
                            minifig.copy(
                                missingQty = newOccurrences.sumOf { it.missingQty },
                                occurrences = newOccurrences,
                            )
                        }
                    }
                },
            )
        }
        enqueueWrite { repository.setMinifigFound(setNum, figNum, clamped) }
    }

    private fun enqueueWrite(block: suspend () -> Unit) {
        viewModelScope.launch {
            writeMutex.withLock {
                try {
                    block()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (exception: Exception) {
                    Log.e(TAG, "Could not persist missing-part change", exception)
                }
            }
        }
    }

    private fun startObservation() {
        _uiState.update { it.copy(loading = true, error = false) }
        observeJob = viewModelScope.launch {
            combine(
                repository.observeMissingParts(),
                repository.observeMissingMinifigs(),
                repository.observeTrackedSetCount(),
            ) { parts, minifigs, trackedCount ->
                Triple(parts, minifigs, trackedCount)
            }.catch { exception ->
                if (exception is CancellationException) throw exception
                Log.e(TAG, "Could not observe missing parts", exception)
                _uiState.update { it.copy(loading = false, error = true) }
            }.collect { (parts, minifigs, trackedCount) ->
                _uiState.update {
                    it.copy(
                        loading = false,
                        error = false,
                        parts = parts,
                        minifigs = minifigs,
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
