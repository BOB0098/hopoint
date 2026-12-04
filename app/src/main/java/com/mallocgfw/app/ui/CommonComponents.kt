package com.mallocgfw.app.ui

import android.graphics.drawable.Icon
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.mallocgfw.app.model.DiagnosticStatus
import com.mallocgfw.app.model.DiagnosticStep
import com.mallocgfw.app.model.ServerNode
import com.mallocgfw.app.model.StreamingMediaService
import com.mallocgfw.app.ui.theme.Error
import com.mallocgfw.app.ui.theme.IsLightTheme
import com.mallocgfw.app.ui.theme.Primary
import com.mallocgfw.app.ui.theme.PrimaryStrong
import com.mallocgfw.app.ui.theme.Success
import com.mallocgfw.app.ui.theme.Surface as SurfaceTone
import com.mallocgfw.app.ui.theme.SurfaceBright
import com.mallocgfw.app.ui.theme.SurfaceLow
import com.mallocgfw.app.ui.theme.TextPrimary
import com.mallocgfw.app.ui.theme.TextSecondary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONObject

/**
 * The app's single snackbar queue (P0 M4, X1). The host lives at the root in
 * [MallocGfwApp]; this state is shared so any screen or plain callback can
 * post a message without threading a host state through every call site.
 * Messages queue in order; posting never blocks the caller.
 */
internal val appSnackbarHostState = SnackbarHostState()
private val appSnackbarScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

/** Posts [message] to the root snackbar. No-op for blank text. */
internal fun showAppSnackbar(message: String) {
    if (message.isBlank()) return
    appSnackbarScope.launch { appSnackbarHostState.showSnackbar(message) }
}

@Composable
internal fun DiagnosticsScreenPadding(content: @Composable () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) { content() }
}

@Composable
internal fun DiagnosticCard(step: DiagnosticStep) {
    val accent = when (step.status) {
        DiagnosticStatus.Success -> Success
        DiagnosticStatus.Pending -> Primary
        DiagnosticStatus.Failed -> Error
        DiagnosticStatus.NoNode -> TextSecondary
    }
    SurfaceCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.Large),
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = uiText(step.title),
                    fontSize = TypeScale.ListTitle,
                    lineHeight = TypeScale.ListTitleLine,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    uiText(step.detail),
                    color = TextSecondary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                    modifier = Modifier.padding(top = Spacing.XSmall),
                )
            }
            StatusPill(
                text = when (step.status) {
                    DiagnosticStatus.Success -> uiText("通过")
                    DiagnosticStatus.Pending -> uiText("检测中")
                    DiagnosticStatus.Failed -> uiText("失败")
                    DiagnosticStatus.NoNode -> uiText("暂无节点")
                },
                color = accent,
                background = accent.copy(alpha = 0.14f),
            )
        }
    }
}

@Composable
internal fun FeatureList(items: List<FeatureAction>) {
    GroupedCard {
        items.forEachIndexed { index, action ->
            if (index > 0) GroupDivider(startIndent = 56.dp)
            FeatureListRow(action = action)
        }
    }
}

@Composable
internal fun FeatureListRow(action: FeatureAction) {
    ListRow(
        title = action.title,
        value = action.subtitle,
        icon = action.icon,
        onClick = action.onClick,
    )
}

/** A white rounded container for iOS-style grouped rows. */
@Composable
internal fun GroupedCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CardRadius))
            .background(SurfaceTone),
        content = content,
    )
}

@Composable
internal fun GroupDivider(startIndent: Dp = 16.dp) {
    // Default 16dp: the divider starts at the title edge of a row that
    // carries its own 16dp start padding (ListRow, RuleSourceCard inside
    // an unpadded GroupedCard). Rows inside a SettingsGroup sit in the
    // container's 16dp padding already, so those call sites pass
    // startIndent = 0.dp; icon rows pass ListRowIconTitleIndent (58dp).
    // FlClash: the hairline starts where the title starts, not at the
    // container edge (list_row_separator.dart).
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = startIndent)
            .height(0.6.dp)
            .background(DividerColor),
    )
}

/** Small caption shown above a grouped card, like iOS section headers.
 * FlClash list header (prism_ui list.dart:91-97, typography.dart:14):
 * 17sp semibold in onSurfaceVariant, 6dp between header and first row.
 * The header carries the section gap: the LazyColumn's 24dp SectionGap
 * plus this 12dp top inset puts the header text 36dp below the previous
 * group — the Hopoint-token adaptation of FlClash listSectionGap 35dp. */
@Composable
internal fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            // No start padding: the label text sits on the shared 16dp
            // page/card axis (better-layout, "Align to shared edges").
            // The old 6dp start put labels at x=22 while every card
            // edge sits at x=16. End stays 4dp: trailing controls sit
            // slightly inside the card's right edge.
            .padding(end = Spacing.XSmall, top = Spacing.Large),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = uiText(text),
            color = TextSecondary,
            fontSize = TypeScale.CardTitle,
            lineHeight = TypeScale.CardTitleLine,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        trailing?.invoke()
    }
}

/** Tinted badge box behind a ListRow icon (iOS-Settings-style badge).
 * FlClash's leading slot is a bare 24dp glyph (metrics.dart:104); Hopoint
 * keeps its established 30dp tinted badge instead — the divider indent
 * below is derived from it so the hairline still starts at the title edge. */
