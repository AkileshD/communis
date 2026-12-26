package io.github.akileshd.communis.feature.diary.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.component.EmptyNote
import io.github.akileshd.communis.core.designsystem.component.coverFrame
import io.github.akileshd.communis.core.designsystem.component.labelRes
import io.github.akileshd.communis.core.designsystem.component.openEntry
import io.github.akileshd.communis.core.designsystem.component.rememberDayLongMonthFormatter
import io.github.akileshd.communis.core.designsystem.component.rememberMonthYearFormatter
import io.github.akileshd.communis.core.designsystem.cover.CoverPalettes
import io.github.akileshd.communis.core.designsystem.cover.CoverTitle
import io.github.akileshd.communis.core.designsystem.cover.CoverUi
import io.github.akileshd.communis.core.designsystem.cover.EntryCover
import io.github.akileshd.communis.core.designsystem.icon.CommunisIcons
import io.github.akileshd.communis.core.designsystem.motion.CoverSection
import io.github.akileshd.communis.core.designsystem.motion.coverKey
import io.github.akileshd.communis.core.designsystem.motion.sharedCover
import io.github.akileshd.communis.domain.details.FixedStamp
import io.github.akileshd.communis.domain.details.Stamp
import io.github.akileshd.communis.domain.model.Diary
import io.github.akileshd.communis.domain.model.DiarySummary
import io.github.akileshd.communis.feature.diary.domain.DiaryLayout
import io.github.akileshd.communis.feature.diary.domain.DiaryMark
import io.github.akileshd.communis.feature.diary.domain.DiaryMonth
import io.github.akileshd.communis.feature.diary.domain.DiarySpeech
import io.github.akileshd.communis.feature.diary.domain.MarkWords
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun DiaryRoute(
    onBack: () -> Unit,
    onOpenEntry: (String) -> Unit,
    viewModel: DiaryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val summaries by viewModel.manage.collectAsStateWithLifecycle()
    var managing by rememberSaveable { mutableStateOf(false) }
    DiaryScreen(
        state = state,
        onBack = onBack,
        onManage = { managing = true },
        onSelect = viewModel::select,
        onOpenEntry = onOpenEntry,
    )
    if (managing) {
        ManageDiariesSheet(
            diaries = summaries,
            onDismiss = { managing = false },
            onCreate = viewModel::create,
            onRename = viewModel::rename,
            onDelete = viewModel::delete,
            onSetHidden = viewModel::setHidden,
            onReorder = viewModel::reorder,
        )
    }
}

@Composable
fun DiaryScreen(
    state: DiaryUiState,
    onBack: () -> Unit,
    onManage: () -> Unit,
    onSelect: (String) -> Unit,
    onOpenEntry: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sizes = CommunisTheme.sizes
    Column(modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().heightIn(min = sizes.touchTarget), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(CommunisIcons.Back, stringResource(R.string.nav_back), Modifier.size(sizes.icon))
            }
            Text(
                text = stringResource(R.string.diary_title),
                style = CommunisTheme.typography.titleLarge,
                color = CommunisTheme.palette.ink,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            IconButton(onClick = onManage) {
                Icon(CommunisIcons.More, stringResource(R.string.diary_manage), Modifier.size(sizes.icon))
            }
        }
        when (state) {
            DiaryUiState.Loading -> Unit
            DiaryUiState.Error -> EmptyNote(stringResource(R.string.dbfail_body))
            is DiaryUiState.Ready -> {
                val selected = state.selected
                DiaryTabs(state.tabs, selected.id, onSelect)
                // One scroll position per tab, kept while the screen is on the back stack.
                val listState = rememberSaveable(selected.id, saver = LazyListState.Saver) { LazyListState() }
                when {
                    state.months.isNotEmpty() -> DiaryList(state.months, listState, onOpenEntry)
                    selected.isOthers -> EmptyNote(stringResource(R.string.diary_others_empty))
                    else -> EmptyNote(stringResource(R.string.diary_empty, selected.name))
                }
            }
        }
    }
}

