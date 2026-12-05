package com.mallocgfw.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.mallocgfw.app.model.ConfigOverride
import com.mallocgfw.app.model.SubscriptionItem
import com.mallocgfw.app.ui.theme.Error
import com.mallocgfw.app.ui.theme.TextPrimary
import com.mallocgfw.app.ui.theme.Warning

/**
 * T3-4 (2026-12-05): whether the override editor has unsaved changes.
 * Pure decision — no state, no I/O — so the unit test pins it.
 */
internal fun isOverrideDirty(text: String, storedJson: String): Boolean {
    return text != storedJson
}

/**
 * Per-subscription config override editor (a3; FlClash "override" +
 * "extend", lib/views/config/override.dart +
 * lib/views/profiles/extend/extend.dart, as a JSON patch of the generated
 * Xray config — see ConfigOverride for the merge rule).
 *
 * Plain text area with validation: [onSave] only ever receives a fragment
 * that passed [ConfigOverride.validate] (blank clears the override).
 * Invalid input is refused here with the reason shown under the field,
 * and the stored fragment is untouched. The override applies to this
 * subscription's nodes only, from the next connection.
 */
@Composable
internal fun SubscriptionOverrideScreen(
    padding: PaddingValues,
    subscription: SubscriptionItem,
    onBack: () -> Unit,
    onSave: (String) -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(subscription.configOverrideJson) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    // D3: a Valid result may carry a warning (replacing a built-in
    // outbound reroutes traffic). The first save tap only shows it; the
    // second tap on unchanged text confirms and saves. Editing clears the
    // acknowledgement, so a new warning always needs its own confirm.
    var warning by rememberSaveable { mutableStateOf<String?>(null) }
    var warnedText by rememberSaveable { mutableStateOf<String?>(null) }
    val hasStoredOverride = subscription.configOverrideJson.isNotBlank()
    val isDirty = isOverrideDirty(text, subscription.configOverrideJson)
    // T3-4: back used to drop unsaved edits silently. Like the rule editor
    // (exitAttempt), leaving auto-saves when the text is valid; invalid
    // text, or a Valid result whose built-in-outbound warning has not been
    // confirmed yet, stays on screen with the reason, and the discard
    // button below offers the explicit way out.
    fun trySave(): Boolean {
        return when (val result = ConfigOverride.validate(text)) {
            is ConfigOverride.Validation.Valid -> {
                // D3: replacing a built-in outbound needs an explicit
                // second tap — an exit must not confirm it silently.
                if (result.warning != null && warnedText != text) {
                    error = null
                    warning = result.warning
                    warnedText = text
                    false
                } else {
                    onSave(result.normalizedJson)
                    true
                }
            }
            is ConfigOverride.Validation.Invalid -> {
                warning = null
                warnedText = null
                error = result.reason
                false
            }
        }
    }
    fun exitAttempt() {
        if (!isDirty) {
            onBack()
            return
        }
        if (trySave()) onBack()
    }
    BackHandler { exitAttempt() }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        contentPadding = screenPadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.SectionGap),
    ) {
        item {
            AppTopBar(
                title = "配置覆写",
                subtitle = subscription.name,
                onBack = { exitAttempt() },
            )
        }
        item {
            // What it does, in one paragraph: patch, don't replace (a4's
            // custom config is the replace-it-all one). The merge rule in
            // short: objects merge, routing.rules go on top, outbounds
            // merge by tag; inbounds can't be touched.
            NoteBox(
                uiText(
                    "给这个订阅的 Xray 配置打补丁，不改订阅本身。只对这个订阅的节点生效，保存后重新连接即可生效。写法：JSON 对象，可用 log、dns、routing、outbounds、policy；routing.rules 里的规则会排在自动生成的规则前面（先匹配先生效），outbounds 按 tag 合并，inbounds 不可改。整份替换请用自定义配置（设置 → 高级 → 配置）。",
                    "Patches this subscription's generated Xray config without changing the subscription itself. Applies to this subscription's nodes only, from the next connection. A JSON object using log, dns, routing, outbounds or policy; routing.rules entries go before the generated rules (first match wins), outbounds merge by tag, inbounds can't be changed. To replace the whole config, use Custom config (Settings → Advanced → Config).",
                    "Накладывает заплатку на сгенерированную конфигурацию Xray этой подписки, не меняя саму подписку. Действует только для узлов этой подписки, со следующего подключения. Объект JSON с ключами log, dns, routing, outbounds или policy; правила routing.rules встанут перед сгенерированными (первое совпадение побеждает), outbounds сливаются по tag, inbounds менять нельзя. Чтобы заменить конфигурацию целиком, используйте «Своя конфигурация» (Настройки → Расширенные → Конфигурация).",
                ),
            )
        }
        item {
            SurfaceCard {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.Medium)) {
                    Text(
                        text = uiText("覆写内容（JSON）", "Override JSON", "Переопределение (JSON)"),
                        color = TextPrimary,
                        fontSize = TypeScale.Body,
                        lineHeight = TypeScale.BodyLine,
                        fontWeight = FontWeight.SemiBold,
                    )
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it; error = null; warning = null; warnedText = null },
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = compactInputTextStyle(),
                        minLines = 10,
                        maxLines = 24,
                        placeholder = {
                            CompactInputPlaceholder(
                                "{\n" +
                                    "  \"routing\": {\n" +
                                    "    \"rules\": [\n" +
                                    "      {\n" +
                                    "        \"type\": \"field\",\n" +
                                    "        \"domain\": [\"domain:example.com\"],\n" +
                                    "        \"outboundTag\": \"direct\"\n" +
                                    "      }\n" +
                                    "    ]\n" +
                                    "  }\n" +
                                    "}",
                            )
                        },
                        shape = Radius.MediumShape,
                        colors = ruleFieldColors(),
                    )
                    if (error != null) {
                        Text(
                            text = uiText(error ?: ""),
                            color = Error,
                            fontSize = TypeScale.Meta,
                            lineHeight = TypeScale.MetaLine,
                        )
                    }
                    if (warning != null) {
                        Text(
                            text = uiText(warning ?: ""),
                            color = Warning,
                            fontSize = TypeScale.Meta,
                            lineHeight = TypeScale.MetaLine,
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
                    ) {
                        CompactPrimaryActionButton(
                            text = uiText(if (warning != null) "确认替换并保存" else "保存", if (warning != null) "Confirm replacement & save" else "Save", if (warning != null) "Подтвердить замену и сохранить" else "Сохранить"),
                            enabled = true,
                            onClick = { trySave() },
                        )
                        if (hasStoredOverride) {
                            TextButton(onClick = { onSave("") }) {
                                Text(
                                    text = uiText("清除覆写", "Clear override", "Убрать переопределение"),
                                    color = Error,
                                    fontSize = TypeScale.Body,
                                    lineHeight = TypeScale.BodyLine,
                                )
                            }
                        }
                        // T3-4: the way out when an exit auto-save failed
                        // (invalid text, or an unconfirmed warning) — the
                        // error/warning above says why the exit stayed.
                        if (error != null || warning != null) {
                            TextButton(onClick = onBack) {
                                Text(
                                    text = uiText("放弃修改", "Discard changes", "Отменить изменения"),
                                    color = Error,
                                    fontSize = TypeScale.Body,
                                    lineHeight = TypeScale.BodyLine,
                                )
                            }
                        }
                    }
                }
            }
        }
        item {
            // One-tap example: the most common patch (one rule on top),
            // so the field is never a blank page for a first-time user.
            NoteBox(
                uiText(
                    "示例：上面占位里的片段会让 example.com 直连。留空保存就是清除覆写，恢复纯自动生成的配置。",
                    "Example: the placeholder snippet above sends example.com direct. Saving an empty field clears the override and restores the pure generated config.",
                    "Пример: фрагмент из подсказки выше отправит example.com напрямую. Сохранение пустого поля убирает переопределение и возвращает чисто сгенерированную конфигурацию.",
                ),
            )
            Spacer(Modifier.height(Spacing.SectionGap))
        }
    }
}
