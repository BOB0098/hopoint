package com.mallocgfw.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mallocgfw.app.model.AppSettings
import com.mallocgfw.app.model.ConfigSource
import com.mallocgfw.app.model.CustomConfig
import com.mallocgfw.app.ui.theme.Error
import com.mallocgfw.app.ui.theme.Success
import com.mallocgfw.app.ui.theme.TextPrimary
import com.mallocgfw.app.ui.theme.TextSecondary
import com.mallocgfw.app.xray.ConfigPreview
import com.mallocgfw.app.xray.PreviewOrigin
import com.mallocgfw.app.xray.XrayCoreManager

/**
 * T3-4 (2026-12-05): whether the custom-config editor has unsaved changes.
 * Pure decision — no state, no I/O — so the unit test pins it.
 */
internal fun isCustomConfigDirty(text: String, enabled: Boolean, settings: AppSettings): Boolean {
    return text != settings.customConfigText || enabled != settings.customConfigEnabled
}

/**
 * Hand-written full Xray config (a4, FlClash custom profile): the user writes
 * the whole config; enabling requires [CustomConfig.validate] to pass, and
 * the core falls back to the generated config when it rejects the text at
 * apply time. "恢复生成配置" disables custom mode at once (the hand-written
 * text is kept, so it can be fixed and re-enabled) and reconnects a running
 * VPN so the generated config takes effect immediately.
 */