internal val RowIconBoxSize = 30.dp

/**
 * Title edge of an icon ListRow, for [GroupDivider]: 16dp row padding +
 * 30dp icon badge + 12dp gap. Plain rows (no icon) need no indent — the
 * container's 16dp padding already puts the divider at their title edge.
 */
internal val ListRowIconTitleIndent: Dp = Spacing.XLarge + RowIconBoxSize + Spacing.Large

/** Tinted rounded-square icon used at the start of list rows. */
@Composable
internal fun RowIcon(
    icon: ImageVector,
    tint: Color = Primary,
) {
    Box(
        modifier = Modifier
            .size(RowIconBoxSize)
            .clip(Radius.SmallShape)
            .background(tint.copy(alpha = if (IsLightTheme) 0.12f else 0.20f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
    }
}

/** Standard grouped-list row: icon · title/subtitle · value · chevron or trailing.
 * FlClash row rhythm (prism_ui metrics.dart:82-99, list_row.dart): min
 * 44dp, single-line 53dp (22 title + 2×15.5), two-line 62dp
 * (22 + 20 + 2×10); title 17sp/22, subtitle 15sp/20. The 10dp vertical
 * padding plus the min heights centre single-line content at exactly
 * 15.5dp top/bottom, so both heights land without per-row arithmetic.
 * Icons only on rows that navigate to a sub-page (FlClash §7.3). */
@Composable
internal fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    value: String? = null,
    valueColor: Color = TextSecondary,
    icon: ImageVector? = null,
    iconTint: Color = Primary,
    titleColor: Color = TextPrimary,
    enabled: Boolean = true,
    showChevron: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    badge: Boolean = false,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (subtitle.isNullOrBlank()) SettingRowOneLineMinHeight else SettingRowTwoLineMinHeight)
            .then(if (onClick != null) Modifier.clickable(enabled = enabled, onClick = onClick) else Modifier)
            // Uniform 10dp vertical: with the min heights above, a
            // single-line row is 53dp and a two-line row 62dp.
            .padding(horizontal = Spacing.XLarge, vertical = SettingRowVerticalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.Large),
    ) {
        if (icon != null) RowIcon(icon = icon, tint = iconTint)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = uiText(title),
                color = if (enabled) titleColor else TextSecondary,
                fontSize = TypeScale.CardTitle,
                lineHeight = TypeScale.CardTitleLine,
                fontWeight = FontWeight.Medium,
                // Two lines: longer translations (Russian) wrap instead of being cut off.
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = uiText(subtitle),
                    color = TextSecondary,
                    fontSize = TypeScale.Body,
                    lineHeight = TypeScale.BodyLine,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (badge) RedDot()
        if (!value.isNullOrBlank()) {
            Text(
                text = uiText(value),
                color = valueColor,
                // 13sp Semibold, not 15sp Regular: a trailing state
                // like "16 个连接" / "已授权" must read as metadata, not
                // a second title rivalling the 16sp Medium row title
                // (better-typography, "Heading sizes descend").
                fontSize = TypeScale.Meta,
                lineHeight = TypeScale.MetaLine,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.widthIn(max = 150.dp),
            )
        }
        if (trailing != null) {
            trailing()
        } else if (onClick != null && showChevron) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/**
 * FlClash grouped-list row rhythm (prism_ui metrics.dart:82-99,
 * list_row.dart): min 44dp, single-line 53dp (22 title + 2×15.5),
 * two-line 62dp (22 + 20 + 2×10). Hopoint's type scale already holds both
 * sizes: title 17sp/22 ([TypeScale.CardTitle]), subtitle 15sp/20
 * ([TypeScale.Body]). Rows carry 10dp vertical padding; the min heights
 * centre single-line content at exactly 15.5dp top/bottom. The 44dp
 * minimum is subsumed by the 53/62dp heights.
 */
private val SettingRowOneLineMinHeight = 53.dp
private val SettingRowTwoLineMinHeight = 62.dp
private val SettingRowVerticalPadding = 10.dp

/**
 * One FlClash grouped-list section: a 17sp semibold header in
 * onSurfaceVariant, then the rows in a single 28dp-corner container
 * ([CardRadius] is the nearest P1 token to FlClash AppCorner.listGroup
 * 26dp) with hairline dividers between rows — no cards, no collapsible
 * groups, no coloured headers (FLCLASH-SETTINGS.md §6).
 * [title] null renders an untitled group (FlClash Tools' first group).
 * Row groups pass [contentPadding] with vertical 0 so rows sit flush to
 * the container like FlClash's; the default keeps the old 16dp padding
 * for text-content groups (licences, release notes).
 */
@Composable
internal fun SettingsGroup(
    title: String?,
    contentPadding: PaddingValues = PaddingValues(Spacing.XLarge),
    contentArrangement: Arrangement.Vertical = Arrangement.Top,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.Small)) {
        if (title != null) SectionLabel(title)
        SurfaceCard(contentPadding = contentPadding, contentArrangement = contentArrangement, content = content)
    }
}

@Composable
internal fun SettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (subtitle.isBlank()) SettingRowOneLineMinHeight else SettingRowTwoLineMinHeight)
            .padding(vertical = SettingRowVerticalPadding),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = Spacing.Large)) {
            SettingTitle(title)
            SettingSubtitle(subtitle)
        }
        TogglePill(checked = checked)
    }
}

