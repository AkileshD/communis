package io.github.akileshd.communis.feature.updates.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.core.net.toUri
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.component.CommunisSheet
import io.github.akileshd.communis.core.designsystem.component.MarkdownBody
import io.github.akileshd.communis.core.designsystem.component.PrimaryButton
import io.github.akileshd.communis.core.designsystem.component.SectionLabel
import io.github.akileshd.communis.core.designsystem.component.SheetTitle
import io.github.akileshd.communis.core.network.update.UpdateChecker
import io.github.akileshd.communis.domain.text.Markdown

/** Opens one of the app's constant https pages in the browser (#206: never a URL from the network). */
fun openInBrowser(context: Context, url: String = UpdateChecker.RELEASES_PAGE) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addCategory(Intent.CATEGORY_BROWSABLE))
    } catch (e: ActivityNotFoundException) {
        // No browser: nothing to open, and nothing to tell beyond the page staying shut.
    }
}

/** Whichever sheet [sheet] is, in the app's sheet style (DESIGN.md → Phase 6). */
@Composable
fun UpdateSheet(
    sheet: UpdateSheetUi,
    onWhatsNewDone: () -> Unit,
    onCheckDaily: () -> Unit,
    onNotNow: () -> Unit,
    onGetIt: (String) -> Unit,
    onLater: (String) -> Unit,
) {
    when (sheet) {
        is UpdateSheetUi.WhatsNew -> WhatsNewSheet(sheet.version, sheet.text, onWhatsNewDone)
        UpdateSheetUi.Question -> CommunisSheet(onNotNow) { QuestionContent(onCheckDaily, onNotNow) }
        is UpdateSheetUi.Prompt -> CommunisSheet({ onLater(sheet.version) }) {
            PromptContent(sheet.version, onGetIt = { onGetIt(sheet.version) }, onLater = { onLater(sheet.version) })
        }
    }
}

@Composable
private fun QuestionContent(onCheckDaily: () -> Unit, onNotNow: () -> Unit) {
    val spacing = CommunisTheme.spacing
    SheetTitle(stringResource(R.string.update_question_title))
    Text(
        stringResource(R.string.update_question_body),
        style = CommunisTheme.typography.bodyMedium,
        color = CommunisTheme.palette.reading,
        modifier = Modifier.padding(horizontal = spacing.lg),
    )
    Spacer(Modifier.height(spacing.lg))
    PrimaryButton(stringResource(R.string.update_check_daily), onCheckDaily, Modifier.padding(horizontal = spacing.lg))
    SheetTextButton(stringResource(R.string.update_not_now), onNotNow)
}

@Composable
private fun PromptContent(version: String, onGetIt: () -> Unit, onLater: () -> Unit) {
    val spacing = CommunisTheme.spacing
    SheetTitle(stringResource(R.string.update_prompt_title, version))
    Text(
        stringResource(R.string.update_prompt_body),
        style = CommunisTheme.typography.bodyMedium,
        color = CommunisTheme.palette.muted,
        modifier = Modifier.padding(horizontal = spacing.lg),
    )
    Spacer(Modifier.height(spacing.lg))
    PrimaryButton(stringResource(R.string.update_get_it), onGetIt, Modifier.padding(horizontal = spacing.lg))
    SheetTextButton(stringResource(R.string.update_later), onLater)
}

/** What's new (#208): the version's changelog section in the reading style, scrolling inside the sheet. */
@Composable
fun WhatsNewSheet(version: String, text: String, onDone: () -> Unit) {
    val spacing = CommunisTheme.spacing
    val blocks = remember(text) { Markdown.parse(text) }
    val windowHeight = LocalWindowInfo.current.containerSize.height
    val maxHeight = with(LocalDensity.current) { (windowHeight * WHATS_NEW_MAX_HEIGHT).toDp() }
    CommunisSheet(onDone) {
        SectionLabel(stringResource(R.string.whats_new_label), Modifier.padding(horizontal = spacing.lg))
        SheetTitle(stringResource(R.string.whats_new_title, version))
        Column(
            Modifier
                .heightIn(max = maxHeight)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.lg),
        ) {
            if (blocks.isEmpty()) {
                Text(stringResource(R.string.whats_new_empty), style = CommunisTheme.typography.bodyMedium, color = CommunisTheme.palette.muted)
            } else {
                MarkdownBody(blocks)
            }
        }
        SheetTextButton(stringResource(R.string.whats_new_done), onDone)
    }
}

@Composable
private fun SheetTextButton(text: String, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = CommunisTheme.spacing.lg)
            .heightIn(min = CommunisTheme.sizes.touchTarget),
    ) {
        Text(text, style = CommunisTheme.type.action, color = CommunisTheme.palette.muted)
    }
}

/** The sheet's column may take most of the screen before it scrolls. */
private const val WHATS_NEW_MAX_HEIGHT = 0.6f

@Preview(showBackground = true)
@Composable
private fun QuestionPreview() {
    CommunisTheme(darkTheme = false) {
        Surface(color = CommunisTheme.palette.raised) { Column { QuestionContent({}, {}) } }
    }
}

@Preview(showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun QuestionDarkPreview() {
    CommunisTheme(darkTheme = true) {
        Surface(color = CommunisTheme.palette.raised) { Column { QuestionContent({}, {}) } }
    }
}

@Preview(showBackground = true)
@Composable
private fun PromptPreview() {
    CommunisTheme(darkTheme = false) {
        Surface(color = CommunisTheme.palette.raised) { Column { PromptContent("1.1.0", {}, {}) } }
    }
}

@Preview(showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PromptDarkPreview() {
    CommunisTheme(darkTheme = true) {
        Surface(color = CommunisTheme.palette.raised) { Column { PromptContent("1.1.0", {}, {}) } }
    }
}
