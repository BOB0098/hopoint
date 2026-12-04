package com.mallocgfw.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mallocgfw.app.model.AppLogLevel
import com.mallocgfw.app.ui.theme.Primary
import com.mallocgfw.app.ui.theme.TextSecondary

/**
 * Settings → 高级 → 诊断 → 开发者模式 (b4).
 *
 * FlClash's developer page (tools.dart:260) holds a mode switch plus test
 * actions (message test, 1000 log lines, crash the core, download test,
 * clear data). Hopoint takes only the skeleton: the mode switch and the
 * log-level selector. No test actions — crashing the core, writing junk
 * logs or wiping data is outside "a switch + gated entries", and the log
 * level is here because b4 takes it over from a1's "记录请求" switch (see
 * below).
 *
 * Log level ownership: [AppLogLevel] is the single value behind both this
 * selector and the Request Log screen's "记录请求" switch — Info and Debug
 * both record request destinations ([AppLogManager.recordsAccessLog]), so
 * the switch reads ON for either, and turning it off sets Warning. This
 * screen is the only place that can pick Debug, and the only place that
 * can pick a level without opening the Request Log screen.
 */
@Composable
internal fun DeveloperScreen(
    padding: PaddingValues,
    developerMode: Boolean,
    logLevel: AppLogLevel,
    onBack: () -> Unit,
    onToggleDeveloperMode: (Boolean) -> Unit,
    onSelectLogLevel: (AppLogLevel) -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        state = rememberRetainedLazyListState(),
        contentPadding = screenPadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.SectionGap),
    ) {
        item(key = "developer-topbar") {
            AppTopBar(
                title = uiText("开发者模式", "Developer mode", "Режим разработчика"),
                subtitle = uiText("调试入口", "Debug entry", "Отладка"),
                onBack = onBack,
            )
        }
        item(key = "developer-mode") {
            GroupedCard {
                ListRow(
                    title = uiText("开发者模式", "Developer mode", "Режим разработчика"),
                    subtitle = uiText(
                        "开启后，高级设置里出现系统诊断、运行时预览与开发者入口；关闭后它们再次隐藏。自定义配置不受开发者模式影响。",
                        "When on, the Advanced page shows the system diagnostics, runtime preview and developer entries; when off they hide again. Custom config is not affected by developer mode.",
                        "Когда включено, на странице «Дополнительно» появляются системная диагностика, предпросмотр и запись для разработчиков; при отключении они снова скрываются. Пользовательская конфигурация от режима разработчика не зависит.",
                    ),
                    showChevron = false,
                    trailing = {
                        TogglePill(
                            checked = developerMode,
                            onClick = { onToggleDeveloperMode(!developerMode) },
                        )
                    },
                    onClick = { onToggleDeveloperMode(!developerMode) },
                )
            }
        }
        item(key = "developer-log-level") {
            // The log level is one value shared with the Request Log
            // screen: Warning = no request recording, Info/Debug = it
            // records. Picking a level reconnects once if connected, the
            // same as the "记录请求" switch (see updateLogLevel).
            SettingsGroup(title = uiText("日志级别", "Log level", "Уровень журнала"), contentPadding = SettingsRowGroupPadding) {
                ListRow(
                    title = "Warning",
                    subtitle = uiText("只记警告与错误；请求日志关闭。", "Warnings and errors only; request logging off.", "Только предупреждения и ошибки; журнал запросов выключен."),
                    showChevron = false,
                    trailing = if (logLevel == AppLogLevel.Warning) {
                        { Icon(Icons.Rounded.Check, contentDescription = null, tint = Primary) }
                    } else {
                        null
                    },
                    onClick = { onSelectLogLevel(AppLogLevel.Warning) },
                )
                GroupDivider(startIndent = 0.dp)
                ListRow(
                    title = "Info",
                    subtitle = uiText("额外记录每次请求的去向；请求日志的来源。", "Also records where each request went; the Request Log's source.", "Также записывает, куда ушёл каждый запрос; источник журнала запросов."),
                    showChevron = false,
                    trailing = if (logLevel == AppLogLevel.Info) {
                        { Icon(Icons.Rounded.Check, contentDescription = null, tint = Primary) }
                    } else {
                        null
                    },
                    onClick = { onSelectLogLevel(AppLogLevel.Info) },
                )
                GroupDivider(startIndent = 0.dp)
                ListRow(
                    title = "Debug",
                    subtitle = uiText("最详细，含核心调试信息；请求日志同样开启。", "Most verbose, including core debug output; request logging on too.", "Самый подробный, включая отладку ядра; журнал запросов также включён."),
                    showChevron = false,
                    trailing = if (logLevel == AppLogLevel.Debug) {
                        { Icon(Icons.Rounded.Check, contentDescription = null, tint = Primary) }
                    } else {
                        null
                    },
                    onClick = { onSelectLogLevel(AppLogLevel.Debug) },
                )
            }
        }
        item(key = "developer-log-note") {
            Text(
                text = uiText(
                    "切换级别后，如已连接会重连一次，下次连接时生效。",
                    "Switching levels reconnects once if connected, and applies from the next connection otherwise.",
                    "Смена уровня переподключает VPN, если он активен, иначе вступит в силу со следующего подключения.",
                ),
                color = TextSecondary,
                fontSize = TypeScale.Meta,
                lineHeight = TypeScale.MetaLine,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
