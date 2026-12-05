package com.mallocgfw.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.MonitorHeart
import com.mallocgfw.app.R
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.material.icons.rounded.ToggleOn
import com.mallocgfw.app.model.AppLanguage
import com.mallocgfw.app.model.DelayTestTimeoutOptionsSeconds
import com.mallocgfw.app.model.DelayTestUrlPresets
import com.mallocgfw.app.model.SpeedTestServers
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import com.mallocgfw.app.sync.isValidWebDavServerUrl
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mallocgfw.app.model.AppDnsMode
import com.mallocgfw.app.model.AppGeoRoutingRegion
import com.mallocgfw.app.model.DnsInput
import com.mallocgfw.app.ui.theme.Error
import com.mallocgfw.app.ui.theme.IsLightTheme
import com.mallocgfw.app.ui.theme.Primary
import com.mallocgfw.app.ui.theme.PrimaryStrong
import com.mallocgfw.app.ui.theme.SurfaceHigh
import com.mallocgfw.app.ui.theme.SurfaceLow
import com.mallocgfw.app.ui.theme.TextPrimary
import com.mallocgfw.app.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Frame shared by the settings choice dialogs: icon header, content, note, Cancel / Save. */
@Composable
internal fun ChoiceDialogFrame(
    icon: ImageVector,
    title: String,
    subtitle: String,
    note: String?,
    canSave: Boolean,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    saveText: String? = null,
    /** Null: a single full-width primary button. */
    dismissText: String? = "",
    /** Fill of the save button: [PrimaryStrong] normally, [Error] for destructive saves. */
    saveContainerColor: Color = PrimaryStrong,
    /**
     * What the Cancel button does, when it must differ from [onDismiss]
     * (e.g. the MCP approval dialog, where backing out of the dialog is not
     * the same as denying). Defaults to [onDismiss].
     */
    onDismissButton: (() -> Unit)? = null,
    /**
     * F7 (Hiddify HISTORY.md v5.9.9): long-press the header title to open
     * the related settings. Null = no long-press (every existing caller).
     * The header row merges its title + subtitle into one TalkBack node
     * when this is set, so the long-press is announced on the title.
     */
    onTitleLongClick: (() -> Unit)? = null,
    titleLongClickLabel: String? = null,
    content: @Composable () -> Unit,
) {
    // P3-C: one motion language for every dialog built on this frame
    // (all ChoiceDialogs, ConfirmDeleteDialog and
    // the AutoSelect pickers). Enter: fade + scale 0.97 -> 1 over
    // MotionDuration.Sheet with MotionEasing.Enter; exit: the same path
    // back over ~60% of the enter with MotionEasing.Exit. Both specs go
    // through motionSpec, so reduced motion collapses them to instant.
    // The exit runs before the callback fires — the frame stays mounted
    // for the ~210ms exit, mirroring OptionSheet's hide-then-report
    // close() — so a dismiss/save tapped twice, or back pressed
    // mid-exit, only ever fires its callback once. If the host removes
    // the dialog from outside (not through these callbacks) there is no
    // exit animation: the Dialog is unmounted, not dismissed.
    // Back and outside-tap already dismiss through Dialog's
    // onDismissRequest (DialogProperties defaults); focus return is the
    // platform Dialog window's own restoration, no manual plumbing.
    val reducedMotion = isReducedMotion()
    val dialogExitMs =
        MotionDuration.Sheet * MotionDuration.ExitRatioNumerator / MotionDuration.ExitRatioDenominator
    val dialogEnterSpec = motionSpec<Float>(MotionDuration.Sheet, MotionEasing.Enter)
    val dialogExitSpec = motionSpec<Float>(dialogExitMs, MotionEasing.Exit)
    var dialogVisible by remember { mutableStateOf(false) }
    var dialogExiting by remember { mutableStateOf(false) }
    val dialogScope = rememberCoroutineScope()
    val dialogAlpha by animateFloatAsState(
        targetValue = if (dialogVisible) 1f else 0f,
        animationSpec = if (dialogVisible) dialogEnterSpec else dialogExitSpec,
        label = "dialog-alpha",
    )
    val dialogScale by animateFloatAsState(
        targetValue = if (dialogVisible) 1f else 0.97f,
        animationSpec = if (dialogVisible) dialogEnterSpec else dialogExitSpec,
        label = "dialog-scale",
    )
    LaunchedEffect(Unit) { dialogVisible = true }
    fun exitThen(action: () -> Unit) {
        if (dialogExiting) return
        dialogExiting = true
        dialogVisible = false
        if (reducedMotion) {
            action()
        } else {
            dialogScope.launch {
                delay(dialogExitMs.toLong())
                action()
            }
        }
    }
    Dialog(onDismissRequest = { exitThen(onDismiss) }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.XXLarge)
                .imePadding()
                .graphicsLayer {
                    alpha = dialogAlpha
                    scaleX = dialogScale
                    scaleY = dialogScale
                },
            shape = Radius.XXLargeShape,
            color = SurfaceHigh,
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(start = Spacing.XXLarge, end = Spacing.XXLarge, top = Spacing.XLarge, bottom = Spacing.XXLarge),
            ) {
                Row(
                    modifier = if (onTitleLongClick != null) {
                        Modifier
                            .semantics(mergeDescendants = true) {}
                            .combinedClickable(
                                onClick = {},
                                onLongClick = onTitleLongClick,
                                onLongClickLabel = titleLongClickLabel,
                            )
                    } else {
                        Modifier
                    },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.Large),
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(Radius.MediumShape)
                            .background(Primary.copy(alpha = if (IsLightTheme) 0.12f else 0.20f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(icon, contentDescription = null, tint = Primary, modifier = Modifier.size(24.dp))
                    }
                    Column {
                        Text(title, color = TextPrimary, fontSize = TypeScale.CardTitle, lineHeight = TypeScale.CardTitleLine, fontWeight = FontWeight.ExtraBold)
                        Text(subtitle, color = TextSecondary, fontSize = TypeScale.Meta, lineHeight = TypeScale.MetaLine)
                    }
                }
                Spacer(modifier = Modifier.height(Spacing.XLarge))
                content()
                if (note != null) {
                    Spacer(modifier = Modifier.height(Spacing.Large))
                    Text(note, color = TextSecondary, fontSize = TypeScale.Tiny, lineHeight = TypeScale.TinyLine, modifier = Modifier.padding(start = Spacing.XSmall))
                }
                Spacer(modifier = Modifier.height(Spacing.Large))
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.Large)) {
                    if (dismissText != null) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                // (a11y) min-height, not fixed height: at
                                // large system font scale the label grows
                                // past 48dp and a fixed height clips it.
                                .heightIn(min = ButtonHeight.Medium)
                                .clip(Radius.MediumShape)
                                .background(SurfaceLow)
                                .clickable(onClick = { exitThen(onDismissButton ?: onDismiss) }),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(dismissText.ifEmpty { uiText("取消") }, color = TextPrimary, fontSize = TypeScale.Body, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        CompactPrimaryActionButton(text = saveText ?: uiText("保存"), enabled = canSave, onClick = { exitThen(onSave) }, modifier = Modifier.fillMaxWidth(), containerColor = saveContainerColor)
                    }
                }
            }
        }
    }
}

