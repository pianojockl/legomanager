package com.legomanager.app.ui.browse

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.legomanager.app.data.LegoRepository
import com.legomanager.app.data.catalog.SetSummary
import com.legomanager.app.data.catalog.ThemeCategory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BrowseUiState(
    val loading: Boolean = true,
    val error: Boolean = false,
    val query: String = "",
    val categories: List<ThemeCategory> = emptyList(),
    val favoriteThemeIds: Set<Int> = emptySet(),
)

class BrowseViewModel(private val repository: LegoRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(BrowseUiState())
    val uiState: StateFlow<BrowseUiState> = _uiState.asStateFlow()

    private var allCategories: List<ThemeCategory> = emptyList()

    init {
        load()
        observeFavorites()
    }

    private fun observeFavorites() {
        viewModelScope.launch {
            try {
                repository.observeCategoryFavorites().collect { favoriteIds ->
                    _uiState.update { it.copy(favoriteThemeIds = favoriteIds) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Keep the last known favorites on transient failures.
            }
        }
    }

    fun setCategoryFavorite(themeId: Int, favorite: Boolean) {
        viewModelScope.launch {
            try {
                repository.setCategoryFavorite(themeId, favorite)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // The favorites flow refreshes on the next successful write.
            }
        }
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = false) }
            try {
                allCategories = repository.getThemeCategories()
                _uiState.update {
                    it.copy(
                        loading = false,
                        error = false,
                        categories = filterCategories(allCategories, it.query),
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                Log.e(TAG, "Could not load theme categories", exception)
                _uiState.update { it.copy(loading = false, error = true) }
            }
        }
    }

    fun onQueryChange(newQuery: String) {
        _uiState.update {
            it.copy(query = newQuery, categories = filterCategories(allCategories, newQuery))
        }
    }

    private fun filterCategories(
        categories: List<ThemeCategory>,
        query: String,
    ): List<ThemeCategory> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return categories
        val tokens = trimmed.split(Regex("\\s+")).filter { it.isNotBlank() }
        return categories.filter { category ->
            tokens.all { token ->
                category.name.contains(token, ignoreCase = true) ||
                    category.fullName.contains(token, ignoreCase = true)
            }
        }
    }
    companion object {
        private const val TAG = "BrowseViewModel"
    }
}

class BrowseViewModelFactory(private val repository: LegoRepository) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(BrowseViewModel::class.java)) {
            return BrowseViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}

data class CategorySetsUiState(
    val themeId: Int,
    val loading: Boolean = true,
    val error: Boolean = false,
    val category: ThemeCategory? = null,
    val sets: List<SetSummary> = emptyList(),
    val isFavorite: Boolean = false,
)

class CategorySetsViewModel(
    private val repository: LegoRepository,
    private val themeId: Int,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CategorySetsUiState(themeId = themeId))
    val uiState: StateFlow<CategorySetsUiState> = _uiState.asStateFlow()

    init {
        load()
        observeFavorite()
    }

    private fun observeFavorite() {
        viewModelScope.launch {
            try {
                repository.observeCategoryFavorite(themeId).collect { isFavorite ->
                    _uiState.update { it.copy(isFavorite = isFavorite) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Keep the last known favorite state on transient failures.
            }
        }
    }

    fun setFavorite(favorite: Boolean) {
        viewModelScope.launch {
            try {
                repository.setCategoryFavorite(themeId, favorite)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // The favorites flow refreshes on the next successful write.
            }
        }
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = false) }
            try {
                val category = repository.getThemeCategories()
                    .firstOrNull { it.themeId == themeId }
                val sets = repository.getThemeSets(themeId)
                _uiState.update {
                    it.copy(
                        loading = false,
                        error = false,
                        category = category,
                        sets = sets,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                Log.e(TAG, "Could not load sets for theme $themeId", exception)
                _uiState.update { it.copy(loading = false, error = true) }
            }
        }
    }

    companion object {
        private const val TAG = "CategorySetsViewModel"
    }
}

class CategorySetsViewModelFactory(
    private val repository: LegoRepository,
    private val themeId: Int,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(CategorySetsViewModel::class.java)) {
            return CategorySetsViewModel(repository, themeId) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
