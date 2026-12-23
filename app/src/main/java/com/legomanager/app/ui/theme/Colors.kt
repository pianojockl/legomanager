package com.legomanager.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

@Composable
fun successColor(): Color =
    if (isSystemInDarkTheme()) Color(0xFFA6E3A1) else Color(0xFF1E7E34)
