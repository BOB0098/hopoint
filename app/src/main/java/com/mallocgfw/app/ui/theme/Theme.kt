package com.mallocgfw.app.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color.TRANSPARENT
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.mallocgfw.app.ui.TypeScale

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimaryColor,
    onPrimary = DarkOnPrimaryColor,
    secondary = DarkSecondaryColor,
    onSecondary = DarkOnSecondaryColor,
    background = DarkBackgroundColor,
    onBackground = DarkTextPrimaryColor,
    surface = DarkSurfaceColor,
    onSurface = DarkTextPrimaryColor,
    surfaceVariant = DarkSurfaceHighColor,
    onSurfaceVariant = DarkTextSecondaryColor,
    outline = DarkOutlineColor,
    error = DarkErrorColor,
)

private val LightColorScheme = lightColorScheme(
    primary = LightPrimaryColor,
    onPrimary = Color(0xFFFFFFFF),
    secondary = LightSecondaryColor,
    onSecondary = Color(0xFFFFFFFF),
    background = LightBackgroundColor,
    onBackground = LightTextPrimaryColor,
    surface = LightSurfaceColor,
    onSurface = LightTextPrimaryColor,
    surfaceVariant = LightSurfaceHighColor,
    onSurfaceVariant = LightTextSecondaryColor,
    outline = LightOutlineColor,
    error = LightErrorColor,
)

/**
 * App typography (P1). Wires the existing [TypeScale] sizes/line-heights —
 * all values unchanged, 418 call sites depend on them — into Material3
 * [Typography] with font-weight assignments: titles SemiBold/Bold, body
 * Regular, meta Regular, button/label text Medium. Exposed via
 * `MallocGfwTheme` as `MaterialTheme(typography = AppTypography)`.
 *
 * Mapping (TypeScale size / line-height -> M3 slot):
 * Hero 30/36 Bold -> displayLarge; LargeMetric 29/33 SemiBold ->
 * displayMedium; Metric 23/27 SemiBold -> displaySmall; PageTitle 28/34
 * SemiBold -> headlineLarge; SectionTitle 20/25 SemiBold ->
 * headlineMedium; CardTitle 17/22 SemiBold -> headlineSmall; ListTitle
 * 16/21 SemiBold -> titleLarge; Body 15/20 Medium -> titleMedium and
 * labelLarge (button text); Meta 13/17 Medium -> titleSmall, labelMedium;
 * Body 15/20 Regular -> bodyLarge; Meta 13/17 Regular -> bodyMedium;
 * Tiny 12/15 Regular -> bodySmall, Medium -> labelSmall.
 *
 * TypeScale.Code 14/19 has no M3 slot (it is monospace code text); it stays
 * TypeScale-only — use TypeScale.Code / CodeLine directly for code.
 */
internal val AppTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = TypeScale.Hero,
        lineHeight = TypeScale.HeroLine,
        letterSpacing = (-0.5).sp,
    ),
    displayMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = TypeScale.LargeMetric,
        lineHeight = TypeScale.LargeMetricLine,
    ),
    displaySmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = TypeScale.Metric,
        lineHeight = TypeScale.MetricLine,
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = TypeScale.PageTitle,
        lineHeight = TypeScale.PageTitleLine,
        letterSpacing = (-0.25).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = TypeScale.SectionTitle,
        lineHeight = TypeScale.SectionTitleLine,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = TypeScale.CardTitle,
        lineHeight = TypeScale.CardTitleLine,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = TypeScale.ListTitle,
        lineHeight = TypeScale.ListTitleLine,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = TypeScale.Body,
        lineHeight = TypeScale.BodyLine,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = TypeScale.Meta,
        lineHeight = TypeScale.MetaLine,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = TypeScale.Body,
        lineHeight = TypeScale.BodyLine,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = TypeScale.Meta,
        lineHeight = TypeScale.MetaLine,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = TypeScale.Tiny,
        lineHeight = TypeScale.TinyLine,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = TypeScale.Body,
        lineHeight = TypeScale.BodyLine,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = TypeScale.Meta,
        lineHeight = TypeScale.MetaLine,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = TypeScale.Tiny,
        lineHeight = TypeScale.TinyLine,
    ),
)

// Squared shape system (redesign phase 1, DESIGN.md §3.3): 8dp is the
// main step for cards and buttons, replacing the old 16/22/28dp rounds.
// Literal RoundedCornerShape call sites migrate page by page (phase 2+).
private val AppShapes = Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(6.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
)

@Composable
fun MallocGfwTheme(
    lightTheme: Boolean = !isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val view = LocalView.current
    val activity = LocalContext.current.findActivity()
    SideEffect {
        applyThemePreference(lightTheme)
        val window = activity?.window ?: return@SideEffect
        window.statusBarColor = TRANSPARENT
        window.navigationBarColor = TRANSPARENT
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = lightTheme
            isAppearanceLightNavigationBars = lightTheme
        }
    }
    MaterialTheme(
        colorScheme = if (lightTheme) LightColorScheme else DarkColorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}

private tailrec fun Context.findActivity(): Activity? {
    return when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}