/** Scrollable tabs (#234): the open one in Ink with a Marigold underline, the rest Faint. */
@Composable
private fun DiaryTabs(tabs: List<DiaryTab>, selectedId: String, onSelect: (String) -> Unit) {
    val spacing = CommunisTheme.spacing
    val palette = CommunisTheme.palette
    val rowState = rememberLazyListState()
    val index = tabs.indexOfFirst { it.id == selectedId }
    LaunchedEffect(index) { if (index >= 0) rowState.animateScrollToItem(index) }
    Column {
        LazyRow(
            state = rowState,
            contentPadding = PaddingValues(horizontal = spacing.gutter - spacing.sm),
            modifier = Modifier.fillMaxWidth().selectableGroup(),
        ) {
            items(tabs, key = { it.id }) { tab ->
                val on = tab.id == selectedId
                Column(
                    modifier = Modifier
                        .heightIn(min = CommunisTheme.sizes.touchTarget)
                        .width(IntrinsicSize.Max)
                        .selectable(selected = on, role = Role.Tab, onClick = { onSelect(tab.id) })
                        .padding(horizontal = spacing.sm),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Spacer(Modifier.weight(1f, fill = false))
                    Text(
                        text = if (tab.isOthers) stringResource(R.string.diary_others) else tab.name,
                        style = CommunisTheme.type.rowAction,
                        color = if (on) palette.ink else palette.faint,
                        maxLines = 1,
                        modifier = Modifier.padding(vertical = spacing.sm),
                    )
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(CommunisTheme.sizes.diaryTabUnderline)
                            .background(if (on) palette.accent else palette.background),
                    )
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(CommunisTheme.sizes.hairline).background(palette.hairline))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DiaryList(months: List<DiaryMonth<DiaryRowUi>>, listState: LazyListState, onOpenEntry: (String) -> Unit) {
    val monthFormat = rememberMonthYearFormatter()
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(bottom = CommunisTheme.spacing.xxl),
        modifier = Modifier.fillMaxSize().navigationBarsPadding(),
    ) {
        months.forEach { month ->
            stickyHeader(key = "m-${month.month}", contentType = "month") {
                MonthBand(monthFormat.format(month.month).uppercase())
            }
            itemsIndexed(month.rows, key = { _, r -> r.id }, contentType = { _, _ -> "row" }) { _, row ->
                DiaryRowItem(row, onClick = { onOpenEntry(row.id) })
            }
        }
    }
}

/** Month band (#234): Raised, Inter Tight 500 caps 11 sp, Muted, 32 dp. */
@Composable
private fun MonthBand(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = CommunisTheme.sizes.diaryMonthBand)
            .background(CommunisTheme.palette.raised)
            .padding(horizontal = CommunisTheme.spacing.gutter)
            .semantics { heading() },
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(text, style = CommunisTheme.type.diaryMonth, color = CommunisTheme.palette.muted)
    }
}

/**
 * One diary row (#234): the day in a box, a 2:3 cover, the title on one line and the marks line;
 * a hairline under the text column. TalkBack reads it as one button.
 */