@Composable
internal fun CustomConfigScreen(
    padding: PaddingValues,
    settings: AppSettings,
    connected: Boolean,
    onBack: () -> Unit,
    /** Returns the save outcome: the refusal reason (null when the save landed) and whether a reconnect actually started (D8 — the "正在重连" copy is decided by this, not by `connected && affectsTunnel` alone). */
    onSave: (String, Boolean) -> CustomConfigSaveOutcome,
    /** Returns true when restoring actually started a reconnect (D8). */
    onRestoreGenerated: () -> Boolean,
) {
    var text by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(settings.customConfigText))
    }
    var enabled by rememberSaveable { mutableStateOf(settings.customConfigEnabled) }
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    var messageIsError by rememberSaveable { mutableStateOf(false) }
    val check = CustomConfig.validate(text.text)
    // uiText is @Composable: read the strings here, not inside onClick.
    val savedMessage = uiText("已保存。", "Saved.", "Сохранено.")
    val savedReconnectingMessage = uiText("已保存，正在重连 VPN…", "Saved. Reconnecting VPN…", "Сохранено. Переподключение VPN…")
    val savedDeferredMessage = uiText("已保存，下次连接时生效。", "Saved. Takes effect on the next connection.", "Сохранено. Вступит в силу при следующем подключении.")
    val restoredMessage = uiText("已恢复生成配置，手写内容已保留。", "Generated config restored. Your hand-written text is kept.", "Сгенерированная конфигурация восстановлена. Ваш текст сохранён.")
    val restoredReconnectingMessage = uiText("已恢复生成配置，正在重连 VPN…", "Generated config restored. Reconnecting VPN…", "Сгенерированная конфигурация восстановлена. Переподключение VPN…")

    val isDirty = isCustomConfigDirty(text.text, enabled, settings)
    // T3-4: back used to drop unsaved edits silently. Like the rule editor
    // (exitAttempt), leaving auto-saves when the text is valid; an invalid
    // config that is enabled stays on screen with the error, and the discard
    // button below offers the explicit way out. (An invalid config that is
    // disabled still saves — it is kept, not run.)
    fun exitAttempt() {
        if (!isDirty) {
            onBack()
            return
        }
        val outcome = onSave(text.text, enabled)
        if (outcome.error != null) {
            message = outcome.error
            messageIsError = true
        } else {
            onBack()
        }
    }
    BackHandler { exitAttempt() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(Spacing.SectionGap),
    ) {
        AppTopBar(title = uiText("自定义配置", "Custom config", "Пользовательская конфигурация"), onBack = { exitAttempt() })
        SettingsGroup(title = null, contentPadding = SettingsRowGroupPadding) {
            SettingToggleRow(
                title = uiText("启用自定义配置", "Use custom config", "Использовать свою конфигурацию"),
                subtitle = uiText("开启后，核心使用下面这份手写配置，不再使用自动生成的配置。", "When on, the core runs the hand-written config below instead of the generated one.", "Когда включено, ядро использует написанную ниже конфигурацию вместо сгенерированной."),
                checked = enabled,
                onToggle = {
                    enabled = !enabled
                    message = null
                },
            )
        }
        NoteBox(
            text = uiText(
                "手写配置会完全替代自动生成的配置。须包含一个 protocol 为 tun 的入站；测速与本地代理还依赖 app-socks-in 与 speedtest-http-in 入站，缺了它们 VPN 能连、测速不可用。",
                "A hand-written config fully replaces the generated one. It must contain a tun inbound; speed tests and the local proxy also need the app-socks-in and speedtest-http-in inbounds — without them the VPN connects but speed tests don't work.",
                "Своя конфигурация полностью заменяет сгенерированную. Нужен входящий с protocol tun; для тестов скорости и локального прокси нужны также app-socks-in и speedtest-http-in — без них VPN подключится, но тесты скорости не работают.",
            ),
        )
        OutlinedTextField(
            value = text,
            onValueChange = {
                text = it
                message = null
            },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            textStyle = TextStyle(
                fontFamily = FontFamily.Monospace,
                fontSize = TypeScale.Meta,
                lineHeight = 19.sp,
                color = TextPrimary,
            ),
            placeholder = {
                Text(
                    text = uiText("粘贴完整的 Xray JSON 配置……", "Paste the full Xray JSON config…", "Вставьте полную JSON-конфигурацию Xray…"),
                    fontFamily = FontFamily.Monospace,
                    fontSize = TypeScale.Meta,
                    color = TextSecondary,
                )
            },
            shape = Radius.MediumShape,
            colors = ruleFieldColors(),
            singleLine = false,
            maxLines = Int.MAX_VALUE,
        )
        when (check) {
            is CustomConfig.Check.Valid -> Text(
                text = uiText(
                    "校验通过：${check.inbounds} 个入站 / ${check.outbounds} 个出站。",
                    "Valid: ${check.inbounds} inbounds / ${check.outbounds} outbounds.",
                    "Проверка пройдена: входящих ${check.inbounds} / исходящих ${check.outbounds}.",
                ),
                color = Success,
                fontSize = TypeScale.Meta,
                lineHeight = TypeScale.MetaLine,
            )
            is CustomConfig.Check.Invalid -> Text(
                text = check.reason,
                color = Error,
                fontSize = TypeScale.Meta,
                lineHeight = TypeScale.MetaLine,
            )
        }
        message?.let {
            Text(
                text = it,
                color = if (messageIsError) Error else TextSecondary,
                fontSize = TypeScale.Meta,
                lineHeight = TypeScale.MetaLine,
            )
        }
        // T3-4: the error only appears when a save (or an exit auto-save)
        // failed on invalid content; "放弃修改" next to it is the explicit
        // way out — nothing is silently discarded.
        if (messageIsError) {
            TextAction(
                text = uiText("放弃修改并返回", "Discard changes and go back", "Отменить изменения и выйти"),
                onClick = onBack,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.Large),
        ) {
            TextAction(
                text = uiText("保存", "Save", "Сохранить"),
                onClick = {
                    val outcome = onSave(text.text, enabled)
                    if (outcome.error != null) {
                        message = outcome.error
                        messageIsError = true
                    } else {
                        val affectsTunnel = enabled != settings.customConfigEnabled ||
                            (enabled && text.text != settings.customConfigText)
                        // D8: "正在重连" only when a reconnect really
                        // started; connected-but-nothing-to-reconnect-to
                        // says the change waits for the next connect.
                        message = when {
                            connected && affectsTunnel && outcome.reconnected -> savedReconnectingMessage
                            connected && affectsTunnel -> savedDeferredMessage
                            else -> savedMessage
                        }
                        messageIsError = false
                    }
                },
            )
            TextAction(
                text = uiText("恢复生成配置", "Restore generated config", "Вернуть сгенерированную"),
                onClick = {
                    // Always works: disables custom mode and saves at once,
                    // so the generated config is what runs next. The text
                    // is kept for fixing and re-enabling later.
                    val wasEnabled = settings.customConfigEnabled
                    val reconnected = onRestoreGenerated()
                    enabled = false
                    // D8: "正在重连" only when a reconnect really started.
                    message = if (connected && wasEnabled && reconnected) restoredReconnectingMessage else restoredMessage
                    messageIsError = false
                },
            )
        }
        Spacer(Modifier.height(Spacing.Large))
    }
}