@Composable
internal fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onToggle: () -> Unit,
    /**
     * False renders the pill unclickable and dims the row: for a switch
     * whose value is fixed somewhere else (Smart Routing's DNS switch when
     * a custom DNS server is set in Settings — the sheet must not overwrite
     * that choice, so the switch shows on but cannot be flipped here).
     */
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (subtitle.isBlank()) SettingRowOneLineMinHeight else SettingRowTwoLineMinHeight)
            .alpha(if (enabled) 1f else 0.5f)
            .padding(vertical = SettingRowVerticalPadding),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = Spacing.Large)) {
            SettingTitle(title)
            SettingSubtitle(subtitle)
        }
        TogglePill(checked = checked, onClick = if (enabled) onToggle else null)
    }
}

/**
 * A navigation row in the [SettingToggleRow] shape: title/subtitle on the
 * left, a chevron on the right. Used where one sheet opens another
 * (quick settings -> Smart Routing, Smart Routing -> Rules). No leading
 * icon: FlClash's General page carries no icons on any row (§7.3) — icons
 * live only on the Tools/Advanced navigation rows.
 */
@Composable
internal fun SettingNavRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (subtitle.isBlank()) SettingRowOneLineMinHeight else SettingRowTwoLineMinHeight)
            .clickable(onClick = onClick)
            .padding(vertical = SettingRowVerticalPadding),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = Spacing.Large)) {
            SettingTitle(title)
            SettingSubtitle(subtitle)
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(IconSize.Small),
        )
    }
}

@Composable
internal fun SettingActionRow(
    title: String,
    subtitle: String,
    actionText: String,
    onAction: () -> Unit,
    actionEnabled: Boolean = true,
    badge: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (subtitle.isBlank()) SettingRowOneLineMinHeight else SettingRowTwoLineMinHeight)
            .padding(vertical = SettingRowVerticalPadding),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = Spacing.Large)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SettingTitle(title)
                if (badge) {
                    Spacer(modifier = Modifier.width(6.dp))
                    RedDot()
                }
            }
            SettingSubtitle(subtitle)
        }
        TextAction(text = actionText, enabled = actionEnabled, onClick = onAction)
    }
}

@Composable
internal fun SettingDualActionRow(
    title: String,
    subtitle: String,
    primaryActionText: String,
    onPrimaryAction: () -> Unit,
    secondaryActionText: String,
    onSecondaryAction: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (subtitle.isBlank()) SettingRowOneLineMinHeight else SettingRowTwoLineMinHeight)
            .padding(vertical = SettingRowVerticalPadding),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = Spacing.Large)) {
            SettingTitle(title)
            SettingSubtitle(subtitle)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.Small)) {
            TextAction(text = primaryActionText, onClick = onPrimaryAction)
            TextAction(text = secondaryActionText, onClick = onSecondaryAction)
        }
    }
}

@Composable
internal fun SettingInfoRow(
    title: String,
    subtitle: String,
    ) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = SettingRowVerticalPadding)) {
        SettingTitle(title)
        SettingSubtitle(subtitle)
    }
}

@Composable
private fun SettingTitle(title: String) {
    Text(
        text = uiText(title),
        color = TextPrimary,
        fontSize = TypeScale.CardTitle,
        lineHeight = TypeScale.CardTitleLine,
        fontWeight = FontWeight.Medium,
    )
}

@Composable
private fun SettingSubtitle(subtitle: String) {
    if (subtitle.isBlank()) return
    Text(
        text = uiText(subtitle),
        color = TextSecondary,
        fontSize = TypeScale.Body,
        lineHeight = TypeScale.BodyLine,
    )
}

/** Compact tonal text button used at the end of setting rows. */
@Composable
internal fun TextAction(
    text: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (enabled) Primary.copy(alpha = if (IsLightTheme) 0.10f else 0.18f) else ControlSurfaceColor)
            .heightIn(min = TouchTarget.Min)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = Spacing.Large, vertical = Spacing.Small),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = uiText(text),
            color = if (enabled) Primary else TextSecondary,
            fontWeight = FontWeight.SemiBold,
            fontSize = TypeScale.Meta,
            lineHeight = TypeScale.MetaLine,
            maxLines = 1,
        )
    }
}

@Composable
internal fun MediaRoutingServiceRow(
    service: StreamingMediaService,
    enabled: Boolean,
    selectedNodeLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = TouchTarget.Min)
            .clip(Radius.MediumShape)
            .background(ControlSurfaceColor)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = Spacing.Large),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.Large),
    ) {
        MiniIcon(Icons.Rounded.LiveTv)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = service.name,
                fontSize = TypeScale.ListTitle,
                lineHeight = TypeScale.ListTitleLine,
                fontWeight = FontWeight.Bold,
            )
            Text(
                uiText(service.suggestedRegion),
                color = TextSecondary,
                fontSize = TypeScale.Tiny,
                lineHeight = TypeScale.TinyLine,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = uiText(selectedNodeLabel),
            color = if (enabled) TextPrimary else TextSecondary,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(112.dp),
            textAlign = TextAlign.End,
        )
    }
}

