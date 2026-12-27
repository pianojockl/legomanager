package com.legomanager.app.ui.detail

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.legomanager.app.R
import com.legomanager.app.data.LegoRepository
import com.legomanager.app.data.PartLinkTargets
import com.legomanager.app.data.catalog.SetSummary
import com.legomanager.app.data.settings.AppSettings
import com.legomanager.app.domain.SetMinifig
import com.legomanager.app.domain.SetPart
import com.legomanager.app.domain.calculateSetProgress
import com.legomanager.app.ui.components.ColorDot
import com.legomanager.app.ui.components.SetImage
import com.legomanager.app.ui.components.ZoomableImageDialog
import com.legomanager.app.ui.theme.successColor
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun SetDetailScreen(
    repository: LegoRepository,
    setNum: String,
    onBack: () -> Unit,
    onAppearsIn: (SetPart) -> Unit,
) {
    val context = LocalContext.current
    val settings = remember(context) { AppSettings(context) }
    val viewModel: SetDetailViewModel = viewModel(
        key = setNum,
        factory = SetDetailViewModelFactory(repository, setNum, settings),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showUntrackDialog by remember { mutableStateOf(false) }
    var detailMenuExpanded by remember { mutableStateOf(false) }
    var selectedPart by remember { mutableStateOf<SetPart?>(null) }
    var partLinks by remember { mutableStateOf<PartLinkTargets?>(null) }
    var fullscreenImageUrl by remember { mutableStateOf<String?>(null) }
    val uriHandler = LocalUriHandler.current
    val elementCopyMessage = stringResource(R.string.element_copy_success)
    val persistErrorMessage = stringResource(R.string.detail_persist_error)
    val reloadActionLabel = stringResource(R.string.action_reload)
    val undoActionLabel = stringResource(R.string.action_undo)
    val undoPartCompleted = stringResource(R.string.undo_part_completed)
    val undoPartReset = stringResource(R.string.undo_part_reset)
    val undoAllParts = stringResource(R.string.undo_all_parts_found)
    val undoMinifigCompleted = stringResource(R.string.undo_minifig_completed)
    val undoMinifigReset = stringResource(R.string.undo_minifig_reset)
    val undoAllMinifigs = stringResource(R.string.undo_all_minifigs_found)
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(selectedPart) {
        val part = selectedPart
        partLinks = if (part == null) {
            null
        } else {
            runCatching {
                repository.resolvePartLinks(part.partNum, part.colorId, part.elementIds)
            }.getOrNull()
        }
    }

    LaunchedEffect(state.persistError) {
        if (state.persistError) {
            val result = snackbarHostState.showSnackbar(
                message = persistErrorMessage,
                actionLabel = reloadActionLabel,
            )
            viewModel.resolvePersistError(retry = result == SnackbarResult.ActionPerformed)
        }
    }

    val undoPrompt = state.undoPrompt
    LaunchedEffect(undoPrompt?.id) {
        if (undoPrompt != null) {
            val message = when (undoPrompt.kind) {
                UndoPromptKind.PART_COMPLETED -> undoPartCompleted
                UndoPromptKind.PART_RESET -> undoPartReset
                UndoPromptKind.ALL_PARTS_FOUND -> undoAllParts
                UndoPromptKind.MINIFIG_COMPLETED -> undoMinifigCompleted
                UndoPromptKind.MINIFIG_RESET -> undoMinifigReset
                UndoPromptKind.ALL_MINIFIGS_FOUND -> undoAllMinifigs
            }
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = undoActionLabel,
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.undo()
            } else {
                viewModel.clearUndoPrompt(undoPrompt.id)
            }
        }
    }

    fullscreenImageUrl?.let { url ->
        ZoomableImageDialog(
            imageUrl = url,
            contentDescription = state.set?.let {
                stringResource(R.string.set_image_description, it.name)
            },
            onDismiss = { fullscreenImageUrl = null },
        )
    }

    if (showUntrackDialog) {
        AlertDialog(
            onDismissRequest = { showUntrackDialog = false },
            title = { Text(stringResource(R.string.detail_untrack_title)) },
            text = { Text(stringResource(R.string.detail_untrack_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showUntrackDialog = false
                        viewModel.setTracked(false)
                    },
                ) {
                    Text(stringResource(R.string.detail_remove))
                }
            },
            dismissButton = {
                TextButton(onClick = { showUntrackDialog = false }) {
                    Text(stringResource(R.string.detail_cancel))
                }
            },
        )
    }

    selectedPart?.let { part ->
        ModalBottomSheet(
            onDismissRequest = { selectedPart = null },
            sheetState = rememberModalBottomSheetState(),
        ) {
            PartActionsSheet(
                part = part,
                onCopyElementIds = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(
                        ClipData.newPlainText(part.partNum, part.elementIds.orEmpty()),
                    )
                    Toast.makeText(context, elementCopyMessage, Toast.LENGTH_SHORT).show()
                },
                onAppearsIn = {
                    selectedPart = null
                    onAppearsIn(part)
                },
                onBrickLinkSearch = {
                    val query = partLinks?.brickLinkQuery
                        ?: part.elementIds?.substringBefore(',')?.takeIf { it.isNotBlank() }
                        ?: part.partNum
                    uriHandler.openUri(
                        "https://www.bricklink.com/v2/search.page?q=${Uri.encode(query)}",
                    )
                },
                onBrickOwlSearch = {
                    val query = partLinks?.brickOwlQuery
                        ?: part.elementIds?.substringBefore(',')?.takeIf { it.isNotBlank() }
                        ?: part.partNum
                    uriHandler.openUri(
                        "https://brickowl.com/search/catalog?query=${Uri.encode(query)}&jump=1",
                    )
                },
                onImproveData = {
                    uriHandler.openUri("https://rebrickable.com/sets/${Uri.encode(setNum)}/")
                },
                onDismiss = { selectedPart = null },
            )
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = state.setNum,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        state.set?.name?.let { name ->
                            Text(
                                text = name,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = viewModel::undo,
                        enabled = state.canUndo,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Undo,
                            contentDescription = stringResource(R.string.action_undo),
                        )
                    }
                    IconButton(
                        onClick = {
                            if (state.tracked) {
                                showUntrackDialog = true
                            } else {
                                viewModel.setTracked(true)
                            }
                        },
                    ) {
                        Icon(
                            imageVector = if (state.tracked) {
                                Icons.Filled.Bookmark
                            } else {
                                Icons.Outlined.BookmarkBorder
                            },
                            contentDescription = stringResource(
                                if (state.tracked) {
                                    R.string.detail_bookmark_remove
                                } else {
                                    R.string.detail_bookmark_add
                                },
                            ),
                        )
                    }
                    IconButton(onClick = { detailMenuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = stringResource(R.string.menu_title),
                        )
                    }
                    DropdownMenu(
                        expanded = detailMenuExpanded,
                        onDismissRequest = { detailMenuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.detail_open_instructions)) },
                            onClick = {
                                detailMenuExpanded = false
                                uriHandler.openUri(
                                    "https://www.lego.com/en-us/service/buildinginstructions",
                                )
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.detail_open_rebrickable)) },
                            onClick = {
                                detailMenuExpanded = false
                                uriHandler.openUri(
                                    "https://rebrickable.com/sets/${Uri.encode(setNum)}/",
                                )
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.detail_open_brickset)) },
                            onClick = {
                                detailMenuExpanded = false
                                uriHandler.openUri(
                                    "https://brickset.com/sets/${Uri.encode(setNum)}",
                                )
                            },
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
        },
    ) { innerPadding ->
        when {
            state.loading -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }

            state.error -> CenterMessage(
                message = stringResource(R.string.detail_load_error),
                modifier = Modifier.padding(innerPadding),
                onRetry = viewModel::load,
            )

            state.notFound -> CenterMessage(
                message = stringResource(R.string.set_not_found),
                modifier = Modifier.padding(innerPadding),
            )

            state.set != null -> SetDetailContent(
                state = state,
                onFilterChange = viewModel::setFilter,
                onSortChange = viewModel::setSort,
                onIncrement = viewModel::increment,
                onIncrementByTen = { viewModel.incrementByTen(it, 10) },
                onDecrement = viewModel::decrement,
                onToggleComplete = viewModel::toggleComplete,
                onPartLongClick = { selectedPart = it },
                onSetImageClick = { state.set?.imgUrl?.let { fullscreenImageUrl = it } },
                onPartImageClick = { part -> part.imgUrl?.let { fullscreenImageUrl = it } },
                onMinifigImageClick = { minifig -> minifig.imgUrl?.let { fullscreenImageUrl = it } },
                onMarkAllFound = viewModel::markAllFound,
                onMinifigIncrement = viewModel::incrementMinifig,
                onMinifigDecrement = viewModel::decrementMinifig,
                onMinifigToggle = viewModel::toggleMinifigComplete,
                onMarkAllMinifigsFound = viewModel::markAllMinifigsFound,
                modifier = Modifier.padding(innerPadding),
            )
        }
    }
}