/**
 * Runtime preview (a4, FlClash PreviewProfileView): a read-only view of the
 * effective Xray config — exactly what the core is running when connected,
 * the last config it ran after disconnect, or the config the next connect
 * will use when it never started. The source line says which (generated,
 * custom, or custom rejected and fallen back to generated). The core also
 * gets an `env` block injected (asset dir + tun fd); it is transport, not
 * config content, so the preview shows the config JSON itself.
 */
@Composable
internal fun ConfigPreviewScreen(
    padding: PaddingValues,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var preview by remember { mutableStateOf<ConfigPreview?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var copied by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        runCatching { XrayCoreManager.previewVpnConfig(context) }
            .onSuccess { preview = it }
            .onFailure { loadError = it.message }
        loaded = true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(Spacing.SectionGap),
    ) {
        AppTopBar(
            title = uiText("运行时预览", "Runtime preview", "Предпросмотр"),
            onBack = onBack,
            actions = {
                TextAction(
                    text = if (copied) uiText("已复制", "Copied", "Скопировано") else uiText("复制", "Copy", "Копировать"),
                    enabled = preview != null,
                    onClick = {
                        val json = preview?.json ?: return@TextAction
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("Hopoint", json))
                        copied = true
                    },
                )
            },
        )
        when {
            loadError != null -> Text(
                text = loadError?.takeIf { it.isNotBlank() }
                    ?: uiText("加载失败。", "Couldn't load the preview.", "Не удалось загрузить предпросмотр."),
                color = Error,
                fontSize = TypeScale.Meta,
                lineHeight = TypeScale.MetaLine,
            )
            preview == null && !loaded -> Text(
                text = uiText("正在生成预览…", "Building the preview…", "Сборка предпросмотра…"),
                color = TextSecondary,
                fontSize = TypeScale.Meta,
                lineHeight = TypeScale.MetaLine,
            )
            preview == null -> Text(
                text = uiText("还没有节点，导入订阅或添加节点后，这里会显示将要运行的配置。", "No nodes yet. Import a subscription or add a node and the config it will run shows up here.", "Пока нет узлов. Импортируйте подписку или добавьте узел — здесь появится конфигурация."),
                color = TextSecondary,
                fontSize = TypeScale.Meta,
                lineHeight = TypeScale.MetaLine,
            )
            else -> {
                val shown = preview!!
                SettingsGroup(title = null, contentPadding = SettingsRowGroupPadding) {
                    SettingInfoRow(
                        title = when (shown.source) {
                            ConfigSource.Generated -> uiText("生成配置", "Generated config", "Сгенерированная конфигурация")
                            ConfigSource.Custom -> uiText("自定义配置", "Custom config", "Пользовательская конфигурация")
                            ConfigSource.CustomFallback -> uiText("生成配置（自定义配置已被核心拒绝）", "Generated config (custom config rejected by the core)", "Сгенерированная конфигурация (ядро отклонило пользовательскую)")
                            ConfigSource.OverrideFallback -> uiText("生成配置（配置覆写已被核心拒绝）", "Generated config (config override rejected by the core)", "Сгенерированная конфигурация (ядро отклонило переопределение)")
                        },
                        subtitle = when (shown.origin) {
                            PreviewOrigin.Running -> uiText("核心正在运行：下面就是实际运行的配置。", "The core is running: this is the config it is actually running.", "Ядро работает: это конфигурация, которую оно реально выполняет.")
                            PreviewOrigin.LastRun -> uiText("核心已断开：下面是上次运行的配置。", "The core is stopped: this is the config it last ran.", "Ядро остановлено: это конфигурация последнего запуска.")
                            PreviewOrigin.WouldBe -> uiText("尚未连接过：下面是下次连接时将使用的配置。", "Never connected: this is the config the next connection will use.", "Подключений ещё не было: это конфигурация следующего подключения.")
                        },
                    )
                }
                shown.note?.let { NoteBox(text = it) }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                ) {
                    SelectionContainer {
                        Text(
                            text = shown.json,
                            fontFamily = FontFamily.Monospace,
                            fontSize = TypeScale.Tiny,
                            lineHeight = 17.sp,
                            color = TextPrimary,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(Spacing.Large))
    }
}