/** DNS settings: three option cards; "manual" opens an address box with common servers. */
@Composable
internal fun DnsSettingsDialog(
    initialMode: AppDnsMode,
    initialCustomDns: String,
    region: AppGeoRoutingRegion,
    onDismiss: () -> Unit,
    onConfirm: (AppDnsMode, String) -> Unit,
) {
    var modeName by rememberSaveable(initialMode) { mutableStateOf(initialMode.name) }
    // Enums are not Bundle-saveable by default; the name is, and restores the value.
    val mode = runCatching { AppDnsMode.valueOf(modeName) }.getOrElse { AppDnsMode.System }
    var custom by rememberSaveable(initialCustomDns) { mutableStateOf(initialCustomDns) }
    val customValid = DnsInput.isValid(custom)
    val canSave = mode != AppDnsMode.Custom || customValid

    ChoiceDialogFrame(
        icon = Icons.Rounded.Dns,
        title = uiText("DNS 设置", "DNS", "DNS"),
        subtitle = uiText("把网址解析成 IP 地址。不确定就选“系统 DNS”。", "Turns site names into IP addresses. Pick System DNS if unsure.", "Переводит адреса сайтов в IP. Если не уверены, выберите системный DNS."),
        note = uiText("连接中保存会自动重连 VPN 生效。", "Saving while connected reconnects the VPN to apply it.", "При сохранении во время подключения VPN переподключится."),
        canSave = canSave,
        onDismiss = onDismiss,
        onSave = { onConfirm(mode, if (mode == AppDnsMode.Custom) DnsInput.normalize(custom) else custom) },
    ) {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.Large)) {
                    ChoiceOptionCard(
                        icon = Icons.Rounded.Smartphone,
                        title = uiText("系统 DNS", "System DNS", "Системный DNS"),
                        badge = uiText("推荐", "Recommended", "Рекомендуется"),
                        subtitle = uiText("跟随手机当前 Wi-Fi 或移动网络的 DNS。", "Uses the DNS of the current Wi-Fi or mobile network.", "DNS текущей сети Wi-Fi или мобильной сети."),
                        selected = mode == AppDnsMode.System,
                        onClick = { modeName = AppDnsMode.System.name },
                    )
                    ChoiceOptionCard(
                        icon = Icons.Rounded.Public,
                        title = "Cloudflare 1.1.1.1",
                        subtitle = uiText("经代理查询，避开本地网络的 DNS 污染。", "Queried through the proxy, away from local DNS tampering.", "Запросы через прокси, без подмены DNS в локальной сети."),
                        selected = mode == AppDnsMode.Remote,
                        onClick = { modeName = AppDnsMode.Remote.name },
                    )
                    ChoiceOptionCard(
                        icon = Icons.Rounded.Edit,
                        title = uiText("手动输入", "Enter manually", "Вручную"),
                        subtitle = if (mode == AppDnsMode.Custom || custom.isBlank()) {
                            uiText("填写 DNS 服务器 IP，或加密 DNS（DoH / DoT / DoQ）地址。", "A DNS server IP, or an encrypted DNS (DoH / DoT / DoQ) address.", "IP DNS-сервера или адрес зашифрованного DNS (DoH / DoT / DoQ).")
                        } else {
                            uiText("上次填写：$custom", "Last used: $custom", "Ранее: $custom")
                        },
                        selected = mode == AppDnsMode.Custom,
                        onClick = { modeName = AppDnsMode.Custom.name },
                    )
                }

                if (mode == AppDnsMode.Custom) {
                    Spacer(modifier = Modifier.height(Spacing.Large))
                    OutlinedTextField(
                        value = custom,
                        // A Chinese input method types 。 and ： for . and :; show and keep ASCII.
                        onValueChange = { custom = DnsInput.toHalfWidth(it) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        textStyle = compactInputTextStyle(),
                        label = { CompactInputLabel(uiText("DNS 服务器地址", "DNS server address", "Адрес DNS-сервера")) },
                        placeholder = { CompactInputPlaceholder("8.8.8.8 / https://… / tls://… / quic://…") },
                        isError = custom.isNotBlank() && !customValid,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        shape = Radius.MediumShape,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = SurfaceLow,
                            unfocusedContainerColor = SurfaceLow,
                            errorContainerColor = SurfaceLow,
                            focusedBorderColor = Primary.copy(alpha = 0.4f),
                            unfocusedBorderColor = Color.Transparent,
                            errorBorderColor = Error.copy(alpha = 0.6f),
                            cursorColor = Primary,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                        ),
                    )
                    val encrypted = DnsInput.encryptedOf(custom)
                    val unreachableDoq = customValid && DnsInput.isUnreachableDoq(custom, region)
                    Text(
                        text = when {
                            custom.isNotBlank() && DnsInput.isRefusedByAndroid(custom) -> uiText(
                                "本机回环（127.x、::1）和未指定地址（0.0.0.0、::）不能用作 VPN 的 DNS，Android 会拒绝。请填写真实的 DNS 服务器地址。",
                                "Loopback (127.x, ::1) and unspecified (0.0.0.0, ::) addresses can't be the VPN's DNS: Android refuses them. Enter a real DNS server.",
                                "Адреса loopback (127.x, ::1) и неуказанные (0.0.0.0, ::) нельзя использовать как DNS для VPN: Android их отклоняет. Укажите настоящий DNS-сервер.",
                            )
                            custom.isNotBlank() && !customValid -> uiText(
                                "请填 IP 地址（端口固定 53），或加密 DNS 地址：https://…（DoH）、tls://…（DoT）、quic://…（DoQ）。",
                                "Enter an IP (port 53), or an encrypted DNS address: https://… (DoH), tls://… (DoT), quic://… (DoQ).",
                                "Введите IP (порт 53) или адрес зашифрованного DNS: https://… (DoH), tls://… (DoT), quic://… (DoQ).",
                            )
                            unreachableDoq -> uiText(
                                "国外的 DoQ 服务器在国内通常连不上：DoQ 只能直连，不能经代理。请改用同一服务的 DoH（https://…）或 DoT（tls://…），它们会自动经代理连接。",
                                "Foreign DoQ servers usually can't be reached from China: DoQ only connects directly, never through the proxy. Use the same service's DoH (https://…) or DoT (tls://…) instead; they go through the proxy automatically.",
                                "Зарубежные DoQ-серверы обычно недоступны из Китая: DoQ подключается только напрямую, без прокси. Используйте DoH (https://…) или DoT (tls://…) того же сервиса — они автоматически идут через прокси.",
                            )
                            encrypted?.kind == DnsInput.EncryptedDns.Kind.DoQ -> uiText(
                                "加密 DNS（DoQ）：查询加密发送，DoQ 始终直连服务器，不经代理。" + ADDRESS_ONLY_DNS_NOTE_ZH,
                                "Encrypted DNS (DoQ): queries are encrypted; DoQ always connects directly, not through the proxy." + ADDRESS_ONLY_DNS_NOTE_EN,
                                "Зашифрованный DNS (DoQ): запросы шифруются; DoQ всегда подключается напрямую, без прокси." + ADDRESS_ONLY_DNS_NOTE_RU,
                            )
                            encrypted?.kind == DnsInput.EncryptedDns.Kind.DoH -> uiText(
                                "加密 DNS（DoH）：查询加密发送，按分流规则直连或经代理连接服务器（国内区域下，Google、Cloudflare 等国外服务器固定经代理）。" + ADDRESS_ONLY_DNS_NOTE_ZH,
                                "Encrypted DNS (DoH): queries are encrypted and reach the server direct or through the proxy, following your rules (in the China region, foreign servers such as Google and Cloudflare always go through the proxy)." + ADDRESS_ONLY_DNS_NOTE_EN,
                                "Зашифрованный DNS (DoH): запросы шифруются и идут к серверу напрямую или через прокси по правилам (в регионе «Китай» зарубежные серверы, например Google и Cloudflare, всегда идут через прокси)." + ADDRESS_ONLY_DNS_NOTE_RU,
                            )
                            encrypted != null -> uiText(
                                "加密 DNS（${encrypted.label}）：查询加密发送，按分流规则直连或经代理连接服务器（国内区域下，Google、Cloudflare 等国外服务器固定经代理），支持所有记录类型。",
                                "Encrypted DNS (${encrypted.label}): queries are encrypted and reach the server direct or through the proxy, following your rules (in the China region, foreign servers such as Google and Cloudflare always go through the proxy). All record types are supported.",
                                "Зашифрованный DNS (${encrypted.label}): запросы шифруются и идут к серверу напрямую или через прокси по правилам (в регионе «Китай» зарубежные серверы, например Google и Cloudflare, всегда идут через прокси). Поддерживаются все типы записей.",
                            )
                            else -> uiText("也可以直接点下面的常用服务器：", "Or pick a common server:", "Или выберите популярный сервер:")
                        },
                        color = if ((custom.isNotBlank() && !customValid) || unreachableDoq) Error else TextSecondary,
                        fontSize = TypeScale.Meta,
                        lineHeight = TypeScale.MetaLine,
                        modifier = Modifier.padding(top = Spacing.Small, start = Spacing.XSmall),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    DnsPresetRow(DnsInput.presets, custom) { custom = it }
                    Text(
                        text = uiText("加密 DNS", "Encrypted DNS", "Зашифрованный DNS"),
                        color = TextSecondary,
                        fontSize = TypeScale.Meta,
                        lineHeight = TypeScale.MetaLine,
                        modifier = Modifier.padding(top = Spacing.Large, bottom = Spacing.Medium, start = Spacing.XSmall),
                    )
                    DnsPresetRow(DnsInput.encryptedPresets, custom) { custom = it }
                }

    }
}

