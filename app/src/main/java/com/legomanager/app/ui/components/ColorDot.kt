package com.legomanager.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

fun parseLegoColor(rgb: String): Color {
    val cleaned = rgb.trim().removePrefix("#")
    if (cleaned.length != 6) return Color.Gray
    val value = cleaned.toLongOrNull(16) ?: return Color.Gray
    return Color(0xFF000000L or value)
}

@Composable
fun ColorDot(
    rgb: String,
    isTrans: Boolean,
    modifier: Modifier = Modifier,
) {
    val color = parseLegoColor(rgb)
    Box(
        modifier = modifier
            .size(12.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = if (isTrans) 0.6f else 1f))
            .then(
                if (isTrans) {
                    Modifier.border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                } else {
                    Modifier
                },
            ),
    )
}
