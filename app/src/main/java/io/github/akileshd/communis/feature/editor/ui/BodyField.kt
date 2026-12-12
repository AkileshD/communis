package io.github.akileshd.communis.feature.editor.ui

import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.content.MediaType
import androidx.compose.foundation.content.consume
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.foundation.content.hasMediaType
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import io.github.akileshd.communis.feature.share.ShareIntentRules

/**
 * The editor body (DECISIONS.md #113). It accepts images from paste or the keyboard through
 * `Modifier.contentReceiver`, which is `@ExperimentalFoundationApi` and only works on the
 * state-based [BasicTextField]; this is the only file that opts in. The ViewModel keeps its
 * [TextFieldValue]; the two are synced here (text and selection) so formatting keeps working.
 * Text content keeps its normal behaviour; the first acceptable image item goes to [onImage].
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BodyField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    onImage: (String) -> Unit,
    ownPackage: String,
    textStyle: TextStyle,
    cursorBrush: Brush,
    keyboardOptions: KeyboardOptions,
    modifier: Modifier = Modifier,
    /** The field gained focus, with its own cursor: the ViewModel learns which piece is active. */
    onFocused: (TextRange) -> Unit = {},
    placeholder: @Composable () -> Unit,
) {
    val state = rememberTextFieldState(value.text, value.selection)
    val sync = remember { FieldSync(value) }
    val latestOnChange by rememberUpdatedState(onValueChange)
    val latestOnImage by rememberUpdatedState(onImage)
    val latestOnFocused by rememberUpdatedState(onFocused)

    // ViewModel → field: loads, formatting buttons, inserted blocks; never the field's own echoes (#163).
    LaunchedEffect(value.text, value.selection) { if (sync.valueArrived(value)) state.syncFrom(value) }
    // Field → ViewModel (typing, IME, paste of text).
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() to state.selection }.collect { (text, selection) ->
            val now = TextFieldValue(text, selection)
            if (sync.fieldChanged(now)) latestOnChange(now)
        }
    }

    BasicTextField(
        state = state,
        textStyle = textStyle,
        cursorBrush = cursorBrush,
        keyboardOptions = keyboardOptions,
        lineLimits = TextFieldLineLimits.MultiLine(),
        modifier = modifier.onFocusChanged { if (it.isFocused) latestOnFocused(state.selection) }.contentReceiver { content ->
            if (!content.hasMediaType(MediaType.Image)) return@contentReceiver content
            var taken = false
            content.consume { item ->
                val uri: Uri? = item.uri
                val ok = !taken && uri != null &&
                    ShareIntentRules.acceptsUri(ShareIntentRules.UriParts(uri.toString(), uri.scheme, uri.authority), ownPackage)
                if (ok && uri != null) {
                    taken = true
                    latestOnImage(uri.toString())
                }
                // Only the image item is consumed; text items fall through to normal text handling.
                ok
            }
        },
        decorator = { inner ->
            Box {
                if (state.text.isEmpty()) placeholder()
                inner()
            }
        },
    )
}

private fun TextFieldState.syncFrom(value: TextFieldValue) {
    if (text.toString() == value.text && selection == value.selection) return
    edit {
        if (toString() != value.text) replace(0, length, value.text)
        selection = TextRange(value.selection.start.coerceIn(0, length), value.selection.end.coerceIn(0, length))
    }
}