@Composable
internal fun MediaRoutingNodeRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
    disabledLabel: String = "不可用",
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TouchTarget.Min)
            .clip(Radius.MediumShape)
            .background(if (enabled) ControlSurfaceColor else ControlSurfaceColor.copy(alpha = 0.5f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = Spacing.Large),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.Large),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = uiText(title),
                fontSize = TypeScale.ListTitle,
                lineHeight = TypeScale.ListTitleLine,
                fontWeight = FontWeight.Bold,
                color = if (enabled) TextPrimary else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = uiText(subtitle),
                color = TextSecondary,
                // Was the Compose default size (~16sp) with no
                // truncation — the subtitle rivalled the 16sp Bold
                // title instead of reading as subordinate
                // (better-typography, "Heading sizes descend"), and a
                // long node name could push the row taller.
                fontSize = TypeScale.Meta,
                lineHeight = TypeScale.MetaLine,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (selected) {
            StatusPill(
                text = uiText("已选"),
                color = Primary,
                background = Primary.copy(alpha = 0.16f),
            )
        } else if (!enabled) {
            StatusPill(
                text = uiText(disabledLabel),
                color = TextSecondary,
                background = ControlSurfaceTrackColor,
            )
        } else {
            OutlinedActionChip(uiText("选择"))
        }
    }
}

@Composable
internal fun SearchField(
    search: String,
    placeholder: String = "搜索服务器、地区或协议…",
    onValueChange: (String) -> Unit,
) {
    val shape = Radius.MediumShape
    // P3-B: the field is already full-width, so there is no width to expand
    // into — focus is shown restrainedly instead: the border fades in and
    // the search icon tints to Primary, both on the Icon token (200ms,
    // instant under reduced motion). Typing itself stays instant: no
    // animation touches the text or the list, so keystrokes never wait on
    // motion and the list is never rebuilt for the field.
    var focused by remember { mutableStateOf(false) }
    val borderColor by animateColorAsState(
        targetValue = if (focused) Primary.copy(alpha = 0.5f) else Color.Transparent,
        animationSpec = motionSpec(MotionDuration.Icon),
        label = "search-focus-border",
    )
    val iconTint by animateColorAsState(
        targetValue = if (focused) Primary else TextSecondary,
        animationSpec = motionSpec(MotionDuration.Icon),
        label = "search-focus-icon",
    )
    BasicTextField(
        value = search,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = TextStyle(
            color = TextPrimary,
            fontSize = TypeScale.Body,
            lineHeight = TypeScale.BodyLine,
        ),
        cursorBrush = SolidColor(Primary),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = ButtonHeight.Medium)
            // (a11y) min-height, not fixed height: at large system font
            // scale the single-line 15sp text grows past 48dp and a fixed
            // height clips it; min-height lets the field grow instead.
            .clip(shape)
            .background(SurfaceTone)
            // 1dp border in both states (transparent when unfocused), so
            // focusing never shifts layout.
            .border(1.dp, borderColor, shape)
            .onFocusChanged { focused = it.isFocused },
        decorationBox = { innerTextField ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = Spacing.Large),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(19.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (search.isEmpty()) {
                        Text(
                            text = uiText(placeholder),
                            color = TextSecondary,
                            fontSize = TypeScale.Body,
                            lineHeight = TypeScale.BodyLine,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    innerTextField()
                }
            }
        },
    )
}

@Composable
internal fun FilterRow(
    filter: String,
    onFilterChange: (String) -> Unit,
) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
    ) {
        listOf(
            "all" to uiText("全部", "All", "Все"),
            "asia" to uiText("亚洲"),
            "latency" to uiText("低延迟"),
            "favorites" to uiText("收藏"),
            "fast" to uiText("下载快", "Fastest", "Быстрые"),
        ).forEach { (value, label) ->
            ChoiceChip(text = label, selected = filter == value, onClick = { onFilterChange(value) })
        }
    }
}

/** Pill chip: solid accent when selected, white otherwise. */
@Composable
internal fun ChoiceChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) Primary else SurfaceTone)
            .heightIn(min = TouchTarget.Min)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = Spacing.Medium),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (selected) AccentContentColor else TextPrimary,
            fontSize = TypeScale.Meta,
            lineHeight = TypeScale.MetaLine,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            // Tabular digits (better-typography): chip labels carry
            // counts, and proportional digits jitter the chip width.
            style = TextStyle(fontFeatureSettings = "tnum"),
        )
    }
}

/**
 * Mutually exclusive options in one track; the active segment is filled with
 * the accent so it is obvious which one is on.
 */
