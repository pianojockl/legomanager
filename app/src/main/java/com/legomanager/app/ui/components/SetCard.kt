package com.legomanager.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.legomanager.app.R
import com.legomanager.app.data.catalog.SetSummary
import com.legomanager.app.domain.TrackedSet
import com.legomanager.app.domain.calculateSetProgress
import com.legomanager.app.ui.theme.successColor
import kotlin.math.roundToInt

@Composable
fun SetImage(
    imgUrl: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(12.dp)
    val clickModifier = if (onClick != null && !imgUrl.isNullOrBlank()) {
        Modifier.clickable(onClick = onClick)
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .then(clickModifier),
        contentAlignment = Alignment.Center,
    ) {
        if (imgUrl.isNullOrBlank()) {
            Icon(
                imageVector = Icons.Filled.Extension,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(32.dp),
            )
        } else {
            val context = LocalContext.current
            val model = remember(context, imgUrl) {
                ImageRequest.Builder(context)
                    .data(imgUrl)
                    .crossfade(true)
                    .build()
            }
            AsyncImage(
                model = model,
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
fun SetCard(
    set: SetSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trackedSet: TrackedSet? = null,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SetImage(
                imgUrl = set.imgUrl,
                contentDescription = stringResource(R.string.set_image_description, set.name),
                modifier = Modifier.size(width = 96.dp, height = 72.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = set.setNum,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = set.name,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                SetMetaText(set = set)
                if (trackedSet != null) {
                    Spacer(Modifier.height(6.dp))
                    TrackedProgress(trackedSet = trackedSet)
                }
            }
        }
    }
}

@Composable
fun TrackedSetCard(
    trackedSet: TrackedSet,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val set = trackedSet.set

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SetImage(
                imgUrl = set.imgUrl,
                contentDescription = stringResource(R.string.set_image_description, set.name),
                modifier = Modifier.size(width = 96.dp, height = 72.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = set.setNum,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = set.name,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                SetMetaText(set = set)
                Spacer(Modifier.height(6.dp))
                TrackedProgress(trackedSet = trackedSet)
            }
        }
    }
}

@Composable
private fun TrackedProgress(trackedSet: TrackedSet) {
    val progress = calculateSetProgress(trackedSet.totalRequired, trackedSet.totalFound)
    val percent = (progress * 100).roundToInt()
    val complete = trackedSet.totalRequired > 0 && trackedSet.missingQty == 0
    LinearProgressIndicator(
        progress = { progress },
        modifier = Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp)),
        color = if (complete) successColor() else MaterialTheme.colorScheme.primary,
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
    ) {
        Text(
            text = if (complete) {
                stringResource(R.string.home_tracked_complete)
            } else {
                stringResource(R.string.home_tracked_missing, trackedSet.missingQty)
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (complete) {
                successColor()
            } else {
                MaterialTheme.colorScheme.tertiary
            },
        )
        Text(
            text = stringResource(R.string.home_progress_percent, percent),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SetMetaText(set: SetSummary) {
    val partsText = set.numParts?.let { stringResource(R.string.set_parts_count, it) }
    val meta = listOfNotNull(
        set.year?.toString(),
        set.themeName?.takeIf { it.isNotBlank() },
        partsText,
    ).joinToString(" · ")
    if (meta.isNotEmpty()) {
        Text(
            text = meta,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
