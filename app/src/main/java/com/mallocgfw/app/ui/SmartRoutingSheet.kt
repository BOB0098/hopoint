package com.mallocgfw.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mallocgfw.app.model.AppDnsMode
import com.mallocgfw.app.model.AppGeoRoutingRegion
import com.mallocgfw.app.model.RuleSourceItem
import com.mallocgfw.app.model.RuleSourceManager
import com.mallocgfw.app.model.SmartRouting
import com.mallocgfw.app.ui.theme.TextPrimary
import com.mallocgfw.app.ui.theme.TextSecondary

/**
 * Smart Routing sheet (TOP-1; OneXray's switch set, opened from the home
 * quick-settings sheet): three plain-language switches, each writing to
 * Hopoint's existing rule system, plus a read-only preview of the rules
 * they generate. No switch here is simulated: flipping one calls the same
 * [toggleRuleSourceEnabled] / DNS path the Rules and Settings pages use,
 * and the preview is derived from the same state the switches show (see
 * [SmartRouting]), so it stays truthful if the user changed the same
 * sources in the Rules page.
 *
 * Manual rule editing stays available: "手动编辑规则" opens the Rules page,
 * where the two built-in sources the switches control are listed by name.
 * The switches never touch user-added sources, and turning them all off
 * leaves no Smart Routing rules active.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SmartRoutingSheet(
    sources: List<RuleSourceItem>,
    dnsMode: AppDnsMode,
    region: AppGeoRoutingRegion,
    globalMode: Boolean,
    onToggleRuleSource: (String) -> Unit,
    onSetDnsDirect: (Boolean) -> Unit,
    onOpenRules: () -> Unit,
    onDismiss: () -> Unit,
) {
    val state = SmartRouting.stateOf(sources, dnsMode)
    val preview = SmartRouting.preview(state, region, globalMode)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ModalSurfaceColor,
        scrimColor = ModalScrimColor,
        shape = RoundedCornerShape(topStart = Radius.XXLarge, topEnd = Radius.XXLarge),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(start = Spacing.XXLarge, end = Spacing.XXLarge, top = Spacing.Medium, bottom = Spacing.XXLarge),
            verticalArrangement = Arrangement.spacedBy(Spacing.Large),
        ) {
            Column(
                modifier = Modifier.padding(start = Spacing.XSmall, bottom = Spacing.Small),
                verticalArrangement = Arrangement.spacedBy(Spacing.XSmall),
            ) {
                Text(
                    text = uiText("智能路由", "Smart routing", "Умная маршрутизация"),
                    color = TextPrimary,
                    fontSize = TypeScale.SectionTitle,
                    lineHeight = TypeScale.SectionTitleLine,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = uiText(
                        "几个开关代替规则编辑器：打开就有分流，不用自己写规则。",
                        "A few switches instead of a rule editor: turn one on and traffic splits, no rules to write.",
                        "Несколько переключателей вместо редактора правил: включил — и трафик разделился.",
                    ),
                    color = TextSecondary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                )
            }
            val domesticTitle = SmartRouting.domesticTitle(region)
            val domesticSubtitle = SmartRouting.domesticSubtitle(region)
            SettingToggleRow(
                title = uiText(domesticTitle.first, domesticTitle.second, domesticTitle.third),
                subtitle = uiText(domesticSubtitle.first, domesticSubtitle.second, domesticSubtitle.third),
                checked = state.domesticDirect,
                onToggle = { onToggleRuleSource(RuleSourceManager.HOME_SITES_ID) },
            )
            val adsSubtitle = SmartRouting.adsSubtitle()
            SettingToggleRow(
                title = uiText("广告拦截", "Block ads", "Блокировка рекламы"),
                subtitle = uiText(adsSubtitle.first, adsSubtitle.second, adsSubtitle.third),
                checked = state.adsBlocked,
                onToggle = { onToggleRuleSource(RuleSourceManager.ADS_RULE_ID) },
            )
            SettingToggleRow(
                title = uiText("DNS 直连", "Direct DNS", "DNS напрямую"),
                subtitle = if (state.dnsCustom) {
                    uiText(
                        "正在用自定义 DNS，在设置里改。",
                        "Using a custom DNS server; change it in Settings.",
                        "Используется свой DNS-сервер; изменить можно в настройках.",
                    )
                } else {
                    uiText(
                        "DNS 查询不走代理，直接解析。",
                        "DNS queries go direct, not through the proxy.",
                        "DNS-запросы идут напрямую, без прокси.",
                    )
                },
                checked = state.dnsDirect,
                onToggle = { onSetDnsDirect(!state.dnsDirect) },
                // A custom DNS server is the user's explicit choice in
                // Settings; the switch shows on (custom DNS goes direct)
                // but cannot flip it away from here.
                enabled = !state.dnsCustom,
            )
            GroupDivider()
            SectionLabel(uiText("生效规则预览", "Rules in effect", "Действующие правила"))
            preview.dormantNote?.let { note ->
                Text(
                    text = uiText(note.first, note.second, note.third),
                    color = TextSecondary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                )
            }
            if (preview.switchLines.isEmpty()) {
                Text(
                    text = uiText(
                        "没有开关打开。",
                        "No switches on.",
                        "Ничего не включено.",
                    ),
                    color = TextSecondary,
                    fontSize = TypeScale.Body,
                    lineHeight = TypeScale.BodyLine,
                )
            } else {
                preview.switchLines.forEach { line ->
                    Text(
                        text = uiText(line.zh, line.en, line.ru),
                        color = TextPrimary,
                        fontSize = TypeScale.Body,
                        lineHeight = TypeScale.BodyLine,
                    )
                }
            }
            SectionLabel(uiText("始终生效", "Always on", "Всегда включено"))
            preview.alwaysOnLines.forEach { line ->
                Text(
                    text = uiText(line.zh, line.en, line.ru),
                    color = TextPrimary,
                    fontSize = TypeScale.Body,
                    lineHeight = TypeScale.BodyLine,
                )
            }
            GroupDivider()
            SettingNavRow(
                title = uiText("手动编辑规则", "Edit rules manually", "Редактировать правила вручную"),
                subtitle = uiText(
                    "在规则页里写自己的规则，和开关不冲突。",
                    "Write your own rules on the Rules page; they live alongside the switches.",
                    "Свои правила — на странице правил; они не конфликтуют с переключателями.",
                ),
                onClick = onOpenRules,
            )
            Text(
                text = uiText(
                    "规则开关在重新连接后生效；DNS 改动会立即重连一次。",
                    "Rule switches apply after reconnecting; a DNS change reconnects right away.",
                    "Переключатели правил вступят в силу после переподключения; смена DNS переподключает сразу.",
                ),
                color = TextSecondary,
                fontSize = TypeScale.Meta,
                lineHeight = TypeScale.MetaLine,
            )
        }
    }
}
