package com.legomanager.app.ui.detail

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.legomanager.app.R
import com.legomanager.app.data.LegoRepository
import com.legomanager.app.data.catalog.SetSummary
import com.legomanager.app.domain.SetPart
import com.legomanager.app.domain.calculateSetProgress
import com.legomanager.app.ui.components.ColorDot
import com.legomanager.app.ui.components.SetImage
import com.legomanager.app.ui.theme.successColor
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetDetailScreen(
    repository: LegoRepository,
    setNum: String,
    onBack: () -> Unit,
    viewModel: SetDetailViewModel = viewModel(
        key = setNum,
        factory = SetDetailViewModelFactory(repository, setNum),
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showUntrackDialog by remember { mutableStateOf(false) }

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

    Scaffold(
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
                onIncrement = viewModel::increment,
                onDecrement = viewModel::decrement,
                onToggleComplete = viewModel::toggleComplete,
                modifier = Modifier.padding(innerPadding),
            )
        }
    }
}

@Composable
private fun SetDetailContent(
    state: SetDetailUiState,
    onFilterChange: (PartFilter) -> Unit,
    onIncrement: (SetPart) -> Unit,
    onDecrement: (SetPart) -> Unit,
    onToggleComplete: (SetPart) -> Unit,
    modifier: Modifier = Modifier,
) {
    val set = state.set ?: return
    val parts = state.parts
    val totalRequired = parts.sumOf { it.required }
    val totalFound = parts.sumOf { it.found }
    val missingQty = (totalRequired - totalFound).coerceAtLeast(0)
    val progress = calculateSetProgress(totalRequired, totalFound)
    val completeCount = parts.count { it.complete }

    val filteredParts = remember(parts, state.filter) {
        when (state.filter) {
            PartFilter.ALL -> parts
            PartFilter.MISSING -> parts.filter { !it.complete }
            PartFilter.COMPLETE -> parts.filter { it.complete }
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
            )
        }
        item(key = "filters") {
            FilterSection(
                selected = state.filter,
                onSelect = onFilterChange,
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
                        onDecrement = { onDecrement(part) },
                        onToggleComplete = { onToggleComplete(part) },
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
            }
        }
    }
}

@Composable
private fun FilterSection(
    selected: PartFilter,
    onSelect: (PartFilter) -> Unit,
    completeCount: Int,
    totalPositions: Int,
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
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

@Composable
private fun PartRow(
    part: SetPart,
    onIncrement: () -> Unit,
    onDecrement: () -> Unit,
    onToggleComplete: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SetImage(
            imgUrl = part.imgUrl,
            contentDescription = stringResource(R.string.part_image_description, part.name),
            modifier = Modifier.size(56.dp),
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
            IconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onIncrement()
                },
                enabled = part.found < part.required,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.detail_increment),
                )
            }
            IconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onToggleComplete()
                },
                modifier = Modifier.size(40.dp),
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