@Composable
internal fun <T> SegmentedControl(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    /** Track colour: [SurfaceLow] inside a card; the card colour on the bare page. */
    trackColor: Color = SurfaceLow,
    /**
     * Options that show but can't be picked (§1.5(b) "最快 N 个": the
     * top5/10/20 tiers are always listed, greyed out until enough nodes
     * have a latency result). Disabled segments ignore taps and read as
     * disabled to TalkBack; they can never be the selected one.
     */
    disabledOptions: Set<T> = emptySet(),
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(Radius.MediumShape)
            .background(trackColor)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEach { (value, label) ->
            val active = value == selected
            val disabled = value in disabledOptions
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = TouchTarget.Min)
                    .clip(Radius.MediumShape)
                    .background(if (active) Primary else Color.Transparent)
                    .clickable(enabled = !disabled) { if (!active) onSelect(value) }
                    // TalkBack: a segment is one of a mutually exclusive
                    // set — announce which is on (was just the label +
                    // "double tap to activate" on every segment).
                    .semantics {
                        // The `selected` parameter of SegmentedControl
                        // shadows the semantics extension property of the
                        // same name (a val can't be assigned): qualify it.
                        this.selected = active
                        role = Role.RadioButton
                        if (disabled) disabled()
                    }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    color = if (active) AccentContentColor else if (disabled) TextSecondary.copy(alpha = 0.45f) else TextSecondary,
                    fontSize = TypeScale.Body,
                    lineHeight = TypeScale.BodyLine,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    // Ellipsis, not a clip: at 320dp in longer locales
                    // (Russian) a segment label can exceed its third of
                    // the track, and without this it is cut mid-glyph
                    // (better-layout, "Plan for growth and clipping").
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Card corner radius. 28dp (Radius.XXLarge), not the old 20dp literal:
 * better-ui, "Outer radius = inner radius + padding" — the inset
 * rounded surfaces inside cards (SegmentedControl track, media rows,
 * NoteBox) are all Radius.Medium 12dp and card padding is 16dp, so
 * 12 + 16 = 28 exactly. Shared with ServerGroupComponents and
 * SettingsScreens through this val; those files are untouched.
 * Compact cards (12dp padding) sit 4dp off the rule; their contents
 * are text/rows and pills, not inset rounded rects, so the rule's
 * "separate surfaces" escape applies there.
 */
internal val CardRadius = Radius.XXLarge

/**
 * Plain card: solid surface on the neutral canvas. [background] is only for
 * the rare highlighted card; leave it null for the standard look.
 */
@Composable
internal fun SurfaceCard(
    modifier: Modifier = Modifier,
    background: Brush? = null,
    border: BorderStroke? = null,
    compact: Boolean = false,
    shape: RoundedCornerShape = RoundedCornerShape(CardRadius),
    /** Gap between direct children; [Arrangement.Top] (no gap) by default. */
    contentArrangement: Arrangement.Vertical = Arrangement.Top,
    /** Inner padding. Row groups ([SettingsGroup]) pass vertical 0 so rows
     * sit flush to the container, FlClash-style; text content keeps 16dp. */
    contentPadding: PaddingValues = PaddingValues(Spacing.XLarge),
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = Color.Transparent,
        border = border,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .background(background ?: SolidColor(SurfaceTone), shape)
                .padding(if (compact) PaddingValues(Spacing.Large) else contentPadding),
            verticalArrangement = contentArrangement,
            content = content,
        )
    }
}

@Composable
internal fun InfoRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
) {
    SurfaceCard {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            // 22dp icon (Standard), not 12dp: a 12dp glyph inside a
            // 48dp badge occupies a quarter of the tile and reads as
            // lost (better-ui, icon proportion to its container;
            // RowIcon next door runs 18dp in 30dp, a 60% ratio).
            GlassBadge(icon = icon, modifier = Modifier.size(48.dp), innerPadding = IconSize.Standard)
            Column {
                Text(
                    text = uiText(title),
                    fontSize = TypeScale.CardTitle,
                    lineHeight = TypeScale.CardTitleLine,
                    fontWeight = FontWeight.ExtraBold,
                )
                Text(uiText(subtitle), color = TextSecondary)
            }
        }
    }
}

@Composable
internal fun DetailRow(
    label: String,
    value: String,
    trailing: String,
    trailingClickable: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Eyebrow(uiText(label))
            Text(
                text = value,
                fontSize = TypeScale.ListTitle,
                lineHeight = TypeScale.ListTitleLine,
                fontWeight = FontWeight.Bold,
            )
        }
        if (trailingClickable != null) {
            Text(
                text = trailing,
                color = Primary,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable(onClick = trailingClickable),
            )
        } else {
            OutlinedActionChip(trailing)
        }
    }
}

@Composable
internal fun DetailMenuRow(
    label: String,
    value: String,
    selection: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TouchTarget.Min)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(start = Spacing.Medium, top = Spacing.Large, end = Spacing.XSmall, bottom = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 18.dp)) {
            Text(
                text = uiText(label),
                color = TextSecondary,
                fontSize = TypeScale.Meta,
                lineHeight = TypeScale.MetaLine,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = uiText(value),
                fontSize = TypeScale.ListTitle,
                lineHeight = TypeScale.ListTitleLine,
                fontWeight = FontWeight.Bold,
                color = if (enabled) TextPrimary else TextSecondary,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
        ) {
            Text(
                text = when (selection) {
                    "未设置", "不支持" -> uiText(selection)
                    else -> selection
                },
                color = if (enabled) Primary else TextSecondary,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 168.dp),
            )
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
                contentDescription = null,
                tint = if (enabled) Primary else TextSecondary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
internal fun ParameterReadRow(
    label: String,
    value: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.Small)) {
        Eyebrow(label)
        SelectionContainer {
            Text(
                text = value.ifBlank { "--" },
                fontSize = TypeScale.ListTitle,
                lineHeight = TypeScale.ListTitleLine,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
            )
        }
    }
}