@Composable
internal fun DiaryRowItem(row: DiaryRowUi, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val spacing = CommunisTheme.spacing
    val sizes = CommunisTheme.sizes
    val palette = CommunisTheme.palette
    val untitled = stringResource(R.string.entry_untitled)
    val label = row.title ?: untitled
    val speech = rowSpeech(row, label)
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .heightIn(min = sizes.diaryRowHeight)
            .openEntry(row.id, CoverSection.DIARY, label, interaction, onClick)
            .clearAndSetSemantics {
                contentDescription = speech
                role = Role.Button
            }
            .padding(start = spacing.gutter),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .sizeIn(minWidth = sizes.diaryDayBox, minHeight = sizes.diaryDayBox)
                .border(sizes.hairline, palette.chipStroke, CommunisTheme.shapes.small)
                .padding(spacing.xxs),
            contentAlignment = Alignment.Center,
        ) {
            // Every box is as wide as two digits, so covers line up at any font size.
            Text(TWO_DIGITS, style = CommunisTheme.type.diaryDay, color = palette.ink, modifier = Modifier.alpha(0f))
            Text(row.date.dayOfMonth.toString(), style = CommunisTheme.type.diaryDay, color = palette.ink)
        }
        Spacer(Modifier.width(spacing.sm))
        EntryCover(
            cover = row.cover,
            titleSize = CoverTitle.Initial,
            modifier = Modifier
                .sharedCover(coverKey(CoverSection.DIARY, row.id))
                .size(sizes.diaryCoverWidth, sizes.diaryCoverHeight)
                .coverFrame(CommunisTheme.shapeTokens.coverSmall),
        )
        Spacer(Modifier.width(spacing.sm))
        Box(Modifier.weight(1f).fillMaxHeight()) {
            Column(
                modifier = Modifier.align(Alignment.CenterStart).padding(end = spacing.gutter, top = spacing.xs, bottom = spacing.xs),
            ) {
                Text(
                    text = label,
                    style = CommunisTheme.type.diaryTitle,
                    color = palette.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (row.marks.isNotEmpty()) {
                    Spacer(Modifier.height(spacing.xxs))
                    MarksLine(row.marks)
                }
            }
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(sizes.hairline).background(palette.hairline))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MarksLine(marks: List<DiaryMark>) {
    val line = DiaryLayout.line(marks)
    val spacing = CommunisTheme.spacing
    val palette = CommunisTheme.palette
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
        verticalArrangement = Arrangement.spacedBy(spacing.xxs),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        line.shown.forEach { mark ->
            Icon(mark.icon(), contentDescription = null, tint = palette.muted, modifier = Modifier.size(CommunisTheme.sizes.stampIcon))
        }
        if (line.overflow > 0) {
            Text(stringResource(R.string.diary_more_marks, line.overflow), style = CommunisTheme.type.meta, color = palette.muted)
        }
    }
}

private const val TWO_DIGITS = "28"

private fun DiaryMark.icon(): ImageVector = when (this) {
    DiaryMark.Pinned -> CommunisIcons.Pin
    DiaryMark.First -> CommunisIcons.First
    DiaryMark.Again -> CommunisIcons.Again
    is DiaryMark.Stamps -> CommunisIcons.Stamp
    DiaryMark.Unfinished -> CommunisIcons.Unfinished
    DiaryMark.Moment -> CommunisIcons.Moment
    DiaryMark.Voice -> CommunisIcons.Mic
    DiaryMark.Thread -> CommunisIcons.Link
    DiaryMark.Comfort -> CommunisIcons.Comfort
}

@Composable
private fun rowSpeech(row: DiaryRowUi, title: String): String {
    val resources = LocalResources.current
    val date = rememberDayLongMonthFormatter().format(row.date)
    val words = MarkWords(
        pinned = stringResource(R.string.diary_mark_pinned),
        first = stringResource(R.string.diary_mark_first),
        again = stringResource(R.string.diary_mark_again),
        stamps = { resources.getString(R.string.diary_mark_stamps, it) },
        and = stringResource(R.string.diary_mark_and),
        unfinished = stringResource(R.string.diary_mark_unfinished),
        moment = stringResource(R.string.diary_mark_moment),
        voice = stringResource(R.string.diary_mark_voice),
        thread = stringResource(R.string.diary_mark_thread),
        comfort = stringResource(R.string.diary_mark_comfort),
    )
    return DiarySpeech.describe(date, title, row.marks, words) { s ->
        when (s) {
            is Stamp.Fixed -> resources.getString(s.stamp.labelRes())
            is Stamp.Custom -> s.word
        }
    }
}

// --- Previews: a full tab over two months with every mark, no marks and a long title; an empty tab. ---