/** G2: sentinel for the "Custom…" item in the delay-test URL preset dropdown (not a URL). */
private const val DELAY_TEST_URL_CUSTOM = "__custom__"

/** Delay (latency) test settings (a8, FlClash general delayTestTimeout + per-group testUrl): probe address + per-request timeout. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DelayTestSettingsDialog(
    initialUrl: String,
    initialTimeoutSeconds: Int,
    onDismiss: () -> Unit,
    onConfirm: (String, Int) -> Unit,
) {
    var url by rememberSaveable(initialUrl) { mutableStateOf(initialUrl) }
    var timeoutSeconds by rememberSaveable(initialTimeoutSeconds) { mutableStateOf(initialTimeoutSeconds) }
    // G2 (Hiddify connection-test-url): a preset dropdown + a Custom item
    // instead of a bare text field. The saved URL decides the initial
    // pick: a preset URL selects itself, anything else opens on Custom
    // with the text field showing the saved value.
    var preset by rememberSaveable(initialUrl) {
        mutableStateOf(initialUrl.trim().let { if (it in DelayTestUrlPresets) it else DELAY_TEST_URL_CUSTOM })
    }
    var presetMenuExpanded by rememberSaveable { mutableStateOf(false) }
    val urlValid = SpeedTestServers.isValidCustomUrl(url)
    val canSave = urlValid

    ChoiceDialogFrame(
        icon = Icons.Rounded.Speed,
        title = uiText("延迟测速", "Latency test", "Проверка задержки"),
        subtitle = uiText("测节点延迟用的地址与超时。", "The address and timeout used to test node latency.", "Адрес и тайм-аут для проверки задержки узлов."),
        note = uiText("地址要是能返回 204 的轻量地址；超时越短测得越快，但慢节点更容易被判失败。", "The address should be a light one that answers 204; a shorter timeout tests faster, but slow nodes fail more often.", "Адрес должен быть лёгким и отвечать 204; чем короче тайм-аут, тем быстрее проверка, но медленные узлы чаще признаются недоступными."),
        canSave = canSave,
        onDismiss = onDismiss,
        onSave = { onConfirm(url.trim(), timeoutSeconds) },
    ) {
        ExposedDropdownMenuBox(
            expanded = presetMenuExpanded,
            onExpandedChange = { presetMenuExpanded = it },
        ) {
            OutlinedTextField(
                value = if (preset == DELAY_TEST_URL_CUSTOM) {
                    uiText("自定义地址", "Custom URL", "Свой адрес")
                } else {
                    preset
                },
                onValueChange = {},
                readOnly = true,
                modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                singleLine = true,
                textStyle = compactInputTextStyle(),
                label = { CompactInputLabel(uiText("测速地址", "Test URL", "Адрес проверки")) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = presetMenuExpanded) },
                shape = Radius.MediumShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = SurfaceLow,
                    unfocusedContainerColor = SurfaceLow,
                    errorContainerColor = SurfaceLow,
                    focusedBorderColor = Primary.copy(alpha = 0.4f),
                    unfocusedBorderColor = Color.Transparent,
                    errorBorderColor = Error.copy(alpha = 0.6f),
                    cursorColor = Primary,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                ),
            )
            DropdownMenu(
                expanded = presetMenuExpanded,
                onDismissRequest = { presetMenuExpanded = false },
            ) {
                DelayTestUrlPresets.forEach { presetUrl ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = presetUrl,
                                color = TextPrimary,
                                fontSize = TypeScale.Meta,
                                lineHeight = TypeScale.MetaLine,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        onClick = {
                            preset = presetUrl
                            url = presetUrl
                            presetMenuExpanded = false
                        },
                    )
                }
                DropdownMenuItem(
                    text = {
                        Text(
                            text = uiText("自定义…", "Custom…", "Свой…"),
                            color = TextPrimary,
                            fontSize = TypeScale.Meta,
                            lineHeight = TypeScale.MetaLine,
                        )
                    },
                    onClick = {
                        preset = DELAY_TEST_URL_CUSTOM
                        presetMenuExpanded = false
                    },
                )
            }
        }
        if (preset == DELAY_TEST_URL_CUSTOM) {
            Spacer(modifier = Modifier.height(Spacing.Large))
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                textStyle = compactInputTextStyle(),
                label = { CompactInputLabel(uiText("自定义测速地址", "Custom test URL", "Свой адрес проверки")) },
                placeholder = { CompactInputPlaceholder("http://www.gstatic.com/generate_204") },
                isError = url.isNotBlank() && !urlValid,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                shape = Radius.MediumShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = SurfaceLow,
                    unfocusedContainerColor = SurfaceLow,
                    errorContainerColor = SurfaceLow,
                    focusedBorderColor = Primary.copy(alpha = 0.4f),
                    unfocusedBorderColor = Color.Transparent,
                    errorBorderColor = Error.copy(alpha = 0.6f),
                    cursorColor = Primary,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                ),
            )
            if (url.isNotBlank() && !urlValid) {
                Text(
                    text = uiText("请输入 http:// 或 https:// 开头的地址。", "Enter an address starting with http:// or https://.", "Введите адрес, начинающийся с http:// или https://."),
                    color = Error,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                    modifier = Modifier.padding(top = Spacing.Small, start = Spacing.XSmall),
                )
            }
        }
        Spacer(modifier = Modifier.height(Spacing.Large))
        Text(
            text = uiText("超时", "Timeout", "Тайм-аут"),
            color = TextSecondary,
            fontSize = TypeScale.Meta,
            lineHeight = TypeScale.MetaLine,
            modifier = Modifier.padding(bottom = Spacing.Medium, start = Spacing.XSmall),
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
            verticalArrangement = Arrangement.spacedBy(Spacing.Medium),
        ) {
            DelayTestTimeoutOptionsSeconds.forEach { seconds ->
                ModeChip(
                    text = uiText("$seconds 秒", "$seconds s", "$seconds с"),
                    selected = timeoutSeconds == seconds,
                ) { timeoutSeconds = seconds }
            }
        }
    }
}

// DoH / DoQ go through Xray's DNS module, which only resolves addresses
// (see XrayConfigFactory.encryptedDnsForwardsAllQueryTypes).
private const val ADDRESS_ONLY_DNS_NOTE_ZH =
    "仅解析 IPv4 / IPv6 地址（A / AAAA）；HTTPS、SVCB、TXT、SRV 等其他记录会得到空结果，依赖它们的应用可能无法正常工作。需要完整支持请改用 DoT（tls://…）。"
private const val ADDRESS_ONLY_DNS_NOTE_EN =
    " Only IPv4 / IPv6 addresses (A / AAAA) are resolved; HTTPS, SVCB, TXT, SRV and other records get an empty answer, so apps that rely on them may not work. Use DoT (tls://…) for full support."
private const val ADDRESS_ONLY_DNS_NOTE_RU =
    " Разрешаются только адреса IPv4 / IPv6 (A / AAAA); на HTTPS, SVCB, TXT, SRV и другие записи приходит пустой ответ, поэтому зависящие от них приложения могут не работать. Для полной поддержки используйте DoT (tls://…)."

/** A scrollable row of DNS servers; tapping one fills the address box. */
@Composable
private fun DnsPresetRow(presets: List<DnsInput.Preset>, current: String, onPick: (String) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
    ) {
        presets.forEach { preset ->
            val selected = current.trim() == preset.address
            Column(
                modifier = Modifier
                    .clip(Radius.MediumShape)
                    .background(if (selected) Primary.copy(alpha = 0.18f) else SurfaceLow)
                    .border(1.dp, if (selected) Primary.copy(alpha = 0.6f) else Color.Transparent, Radius.MediumShape)
                    .heightIn(min = TouchTarget.Min)
                    .clickable { onPick(preset.address) }
                    .padding(horizontal = Spacing.Large, vertical = Spacing.Medium),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(uiText(preset.name), color = if (selected) Primary else TextPrimary, fontSize = TypeScale.Meta, lineHeight = TypeScale.MetaLine, fontWeight = FontWeight.SemiBold)
                Text(preset.address.removePrefix("https://").removeSuffix("/dns-query"), color = TextSecondary, fontSize = TypeScale.Tiny, lineHeight = TypeScale.TinyLine)
            }
        }
    }
}