internal fun buildNodeParameterRows(server: ServerNode): List<Pair<String, String>> {
    val rows = mutableListOf<Pair<String, String>>()
    rows += "名称" to server.name
    rows += "协议类型" to server.protocol
    rows += "安全层" to server.security
    rows += "传输层" to server.transport
    rows += "接入地址" to "${server.address}:${server.port}"
    rows += "来源" to server.subscription
    server.flow.takeIf { it.isNotBlank() }?.let { rows += "Flow / 附加字段" to it }
    server.rawUri.takeIf { it.isNotBlank() }?.let { rows += "分享链接" to it }
    if (server.mihomoProxyJson.isNotBlank()) {
        rows += "配置状态" to "由旧版本保存，当前版本不可运行"
        runCatching { flattenJsonParameters(prefix = "配置", value = JSONObject(server.mihomoProxyJson), rows = rows) }
        return rows
    }
    if (server.outboundJson.isBlank()) {
        return rows
    }
    return runCatching {
        val outbound = JSONObject(server.outboundJson)
        flattenJsonParameters(prefix = "配置", value = outbound, rows = rows)
        rows
    }.getOrElse {
        rows + ("配置 JSON" to server.outboundJson)
    }
}

internal fun flattenJsonParameters(
    prefix: String,
    value: Any?,
    rows: MutableList<Pair<String, String>>,
) {
    when (value) {
        null -> return
        is JSONObject -> {
            val keys = value.keys().asSequence().toList().sorted()
            if (keys.isEmpty()) {
                rows += prefix to "{}"
                return
            }
            keys.forEach { key ->
                flattenJsonParameters("$prefix.$key", value.opt(key), rows)
            }
        }

        is JSONArray -> {
            if (value.length() == 0) {
                rows += prefix to "[]"
                return
            }
            for (index in 0 until value.length()) {
                flattenJsonParameters("$prefix[$index]", value.opt(index), rows)
            }
        }

        else -> rows += prefix to value.toString()
    }
}

@Composable
internal fun NoteBox(text: String, onClick: (() -> Unit)? = null) {
    val base = Modifier
        .fillMaxWidth()
        .padding(top = 10.dp)
        .clip(Radius.MediumShape)
        .background(ControlSurfaceColor)
    Text(
        text = uiText(text),
        color = TextSecondary,
        fontSize = TypeScale.Meta,
        lineHeight = TypeScale.MetaLine,
        // Tappable only when onClick is supplied (the "失败 N 项" banner);
        // plain text elsewhere. The banner text itself says to tap it.
        modifier = (if (onClick != null) base.clickable(onClick = onClick) else base)
            .padding(horizontal = Spacing.Large, vertical = 10.dp),
    )
}

@Composable
internal fun PendingSwitchBanner(
    serverName: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(Radius.LargeShape)
            .background(PendingBannerColor)
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.XLarge, vertical = Spacing.Large),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = uiText("待切换节点"),
                color = TextSecondary,
                fontSize = TypeScale.Tiny,
                lineHeight = TypeScale.TinyLine,
            )
            Text(
                text = serverName,
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        TextAction(text = "去切换", onClick = onClick)
    }
}