internal fun previewDiaryMonths(): List<DiaryMonth<DiaryRowUi>> {
    fun row(n: Int, title: String?, date: LocalDate, key: String, marks: List<DiaryMark>) =
        DiaryRowUi("r$n", title, date, CoverUi.Default(CoverPalettes.forEntry(key, "r$n"), title), marks)
    val all = listOf(
        DiaryMark.Pinned, DiaryMark.Again,
        DiaryMark.Stamps(listOf(Stamp.Fixed(FixedStamp.CRIED), Stamp.Fixed(FixedStamp.MOVED))),
        DiaryMark.Unfinished, DiaryMark.Moment, DiaryMark.Voice, DiaryMark.Thread, DiaryMark.Comfort,
    )
    return listOf(
        DiaryMonth(
            YearMonth.of(2026, 12),
            listOf(
                row(1, "Perfect Days", LocalDate.of(2026, 12, 17), "dusk", all),
                row(2, "Aftersun", LocalDate.of(2026, 12, 9), "ember", listOf(DiaryMark.First, DiaryMark.Voice)),
                row(3, "Portrait of a Lady on Fire, seen again on a winter night with the lights off", LocalDate.of(2026, 12, 2), "slate", emptyList()),
            ),
        ),
        DiaryMonth(
            YearMonth.of(2026, 11),
            listOf(
                row(4, "Past Lives", LocalDate.of(2026, 11, 28), "tide", listOf(DiaryMark.Stamps(listOf(Stamp.Custom("harbour"))))),
                row(5, null, LocalDate.of(2026, 11, 3), "moss", listOf(DiaryMark.Pinned)),
            ),
        ),
    )
}

private val previewTabs = listOf(DiaryTab("a", "Anime & Manga"), DiaryTab("m", "Movies"), DiaryTab("t", "TV"), DiaryTab("b", "Books"), DiaryTab("g", "Games"), DiaryTab.Others)

@Composable
private fun DiaryPreview(dark: Boolean, state: DiaryUiState) {
    CommunisTheme(darkTheme = dark) {
        Surface(color = CommunisTheme.palette.background) {
            DiaryScreen(state, {}, {}, {}, {})
        }
    }
}

@Preview(showBackground = true, heightDp = 760)
@Composable
private fun DiaryScreenPreview() = DiaryPreview(false, DiaryUiState.Ready(previewTabs, previewTabs[1], previewDiaryMonths()))

@Preview(showBackground = true, heightDp = 760, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DiaryScreenDarkPreview() = DiaryPreview(true, DiaryUiState.Ready(previewTabs, previewTabs[1], previewDiaryMonths()))

@Preview(showBackground = true, heightDp = 760, fontScale = 2f)
@Composable
private fun DiaryScreenLargeFontPreview() = DiaryPreview(false, DiaryUiState.Ready(previewTabs, previewTabs[1], previewDiaryMonths()))

@Preview(showBackground = true, heightDp = 400)
@Composable
private fun DiaryEmptyTabPreview() = DiaryPreview(false, DiaryUiState.Ready(previewTabs, previewTabs[3], emptyList()))

@Preview(showBackground = true, heightDp = 400, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DiaryEmptyTabDarkPreview() = DiaryPreview(true, DiaryUiState.Ready(previewTabs, previewTabs[3], emptyList()))

@Preview(showBackground = true, heightDp = 400)
@Composable
private fun DiaryEmptyOthersPreview() = DiaryPreview(false, DiaryUiState.Ready(previewTabs, DiaryTab.Others, emptyList()))

internal fun previewSummaries(): List<DiarySummary> = listOf(
    DiarySummary(Diary("a", "Anime & Manga", 0, Instant.EPOCH, io.github.akileshd.communis.domain.model.BuiltInDiary.ANIME_MANGA), 12),
    DiarySummary(Diary("m", "Movies", 1, Instant.EPOCH, io.github.akileshd.communis.domain.model.BuiltInDiary.MOVIES), 40),
    DiarySummary(Diary("t", "TV", 2, Instant.EPOCH, io.github.akileshd.communis.domain.model.BuiltInDiary.TV), 3),
    DiarySummary(Diary("g", "Games", 4, Instant.EPOCH), 1),
    DiarySummary(Diary("b", "Books", 3, Instant.EPOCH, io.github.akileshd.communis.domain.model.BuiltInDiary.BOOKS, hidden = true), 7),
)