/** Log level: four explained cards. */
@Composable
internal fun LanguageDialog(
    selected: AppLanguage,
    onDismiss: () -> Unit,
    onConfirm: (AppLanguage) -> Unit,
) {
    var pendingName by rememberSaveable(selected) { mutableStateOf(selected.name) }
    val pending = runCatching { AppLanguage.valueOf(pendingName) }.getOrElse { selected }
    ChoiceDialogFrame(
        icon = Icons.Rounded.Translate,
        title = uiText("界面语言", "Display language", "Язык интерфейса"),
        subtitle = uiText("选择 App 显示的语言。", "Choose the language the app is shown in.", "Выберите язык приложения."),
        note = null,
        canSave = true,
        onDismiss = onDismiss,
        onSave = { onConfirm(pending) },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.Large)) {
            AppLanguage.entries.forEach { language ->
                ChoiceOptionCard(
                    icon = if (language == AppLanguage.System) Icons.Rounded.Smartphone else Icons.Rounded.Translate,
                    title = languageNativeName(language),
                    subtitle = when (language) {
                        AppLanguage.System -> uiText("跟随手机的系统语言。", "Follows the phone's language.", "Как в системе телефона.")
                        AppLanguage.Chinese -> uiText("简体中文", "Chinese", "Китайский")
                        AppLanguage.English -> uiText("英语", "English", "Английский")
                        AppLanguage.Russian -> uiText("俄语", "Russian", "Русский")
                    },
                    selected = pending == language,
                    onClick = { pendingName = language.name },
                )
            }
        }
    }
}

