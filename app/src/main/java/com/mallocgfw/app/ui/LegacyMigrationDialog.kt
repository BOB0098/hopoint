package com.mallocgfw.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ImportExport
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mallocgfw.app.model.LegacyMigration
import com.mallocgfw.app.ui.theme.Primary
import com.mallocgfw.app.ui.theme.TextPrimary
import com.mallocgfw.app.ui.theme.TextSecondary

/**
 * Shown from Settings → Backup and restore, and once on first launch when the
 * pre-1.0 app is still installed. It only explains and hands off: opening the
 * old app to export, or picking the backup file here.
 */
@Composable
internal fun LegacyMigrationDialog(
    legacyVersion: String?,
    onDismiss: () -> Unit,
    onOpenLegacy: () -> Unit,
    onImportBackup: () -> Unit,
) {
    ChoiceDialogFrame(
        icon = Icons.Rounded.ImportExport,
        title = uiText("从旧版迁移", "Migrate from the old app", "Перенос из старого приложения"),
        subtitle = if (legacyVersion != null) {
            uiText("检测到旧版 $legacyVersion。", "Old app $legacyVersion found.", "Найдено старое приложение $legacyVersion.")
        } else {
            uiText("旧版已不在，但备份文件仍然可用。", "The old app is gone, but its backup file still works.", "Старого приложения нет, но файл копии ещё подойдёт.")
        },
        note = uiText(
            "1.0 换了包名，系统把它当成另一个应用，旧版的数据不会自动过来。用两版都认的备份文件搬一次即可；确认都在之后，再卸载旧版。",
            "1.0 uses a new package name, so Android treats it as a different app and the old data doesn't come across by itself. Move it once with the backup file both versions read, then uninstall the old app.",
            "В 1.0 новый идентификатор пакета, поэтому Android считает это другим приложением и старые данные сами не переносятся. Перенесите их один раз файлом копии, затем удалите старое приложение.",
        ),
        canSave = legacyVersion != null,
        onDismiss = onDismiss,
        onSave = onOpenLegacy,
        saveText = uiText("打开旧版导出", "Open old app", "Открыть старое"),
        dismissText = uiText("稍后", "Later", "Позже"),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.Medium)) {
            LegacyMigration.steps().forEachIndexed { index, step ->
                Text(
                    text = "${index + 1}. $step",
                    color = TextPrimary,
                    fontSize = TypeScale.Body,
                    lineHeight = TypeScale.BodyLine,
                )
            }
            Box(modifier = Modifier.fillMaxWidth().padding(top = Spacing.XSmall), contentAlignment = Alignment.CenterStart) {
                TextAction(
                    text = uiText("我已经有备份文件，直接导入", "I already have a backup file", "У меня уже есть файл копии"),
                    onClick = onImportBackup,
                )
            }
            Text(
                text = uiText(
                    "备份文件里有节点密码和订阅链接，用完记得删掉。",
                    "The file holds node passwords and subscription links: delete it when you're done.",
                    "В файле пароли узлов и ссылки подписок: удалите его после переноса.",
                ),
                color = TextSecondary,
                fontSize = TypeScale.Meta,
                lineHeight = TypeScale.MetaLine,
                fontWeight = FontWeight.Normal,
            )
        }
    }
}
