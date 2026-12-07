package com.daixiaowei.workrhythm.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Colors = lightColorScheme(
    primary = Color(0xFF315C49),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E8DE),
    background = Color(0xFFF9FAF7),
    surface = Color(0xFFF9FAF7),
    surfaceVariant = Color(0xFFE9EEE9)
)

@Composable
fun WorkRhythmTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = Colors,
        content = content
    )
}
