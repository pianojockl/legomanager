package com.legomanager.app.ui.home

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.legomanager.app.R
import com.legomanager.app.data.LegoRepository
import com.legomanager.app.data.catalog.CatalogDatabase
import com.legomanager.app.data.settings.AppSettings
import com.legomanager.app.ui.components.LegoBottomBar
import com.legomanager.app.ui.components.MainTab
import com.legomanager.app.ui.components.SetCard
import com.legomanager.app.ui.components.TrackedSetCard
import com.legomanager.app.domain.calculateSetProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    repository: LegoRepository,
    onSetClick: (String) -> Unit,
    missingCount: Int,
    onNavigateBrowse: () -> Unit,
    onNavigateMissing: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val settings = remember(context) { AppSettings(context) }
    val viewModel: HomeViewModel = viewModel(
        factory = HomeViewModelFactory(repository, settings),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var showAbout by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    var catalogUpdatedAt by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        catalogUpdatedAt = runCatching {
            repository.getCatalogMeta()["source_updated_at"]
        }.getOrNull()
    }

    val backupSuccessMessage = stringResource(R.string.backup_export_success)
    val backupErrorMessage = stringResource(R.string.backup_error)
    val restoreSuccessMessage = stringResource(R.string.backup_import_success)
    val restoreErrorMessage = stringResource(R.string.backup_error)

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { output ->
                        output.write(repository.exportProgress().toByteArray())
                    } ?: error("Could not open backup file for writing")
                }
            }
            Toast.makeText(
                context,
                if (result.isSuccess) backupSuccessMessage else backupErrorMessage,
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val json = context.contentResolver.openInputStream(uri)?.use { input ->
                        input.readBytes().decodeToString()
                    } ?: error("Could not open backup file for reading")
                    repository.importProgress(json)
                }
            }
            Toast.makeText(
                context,
                if (result.isSuccess) restoreSuccessMessage else restoreErrorMessage,
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    if (showAbout) {
        AlertDialog(
            onDismissRequest = { showAbout = false },
            title = { Text(stringResource(R.string.about_title)) },
            text = {
                Column {
                    Text(
                        text = stringResource(R.string.about_body),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = stringResource(
                            R.string.about_catalog_version,
                            CatalogDatabase.CATALOG_SCHEMA_VERSION,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    catalogUpdatedAt?.let { updatedAt ->
                        Text(
                            text = stringResource(R.string.about_catalog_data_date, updatedAt),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(
                        onClick = {
                            uriHandler.openUri("https://rebrickable.com/help/changerequests/")
                        },
                    ) {
                        Text(stringResource(R.string.about_improve_data))
                    }
                    TextButton(
                        onClick = {
                            uriHandler.openUri("https://library.ldraw.org/tracker")
                        },
                    ) {
                        Text(stringResource(R.string.about_open_ldraw))
                    }
                    TextButton(
                        onClick = {
                            uriHandler.openUri("https://github.com/le0pard/lego-scanner")
                        },
                    ) {
                        Text(stringResource(R.string.about_open_lscan))
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showAbout = false
                        uriHandler.openUri("https://rebrickable.com")
                    },
                ) {
                    Text(stringResource(R.string.about_open_rebrickable))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAbout = false }) {
                    Text(stringResource(R.string.about_close))
                }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = stringResource(R.string.menu_title),
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.backup_export)) },
                            onClick = {
                                menuExpanded = false
                                exportLauncher.launch("legomanager-progress.json")
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.backup_import)) },
                            onClick = {
                                menuExpanded = false
                                importLauncher.launch(arrayOf("application/json"))
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.settings_title)) },
                            onClick = {
                                menuExpanded = false
                                onOpenSettings()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.about_title)) },
                            onClick = {
                                menuExpanded = false
                                showAbout = true
                            },
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
        },
        bottomBar = {
            LegoBottomBar(
                selected = MainTab.SETS,
                missingCount = missingCount,
                onSelect = { tab ->
                    when (tab) {
                        MainTab.SETS -> Unit
                        MainTab.BROWSE -> onNavigateBrowse()
                        MainTab.MISSING -> onNavigateMissing()
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::onQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                singleLine = true,
                placeholder = { Text(stringResource(R.string.search_placeholder)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                    )
                },
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.onQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.search_clear),
                            )
                        }
                    }
                },
                shape = MaterialTheme.shapes.extraLarge,
            )

            if (state.searching) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            when {
                state.query.isBlank() -> TrackedSetsSection(
                    trackedSets = state.trackedSets,
                    sort = state.trackedSort,
                    hideCompleteSets = state.hideCompleteSets,
                    trackedError = state.trackedError,
                    onHideCompleteSetsChange = viewModel::onHideCompleteSetsChange,
                    onRetryTracked = viewModel::retryTrackedSets,
                    onSortChange = viewModel::onSortChange,
                    onSetClick = onSetClick,
                )

                state.error -> HomeMessage(
                    title = stringResource(R.string.search_error),
                )

                state.results.isEmpty() && state.searching -> HomeMessage(
                    title = stringResource(R.string.search_in_progress),
                )

                state.results.isEmpty() -> HomeMessage(
                    title = stringResource(R.string.home_no_results),
                )

                else -> {
                    val trackedBySetNum = remember(state.trackedSets) {
                        state.trackedSets.associateBy { it.set.setNum }
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(
                            items = state.results,
                            key = { it.setNum },
                        ) { set ->
                            SetCard(
                                set = set,
                                onClick = { onSetClick(set.setNum) },
                                trackedSet = trackedBySetNum[set.setNum],
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackedSetsSection(
    trackedSets: List<com.legomanager.app.domain.TrackedSet>,
    sort: TrackedSetSort,
    hideCompleteSets: Boolean,
    trackedError: Boolean,
    onHideCompleteSetsChange: (Boolean) -> Unit,
    onRetryTracked: () -> Unit,
    onSortChange: (TrackedSetSort) -> Unit,
    onSetClick: (String) -> Unit,
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }
    val visibleSets = remember(trackedSets, sort, hideCompleteSets) {
        val filtered = if (hideCompleteSets) {
            trackedSets.filterNot { it.totalRequired > 0 && it.missingQty == 0 }
        } else {
            trackedSets
        }
        when (sort) {
            TrackedSetSort.ADDED -> filtered
            TrackedSetSort.YEAR -> filtered.sortedWith(
                compareByDescending<com.legomanager.app.domain.TrackedSet> {
                    it.set.year ?: Int.MIN_VALUE
                }.thenBy { it.set.name.lowercase() },
            )

            TrackedSetSort.PROGRESS -> filtered.sortedWith(
                compareByDescending<com.legomanager.app.domain.TrackedSet> {
                    calculateSetProgress(it.totalRequired, it.totalFound)
                }.thenByDescending { it.set.name.lowercase() },
            )

            TrackedSetSort.PROGRESS_LEAST_FIRST -> filtered.sortedWith(
                compareBy<com.legomanager.app.domain.TrackedSet> {
                    calculateSetProgress(it.totalRequired, it.totalFound)
                }.thenBy { it.set.name.lowercase() },
            )
        }
    }
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.home_my_sets),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { sortMenuExpanded = true }) {
                Icon(
                    imageVector = Icons.Filled.Sort,
                    contentDescription = stringResource(R.string.sort_title),
                )
            }
            DropdownMenu(
                expanded = sortMenuExpanded,
                onDismissRequest = { sortMenuExpanded = false },
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.sort_added)) },
                    onClick = {
                        sortMenuExpanded = false
                        onSortChange(TrackedSetSort.ADDED)
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.sort_year)) },
                    onClick = {
                        sortMenuExpanded = false
                        onSortChange(TrackedSetSort.YEAR)
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.sort_progress)) },
                    onClick = {
                        sortMenuExpanded = false
                        onSortChange(TrackedSetSort.PROGRESS)
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.sort_progress_least_first)) },
                    onClick = {
                        sortMenuExpanded = false
                        onSortChange(TrackedSetSort.PROGRESS_LEAST_FIRST)
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.home_hide_complete)) },
                    trailingIcon = {
                        Checkbox(
                            checked = hideCompleteSets,
                            onCheckedChange = null,
                        )
                    },
                    onClick = { onHideCompleteSetsChange(!hideCompleteSets) },
                )
            }
        }
        if (trackedError) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                ),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.home_tracked_error),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onRetryTracked) {
                        Text(stringResource(R.string.action_retry))
                    }
                }
            }
        }
        if (trackedSets.isEmpty()) {
            HomeEmptyState(hint = stringResource(R.string.home_empty_hint))
        } else if (visibleSets.isEmpty()) {
            HomeEmptyState(hint = stringResource(R.string.home_all_complete_hidden))
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(
                    items = visibleSets,
                    key = { it.set.setNum },
                ) { tracked ->
                    TrackedSetCard(
                        trackedSet = tracked,
                        onClick = { onSetClick(tracked.set.setNum) },
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeEmptyState(hint: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.Extension,
            contentDescription = null,
            modifier = Modifier.size(72.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = hint,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 16.dp),
        )
    }
}

@Composable
private fun HomeMessage(title: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
