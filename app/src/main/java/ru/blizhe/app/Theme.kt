package ru.blizhe.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object Pink {
    val accent = Color(0xFFF85888)
    val ink = Color(0xFF4A1830)
    val line = Color(0xFFF59BBD)
    val lineStrong = Color(0xFFF48CB4)
    val soft = Color(0xFFF7C3D6)
    val muted = Color(0xFFC98AA3)
    val placeholder = Color(0xFFE7A3BE)
    val bio = Color(0xFFB76B8D)
}

private val colors = lightColorScheme(
    primary = Pink.accent,
    onPrimary = Color.White,
    background = Color.White,
    surface = Color.White,
    onBackground = Pink.ink,
    onSurface = Pink.ink,
)

@Composable
fun BlizheTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, content = content)
}
