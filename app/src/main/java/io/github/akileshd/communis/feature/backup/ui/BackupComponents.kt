package io.github.akileshd.communis.feature.backup.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.icon.CommunisIcons
import java.text.NumberFormat

/** The page of Back up and Restore: a Back button when leaving is allowed, then the gate layout. */
@Composable
internal fun BackupPage(title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val spacing = CommunisTheme.spacing
    val sizes = CommunisTheme.sizes
    Column(modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(sizes.touchTarget), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(CommunisIcons.Back, contentDescription = stringResource(R.string.nav_back), modifier = Modifier.size(sizes.icon))
                }
            }
        }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = spacing.lg, end = spacing.lg, top = spacing.md, bottom = spacing.xxl),
        ) {
            Column(Modifier.widthIn(max = sizes.readingColumnMax)) {
                Text(title, style = CommunisTheme.typography.displaySmall, color = CommunisTheme.palette.ink, modifier = Modifier.semantics { heading() })
                Spacer(Modifier.height(spacing.lg))
                content()
            }
        }
    }
}

@Composable
internal fun Paragraph(text: String) {
    Text(text, style = CommunisTheme.typography.bodyLarge, color = CommunisTheme.palette.ink)
    Spacer(Modifier.height(CommunisTheme.spacing.md))
}

/** A quiet line in Muted (warnings, what was skipped, file names). */
@Composable
internal fun QuietLine(text: String, modifier: Modifier = Modifier) {
    Text(text, style = CommunisTheme.type.metaLarge, color = CommunisTheme.palette.muted, modifier = modifier)
}

/** A calm one-line message read out when it appears (errors, results). */
@Composable
internal fun StatusLine(text: String, isError: Boolean = false) {
    Text(
        text,
        style = CommunisTheme.typography.bodyLarge,
        color = if (isError) CommunisTheme.palette.error else CommunisTheme.palette.ink,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
    Spacer(Modifier.height(CommunisTheme.spacing.md))
}

@Composable
internal fun QuietButton(text: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.heightIn(min = CommunisTheme.sizes.touchTarget)) {
        Text(text, style = CommunisTheme.type.action, color = CommunisTheme.palette.muted)
    }
}

/**
 * A hidden-by-default password field: label in Meta, Inter Tight text, a hairline underline that
 * turns Marigold when focused, a Show/Hide text toggle. [state] must not be saveable (#192).
 */
@Composable
internal fun PasswordField(
    state: TextFieldState,
    label: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    imeAction: ImeAction = ImeAction.Next,
    onDone: () -> Unit = {},
) {
    val palette = CommunisTheme.palette
    val spacing = CommunisTheme.spacing
    var visible by rememberSaveable { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Column(modifier.fillMaxWidth()) {
        Text(label, style = CommunisTheme.type.meta, color = palette.muted)
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicSecureTextField(
                state = state,
                textObfuscationMode = if (visible) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
                textStyle = CommunisTheme.typography.bodyLarge.copy(color = palette.ink),
                cursorBrush = SolidColor(palette.accent),
                interactionSource = interaction,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = imeAction),
                onKeyboardAction = KeyboardActionHandler { if (imeAction == ImeAction.Done) onDone() },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = CommunisTheme.sizes.touchTarget)
                    .padding(vertical = spacing.sm)
                    .semantics {
                        contentDescription = label
                        if (error != null) error(error)
                    },
            )
            TextButton(onClick = { visible = !visible }, modifier = Modifier.heightIn(min = CommunisTheme.sizes.touchTarget)) {
                Text(stringResource(if (visible) R.string.backup_hide else R.string.backup_show), style = CommunisTheme.type.action, color = palette.muted)
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(if (focused) CommunisTheme.sizes.progressBar else CommunisTheme.sizes.hairline)
                .background(if (focused) palette.accent else palette.hairline),
        )
        if (error != null) {
            Spacer(Modifier.height(spacing.xxs))
            Text(error, style = CommunisTheme.type.metaLarge, color = palette.error)
        }
        Spacer(Modifier.height(spacing.md))
    }
}

/** "Backing up…" / "Checking the backup…": the title, a thin determinate bar and "1,240 of 3,800 files". */
@Composable
internal fun ProgressBlock(title: String, done: Int, total: Int) {
    val palette = CommunisTheme.palette
    val spacing = CommunisTheme.spacing
    val format = remember { NumberFormat.getIntegerInstance() }
    val count = if (total > 0) pluralStringResource(R.plurals.backup_progress, total, format.format(done), format.format(total)) else ""
    val fraction = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
    Text(title, style = CommunisTheme.typography.bodyLarge, color = palette.ink)
    Spacer(Modifier.height(spacing.md))
    Box(
        Modifier
            .fillMaxWidth()
            .height(CommunisTheme.sizes.progressBar)
            .background(palette.hairline)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                contentDescription = count.ifEmpty { title }
            },
    ) {
        Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(palette.accent))
    }
    Spacer(Modifier.height(spacing.xs))
    Text(count, style = CommunisTheme.type.meta, color = palette.faint)
    Spacer(Modifier.height(spacing.md))
}

/** Empties a password field (Compose's own text buffer can't be zeroed; this is the most it allows). */
internal fun TextFieldState.wipe() = clearText()

/** The field's text as a CharArray for the KDF; the caller clears it. */
internal fun TextFieldState.toChars(): CharArray = CharArray(text.length) { text[it] }
