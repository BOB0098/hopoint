package com.mallocgfw.app.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mallocgfw.app.BuildConfig
import com.mallocgfw.app.ui.theme.IsLightTheme
import com.mallocgfw.app.ui.theme.Primary
import com.mallocgfw.app.ui.theme.Secondary

internal val APP_BRAND_NAME: String
    get() = com.mallocgfw.app.model.tr("落点", "Hopoint", "Hopoint")
internal val APP_DISPLAY_VERSION: String get() = BuildConfig.VERSION_NAME
internal val APP_VERSION_BADGE: String get() = BuildConfig.VERSION_NAME
internal val HeartbeatIntervalOptionsMinutes = listOf(2, 5, 10)
internal val BrandWordmark = Primary
internal val BrandTitleColor: Color get() = Primary
internal val BrandIconTint = Secondary
internal val ModalScrimColor: Color get() = if (IsLightTheme) Color(0x66000000) else Color(0xB3000000)
internal val ModalSurfaceColor: Color get() = if (IsLightTheme) Color(0xFFFFFFFF) else Color(0xFF0C1730)
internal val LaunchGradientStart: Color get() = if (IsLightTheme) Color(0xFFE9E6FD) else Color(0xFF262257)
internal val ControlSurfaceColor: Color get() = if (IsLightTheme) Color(0xFFF2F3F7) else Color(0xFF1A2748)
internal val ControlSurfaceStrongColor: Color get() = if (IsLightTheme) Color(0xFFE8EAF1) else Color(0xFF22325C)
internal val ControlSurfaceTrackColor: Color get() = if (IsLightTheme) Color(0xFFDFE2EC) else Color(0xFF2C3E6B)
// Content on accent fills: white on the light violet primary (6.57:1),
// the same navy ink as DarkOnPrimaryColor on the dark light-violet
// primary (0xFF0A1530 vs 0xFF9D8FFF = 6.71:1).
internal val AccentContentColor: Color get() = if (IsLightTheme) Color(0xFFFFFFFF) else Color(0xFF0A1530)
internal val PendingBannerColor: Color get() = if (IsLightTheme) Color(0xFFDFF5E9) else Color(0xFF17352A)
internal val SelectedTabBackgroundColor: Color get() = Primary.copy(alpha = if (IsLightTheme) 0.12f else 0.20f)
internal val SelectedTabForegroundColor: Color get() = Primary
internal val BottomBarSurfaceColor: Color get() = if (IsLightTheme) Color(0xF7FFFFFF) else Color(0xF20C1730)
internal val FixedTopBarSurfaceColor: Color get() = if (IsLightTheme) Color(0xF2FAF9F7) else Color(0xF2070D1F)
internal val CardOutlineColor: Color get() = if (IsLightTheme) Color(0x0F0A1530) else Color(0x14FFFFFF)
/** Shade under a group's node rows, so they read as its contents. */
// Redesign phase 1 (DESIGN.md §2/§3.6): the group card is the lavender
// pastel (the P0 lavender folder, retired for green in P1, returns as a
// deliberate brand tint now that the palette is pastel violet). Light
// 0xFFE9E6FD / dark 0xFF262257 are exactly PastelLavender. TextPrimary
// on the fills: light 14.79:1, dark 13.55:1; Primary on the fills:
// light 5.38:1, dark 5.39:1 — body text in Primary is allowed here,
// unlike on the old green tint.
internal val GroupCardColor: Color get() = if (IsLightTheme) Color(0xFFE9E6FD) else Color(0xFF262257)
internal val GroupCardPressedColor: Color get() = if (IsLightTheme) Color(0xFFD9D3FA) else Color(0xFF322C6E)
internal val GroupPanelColor: Color get() = if (IsLightTheme) Color(0xFFFFFFFF) else Color(0xFF0A1428)
internal val DividerColor: Color get() = if (IsLightTheme) Color(0x140A1530) else Color(0x1AFFFFFF)
internal val PromoGradientStartColor: Color get() = if (IsLightTheme) Color(0xFFE9E6FD) else Color(0xFF262257)
internal val PromoGradientEndColor: Color get() = if (IsLightTheme) Color(0xFFFFFFFF) else Color(0xFF0C1730)
internal val PreProxyCardStartColor: Color get() = if (IsLightTheme) Color(0xFFFFF7E0) else Color(0xFF2A2516)
internal val PreProxyCardEndColor: Color get() = if (IsLightTheme) Color(0xFFFFF7E0) else Color(0xFF2A2516)
internal val PreProxyCardBorderColor: Color get() = if (IsLightTheme) Color(0x33C27C0E) else Color(0x4DF5B94C)

/**
 * Spacing tokens (P1, P0 H3). Single source for gaps/padding; no new ad-hoc
 * values — every step is a size already dominant in the codebase
 * (12.dp x203, 8.dp x98, 10.dp x98, 14.dp x81, 6.dp x74, 16.dp x61,
 * 4.dp x59, 18.dp x28, 20.dp x25, 24.dp x21).
 * Grouping rule (better-layout): gap between groups >= 2x gap within a
 * group, so SectionGap (24) = 2x ContentPadding/RowGap (12).
 * P2 migrates call sites; do not add new literal dp values for spacing.
 */
internal object Spacing {
    val XSmall = 4.dp
    val Small = 6.dp
    val Medium = 8.dp
    val Large = 12.dp
    val XLarge = 16.dp
    val XXLarge = 20.dp
    val XXXLarge = 24.dp

