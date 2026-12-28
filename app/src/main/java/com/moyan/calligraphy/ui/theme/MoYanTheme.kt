package com.moyan.calligraphy.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object MoYanColors {
    val InkBlack = Color(0xFF141312)
    val XuanIvory = Color(0xFFF4EFE4)
    val WarmParchment = Color(0xFFE7DEC9)
    val VermilionSeal = Color(0xFFB83B2A)
    val BrassGold = Color(0xFFC8A662)
    val CeladonJade = Color(0xFF8AA89C)
    val PanelDark = Color(0xE6221C17)
    val PanelBorder = Color(0x38D9C7A8)
    val MutedText = Color(0xFFB9AE9C)
}

private val MoYanDarkScheme = darkColorScheme(
    primary = MoYanColors.BrassGold,
    onPrimary = MoYanColors.InkBlack,
    secondary = MoYanColors.CeladonJade,
    onSecondary = MoYanColors.InkBlack,
    tertiary = MoYanColors.VermilionSeal,
    background = Color(0xFF1E1712),
    surface = Color(0xFF261E18),
    onBackground = MoYanColors.XuanIvory,
    onSurface = MoYanColors.XuanIvory
)

@Composable
fun MoYanTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MoYanDarkScheme,
        content = content
    )
}