/** A language's name in that language, so anyone can find their own. */
@Composable
internal fun languageNativeName(language: AppLanguage): String = when (language) {
    AppLanguage.System -> uiText("跟随系统", "System", "Системный")
    AppLanguage.Chinese -> "中文"
    AppLanguage.English -> "English"
    AppLanguage.Russian -> "Русский"
}

/**
 * Explains the Quick Settings tile before Android's own confirm (which apps
 * can't restyle). On Android 12 and older, where apps can't ask, it shows the
 * manual steps instead.
 */
/** How to turn on Android's Always-on VPN for this app (the system has no API to do it). */
@Composable
internal fun AlwaysOnVpnDialog(
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    ChoiceDialogFrame(
        icon = Icons.Rounded.ToggleOn,
        title = uiText("开机自动连接", "Connect on boot", "Подключение при загрузке"),
        subtitle = uiText(
            "由 Android 的“始终开启的 VPN”完成：开机、应用更新后，系统会自动启动落点并连接上次的节点。",
            "Done by Android's Always-on VPN: after the phone starts or the app updates, the system starts Hopoint and connects to the last node.",
            "Это делает «Постоянная VPN» Android: после загрузки телефона или обновления приложения система запускает Hopoint и подключает последний узел.",
        ),
        note = uiText(
            "同一页的“屏蔽未使用 VPN 的连接”请按需打开：打开后不能在 App 里手动断开；分应用模式下，没选中的应用会完全断网。",
            "Turn on \"Block connections without VPN\" on the same page only if you want it: with it on, the VPN can't be turned off from the app, and in per-app mode the apps you didn't select lose all network access.",
            "«Блокировать соединения без VPN» на той же странице включайте только при необходимости: тогда VPN нельзя выключить из приложения, а в режиме по приложениям невыбранные приложения остаются без сети.",
        ),
        canSave = true,
        onDismiss = onDismiss,
        onSave = onOpenSettings,
        saveText = uiText("打开系统 VPN 设置", "Open system VPN settings", "Открыть настройки VPN"),
    ) {
        Text(
            text = uiText(
                "1. 在系统 VPN 列表里点落点右边的齿轮。\n2. 打开“始终开启的 VPN”。\n\n需要先在落点里成功连接过一次。",
                "1. In the system VPN list, tap the gear next to Hopoint.\n2. Turn on \"Always-on VPN\".\n\nConnect once in Hopoint first.",
                "1. В списке VPN нажмите шестерёнку рядом с Hopoint.\n2. Включите «Постоянная VPN».\n\nСначала один раз подключитесь в Hopoint.",
            ),
            color = TextPrimary,
            fontSize = TypeScale.Body,
            lineHeight = TypeScale.BodyLine,
        )
    }
}

