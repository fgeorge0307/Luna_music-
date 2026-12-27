package com.varun.obsidian.theme

import androidx.compose.ui.graphics.Color

/**
 * Theme-aware UI chrome tokens for the app's light/dark ground.
 *
 * [ObsidianTheme] resolves the system dark/light mode before composing content, and Android
 * recreates the activity on a uiMode change, so plain getters stay correct without snapshot
 * state. Dark values match the original hardcoded OLED palette exactly.
 */
object ObsidianPalette {
    @Volatile
    var isDark: Boolean = true
        internal set

    val ground: Color get() = if (isDark) Surface0 else SurfaceLight0
    val surface: Color get() = if (isDark) Surface1 else SurfaceLight1
    val surfaceElevated: Color get() = if (isDark) Surface2 else SurfaceLight2
    val surfaceHigh: Color get() = if (isDark) Surface3 else SurfaceLight3
    val ink: Color get() = if (isDark) TextPrimaryDark else TextPrimaryLight
    val inkSecondary: Color get() = if (isDark) TextSecondaryDark else TextSecondaryLight
    val inkMuted: Color get() = if (isDark) TextMutedDark else Color(0xFF71717A)
    val border: Color get() = if (isDark) BorderDark else DividerLight
    val glassFallback: Color get() = if (isDark) Color(0xFF1A1A1A) else Color(0xFFF4F4F8)
    /** Smoked glass in dark, milk glass in light; drawn over blurred content to keep chrome legible. */
    val glassVeil: Color
        get() = if (isDark) Color(0xFF0F1117).copy(alpha = 0.60f) else Color.White.copy(alpha = 0.68f)
    val scrim: Color get() = if (isDark) Color.Black else SurfaceLight0
    val onAccent: Color get() = if (isDark) TextPrimaryDark else SurfaceLight0
    /** Foreground-safe brand accent for icons/text; primary is light beige in both themes. */
    val accentInk: Color get() = if (isDark) MoltenOrange else Color(0xFF7A6F60)
}
