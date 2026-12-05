package com.mallocgfw.app.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

private object ThemePaletteState {
    var lightThemeEnabled by mutableStateOf(false)
}

internal fun applyThemePreference(lightThemeEnabled: Boolean) {
    ThemePaletteState.lightThemeEnabled = lightThemeEnabled
}

val IsLightTheme: Boolean
    get() = ThemePaletteState.lightThemeEnabled

// Neutral canvas + white cards + one vivid accent (2025-style grouped UI).
internal val DarkBackgroundColor = Color(0xFF0C0C10)
internal val DarkSurfaceColor = Color(0xFF18181D)
internal val DarkSurfaceLowColor = Color(0xFF212128)
internal val DarkSurfaceHighColor = Color(0xFF2A2A33)
internal val DarkSurfaceBrightColor = Color(0xFF34343E)
internal val DarkPrimaryColor = Color(0xFF3DDC97)
internal val DarkPrimaryStrongColor = Color(0xFF2CC488)
internal val DarkSecondaryColor = Color(0xFF7BE8BE)
// Dark ink for text/icons on the green primary/secondary fills (P1).
// Replaces the old purple 0xFF130B30: same job, brand-matched hue.
// 0xFF0A2018 vs DarkPrimary 0xFF3DDC97 = 9.64:1, vs DarkSecondary
// 0xFF7BE8BE = 11.46:1, vs DarkPrimaryStrong 0xFF2CC488 = 7.59:1 (WCAG AA >= 4.5:1).
internal val DarkOnPrimaryColor = Color(0xFF0A2018)
internal val DarkOnSecondaryColor = Color(0xFF0A2018)
internal val DarkTextPrimaryColor = Color(0xFFF3F2F7)
// P1 measured, unchanged: 7.07:1 on DarkBackground 0xFF0C0C10,
// 6.40:1 on DarkSurface 0xFF18181D, 5.14:1 on DarkSurfaceHigh 0xFF2A2A33
// — passes WCAG AA 4.5:1 on every dark surface.
internal val DarkTextSecondaryColor = Color(0xFF9C9AA8)
internal val DarkOutlineColor = Color(0x24FFFFFF)

internal val LightBackgroundColor = Color(0xFFF2F2F7)
internal val LightSurfaceColor = Color(0xFFFFFFFF)
internal val LightSurfaceLowColor = Color(0xFFF1F5F3)
internal val LightSurfaceHighColor = Color(0xFFE6EFEB)
internal val LightSurfaceBrightColor = Color(0xFFD8E6E0)
internal val LightPrimaryColor = Color(0xFF0F9D6E)
internal val LightPrimaryStrongColor = Color(0xFF0B7F59)
internal val LightSecondaryColor = Color(0xFF14B87F)
internal val LightTextPrimaryColor = Color(0xFF16151B)
// P1: darkened from 0xFF75737F so secondary text passes WCAG AA 4.5:1 on
// every light surface it sits on (old: 4.65:1 on white but 4.17:1 on
// LightBackground 0xFFF2F2F7 and 4.23:1 on SurfaceLow 0xFFF1F5F3).
// New 0xFF676572: 5.70:1 white, 5.11:1 F2F2F7, 5.19:1 F1F5F3, 4.87:1 E6EFEB.
// Still 4.43:1 on the brightest tint D8E6E0 — avoid secondary text there.
internal val LightTextSecondaryColor = Color(0xFF676572)
internal val LightOutlineColor = Color(0x1F16151B)

internal val DarkSuccessColor = Color(0xFF4ADE9B)
internal val DarkWarningColor = Color(0xFFF5B94C)
internal val DarkErrorColor = Color(0xFFFF6B70)
internal val LightSuccessColor = Color(0xFF16A06A)
internal val LightWarningColor = Color(0xFFC27C0E)
internal val LightErrorColor = Color(0xFFE5484D)

val Background: Color
    get() = if (IsLightTheme) LightBackgroundColor else DarkBackgroundColor
val Surface: Color
    get() = if (IsLightTheme) LightSurfaceColor else DarkSurfaceColor
val SurfaceLow: Color
    get() = if (IsLightTheme) LightSurfaceLowColor else DarkSurfaceLowColor
val SurfaceHigh: Color
    get() = if (IsLightTheme) LightSurfaceHighColor else DarkSurfaceHighColor
val SurfaceBright: Color
    get() = if (IsLightTheme) LightSurfaceBrightColor else DarkSurfaceBrightColor
val Primary: Color
    get() = if (IsLightTheme) LightPrimaryColor else DarkPrimaryColor
val PrimaryStrong: Color
    get() = if (IsLightTheme) LightPrimaryStrongColor else DarkPrimaryStrongColor
val Secondary: Color
    get() = if (IsLightTheme) LightSecondaryColor else DarkSecondaryColor
val TextPrimary: Color
    get() = if (IsLightTheme) LightTextPrimaryColor else DarkTextPrimaryColor
val TextSecondary: Color
    get() = if (IsLightTheme) LightTextSecondaryColor else DarkTextSecondaryColor
val Success: Color
    get() = if (IsLightTheme) LightSuccessColor else DarkSuccessColor
val Warning: Color
    get() = if (IsLightTheme) LightWarningColor else DarkWarningColor
val Error: Color
    get() = if (IsLightTheme) LightErrorColor else DarkErrorColor
val Outline: Color
    get() = if (IsLightTheme) LightOutlineColor else DarkOutlineColor
