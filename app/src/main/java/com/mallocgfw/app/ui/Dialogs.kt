package com.mallocgfw.app.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.runtime.Composable
import com.mallocgfw.app.ui.theme.Error

/**
 * The single delete-confirm entry point (P0 L5 / M6). The file stays because
 * callers outside the dialog files (MainScreens, RuleScreens) use it;
 * the implementation delegates to [ChoiceDialogFrame] so the shape (28.dp),
 * button row (48.dp), container colour and motion match every other dialog.
 * The confirm button keeps the [Error] fill: deleting is destructive.
 */
@Composable
internal fun ConfirmDeleteDialog(
    title: String,
    message: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    ChoiceDialogFrame(
        icon = Icons.Rounded.Delete,
        title = uiText(title),
        subtitle = uiText(message),
        note = null,
        canSave = true,
        onDismiss = onDismiss,
        onSave = onConfirm,
        saveText = uiText(confirmText),
        saveContainerColor = Error,
    ) {
        // No extra content: title + message carry the whole question.
    }
}
