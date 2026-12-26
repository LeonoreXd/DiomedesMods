package com.leonoremods.diomedes.ui

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val RedScheme = darkColorScheme(
    primary = Color(0xFFFF3B4E),
    onPrimary = Color.White,
    secondary = Color(0xFFFF7883),
    background = Color(0xFF08080B),
    surface = Color(0xFF111116),
    surfaceVariant = Color(0xFF1B1B23),
    onBackground = Color(0xFFF5F5F7),
    onSurface = Color(0xFFF5F5F7),
    outline = Color(0xFF37313A)
)

@Composable
fun DiomedesTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = RedScheme, content = content)
}
