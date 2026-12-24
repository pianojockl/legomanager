package com.legomanager.app.ui.missing

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.legomanager.app.R
import com.legomanager.app.data.settings.AppSettings
import com.legomanager.app.data.shopping.BrickOwlCartResult
import com.legomanager.app.domain.MissingPart
import com.legomanager.app.domain.missingAsText
import com.legomanager.app.ui.components.ColorDot
import com.legomanager.app.ui.components.LegoBottomBar
import com.legomanager.app.ui.components.MainTab
import com.legomanager.app.ui.components.SetImage
import com.legomanager.app.ui.components.ZoomableImageDialog
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MissingPartsScreen(
    viewModel: MissingViewModel,
    onNavigateSets: () -> Unit,
    onNavigateBrowse: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings = remember { AppSettings(context) }
    val totalMissing = state.parts.sumOf { it.missingQty }
    val missingTextHeader = stringResource(R.string.missing_text_header)
    val missingTextPieces = stringResource(R.string.missing_text_pieces)
    var showBuySheet by remember { mutableStateOf(false) }
    var fullscreenImageUrl by remember { mutableStateOf<String?>(null) }
    var buyApiKey by remember { mutableStateOf("") }
    var buyCountry by remember { mutableStateOf("DE") }
    var pendingXml by remember { mutableStateOf<String?>(null) }
    var pendingCsv by remember { mutableStateOf<String?>(null) }
    val exportDoneFormat = stringResource(R.string.buy_export_done)
    val exportSkippedFormat = stringResource(R.string.buy_export_skipped)
    val exportError = stringResource(R.string.buy_export_error)
    val xmlFileName = stringResource(R.string.buy_export_name_xml)
    val csvFileName = stringResource(R.string.buy_export_name_csv)

    val xmlLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/xml"),
    ) { uri ->
        val content = pendingXml
        pendingXml = null
        if (uri != null && content != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use {
                    it.write(content.toByteArray())
                } ?: error("No output stream")
            }.onFailure {
                Toast.makeText(context, exportError, Toast.LENGTH_SHORT).show()
            }
        }
    }
    val csvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        val content = pendingCsv
        pendingCsv = null
        if (uri != null && content != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use {
                    it.write(content.toByteArray())
                } ?: error("No output stream")
            }.onFailure {
                Toast.makeText(context, exportError, Toast.LENGTH_SHORT).show()
            }
        }
    }

    if (fullscreenImageUrl != null) {
        ZoomableImageDialog(
            imageUrl = fullscreenImageUrl.orEmpty(),
            contentDescription = null,
            onDismiss = { fullscreenImageUrl = null },
        )
    }

    if (showBuySheet) {
        ModalBottomSheet(
            onDismissRequest = { showBuySheet = false },
            sheetState = rememberModalBottomSheetState(),
        ) {
            BuyPartsSheet(
                viewModel = viewModel,
                apiKey = buyApiKey,
                country = buyCountry,
                onOpenSettings = {
                    showBuySheet = false
                    onOpenSettings()
                },
                onExportXml = {
                    scope.launch {
                        runCatching { viewModel.exportBrickLinkXml() }
                            .onSuccess { result ->
                                if (result.lineCount > 0) {
                                    Toast.makeText(
                                        context,
                                        String.format(Locale.US, exportDoneFormat, result.lineCount),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                                if (result.skippedCount > 0) {
                                    Toast.makeText(
                                        context,
                                        String.format(Locale.US, exportSkippedFormat, result.skippedCount),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                                if (result.lineCount > 0) {
                                    pendingXml = result.content
                                    xmlLauncher.launch(xmlFileName)
                                }
                            }
                            .onFailure {
                                Toast.makeText(context, exportError, Toast.LENGTH_SHORT).show()
                            }
                    }
                },
                onExportCsv = {
                    scope.launch {
                        runCatching { viewModel.exportPickABrickCsv() }
                            .onSuccess { result ->
                                if (result.lineCount > 0) {
                                    Toast.makeText(
                                        context,
                                        String.format(Locale.US, exportDoneFormat, result.lineCount),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                                if (result.skippedCount > 0) {
                                    Toast.makeText(
                                        context,
                                        String.format(Locale.US, exportSkippedFormat, result.skippedCount),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                                if (result.lineCount > 0) {
                                    pendingCsv = result.content
                                    csvLauncher.launch(csvFileName)
                                }
                            }
                            .onFailure {
                                Toast.makeText(context, exportError, Toast.LENGTH_SHORT).show()
                            }
                    }
                },
                onDismiss = { showBuySheet = false },
            )
        }
    }
    val clipLabel = stringResource(R.string.missing_clip_label)
    val copiedMessage = stringResource(R.string.missing_copied)
    val shareSubject = stringResource(R.string.missing_share_subject)
    val shareTitle = stringResource(R.string.missing_share)

    fun copyList() {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(
            ClipData.newPlainText(
                clipLabel,
                missingAsText(
                    missing = state.parts,
                    headerPrefix = missingTextHeader,
                    piecesWord = missingTextPieces,
                ),
            ),
        )
        Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show()
    }

    fun shareList() {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, shareSubject)
            putExtra(
                Intent.EXTRA_TEXT,
                missingAsText(
                    missing = state.parts,
                    headerPrefix = missingTextHeader,
                    piecesWord = missingTextPieces,
                ),
            )
        }
        context.startActivity(Intent.createChooser(intent, shareTitle))
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tab_missing)) },
                actions = {
                    if (state.parts.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                buyApiKey = settings.getBrickOwlApiKey()
                                buyCountry = settings.getCountry()
                                showBuySheet = true
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ShoppingCart,
                                contentDescription = stringResource(R.string.buy_title),
                            )
                        }
                        IconButton(onClick = { copyList() }) {
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = stringResource(R.string.missing_copy),
                            )
                        }
                        IconButton(onClick = { shareList() }) {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = stringResource(R.string.missing_share),
                            )
                        }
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
                selected = MainTab.MISSING,
                missingCount = totalMissing,
                onSelect = { tab ->
                    when (tab) {
                        MainTab.SETS -> onNavigateSets()
                        MainTab.BROWSE -> onNavigateBrowse()
                        MainTab.MISSING -> Unit
                    }
                },
            )
        },
    ) { innerPadding ->
        when {
            state.loading && state.parts.isEmpty() -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator()
            }

            state.error -> MissingEmptyState(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                title = stringResource(R.string.missing_load_error),
                hint = null,
                iconTint = MaterialTheme.colorScheme.error,
                action = {
                    Button(onClick = viewModel::retry) {
                        Text(stringResource(R.string.action_retry))
                    }
                },
            )

            state.trackedSetCount == 0 -> MissingEmptyState(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                title = stringResource(R.string.missing_empty_no_sets_title),
                hint = stringResource(R.string.missing_empty_no_sets_hint),
                iconTint = MaterialTheme.colorScheme.primary,
                action = {
                    Button(onClick = onNavigateSets) {
                        Text(stringResource(R.string.missing_go_to_sets))
                    }
                },
            )

            state.parts.isEmpty() -> MissingEmptyState(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                title = stringResource(R.string.missing_empty_all_complete),
                hint = null,
                iconTint = MaterialTheme.colorScheme.primary,
            )

            else -> LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(bottom = 16.dp),
            ) {
                item(key = "summary") {
                    MissingSummaryCard(
                        missingQty = totalMissing,
                        positionCount = state.parts.size,
                        trackedSetCount = state.trackedSetCount,
                    )
                }
                items(
                    items = state.parts,
                    key = { "${it.partNum}:${it.colorId}" },
                ) { part ->
                    Column {
                        MissingPartRow(
                            part = part,
                            onImageClick = {
                                part.imgUrl?.let { fullscreenImageUrl = it }
                            },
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
}

@Composable
private fun BuyPartsSheet(
    viewModel: MissingViewModel,
    apiKey: String,
    country: String,
    onOpenSettings: () -> Unit,
    onExportXml: () -> Unit,
    onExportCsv: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    var estimating by remember { mutableStateOf(false) }
    var estimate by remember { mutableStateOf<BrickOwlCartResult?>(null) }
    var estimateError by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.buy_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Button(
            onClick = onExportXml,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.buy_export_bricklink))
        }
        Button(
            onClick = onExportCsv,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.buy_export_pab))
        }
        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
        if (apiKey.isBlank()) {
            Text(
                text = stringResource(R.string.buy_no_key_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = onOpenSettings,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.buy_open_settings))
            }
        } else {
            Button(
                onClick = {
                    estimating = true
                    estimateError = false
                    scope.launch {
                        runCatching {
                            viewModel.estimateBrickOwl(apiKey, country)
                        }.onSuccess {
                            estimate = it
                            estimateError = false
                        }.onFailure {
                            estimate = null
                            estimateError = true
                        }
                        estimating = false
                    }
                },
                enabled = !estimating,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.buy_estimate_brickowl))
            }
            if (estimating) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp))
                    Text(
                        text = stringResource(R.string.buy_estimate_loading),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            if (estimateError) {
                Text(
                    text = stringResource(R.string.buy_estimate_error),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            estimate?.let { result ->
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(
                                R.string.buy_estimate_result,
                                result.total,
                                result.missing,
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Button(
                            onClick = {
                                onDismiss()
                                uriHandler.openUri(
                                    "https://www.brickowl.com/catalog_cart_load/${result.cartId}",
                                )
                            },
                        ) {
                            Text(stringResource(R.string.buy_open_brickowl))
                        }
                    }
                }
            }
        }
        Text(
            text = stringResource(R.string.buy_estimate_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(R.string.buy_attribution),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MissingSummaryCard(
    missingQty: Int,
    positionCount: Int,
    trackedSetCount: Int,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(
                    R.string.missing_header_summary,
                    missingQty,
                    positionCount,
                ),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(R.string.missing_tracked_sets, trackedSetCount),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun MissingPartRow(
    part: MissingPart,
    onImageClick: () -> Unit,
) {
    val occurrenceTemplate = stringResource(R.string.missing_occurrence)
    val occurrenceText = part.occurrences.joinToString(", ") { occurrence ->
        String.format(Locale.US, occurrenceTemplate, occurrence.setNum, occurrence.missingQty)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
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
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${part.missingQty}×",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.tertiary,
                )
                Text(
                    text = stringResource(R.string.missing_few),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            text = stringResource(R.string.missing_in_sets, occurrenceText),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
private fun MissingEmptyState(
    modifier: Modifier = Modifier,
    title: String,
    hint: String?,
    iconTint: androidx.compose.ui.graphics.Color,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.Extension,
            contentDescription = null,
            modifier = Modifier.size(72.dp),
            tint = iconTint,
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 16.dp),
        )
        if (hint != null) {
            Text(
                text = hint,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        if (action != null) {
            Column(modifier = Modifier.padding(top = 16.dp)) {
                action()
            }
        }
    }
}
