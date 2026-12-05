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

// Pastel-note palette (redesign phase 1, DESIGN.md §2/§3): white canvas +
// deep-sea navy ink + one violet accent + four pastel tints. The old
// emerald-on-charcoal brand is retired. Light values come from the
// reference (Notion DESIGN.md); dark values are derived from the same
// navy base #0A1530. Contrast ratios below were computed with the WCAG
// relative-luminance formula when this palette landed.
//
// Dark: navy surfaces stepped up from #070D1F, violet accent lightened
// so it survives on navy.
internal val DarkBackgroundColor = Color(0xFF070D1F)
internal val DarkSurfaceColor = Color(0xFF0C1730)
internal val DarkSurfaceLowColor = Color(0xFF101E3D)
internal val DarkSurfaceHighColor = Color(0xFF16264A)
internal val DarkSurfaceBrightColor = Color(0xFF1E3160)
internal val DarkPrimaryColor = Color(0xFF9D8FFF)
internal val DarkPrimaryStrongColor = Color(0xFFB3A8FF)
internal val DarkSecondaryColor = Color(0xFFB9B0FF)
// Navy ink for text/icons on the light-violet primary/secondary fills:
// 0xFF0A1530 vs DarkPrimary 0xFF9D8FFF = 6.71:1, vs DarkSecondary
// 0xFFB9B0FF = 9.22:1, vs DarkPrimaryStrong 0xFFB3A8FF = 8.57:1 (AA >= 4.5:1).
internal val DarkOnPrimaryColor = Color(0xFF0A1530)
internal val DarkOnSecondaryColor = Color(0xFF0A1530)
internal val DarkTextPrimaryColor = Color(0xFFF5F7FF)
// 0xFFA3AED0: 8.77:1 on DarkBackground 0xFF070D1F, 8.06:1 on
// DarkSurface 0xFF0C1730, 6.75:1 on DarkSurfaceHigh 0xFF16264A,
// 5.72:1 on DarkSurfaceBright 0xFF1E3160 — passes AA on every dark surface.
internal val DarkTextSecondaryColor = Color(0xFFA3AED0)
internal val DarkOutlineColor = Color(0x24FFFFFF)

// Light: reference values. The background is a warm paper white (pure
// white read as glaring); cards stay pure white Surface, so they layer
// off the page instead of melting into it. The stepped surfaces are
// warm paper greys, not navy tints.
internal val LightBackgroundColor = Color(0xFFFAF9F7)
internal val LightSurfaceColor = Color(0xFFFFFFFF)
internal val LightSurfaceLowColor = Color(0xFFF4F3EF)
internal val LightSurfaceHighColor = Color(0xFFECEAE4)
internal val LightSurfaceBrightColor = Color(0xFFE3E0D8)
internal val LightPrimaryColor = Color(0xFF5645D4)
internal val LightPrimaryStrongColor = Color(0xFF4636B8)
internal val LightSecondaryColor = Color(0xFF7C6FE8)
internal val LightTextPrimaryColor = Color(0xFF0A1530)
// 0xFF47536E: 7.31:1 on the warm paper background 0xFFFAF9F7, 7.69:1 on
// white Surface, 6.93:1 on SurfaceLow 0xFFF4F3EF, 6.39:1 on SurfaceHigh
// 0xFFECEAE4, 5.83:1 on SurfaceBright 0xFFE3E0D8 — passes AA on every
// light surface. White text on LightSecondary
// 0xFF7C6FE8 is only 3.97:1, so in light the secondary is for icons and
// decorative fills, never body text (dark carries ink on it at 9.22:1).
internal val LightTextSecondaryColor = Color(0xFF47536E)
internal val LightOutlineColor = Color(0x1A0A1530)

// Pastel tints for functional cards / icon chips (DESIGN.md §2, §3.6).
// TextPrimary on each light pastel: Peach 15.26:1, Lavender 14.79:1
// (Rose/Mint sit between them); on the dark pastels TextPrimary runs
// 13.55:1 on Lavender 0xFF262257, the darkest of the four.
internal val DarkPastelPeachColor = Color(0xFF3A2A1C)
internal val DarkPastelRoseColor = Color(0xFF3A2230)
internal val DarkPastelMintColor = Color(0xFF17352A)
internal val DarkPastelLavenderColor = Color(0xFF262257)
internal val LightPastelPeachColor = Color(0xFFFFE8D4)
internal val LightPastelRoseColor = Color(0xFFFDE9F0)
internal val LightPastelMintColor = Color(0xFFDFF5E9)
internal val LightPastelLavenderColor = Color(0xFFE9E6FD)

internal val DarkSuccessColor = Color(0xFF3ED598)
internal val DarkWarningColor = Color(0xFFF5B94C)
internal val DarkErrorColor = Color(0xFFFF6B70)
internal val LightSuccessColor = Color(0xFF16A06A)
internal val LightWarningColor = Color(0xFFC27C0E)
internal val LightErrorColor = Color(0xFFE5484D)

// Latency tiers (DESIGN.md §3.2): named separately from the semantic
// Success/Warning/Error so latency UI stops borrowing status names.
// Values intentionally match the semantic set — the tiers were tuned
// against these hues (peer-research cutoffs live at the call site in
// LatencyText) — but the tokens can diverge later without touching
// status colours. Used as SemiBold figures, not body text.
internal val DarkLatencyFastColor = DarkSuccessColor
internal val DarkLatencyMidColor = DarkWarningColor
internal val DarkLatencySlowColor = DarkErrorColor
internal val LightLatencyFastColor = LightSuccessColor
internal val LightLatencyMidColor = LightWarningColor
internal val LightLatencySlowColor = LightErrorColor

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
val PastelPeach: Color
    get() = if (IsLightTheme) LightPastelPeachColor else DarkPastelPeachColor
val PastelRose: Color
    get() = if (IsLightTheme) LightPastelRoseColor else DarkPastelRoseColor
val PastelMint: Color
    get() = if (IsLightTheme) LightPastelMintColor else DarkPastelMintColor
val PastelLavender: Color
    get() = if (IsLightTheme) LightPastelLavenderColor else DarkPastelLavenderColor
val LatencyFast: Color
    get() = if (IsLightTheme) LightLatencyFastColor else DarkLatencyFastColor
val LatencyMid: Color
    get() = if (IsLightTheme) LightLatencyMidColor else DarkLatencyMidColor
val LatencySlow: Color
    get() = if (IsLightTheme) LightLatencySlowColor else DarkLatencySlowColor
