package com.gadoon.pakweather.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Color(0xFF1565C0), secondary = Color(0xFF0277BD), tertiary = Color(0xFF00897B),
)
private val Dark = darkColorScheme(
    primary = Color(0xFF90CAF9), secondary = Color(0xFF81D4FA), tertiary = Color(0xFF80CBC4),
    background = Color(0xFF0E141B), surface = Color(0xFF0E141B), surfaceVariant = Color(0xFF1C2630),
)

/** mode: 0 = follow system, 1 = light, 2 = dark */
@Composable
fun PakWeatherTheme(mode: Int, content: @Composable () -> Unit) {
    val dark = when (mode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
}
