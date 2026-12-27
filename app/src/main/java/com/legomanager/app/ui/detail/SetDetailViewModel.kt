package com.legomanager.app.ui.detail

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.legomanager.app.data.LegoRepository
import com.legomanager.app.data.catalog.SetSummary
import com.legomanager.app.data.settings.AppSettings
import com.legomanager.app.domain.SetMinifig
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

enum class UndoPromptKind {
    PART_COMPLETED,
    PART_RESET,
    ALL_PARTS_FOUND,
    MINIFIG_COMPLETED,
    MINIFIG_RESET,
    ALL_MINIFIGS_FOUND,
}

data class UndoPrompt(val id: Long, val kind: UndoPromptKind)

data class SetDetailUiState(
    val setNum: String,
    val loading: Boolean = true,
    val error: Boolean = false,
    val notFound: Boolean = false,
    val set: SetSummary? = null,
    val tracked: Boolean = false,
    val parts: List<SetPart> = emptyList(),
    val minifigs: List<SetMinifig> = emptyList(),
    val filter: PartFilter = PartFilter.ALL,
    val sort: PartSort = PartSort.NAME,
    val persistError: Boolean = false,
    val canUndo: Boolean = false,
    val undoPrompt: UndoPrompt? = null,
)

private data class UndoEntry(
    val promptKind: UndoPromptKind? = null,
    val undo: () -> Unit,
)

