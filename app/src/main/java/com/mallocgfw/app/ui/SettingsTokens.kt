package com.mallocgfw.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.mallocgfw.app.ui.theme.Background
import com.mallocgfw.app.ui.theme.Error
import com.mallocgfw.app.ui.theme.Primary
import com.mallocgfw.app.ui.theme.Surface
import com.mallocgfw.app.ui.theme.TextPrimary
import com.mallocgfw.app.ui.theme.TextSecondary

/**
 * 设置域 token 层：苹果分组列表（iOS grouped list）语义到本仓既有语义
 * 令牌的映射层。设置页只引用本层，不直接拼色值/尺寸字面量。
 *
 * 颜色全部走既有语义 getter，随系统明暗自动切换，本文件不硬编码任何
 * 色值——对应 Apple HIG color.md 的语义色口径（用语义色而非固定色，
 * 让系统在明暗模式下解析），以及 dark-mode.md 的口径：外观跟随系统，
 * 不做应用内外观切换开关。
 *
 * 字号阶梯对齐 HIG typography：正文 17sp、系统最小可读 11sp；本层
 * 行标题取 17sp，分组头/脚注取 13sp，是本层出现的最小字号。
 */
internal object SettingsTokens {
    // ---- 颜色：苹果分组列表语义 -> 本仓语义 getter ----
    /** 分组列表页底，对应 iOS systemGroupedBackground。 */
    val PageBackground: Color get() = Background
    /** 分组卡面。 */
    val GroupSurface: Color get() = Surface
    val Label: Color get() = TextPrimary
    val SecondaryLabel: Color get() = TextSecondary
    val Separator: Color get() = DividerColor
    val Accent: Color get() = Primary
    val Destructive: Color get() = Error
    val ActionSurface: Color get() = ControlSurfaceColor
    val OnAccent: Color get() = AccentContentColor

    // ---- 尺寸 ----
    /** 分组卡圆角：8dp，项目方角体系。 */
    val GroupRadius: Dp = Radius.Medium
    val PageMargin: Dp = Spacing.PageMargin
    val SectionGap: Dp = Spacing.SectionGap
    val GroupHeaderGap: Dp = Spacing.Small
    val RowHorizontalPadding: Dp = Spacing.XLarge

    // ---- 字号 ----
    /** 分组头：13sp。 */
    val HeaderSize: TextUnit = TypeScale.Meta
    val HeaderLine: TextUnit = TypeScale.MetaLine
    /** 行标题：17sp。 */
    val RowTitleSize: TextUnit = TypeScale.CardTitle
    val RowTitleLine: TextUnit = TypeScale.CardTitleLine
    /** 行副标题：15sp。 */
    val RowSubtitleSize: TextUnit = TypeScale.Body
    val RowSubtitleLine: TextUnit = TypeScale.BodyLine
    /** 脚注：13sp。 */
    val FootnoteSize: TextUnit = TypeScale.Meta
    val FootnoteLine: TextUnit = TypeScale.MetaLine

    /** 图标徽章边长，与 CommonComponents 的 RowIconBoxSize 同值。 */
    val IconBadge: Dp = 30.dp
    /** 标准动作按钮高：48dp。 */
    val ActionButtonHeight: Dp = ButtonHeight.Medium
    /** 最小触控目标：48dp。 */
    val TouchMin: Dp = TouchTarget.Min
}