@Composable
private fun SetDetailContent(
    state: SetDetailUiState,
    onFilterChange: (PartFilter) -> Unit,
    onSortChange: (PartSort) -> Unit,
    onIncrement: (SetPart) -> Unit,
    onIncrementByTen: (SetPart) -> Unit,
    onDecrement: (SetPart) -> Unit,
    onToggleComplete: (SetPart) -> Unit,
    onPartLongClick: (SetPart) -> Unit,
    onSetImageClick: () -> Unit,
    onPartImageClick: (SetPart) -> Unit,
    onMinifigImageClick: (SetMinifig) -> Unit,
    onMarkAllFound: () -> Unit,
    onMinifigIncrement: (SetMinifig) -> Unit,
    onMinifigDecrement: (SetMinifig) -> Unit,
    onMinifigToggle: (SetMinifig) -> Unit,
    onMarkAllMinifigsFound: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val set = state.set ?: return
    val parts = state.parts
    val totalRequired = parts.sumOf { it.required }
    val totalFound = parts.sumOf { it.found }
    val missingQty = (totalRequired - totalFound).coerceAtLeast(0)
    val progress = calculateSetProgress(totalRequired, totalFound)
    val completeCount = parts.count { it.complete }

    val filteredParts = remember(parts, state.filter, state.sort) {
        val filtered = when (state.filter) {
            PartFilter.ALL -> parts
            PartFilter.MISSING -> parts.filter { !it.complete }
            PartFilter.COMPLETE -> parts.filter { it.complete }
        }
        when (state.sort) {
            PartSort.NAME -> filtered
            PartSort.QUANTITY -> filtered.sortedWith(
                compareByDescending<SetPart> { it.required }.thenByDescending { it.found }
                    .thenBy { it.name.lowercase() },
            )

            PartSort.COLOR -> filtered.sortedWith(
                compareBy<SetPart> { it.colorName.lowercase() }
                    .thenBy { it.name.lowercase() }
                    .thenBy { it.partNum },
            )
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item(key = "header") {
            DetailHeader(
                set = set,
                totalRequired = totalRequired,
                totalFound = totalFound,
                missingQty = missingQty,
                progress = progress,
                onSetImageClick = onSetImageClick,
                onMarkAllFound = onMarkAllFound,
            )
        }
        if (state.minifigs.isNotEmpty()) {
            item(key = "minifigs") {
                MinifigsSection(
                    minifigs = state.minifigs,
                    onIncrement = onMinifigIncrement,
                    onDecrement = onMinifigDecrement,
                    onToggle = onMinifigToggle,
                    onMarkAllFound = onMarkAllMinifigsFound,
                    onImageClick = onMinifigImageClick,
                )
            }
        }
        item(key = "filters") {
            FilterSection(
                selected = state.filter,
                onSelect = onFilterChange,
                selectedSort = state.sort,
                onSortSelect = onSortChange,
                completeCount = completeCount,
                totalPositions = parts.size,
            )
        }
        when {
            parts.isEmpty() -> item(key = "empty-parts") {
                EmptyMessage(stringResource(R.string.detail_no_parts))
            }

            filteredParts.isEmpty() -> item(key = "empty-filter") {
                val message = when (state.filter) {
                    PartFilter.MISSING -> stringResource(R.string.detail_no_missing)
                    PartFilter.COMPLETE -> stringResource(R.string.detail_no_complete)
                    PartFilter.ALL -> stringResource(R.string.detail_no_parts)
                }
                EmptyMessage(message)
            }

            else -> items(
                items = filteredParts,
                key = { "${it.partNum}:${it.colorId}" },
            ) { part ->
                Column {
                    PartRow(
                        part = part,
                        onIncrement = { onIncrement(part) },
                        onIncrementByTen = { onIncrementByTen(part) },
                        onDecrement = { onDecrement(part) },
                        onToggleComplete = { onToggleComplete(part) },
                        onLongClick = { onPartLongClick(part) },
                        onImageClick = { onPartImageClick(part) },
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailHeader(
    set: SetSummary,
    totalRequired: Int,
    totalFound: Int,
    missingQty: Int,
    progress: Float,
    onSetImageClick: () -> Unit,
    onMarkAllFound: () -> Unit,
) {
    val complete = totalRequired > 0 && missingQty == 0
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SetImage(
                    imgUrl = set.imgUrl,
                    contentDescription = stringResource(R.string.set_image_description, set.name),
                    modifier = Modifier.size(width = 120.dp, height = 90.dp),
                    onClick = onSetImageClick,
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = set.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val meta = listOfNotNull(
                        set.setNum,
                        set.year?.toString(),
                        set.themeName?.takeIf { it.isNotBlank() },
                    ).joinToString(" · ")
                    if (meta.isNotEmpty()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp)),
                color = if (complete) successColor() else MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(
                    R.string.detail_progress_summary,
                    totalFound,
                    totalRequired,
                    (progress * 100).roundToInt(),
                ),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            if (totalRequired > 0) {
                Text(
                    text = if (complete) {
                        stringResource(R.string.detail_all_found)
                    } else {
                        stringResource(R.string.detail_missing_count, missingQty)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (complete) successColor() else MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.padding(top = 2.dp),
                )
                if (!complete) {
                    Button(
                        onClick = onMarkAllFound,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                    ) {
                        Text(stringResource(R.string.detail_all_present))
                    }
                }
            }
        }
    }
}

@Composable
private fun MinifigsSection(
    minifigs: List<SetMinifig>,
    onIncrement: (SetMinifig) -> Unit,
    onDecrement: (SetMinifig) -> Unit,
    onToggle: (SetMinifig) -> Unit,
    onMarkAllFound: () -> Unit,
    onImageClick: (SetMinifig) -> Unit,
) {
    val total = minifigs.sumOf { it.quantity }
    val found = minifigs.sumOf { it.found }
    val allComplete = total > 0 && found >= total
    val haptics = LocalHapticFeedback.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.detail_minifigs_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(R.string.detail_minifigs_count, found, total),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (allComplete) successColor() else MaterialTheme.colorScheme.tertiary,
                )
            }
            if (!allComplete) {
                Button(
                    onClick = onMarkAllFound,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                ) {
                    Text(stringResource(R.string.detail_all_minifigs_present))
                }
            }
            for (minifig in minifigs) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SetImage(
                        imgUrl = minifig.imgUrl,
                        contentDescription = stringResource(
                            R.string.minifig_image_description,
                            minifig.name,
                        ),
                        modifier = Modifier.size(48.dp),
                        onClick = { onImageClick(minifig) },
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = minifig.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(
                                R.string.detail_minifigs_count,
                                minifig.found,
                                minifig.quantity,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (minifig.complete) {
                                successColor()
                            } else {
                                MaterialTheme.colorScheme.tertiary
                            },
                        )
                    }
                    IconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDecrement(minifig)
                        },
                        enabled = minifig.found > 0,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Remove,
                            contentDescription = stringResource(R.string.detail_decrement),
                        )
                    }
                    IconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onIncrement(minifig)
                        },
                        enabled = minifig.found < minifig.quantity,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = stringResource(R.string.detail_increment),
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    IconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onToggle(minifig)
                        },
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            imageVector = if (minifig.complete) {
                                Icons.Filled.CheckCircle
                            } else {
                                Icons.Outlined.CheckCircle
                            },
                            contentDescription = stringResource(
                                if (minifig.complete) {
                                    R.string.detail_mark_unfound
                                } else {
                                    R.string.detail_mark_complete
                                },
                            ),
                            tint = if (minifig.complete) {
                                successColor()
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterSection(
    selected: PartFilter,
    onSelect: (PartFilter) -> Unit,
    selectedSort: PartSort,
    onSortSelect: (PartSort) -> Unit,
    completeCount: Int,
    totalPositions: Int,
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = selected == PartFilter.ALL,
                    onClick = { onSelect(PartFilter.ALL) },
                    label = { Text(stringResource(R.string.detail_filter_all)) },
                )
                FilterChip(
                    selected = selected == PartFilter.MISSING,
                    onClick = { onSelect(PartFilter.MISSING) },
                    label = { Text(stringResource(R.string.detail_filter_missing)) },
                )
                FilterChip(
                    selected = selected == PartFilter.COMPLETE,
                    onClick = { onSelect(PartFilter.COMPLETE) },
                    label = { Text(stringResource(R.string.detail_filter_complete)) },
                )
            }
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
                    text = { Text(stringResource(R.string.sort_name)) },
                    onClick = {
                        sortMenuExpanded = false
                        onSortSelect(PartSort.NAME)
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.sort_quantity)) },
                    onClick = {
                        sortMenuExpanded = false
                        onSortSelect(PartSort.QUANTITY)
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.sort_color)) },
                    onClick = {
                        sortMenuExpanded = false
                        onSortSelect(PartSort.COLOR)
                    },
                )
            }
        }
        Text(
            text = stringResource(
                R.string.detail_complete_count,
                completeCount,
                totalPositions,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PartRow(
    part: SetPart,
    onIncrement: () -> Unit,
    onIncrementByTen: () -> Unit,
    onDecrement: () -> Unit,
    onToggleComplete: () -> Unit,
    onLongClick: () -> Unit,
    onImageClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = {},
                onLongClick = onLongClick,
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SetImage(
            imgUrl = part.imgUrl,
            contentDescription = stringResource(R.string.part_image_description, part.name),
            modifier = Modifier.size(56.dp),
            onClick = onImageClick,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = part.name,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 4.dp),
            ) {
                ColorDot(rgb = part.rgb, isTrans = part.isTrans)
                Spacer(Modifier.width(6.dp))
                Text(
                    text = part.colorName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onDecrement()
                },
                enabled = part.found > 0,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Remove,
                    contentDescription = stringResource(R.string.detail_decrement),
                )
            }
            Text(
                text = "${part.found} / ${part.required}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                color = if (part.complete) {
                    successColor()
                } else {
                    MaterialTheme.colorScheme.tertiary
                },
                modifier = Modifier.widthIn(min = 44.dp),
            )
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .combinedClickable(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onIncrement()
                        },
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onIncrementByTen()
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.detail_increment),
                )
            }
            Spacer(Modifier.width(6.dp))
            IconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onToggleComplete()
                },
                modifier = Modifier.size(44.dp),
            ) {
                Icon(
                    imageVector = if (part.complete) {
                        Icons.Filled.CheckCircle
                    } else {
                        Icons.Outlined.CheckCircle
                    },
                    contentDescription = stringResource(
                        if (part.complete) {
                            R.string.detail_mark_unfound
                        } else {
                            R.string.detail_mark_complete
                        },
                    ),
                    tint = if (part.complete) {
                        successColor()
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}

@Composable
private fun PartActionsSheet(
    part: SetPart,
    onCopyElementIds: () -> Unit,
    onAppearsIn: () -> Unit,
    onBrickLinkSearch: () -> Unit,
    onBrickOwlSearch: () -> Unit,
    onImproveData: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = part.name,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = part.colorName,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        if (!part.elementIds.isNullOrBlank()) {
            TextButton(onClick = onCopyElementIds) {
                Text(stringResource(R.string.action_copy_element_ids))
            }
        }
        TextButton(onClick = onAppearsIn) {
            Text(stringResource(R.string.appears_action))
        }
        TextButton(onClick = onBrickLinkSearch) {
            Text(stringResource(R.string.action_bricklink_search))
        }
        TextButton(onClick = onBrickOwlSearch) {
            Text(stringResource(R.string.action_brickowl_search))
        }
        TextButton(onClick = onImproveData) {
            Text(stringResource(R.string.about_improve_data))
        }
        TextButton(onClick = onDismiss) {
            Text(stringResource(R.string.action_close))
        }
    }
}

@Composable
private fun EmptyMessage(message: String) {
    Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 32.dp),
    )
}

@Composable
private fun CenterMessage(
    message: String,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (onRetry != null) {
            Button(
                onClick = onRetry,
                modifier = Modifier.padding(top = 16.dp),
            ) {
                Text(stringResource(R.string.action_retry))
            }
        }
    }
}