    /** Page side margin. */
    val PageMargin = XLarge // 16.dp
    /** Gap between sections/groups. */
    val SectionGap = XXXLarge // 24.dp
    /** Padding inside a card. */
    val CardPadding = XLarge // 16.dp
    /** Default content padding / gap between rows in a group. */
    val ContentPadding = Large // 12.dp
    val RowGap = Large // 12.dp
    /** Gap between items inside a row/group. */
    val ItemGap = Medium // 8.dp
    /** Tightest gap (icon-to-label, chip internals). */
    val TightGap = XSmall // 4.dp
    /** List outer padding. */
    val ListHorizontalPadding = XLarge // 16.dp
    val ListVerticalPadding = Large // 12.dp
}

/**
 * Radius tokens (P1, P0 H3). Every [RoundedCornerShape] call site should
 * use one of these [RoundedCornerShape] values (or CircleShape for
 * circles).
 *
 * Phase 2 consolidation (DESIGN.md §3.3, layout audit §2): the old
 * 4/8/12/16/22/28 scale is retired onto the approved squared system —
 * the same five tiers as AppShapes in Theme.kt (6/8/8/12/12). Roles:
 * chips and hairline surfaces -> [ExtraSmall] 6; buttons and cards ->
 * [Small]/[Medium] 8 (DESIGN.md: 卡片统一收至 8dp 方角); dialogs,
 * sheets and large panels -> [Large]/[XLarge]/[XXLarge] 12. The tier
 * names are kept so call sites did not need to move; only the values
 * above the 8dp line collapsed (16/22/28 -> 12) and the two lowest
 * tiers aligned (4 -> 6, 12 -> 8). [Pill] is unchanged.
 *
 * Historical P1 migration map (literals at P1 time, for reference):
 * 14.dp -> Medium, 18.dp -> Large, 20.dp -> XLarge, 24.dp -> XXLarge,
 * 10.dp -> Medium, 9/6.dp -> Small, 3/2.dp -> ExtraSmall, 999.dp -> Pill.
 */
internal object Radius {
    val ExtraSmall = 6.dp
    val Small = 8.dp
    val Medium = 8.dp
    val Large = 12.dp
    val XLarge = 12.dp
    val XXLarge = 12.dp
    /** Full-bleed / pill radius (replaces the 999.dp literal). */
    val Pill = 999.dp

    val ExtraSmallShape = RoundedCornerShape(ExtraSmall)
    val SmallShape = RoundedCornerShape(Small)
    val MediumShape = RoundedCornerShape(Medium)
    val LargeShape = RoundedCornerShape(Large)
    val XLargeShape = RoundedCornerShape(XLarge)
    val XXLargeShape = RoundedCornerShape(XXLarge)
    val PillShape = RoundedCornerShape(Pill)
}

/**
 * Elevation / shadow tokens (P1, P0 H3). Three levels max, collapsing the
 * existing `.shadow()` spread (10/12/18/20/24dp):
 * 10/12dp -> [Card]; 18/20dp -> [Raised]; 24dp -> [Modal].
 * Per the task book §3.2, shadows stay restrained: use [Card] for cards,
 * [Raised] only for floating/pressed surfaces, [Modal] for dialogs/sheets.
 */
internal object Elevation {
    val Card = 12.dp
    val Raised = 18.dp
    val Modal = 24.dp
}

/**
 * Icon sizes (P1). From the dominant `.size()` values in the codebase
 * (22.dp x9, 18.dp x9, 24.dp x5, 16.dp x5, 30.dp x4, 20.dp x4):
 * 13/14/15/16.dp -> [Small]; 18/20/22.dp -> [Standard]; 24/30.dp -> [Large].
 * Decorative/illustration sizes (40/64/86/212.dp) are not icons — leave them.
 */
internal object IconSize {
    val Small = 16.dp
    val Standard = 22.dp
    val Large = 30.dp
}

/**
 * Button heights (P1). From the existing 44–56dp range
 * (56.dp x5, 46.dp x4, 52.dp x1, 50.dp x2, 44.dp x1):
 * primary/hero actions -> [Large]; standard actions -> [Medium];
 * compact/secondary actions -> [Small].
 */
internal object ButtonHeight {
    val Small = 44.dp
    val Medium = 48.dp
    val Large = 56.dp
}

/**
 * Touch targets (P1, P0 M2, WCAG 2.5.8 / better-accessibility).
 * Minimum 48x48dp for every interactive element. Known violators P2 must
 * fix by padding the hit area (not by enlarging the visible glyph):
 * TogglePill 51x31dp (CommonComponents.kt), 30dp / 32dp action areas
 * (AppScaffold.kt:307, :419). Never let extended hit areas overlap.
 */
internal object TouchTarget {
    val Min = 48.dp
}

internal object TypeScale {
    val Hero = 30.sp
    val HeroLine = 36.sp
    val PageTitle = 28.sp
    val PageTitleLine = 34.sp
    val SectionTitle = 20.sp
    val SectionTitleLine = 25.sp
    val CardTitle = 17.sp
    val CardTitleLine = 22.sp
    val ListTitle = 16.sp
    val ListTitleLine = 21.sp
    val Body = 15.sp
    val BodyLine = 20.sp
    val Meta = 13.sp
    val MetaLine = 17.sp
    val Tiny = 12.sp
    val TinyLine = 15.sp
    val Metric = 23.sp
    val MetricLine = 27.sp
    val LargeMetric = 29.sp
    val LargeMetricLine = 33.sp
    val Code = 14.sp
    val CodeLine = 19.sp
}

internal enum class NodeLinkPickerMode {
    PreProxy,
    Fallback,
}