@Composable
internal fun QuickTileDialog(
    canRequest: Boolean,
    onDismiss: () -> Unit,
    onContinue: () -> Unit,
) {
    ChoiceDialogFrame(
        icon = Icons.Rounded.ToggleOn,
        title = uiText("添加快捷开关", "Add a Quick Settings tile", "Плитка быстрых настроек"),
        subtitle = uiText("下拉通知栏就能一键连接或断开，不用打开 App。", "Connect or disconnect from the notification shade without opening the app.", "Подключайтесь и отключайтесь из шторки, не открывая приложение."),
        note = null,
        canSave = true,
        onDismiss = onDismiss,
        onSave = if (canRequest) onContinue else onDismiss,
        saveText = if (canRequest) uiText("继续", "Continue", "Продолжить") else uiText("知道了", "Got it", "Понятно"),
        dismissText = if (canRequest) "" else null,
    ) {
        // A mock of the tile as it appears in the shade.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(Radius.XLargeShape)
                .background(SurfaceLow)
                .padding(vertical = Spacing.XLarge),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Primary)
                    .padding(start = Spacing.XLarge, end = Spacing.XXXLarge, top = Spacing.Large, bottom = Spacing.Large),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.Large),
            ) {
                Icon(painterResource(R.drawable.ic_vpn_tile), contentDescription = null, tint = AccentContentColor, modifier = Modifier.size(26.dp))
                Column {
                    Text(stringResource(R.string.qs_tile_label), color = AccentContentColor, fontSize = TypeScale.Body, lineHeight = TypeScale.BodyLine, fontWeight = FontWeight.Bold)
                    Text(uiText("点按连接 / 断开", "Tap to connect / disconnect", "Нажмите, чтобы подключиться"), color = AccentContentColor.copy(alpha = 0.8f), fontSize = TypeScale.Tiny, lineHeight = TypeScale.TinyLine)
                }
            }
        }
        Spacer(modifier = Modifier.height(Spacing.Large))
        val steps = if (canRequest) {
            listOf(
                uiText("点“继续”后，系统会弹出确认框。", "Tap Continue and Android shows a confirmation.", "Нажмите «Продолжить» — Android покажет подтверждение."),
                uiText("在系统确认框里选“添加”，开关就会出现在下拉菜单里。", "Choose Add tile there; the tile appears in the shade.", "Выберите «Добавить» — плитка появится в шторке."),
            )
        } else {
            listOf(
                uiText("从屏幕顶部向下滑两次，展开快捷设置。", "Swipe down twice from the top of the screen to open Quick Settings.", "Дважды проведите вниз от верха экрана, чтобы открыть быстрые настройки."),
                uiText("点“编辑”（铅笔图标）。", "Tap Edit (the pencil icon).", "Нажмите «Изменить» (значок карандаша)."),
                uiText("找到“落点 VPN”，按住拖到上方。", "Find \"Hopoint VPN\" and drag it up.", "Найдите «Hopoint VPN» и перетащите наверх."),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.Large)) {
            steps.forEachIndexed { index, step ->
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(Spacing.Large)) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Primary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("${index + 1}", color = Primary, fontSize = TypeScale.Tiny, fontWeight = FontWeight.Bold)
                    }
                    Text(step, color = TextPrimary, fontSize = TypeScale.Meta, lineHeight = TypeScale.MetaLine, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
internal fun ChoiceOptionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    badge: String? = null,
) {
    val shape = Radius.LargeShape
    // `selected` here must target the semantics receiver's property, not the
    // `selected` function parameter above — hence the `this.` qualifier.
    val isSelected = selected
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { this.selected = isSelected }
            .clip(shape)
            .background(if (selected) Primary.copy(alpha = if (IsLightTheme) 0.10f else 0.16f) else SurfaceLow)
            .border(1.5.dp, if (selected) Primary.copy(alpha = 0.7f) else Color.Transparent, shape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = Spacing.XLarge, vertical = Spacing.Large),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.Large),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(if (selected) Primary.copy(alpha = 0.22f) else Primary.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = Primary, modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            // Wraps: a long title (or a long badge, "Рекомендуется") puts the
            // badge on the next line whole rather than breaking it mid-word.
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.Small),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, color = TextPrimary, fontSize = TypeScale.Body, lineHeight = TypeScale.BodyLine, fontWeight = FontWeight.Bold)
                if (badge != null) {
                    Text(
                        text = badge,
                        color = Primary,
                        fontSize = TypeScale.Tiny,
                        lineHeight = TypeScale.TinyLine,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .clip(Radius.SmallShape)
                            .background(Primary.copy(alpha = 0.14f))
                            .padding(horizontal = Spacing.Small, vertical = 1.dp),
                    )
                }
            }
            Text(subtitle, color = TextSecondary, fontSize = TypeScale.Meta, lineHeight = TypeScale.MetaLine)
        }
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(if (selected) Primary else Color.Transparent)
                .border(1.5.dp, if (selected) Primary else TextSecondary.copy(alpha = 0.5f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = AccentContentColor, modifier = Modifier.size(16.dp))
        }
    }
}