@Composable
internal fun ButtonRow(
    primaryText: String,
    onPrimary: () -> Unit,
    secondaryText: String,
    onSecondary: () -> Unit,
    tertiaryText: String? = null,
    onTertiary: (() -> Unit)? = null,
) {
    // Three buttons in one row truncate their labels; give the primary
    // action its own full-width row and pair the secondary ones below.
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        CompactPrimaryActionButton(
            text = primaryText,
            enabled = true,
            onClick = onPrimary,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CompactOutlinedActionButton(
                text = secondaryText,
                onClick = onSecondary,
                modifier = Modifier.weight(1f),
            )
            if (tertiaryText != null && onTertiary != null) {
                CompactOutlinedActionButton(
                    text = tertiaryText,
                    onClick = onTertiary,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
internal fun CompactButtonRow(
    primaryText: String,
    onPrimary: () -> Unit,
    secondaryText: String,
    onSecondary: () -> Unit,
    primaryEnabled: Boolean = true,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CompactPrimaryActionButton(
            text = primaryText,
            enabled = primaryEnabled,
            onClick = onPrimary,
            modifier = Modifier.weight(1f),
        )
        CompactOutlinedActionButton(
            text = secondaryText,
            onClick = onSecondary,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
internal fun CompactPrimaryActionButton(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** [Error] for destructive confirms; [PrimaryStrong] otherwise. */
    containerColor: Color = PrimaryStrong,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        // (a11y) min-height, not fixed height: at large system font
        // scale the label grows past 48dp and a fixed height clips it.
        modifier = modifier.heightIn(min = ButtonHeight.Medium),
        shape = Radius.XLargeShape,  // 22dp, not the off-token 14dp literal: buttons join the large-radius family with the 28dp cards (better-ui, converge onto the token set; 12dp would be an invisible -2dp step),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = AccentContentColor,
            disabledContainerColor = ControlSurfaceStrongColor,
            disabledContentColor = TextSecondary,
        ),
        contentPadding = PaddingValues(horizontal = Spacing.Large),
    ) {
        Text(
            text = uiText(text),
            fontSize = TypeScale.Body,
            lineHeight = TypeScale.BodyLine,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun CompactOutlinedActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        // (a11y) min-height, not fixed height: at large system font
        // scale the label grows past 48dp and a fixed height clips it.
        modifier = modifier.heightIn(min = ButtonHeight.Medium),
        shape = Radius.XLargeShape,  // 22dp, not the off-token 14dp literal: buttons join the large-radius family with the 28dp cards (better-ui, converge onto the token set; 12dp would be an invisible -2dp step),
        colors = ButtonDefaults.buttonColors(
            containerColor = ControlSurfaceStrongColor,
            contentColor = TextPrimary,
        ),
        contentPadding = PaddingValues(horizontal = Spacing.Large),
    ) {
        Text(
            text = uiText(text),
            fontSize = TypeScale.Body,
            lineHeight = TypeScale.BodyLine,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun PrimaryActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            // (a11y) min-height, not fixed height: at large system font
            // scale the label grows past 48dp and a fixed height clips it.
            .heightIn(min = ButtonHeight.Medium),
        shape = Radius.XLargeShape,  // 22dp, not the off-token 14dp literal: buttons join the large-radius family with the 28dp cards (better-ui, converge onto the token set; 12dp would be an invisible -2dp step),
        colors = ButtonDefaults.buttonColors(
            // P1 open finding: white on Primary (0xFF0F9D6E) is only 3.46:1.
            // PrimaryStrong (0xFF0B7F59) is 5.01:1; dark 0xFF2CC488 vs the
            // dark on-primary ink is 7.59:1.
            containerColor = PrimaryStrong,
            contentColor = AccentContentColor,
        ),
    ) {
        Text(uiText(text), fontWeight = FontWeight.SemiBold, fontSize = TypeScale.Body)
    }
}

@Composable
internal fun OutlinedActionButton(
    text: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            // (a11y) min-height, not fixed height: at large system font
            // scale the label grows past 48dp and a fixed height clips it.
            .heightIn(min = ButtonHeight.Medium),
        shape = Radius.XLargeShape,  // 22dp, not the off-token 14dp literal: buttons join the large-radius family with the 28dp cards (better-ui, converge onto the token set; 12dp would be an invisible -2dp step),
        colors = ButtonDefaults.buttonColors(
            containerColor = ControlSurfaceStrongColor,
            contentColor = TextPrimary,
            disabledContainerColor = ControlSurfaceColor,
            disabledContentColor = TextSecondary,
        ),
    ) {
        Text(uiText(text), fontWeight = FontWeight.SemiBold, fontSize = TypeScale.Body)
    }
}

@Composable
internal fun StatusPill(
    text: String,
    color: Color,
    background: Color,
    compact: Boolean = false,
) {
    Text(
        text = uiText(text),
        color = color,
        fontSize = TypeScale.Tiny,
        lineHeight = TypeScale.TinyLine,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        // Tabular digits (better-typography, "Tabular numbers on
        // changing values"): pill values are numeric and re-render
        // (counts, latencies), and proportional digits jitter width.
        style = TextStyle(fontFeatureSettings = "tnum"),
        modifier = Modifier
            .clip(CircleShape)
            .background(background)
            .padding(horizontal = if (compact) Spacing.Medium else 10.dp, vertical = if (compact) 3.dp else 5.dp),
    )
}

@Composable
internal fun OutlinedActionChip(
    text: String,
    compact: Boolean = false,
) {
    Text(
        text = uiText(text),
        color = TextPrimary,
        fontWeight = FontWeight.Medium,
        fontSize = if (compact) TypeScale.Tiny else TypeScale.Meta,
        lineHeight = if (compact) TypeScale.TinyLine else TypeScale.MetaLine,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .clip(CircleShape)
            .background(ControlSurfaceColor)
            .padding(horizontal = if (compact) Spacing.Medium else Spacing.Large, vertical = if (compact) 3.dp else Spacing.Small),
    )
}

@Composable
internal fun DetectActionChip(
    text: String,
    accent: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.16f))
            .heightIn(min = TouchTarget.Min)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = uiText(text),
            color = accent,
            fontWeight = FontWeight.Bold,
            fontSize = TypeScale.Meta,
            lineHeight = TypeScale.MetaLine,
        )
    }
}

@Composable
internal fun TogglePill(
    checked: Boolean,
    onClick: (() -> Unit)? = null,
) {
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 0.dp,
        animationSpec = motionSpec(MotionDuration.Icon),
        label = "toggle-thumb-offset",
    )
    // The 51x31dp visual is kept; the 48dp hit area is the outer Box, so the
    // pill stays the same size while the touch target meets the minimum.
    // The clickable (with the Switch role) lives on the outer Box, not on
    // the pill: it used to sit on the 51x31dp pill itself, so the real
    // target was 31dp tall despite the outer 48dp Box (WCAG 2.5.8).
    // (The label is computed here: semantics {} is not a @Composable scope,
    // so it cannot call uiText itself.)
    val stateLabel = uiText(if (checked) "开" else "关", if (checked) "On" else "Off", if (checked) "Вкл." else "Выкл.")
    Box(
        modifier = Modifier
            .size(TouchTarget.Min)
            .then(
                if (onClick != null) {
                    Modifier
                        .semantics { stateDescription = stateLabel }
                        .clickable(role = Role.Switch, onClick = { onClick?.invoke() })
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(51.dp)
                .height(31.dp)
                .clip(CircleShape)
                .background(if (checked) Primary else ControlSurfaceTrackColor)
                .padding(2.dp),
        ) {
            Box(
                modifier = Modifier
                    // P4-W1: thumbOffset is an animateDpAsState value; the
                    // old .padding(start = value) read it in Composition
                    // and recomposed the pill on every frame of the 200ms
                    // toggle. The offset lambda reads it in the Layout
                    // phase only. Same geometry: the 27.dp thumb sits at
                    // x=0 unchecked and x=20.dp checked inside the 47.dp
                    // content width (51.dp pill minus 2.dp padding).
                    .offset { IntOffset(thumbOffset.toPx().roundToInt(), 0) }
                    .size(27.dp)
                    .clip(CircleShape)
                    .background(Color.White),
            )
        }
    }
}

@Composable
internal fun GlassBadge(
    icon: ImageVector,
    modifier: Modifier,
    innerPadding: Dp,
    gradient: Brush = Brush.linearGradient(listOf(Primary.copy(alpha = 0.18f), Primary.copy(alpha = 0.08f))),
) {
    Box(
        modifier = modifier
            .clip(Radius.SmallShape)
            .background(gradient)
            .border(1.dp, ControlSurfaceColor, Radius.SmallShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = Primary,
            modifier = Modifier.size(innerPadding),
        )
    }
}

@Composable
internal fun MiniIcon(icon: ImageVector) {
    RowIcon(icon = icon)
}

/** Small red "something new here" dot. */
@Composable
internal fun RedDot(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(9.dp)
            .clip(CircleShape)
            .background(Error),
    )
}