class SetDetailViewModel(
    private val repository: LegoRepository,
    private val setNum: String,
    private val settings: AppSettings,
) : ViewModel() {

    private val initialFilter = PartFilter.entries.firstOrNull {
        it.name == settings.getLastPartFilter()
    } ?: PartFilter.ALL
    private val initialSort = PartSort.entries.firstOrNull {
        it.name == settings.getLastPartSort()
    } ?: PartSort.NAME

    private val _uiState = MutableStateFlow(
        SetDetailUiState(
            setNum = setNum,
            filter = initialFilter,
            sort = initialSort,
        ),
    )
    val uiState: StateFlow<SetDetailUiState> = _uiState.asStateFlow()

    private val writeMutex = Mutex()
    private val undoStack = ArrayDeque<UndoEntry>()
    private var nextPromptId = 1L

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
                    undoStack.clear()
                    _uiState.update {
                        it.copy(
                            loading = false,
                            set = detail.set,
                            tracked = detail.tracked,
                            parts = detail.parts,
                            minifigs = detail.minifigs,
                            error = false,
                            notFound = false,
                            canUndo = false,
                            undoPrompt = null,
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
        settings.setLastPartFilter(filter.name)
    }

    fun setSort(sort: PartSort) {
        _uiState.update { it.copy(sort = sort) }
        settings.setLastPartSort(sort.name)
    }

    fun increment(part: SetPart) {
        val current = currentPart(part)
        applyPartFound(current.partNum, current.colorId, current.found + 1)
    }

    fun incrementByTen(part: SetPart, delta: Int) {
        require(delta > 0) { "delta must be positive" }
        val current = currentPart(part)
        applyPartFound(current.partNum, current.colorId, current.found + delta)
    }

    fun decrement(part: SetPart) {
        val current = currentPart(part)
        applyPartFound(current.partNum, current.colorId, current.found - 1)
    }

    fun toggleComplete(part: SetPart) {
        val current = currentPart(part)
        val target = if (current.complete) 0 else current.required
        val prompt = if (current.complete) UndoPromptKind.PART_RESET else UndoPromptKind.PART_COMPLETED
        applyPartFound(current.partNum, current.colorId, target, promptKind = prompt)
    }

    fun markAllFound() {
        val parts = _uiState.value.parts
        if (parts.isEmpty() || parts.all { it.found >= it.required }) return
        val previous = parts.map { Triple(it.partNum, it.colorId, it.found) }
        pushUndo(
            UndoEntry(promptKind = UndoPromptKind.ALL_PARTS_FOUND) {
                restoreAllParts(previous)
            },
        )
        _uiState.update { state ->
            state.copy(
                tracked = true,
                parts = state.parts.map { it.copy(found = it.required) },
                canUndo = true,
            )
        }
        enqueueWrite { repository.markAllFound(setNum) }
    }

    fun incrementMinifig(minifig: SetMinifig) {
        val current = currentMinifig(minifig)
        applyMinifigFound(current.figNum, current.found + 1)
    }

    fun decrementMinifig(minifig: SetMinifig) {
        val current = currentMinifig(minifig)
        applyMinifigFound(current.figNum, current.found - 1)
    }

    fun toggleMinifigComplete(minifig: SetMinifig) {
        val current = currentMinifig(minifig)
        val target = if (current.complete) 0 else current.quantity
        val prompt = if (current.complete) UndoPromptKind.MINIFIG_RESET else UndoPromptKind.MINIFIG_COMPLETED
        applyMinifigFound(current.figNum, target, promptKind = prompt)
    }

    fun markAllMinifigsFound() {
        val minifigs = _uiState.value.minifigs
        if (minifigs.isEmpty() || minifigs.all { it.found >= it.quantity }) return
        val previous = minifigs.associate { it.figNum to it.found }
        pushUndo(
            UndoEntry(promptKind = UndoPromptKind.ALL_MINIFIGS_FOUND) {
                restoreAllMinifigs(previous)
            },
        )
        _uiState.update { state ->
            state.copy(
                tracked = true,
                minifigs = state.minifigs.map { it.copy(found = it.quantity) },
                canUndo = true,
            )
        }
        enqueueWrite { repository.markAllMinifigsFound(setNum) }
    }

    fun undo() {
        val entry = undoStack.removeLastOrNull() ?: return
        _uiState.update {
            it.copy(
                canUndo = undoStack.isNotEmpty(),
                undoPrompt = null,
            )
        }
        entry.undo()
    }

    fun clearUndoPrompt(id: Long) {
        _uiState.update { state ->
            if (state.undoPrompt?.id == id) state.copy(undoPrompt = null) else state
        }
    }

    private fun applyPartFound(
        partNum: String,
        colorId: Int,
        newFound: Int,
        promptKind: UndoPromptKind? = null,
    ) {
        val current = _uiState.value
        val part = current.parts.firstOrNull { it.partNum == partNum && it.colorId == colorId } ?: return
        val clamped = newFound.coerceIn(0, part.required)
        if (clamped == part.found) return
        val previous = part.found

        val entry = UndoEntry(promptKind = promptKind) {
            restorePartFound(partNum, colorId, previous)
        }
        pushUndo(entry)
        updatePartFoundOptimistic(partNum, colorId, clamped)
        enqueueWrite { repository.setFound(setNum, partNum, colorId, clamped) }
    }

    private fun restorePartFound(partNum: String, colorId: Int, previous: Int) {
        updatePartFoundOptimistic(partNum, colorId, previous)
        enqueueWrite { repository.setFound(setNum, partNum, colorId, previous) }
    }

    private fun updatePartFoundOptimistic(partNum: String, colorId: Int, found: Int) {
        _uiState.update { state ->
            state.copy(
                tracked = true,
                parts = state.parts.map {
                    if (it.partNum == partNum && it.colorId == colorId) {
                        it.copy(found = found.coerceIn(0, it.required))
                    } else {
                        it
                    }
                },
            )
        }
    }

    private fun restoreAllParts(previous: List<Triple<String, Int, Int>>) {
        val previousMap = previous.associate { (it.first to it.second) to it.third }
        _uiState.update { state ->
            state.copy(
                parts = state.parts.map { part ->
                    part.copy(
                        found = (previousMap[part.partNum to part.colorId] ?: 0)
                            .coerceIn(0, part.required),
                    )
                },
            )
        }
        enqueueWrite { repository.replacePartProgress(setNum, previousMap) }
    }

    private fun applyMinifigFound(
        figNum: String,
        newFound: Int,
        promptKind: UndoPromptKind? = null,
    ) {
        val current = _uiState.value
        val minifig = current.minifigs.firstOrNull { it.figNum == figNum } ?: return
        val clamped = newFound.coerceIn(0, minifig.quantity)
        if (clamped == minifig.found) return
        val previous = minifig.found
        pushUndo(
            UndoEntry(promptKind = promptKind) {
                restoreMinifigFound(figNum, previous)
            },
        )
        updateMinifigFoundOptimistic(figNum, clamped)
        enqueueWrite { repository.setMinifigFound(setNum, figNum, clamped) }
    }

    private fun restoreMinifigFound(figNum: String, previous: Int) {
        updateMinifigFoundOptimistic(figNum, previous)
        enqueueWrite { repository.setMinifigFound(setNum, figNum, previous) }
    }

    private fun updateMinifigFoundOptimistic(figNum: String, found: Int) {
        _uiState.update { state ->
            state.copy(
                tracked = true,
                minifigs = state.minifigs.map {
                    if (it.figNum == figNum) {
                        it.copy(found = found.coerceIn(0, it.quantity))
                    } else {
                        it
                    }
                },
            )
        }
    }

    private fun restoreAllMinifigs(previous: Map<String, Int>) {
        _uiState.update { state ->
            state.copy(
                minifigs = state.minifigs.map { minifig ->
                    minifig.copy(
                        found = (previous[minifig.figNum] ?: 0)
                            .coerceIn(0, minifig.quantity),
                    )
                },
            )
        }
        enqueueWrite { repository.replaceMinifigProgress(setNum, previous) }
    }

    private fun pushUndo(entry: UndoEntry) {
        undoStack.addLast(entry)
        while (undoStack.size > MAX_UNDO) {
            undoStack.removeFirst()
        }
        _uiState.update { state ->
            state.copy(
                canUndo = true,
                undoPrompt = entry.promptKind?.let { kind ->
                    UndoPrompt(id = nextPromptId++, kind = kind)
                } ?: state.undoPrompt,
            )
        }
    }

    private fun currentPart(fallback: SetPart): SetPart =
        _uiState.value.parts.firstOrNull {
            it.partNum == fallback.partNum && it.colorId == fallback.colorId
        } ?: fallback

    private fun currentMinifig(fallback: SetMinifig): SetMinifig =
        _uiState.value.minifigs.firstOrNull { it.figNum == fallback.figNum } ?: fallback

    fun setTracked(tracked: Boolean) {
        _uiState.update { state ->
            if (tracked) {
                state.copy(tracked = true)
            } else {
                state.copy(
                    tracked = false,
                    parts = state.parts.map { it.copy(found = 0) },
                    minifigs = state.minifigs.map { it.copy(found = 0) },
                )
            }
        }
        enqueueWrite { repository.setTracked(setNum, tracked) }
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
        private const val MAX_UNDO = 50
    }
}

class SetDetailViewModelFactory(
    private val repository: LegoRepository,
    private val setNum: String,
    private val settings: AppSettings,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(SetDetailViewModel::class.java)) {
            return SetDetailViewModel(repository, setNum, settings) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