/** WebDAV server setup: address, account, password. Same backup as the file export, synced to your own server. */
@Composable
internal fun WebDavSettingsDialog(
    initialServerUrl: String,
    initialUsername: String,
    initialPassword: String,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String) -> Unit,
) {
    var serverUrl by rememberSaveable(initialServerUrl) { mutableStateOf(initialServerUrl) }
    var username by rememberSaveable(initialUsername) { mutableStateOf(initialUsername) }
    var password by rememberSaveable(initialPassword) { mutableStateOf(initialPassword) }
    val trimmedUrl = serverUrl.trim()
    val urlValid = trimmedUrl.isNotEmpty() && isValidWebDavServerUrl(trimmedUrl)
    val userValid = username.isNotBlank()
    val passwordValid = password.isNotEmpty()
    val canSave = urlValid && userValid && passwordValid
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = SurfaceLow,
        unfocusedContainerColor = SurfaceLow,
        errorContainerColor = SurfaceLow,
        focusedBorderColor = Primary.copy(alpha = 0.4f),
        unfocusedBorderColor = Color.Transparent,
        errorBorderColor = Error.copy(alpha = 0.6f),
        cursorColor = Primary,
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
    )

    ChoiceDialogFrame(
        icon = Icons.Rounded.CloudUpload,
        title = uiText("WebDAV 同步", "WebDAV sync", "Синхронизация WebDAV"),
        subtitle = uiText("把备份同步到你自己的 WebDAV 服务器，换手机直接恢复。", "Sync backups to your own WebDAV server and restore them on a new phone.", "Синхронизация копий с вашим сервером WebDAV для восстановления на новом телефоне."),
        note = uiText(
            "备份文件没有加密，里面有节点密码和订阅链接。请只用你信任的服务器；建议用 https，局域网内的 http 服务器也可以用，但账号密码会明文传输。",
            "The backup file isn't encrypted and holds node passwords and subscription links. Use only a server you trust; https is recommended — a plain-http server on your LAN also works, but the username and password travel in clear text.",
            "Файл копии не зашифрован и содержит пароли узлов и ссылки подписок. Используйте только сервер, которому доверяете; рекомендуется https — http-сервер в локальной сети тоже подойдёт, но имя и пароль пойдут открытым текстом.",
        ),
        canSave = canSave,
        onDismiss = onDismiss,
        onSave = { onConfirm(trimmedUrl, username.trim(), password) },
        saveText = uiText("保存", "Save", "Сохранить"),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.Medium)) {
            OutlinedTextField(
                value = serverUrl,
                onValueChange = { serverUrl = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                textStyle = compactInputTextStyle(),
                label = { CompactInputLabel(uiText("服务器地址", "Server address", "Адрес сервера")) },
                placeholder = { CompactInputPlaceholder("https://dav.example.com/backups") },
                isError = serverUrl.isNotBlank() && !urlValid,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                shape = Radius.MediumShape,
                colors = fieldColors,
            )
            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                textStyle = compactInputTextStyle(),
                label = { CompactInputLabel(uiText("账号", "Username", "Имя пользователя")) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                shape = Radius.MediumShape,
                colors = fieldColors,
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                textStyle = compactInputTextStyle(),
                label = { CompactInputLabel(uiText("密码", "Password", "Пароль")) },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                shape = Radius.MediumShape,
                colors = fieldColors,
            )
            if (!canSave) {
                Text(
                    text = when {
                        trimmedUrl.isEmpty() -> uiText("请填写服务器地址，例如 https://dav.example.com/backups。", "Enter the server address, e.g. https://dav.example.com/backups.", "Введите адрес сервера, например https://dav.example.com/backups.")
                        !urlValid -> uiText("服务器地址不对：请填 http(s) 开头的地址，不要在地址里带账号密码。", "That server address is wrong: use an http(s) address, and don't put the username or password in it.", "Неверный адрес сервера: используйте адрес http(s) без имени и пароля в нём.")
                        !userValid -> uiText("请填写账号。", "Enter the username.", "Введите имя пользователя.")
                        else -> uiText("请填写密码。", "Enter the password.", "Введите пароль.")
                    },
                    color = Error,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                )
            }
        }
    }
}
