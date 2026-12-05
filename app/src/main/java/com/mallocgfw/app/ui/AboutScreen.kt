package com.mallocgfw.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mallocgfw.app.ui.theme.TextPrimary
import com.mallocgfw.app.ui.theme.TextSecondary

private const val PROJECT_URL = "https://github.com/mallocfeng/PurpleBear"
private const val ISSUES_URL = "$PROJECT_URL/issues"

/** Settings → About: who we are, which version this is, and where the source lives. */
@Composable
internal fun AboutScreen(
    padding: PaddingValues,
    appVersion: String,
    coreVersion: String?,
    systemVersion: String,
    updateBadge: Boolean,
    onBack: () -> Unit,
    onOpenUpdates: () -> Unit,
    onOpenLicenses: () -> Unit,
    onOpenFailed: () -> Unit,
    /** b4: fired when the hero is tapped five times within a second (FlClash about.dart _DeveloperModeDetector). */
    onDeveloperModeEnabled: () -> Unit = {},
) {
    val uriHandler = LocalUriHandler.current
    fun open(url: String) {
        runCatching { uriHandler.openUri(url) }.onFailure { onOpenFailed() }
    }
    // b4: the hidden developer-mode gesture — five hero taps inside one
    // second, exactly FlClash's window (about.dart: _DeveloperModeDetector
    // counts taps while the gap stays under 1s, enables at five).
    var developerTapCount by remember { mutableStateOf(0) }
    var lastDeveloperTapMs by remember { mutableStateOf(0L) }
    fun onHeroTap() {
        val now = System.currentTimeMillis()
        developerTapCount = if (now - lastDeveloperTapMs < 1000) developerTapCount + 1 else 1
        lastDeveloperTapMs = now
        if (developerTapCount >= 5) {
            developerTapCount = 0
            onDeveloperModeEnabled()
        }
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        state = rememberRetainedLazyListState(),
        contentPadding = screenPadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.XLarge),
    ) {
        item {
            AppTopBar(title = uiText("关于", "About", "О приложении"), onBack = onBack)
        }
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // b4: the whole hero is the tap target (logo + name +
                    // version), no ripple — it is a hidden gesture, not a
                    // visible button.
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onHeroTap() }
                    .padding(vertical = Spacing.Large),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.Small),
            ) {
                BrandLogo(size = 84.dp)
                Text(
                    text = APP_BRAND_NAME,
                    color = TextPrimary,
                    fontSize = TypeScale.SectionTitle,
                    lineHeight = TypeScale.SectionTitleLine,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = Spacing.Large),
                )
                Text(
                    text = uiText("版本 $appVersion", "Version $appVersion", "Версия $appVersion"),
                    color = TextSecondary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = uiText(
                        "Android 节点优选客户端",
                        "Node picking for Android",
                        "Выбор узлов для Android",
                    ),
                    color = TextSecondary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        item {
            GroupedCard {
                ListRow(
                    title = uiText("检查更新", "Check for updates", "Проверить обновления"),
                    value = if (updateBadge) uiText("有新版本", "New version", "Есть новая версия") else null,
                    icon = Icons.Rounded.SystemUpdate,
                    onClick = onOpenUpdates,
                    badge = updateBadge,
                )
                GroupDivider(startIndent = 58.dp)
                ListRow(
                    title = uiText("上游项目", "Upstream project", "Исходный проект"),
                    value = "GitHub",
                    icon = Icons.Rounded.Code,
                    onClick = { open(PROJECT_URL) },
                )
                GroupDivider(startIndent = 58.dp)
                ListRow(
                    title = uiText("问题反馈", "Report a problem", "Сообщить о проблеме"),
                    value = "Issues",
                    icon = Icons.Rounded.BugReport,
                    onClick = { open(ISSUES_URL) },
                )
                GroupDivider(startIndent = 58.dp)
                ListRow(
                    title = uiText("开源许可", "Open-source licenses", "Лицензии"),
                    icon = Icons.Rounded.Description,
                    onClick = onOpenLicenses,
                )
            }
        }
        item {
            Text(
                text = buildString {
                    append((coreVersion ?: "Xray").trim())
                    append(" · ")
                    append(systemVersion)
                    append('\n')
                    append(uiText("基于 PurpleBear（MIT 许可证）二次开发", "Built on PurpleBear (MIT Licence)", "На основе PurpleBear (лицензия MIT)"))
                },
                color = TextSecondary,
                fontSize = TypeScale.Tiny,
                lineHeight = TypeScale.TinyLine,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Spacing.Medium),
            )
        }
    }
}
