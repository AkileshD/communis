package io.github.akileshd.communis.feature.folders.ui

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import kotlinx.coroutines.launch

/** Name a new folder or rename one. [onSubmit] returns an error to show, or null when done. */
@Composable
fun FolderNameDialog(
    title: String,
    confirmLabel: String,
    initial: String,
    onSubmit: suspend (String) -> FolderNameError?,
    onDismiss: () -> Unit,
) = NameDialog(title, confirmLabel, initial, stringResource(R.string.folder_name_hint), { onSubmit(it)?.message() }, onDismiss)

/**
 * The one naming dialog (folders, diaries #233). [onSubmit] returns the string resource of an error
 * to show, or null when done.
 */
@Composable
fun NameDialog(
    title: String,
    confirmLabel: String,
    initial: String,
    hint: String,
    onSubmit: suspend (String) -> Int?,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initial) }
    var error by remember { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    val palette = CommunisTheme.palette
    val submit: () -> Unit = {
        if (!busy) {
            busy = true
            scope.launch {
                val e = onSubmit(name)
                busy = false
                if (e == null) onDismiss() else error = e
            }
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.raised,
        titleContentColor = palette.ink,
        textContentColor = palette.muted,
        shape = CommunisTheme.shapes.large,
        title = { Text(title, style = CommunisTheme.typography.titleLarge) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    error = null
                },
                singleLine = true,
                label = { Text(hint) },
                isError = error != null,
                supportingText = error?.let { e -> { Text(stringResource(e)) } },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                textStyle = CommunisTheme.typography.bodyLarge,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.accentText,
                    unfocusedBorderColor = palette.chipStroke,
                    focusedLabelColor = palette.accentText,
                    unfocusedLabelColor = palette.faint,
                    cursorColor = palette.accentText,
                    focusedTextColor = palette.ink,
                    unfocusedTextColor = palette.ink,
                ),
                modifier = Modifier.focusRequester(focus),
            )
        },
        confirmButton = {
            TextButton(onClick = submit, enabled = !busy) {
                Text(confirmLabel, style = CommunisTheme.typography.labelLarge, color = palette.accentText)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.folder_name_cancel), style = CommunisTheme.typography.labelLarge, color = palette.muted)
            }
        },
    )
}

private fun FolderNameError.message(): Int = when (this) {
    FolderNameError.Blank -> R.string.folder_name_blank
    FolderNameError.TooLong -> R.string.folder_name_too_long
    FolderNameError.Duplicate -> R.string.folder_name_duplicate
    FolderNameError.BuiltIn -> R.string.folder_built_in
}

@Preview
@Composable
private fun FolderNameDialogPreview() {
    CommunisTheme(darkTheme = true) {
        FolderNameDialog("New folder", "Create", "Anime", onSubmit = { FolderNameError.Duplicate }, onDismiss = {})
    }
}
