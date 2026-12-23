package com.legomanager.app.ui.appears

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.legomanager.app.R
import com.legomanager.app.data.LegoRepository
import com.legomanager.app.ui.components.ColorDot
import com.legomanager.app.ui.components.SetCard
import com.legomanager.app.ui.components.SetImage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppearsInScreen(
    repository: LegoRepository,
    partNum: String,
    colorId: Int,
    onBack: () -> Unit,
    onSetClick: (String) -> Unit,
    onOpenBrowse: () -> Unit,
    onOpenSets: () -> Unit,
    viewModel: AppearsInViewModel = viewModel(
        key = "$partNum:$colorId",
        factory = AppearsInViewModelFactory(repository, partNum, colorId),
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.appears_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            PartHeader(state = state)
            ScopeSelector(state = state, onScopeChange = viewModel::setScope)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = state.allColors,
                    onClick = { viewModel.setAllColors(!state.allColors) },
                    label = { Text(stringResource(R.string.appears_all_colors)) },
                )
                Spacer(Modifier.width(12.dp))
                if (!state.loading && !state.error) {
                    Text(
                        text = stringResource(
                            R.string.appears_result_count,
                            state.result.totalCount,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            when {
                state.loading -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }

                state.error -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = stringResource(R.string.browse_load_error),
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = viewModel::retry,
                        modifier = Modifier.padding(top = 16.dp),
                    ) {
                        Text(stringResource(R.string.action_retry))
                    }
                }

                state.result.sets.isEmpty() -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    val message = when (state.scope) {
                        AppearsScope.ALL -> stringResource(R.string.appears_empty_all)
                        AppearsScope.FAVORITE_CATEGORIES ->
                            stringResource(R.string.appears_empty_favorites)

                        AppearsScope.TRACKED -> stringResource(R.string.appears_empty_tracked)
                    }
                    Text(
                        text = message,
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    when (state.scope) {
                        AppearsScope.FAVORITE_CATEGORIES -> Button(
                            onClick = onOpenBrowse,
                            modifier = Modifier.padding(top = 16.dp),
                        ) {
                            Text(stringResource(R.string.appears_open_browse))
                        }

                        AppearsScope.TRACKED -> Button(
                            onClick = onOpenSets,
                            modifier = Modifier.padding(top = 16.dp),
                        ) {
                            Text(stringResource(R.string.appears_open_sets))
                        }

                        AppearsScope.ALL -> Unit
                    }
                }

                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(
                        items = state.result.sets,
                        key = { it.setNum },
                    ) { set ->
                        SetCard(
                            set = set,
                            onClick = { onSetClick(set.setNum) },
                            trackedSet = state.trackedBySetNum[set.setNum],
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PartHeader(state: AppearsInUiState) {
    val part = state.partInfo
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SetImage(
                imgUrl = part?.imgUrl,
                contentDescription = part?.partName?.let {
                    stringResource(R.string.part_image_description, it)
                },
                modifier = Modifier.size(56.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = part?.partName ?: state.partNum,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    ColorDot(
                        rgb = part?.rgb ?: "808080",
                        isTrans = part?.isTrans ?: false,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = part?.colorName ?: "?",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun ScopeSelector(
    state: AppearsInUiState,
    onScopeChange: (AppearsScope) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = state.scope == AppearsScope.ALL,
            onClick = { onScopeChange(AppearsScope.ALL) },
            label = { Text(stringResource(R.string.appears_scope_all)) },
        )
        FilterChip(
            selected = state.scope == AppearsScope.FAVORITE_CATEGORIES,
            onClick = { onScopeChange(AppearsScope.FAVORITE_CATEGORIES) },
            label = { Text(stringResource(R.string.appears_scope_favorites)) },
        )
        FilterChip(
            selected = state.scope == AppearsScope.TRACKED,
            onClick = { onScopeChange(AppearsScope.TRACKED) },
            label = { Text(stringResource(R.string.appears_scope_tracked)) },
        )
    }
}
