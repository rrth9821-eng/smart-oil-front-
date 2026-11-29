package com.example.smartoil.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** 디자인 프로토타입(차콜 + 노란색)과 같은 색상 */
object SO {
    val bg = Color(0xFF161614)
    val surface = Color(0xFF242422)
    val surfaceLow = Color(0xFF1E1E1C)
    val tabBar = Color(0xFF1B1B19)
    val border = Color(0xFF3D3D39)
    val borderLow = Color(0xFF33332F)
    val borderStrong = Color(0xFF55554F)
    val text = Color(0xFFF7F6F2)
    val sub = Color(0xFFB5B3AA)
    val placeholder = Color(0xFF8F8D85)
    val yellow = Color(0xFFFFD21F)
    val yellowSoft = Color(0xFFFFDC4D)
    val yellowTint = Color(0xFF3A3312)
    val yellowDim = Color(0xFF7A6820)
    val onYellow = Color(0xFF171717)
    val light = Color(0xFFE8E6DE)
    val gray = Color(0xFF6B6A63)
    val error = Color(0xFFFF9C8F)
}

@Composable
fun SmartOilAppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = SO.yellow,
            onPrimary = SO.onYellow,
            secondary = SO.light,
            background = SO.bg,
            onBackground = SO.text,
            surface = SO.surface,
            onSurface = SO.text,
            surfaceVariant = SO.surfaceLow,
            onSurfaceVariant = SO.sub,
            outline = SO.border,
            error = SO.error,
        ),
        content = content,
    )
}