@Composable
internal fun IconButtonCard(
    icon: ImageVector,
    onClick: () -> Unit,
    tint: Color = TextPrimary,
    background: Color = SurfaceTone,
    borderColor: Color = Color.Transparent,
    /** TalkBack name; null only when adjacent text already names the action. */
    contentDescription: String? = null,
    enabled: Boolean = true,
    /** Long-press action; null = tap-only. (F7: the nodes top-bar
     * download button long-presses into the speed-test settings.) */
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
) {
    // 48dp hit area around the 38dp visual circle; background and border
    // stay on the 38dp circle so the visual is unchanged. A disabled
    // button dims its tint like CompactIconAction (0.35 alpha).
    Box(
        modifier = Modifier
            .size(TouchTarget.Min)
            .clip(CircleShape)
            .then(
                if (onLongClick != null) {
                    Modifier.combinedClickable(
                        enabled = enabled,
                        onClick = onClick,
                        onLongClick = onLongClick,
                        onLongClickLabel = onLongClickLabel,
                    )
                } else {
                    Modifier.clickable(enabled = enabled, onClick = onClick)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(background)
                .border(1.dp, borderColor, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = contentDescription,
                tint = if (enabled) tint else tint.copy(alpha = 0.35f),
                modifier = Modifier.size(21.dp),
            )
        }
    }
}

@Composable
internal fun CompactIconAction(
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
    enabled: Boolean = true,
    /** TalkBack name; null only when adjacent text already names the action. */
    contentDescription: String? = null,
) {
    // 48dp hit area around the 34dp visual.
    Box(
        modifier = Modifier
            .size(TouchTarget.Min)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = if (enabled) tint else tint.copy(alpha = tint.alpha * 0.35f),
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
internal fun FloatingTag(
    text: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(Radius.LargeShape)
            .background(SurfaceBright.copy(alpha = 0.92f))
            .padding(horizontal = Spacing.Large, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
    ) {
        Icon(icon, contentDescription = null, tint = Primary, modifier = Modifier.size(18.dp))
        Text(text, color = TextPrimary, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun SmallPill(
    text: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(ControlSurfaceColor)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
    ) {
        Icon(icon, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(16.dp))
        Text(
            text = uiText(text),
            color = TextSecondary,
            fontSize = TypeScale.Meta,
            lineHeight = TypeScale.MetaLine,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
internal fun ScreenHeader(
    title: String,
    subtitle: String,
    align: TextAlign = TextAlign.Start,
) {
    Column(modifier = Modifier.padding(horizontal = Spacing.XSmall)) {
        Text(
            text = uiText(title),
            fontSize = TypeScale.SectionTitle,
            lineHeight = TypeScale.SectionTitleLine,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
            textAlign = align,
            modifier = Modifier.fillMaxWidth(),
        )
        if (subtitle.isNotBlank()) {
            Text(
                text = uiText(subtitle),
                color = TextSecondary,
                fontSize = TypeScale.Meta,
                lineHeight = TypeScale.MetaLine,
                textAlign = align,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Spacing.XSmall),
            )
        }
    }
}

@Composable
internal fun Eyebrow(text: String) {
    Text(
        text = uiText(text),
        color = TextSecondary,
        fontSize = TypeScale.Tiny,
        lineHeight = TypeScale.TinyLine,
        fontWeight = FontWeight.Medium,
    )
}

@Composable
internal fun InfoMini(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
) {
    Column(modifier = modifier) {
        Eyebrow(label)
        Text(
            text = value,
            fontSize = TypeScale.Body,
            lineHeight = TypeScale.BodyLine,
            fontWeight = FontWeight.SemiBold,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@Composable
internal fun TwoColumnInfoGrid(
    items: List<Pair<String, String>>,
    compact: Boolean = false,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.Large)) {
        items.chunked(2).forEach { rowItems ->
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.Large)) {
                rowItems.forEach { (label, value) ->
                    InfoMini(label = label, value = value, modifier = Modifier.weight(1f))
                }
                if (rowItems.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

