package io.github.akileshd.communis.feature.search.ui

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.component.EmptyNote
import io.github.akileshd.communis.core.designsystem.component.EmptyStateRules
import io.github.akileshd.communis.core.designsystem.component.coverFrame
import io.github.akileshd.communis.core.designsystem.component.openEntry
import io.github.akileshd.communis.core.designsystem.component.rememberDateFormatter
import io.github.akileshd.communis.core.designsystem.component.rememberShortDateFormatter
import io.github.akileshd.communis.core.designsystem.cover.CoverPalettes
import io.github.akileshd.communis.core.designsystem.cover.CoverTitle
import io.github.akileshd.communis.core.designsystem.cover.CoverUi
import io.github.akileshd.communis.core.designsystem.cover.EntryCover
import io.github.akileshd.communis.core.designsystem.icon.CommunisIcons
import io.github.akileshd.communis.core.designsystem.motion.CoverSection
import io.github.akileshd.communis.core.designsystem.motion.coverKey
import io.github.akileshd.communis.core.designsystem.motion.rememberReducedMotion
import io.github.akileshd.communis.core.designsystem.motion.sharedCover
import io.github.akileshd.communis.domain.model.SearchExcerpt
import io.github.akileshd.communis.domain.model.SearchFilters
import java.time.LocalDate

@Composable
fun SearchRoute(
    onOpenEntry: (String) -> Unit,
    focusRequested: Boolean,
    onFocusConsumed: () -> Unit,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SearchScreen(
        state = state,
        focusRequested = focusRequested,
        onFocusConsumed = onFocusConsumed,
        onQueryChange = viewModel::onQueryChange,
        onClearQuery = viewModel::onClearQuery,
        onDateRange = viewModel::onDateRange,
        onFolder = viewModel::onFolder,
        onPinnedToggle = viewModel::onPinnedToggle,
        onHasPhotoToggle = viewModel::onHasPhotoToggle,
        onClearFilters = viewModel::onClearFilters,
        onOpenEntry = onOpenEntry,
    )
}

/** Search (DESIGN.md → Search, DECISIONS.md #107): field, filter chips, compact result rows. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    state: SearchUiState,
    focusRequested: Boolean,
    onFocusConsumed: () -> Unit,
    onQueryChange: (String) -> Unit,
    onClearQuery: () -> Unit,
    onDateRange: (LocalDate?, LocalDate?) -> Unit,
    onFolder: (String?) -> Unit,
    onPinnedToggle: () -> Unit,
    onHasPhotoToggle: () -> Unit,
    onClearFilters: () -> Unit,
    onOpenEntry: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = CommunisTheme.spacing
    var showDates by rememberSaveable { mutableStateOf(false) }
    var showFolders by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()

    Column(modifier.fillMaxSize().statusBarsPadding()) {
        SearchField(
            query = state.query,
            focusRequested = focusRequested,
            onFocusConsumed = onFocusConsumed,
            onQueryChange = onQueryChange,
            onClear = onClearQuery,
            modifier = Modifier.padding(start = spacing.gutter, end = spacing.gutter, top = spacing.md),
        )
        FilterChips(
            filters = state.filters,
            chips = state.chips,
            folderName = state.folderName,
            onDate = { showDates = true },
            onFolder = { showFolders = true },
            onPinnedToggle = onPinnedToggle,
            onHasPhotoToggle = onHasPhotoToggle,
            onClearFilters = onClearFilters,
        )
        when (val content = state.content) {
            SearchContent.Idle -> EmptyNote(stringResource(R.string.search_idle), padding = PaddingValues(horizontal = CommunisTheme.spacing.gutter, vertical = CommunisTheme.spacing.md))
            SearchContent.Loading -> Note(stringResource(R.string.search_loading))
            SearchContent.InvalidRange -> Note(stringResource(R.string.search_invalid_range))
            SearchContent.Error -> Note(stringResource(R.string.search_error))
            is SearchContent.Results -> if (content.items.isEmpty()) {
                NothingMatches(filtersOn = !state.filters.isEmpty, onClearFilters = onClearFilters)
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(bottom = spacing.xl),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    item(key = "count") {
                        Text(
                            text = pluralStringResource(R.plurals.search_result_count, content.items.size, content.items.size).uppercase(),
                            style = CommunisTheme.type.sectionLabel,
                            color = CommunisTheme.palette.muted,
                            modifier = Modifier
                                .padding(start = spacing.gutter, end = spacing.gutter, top = spacing.xs, bottom = spacing.xs)
                                .semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                    items(content.items, key = { it.id }) { item ->
                        ResultRow(item, onClick = { onOpenEntry(item.id) })
                    }
                }
            }
        }
    }

    if (showDates) {
        DateRangeDialog(
            from = state.filters.from,
            to = state.filters.to,
            onDismiss = { showDates = false },
            onConfirm = { from, to ->
                showDates = false
                onDateRange(from, to)
            },
        )
    }
    if (showFolders) {
        ModalBottomSheet(
            onDismissRequest = { showFolders = false },
            containerColor = CommunisTheme.palette.raised,
            contentColor = CommunisTheme.palette.ink,
            tonalElevation = CommunisTheme.elevation.none,
        ) {
            FolderSheet(
                folders = state.folders,
                selected = state.filters.folderId,
                onSelect = { id ->
                    showFolders = false
                    onFolder(id)
                },
            )
        }
    }
}

@Composable
private fun SearchField(
    query: String,
    focusRequested: Boolean,
    onFocusConsumed: () -> Unit,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = CommunisTheme.palette
    val sizes = CommunisTheme.sizes
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    LaunchedEffect(focusRequested) {
        if (focusRequested) {
            focus.requestFocus()
            keyboard?.show()
            onFocusConsumed()
        }
    }
    val label = stringResource(R.string.search_hint)
    Surface(
        shape = CommunisTheme.shapeTokens.chip,
        color = palette.raised,
        contentColor = palette.ink,
        border = BorderStroke(sizes.hairline, palette.chipStroke),
        modifier = modifier.fillMaxWidth().heightIn(min = sizes.touchTarget),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                CommunisIcons.Search,
                contentDescription = null,
                tint = palette.faint,
                modifier = Modifier.padding(start = CommunisTheme.spacing.sm).size(sizes.icon),
            )
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = CommunisTheme.typography.bodyLarge.copy(color = palette.ink),
                cursorBrush = SolidColor(palette.accentText),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    keyboard?.hide()
                    focusManager.clearFocus()
                }),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = CommunisTheme.spacing.sm)
                    .focusRequester(focus)
                    .semantics { contentDescription = label },
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(label, style = CommunisTheme.typography.bodyLarge, color = palette.faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        inner()
                    }
                },
            )
            if (query.isNotEmpty()) {
                IconButton(onClick = onClear) {
                    Icon(
                        CommunisIcons.Close,
                        contentDescription = stringResource(R.string.search_clear),
                        tint = palette.muted,
                        modifier = Modifier.size(sizes.icon),
                    )
                }
            }
        }
    }
}

/**
 * Draws [chips] in the order it gets (#117): one scrolling row that goes back to its start whenever a
 * filter changes, or, at large font sizes, a row that wraps.
 */
@Composable
private fun FilterChips(
    filters: SearchFilters,
    chips: List<FilterChipSlot>,
    folderName: String?,
    onDate: () -> Unit,
    onFolder: () -> Unit,
    onPinnedToggle: () -> Unit,
    onHasPhotoToggle: () -> Unit,
    onClearFilters: () -> Unit,
) {
    val spacing = CommunisTheme.spacing
    val dates = rememberShortDateFormatter()
    val dateLabel = when {
        filters.from != null && filters.to != null -> stringResource(R.string.search_date_range, dates.format(filters.from), dates.format(filters.to))
        filters.from != null -> stringResource(R.string.search_date_from, dates.format(filters.from))
        filters.to != null -> stringResource(R.string.search_date_to, dates.format(filters.to))
        else -> stringResource(R.string.search_filter_date)
    }
    val on = stringResource(R.string.search_filter_on)
    val off = stringResource(R.string.search_filter_off)
    val chipContent: @Composable () -> Unit = {
        chips.forEach { chip ->
            val state = if (chip.active) on else off
            key(chip.kind) {
                when (chip.kind) {
                    FilterChipKind.Date -> FilterChip(dateLabel, chip.active, CommunisIcons.Calendar, Role.Button, state, onDate)
                    FilterChipKind.Folder -> FilterChip(
                        folderName ?: stringResource(R.string.search_filter_folder), chip.active, CommunisIcons.Folder, Role.Button, state, onFolder,
                    )
                    FilterChipKind.Pinned -> FilterChip(stringResource(R.string.search_filter_pinned), chip.active, CommunisIcons.Pin, Role.Switch, state, onPinnedToggle)
                    FilterChipKind.HasPhoto -> FilterChip(stringResource(R.string.search_filter_photo), chip.active, null, Role.Switch, state, onHasPhotoToggle)
                    FilterChipKind.Clear -> FilterChip(
                        stringResource(R.string.search_filter_clear), active = false, icon = CommunisIcons.Close, role = Role.Button, state = null, onClick = onClearFilters,
                    )
                }
            }
        }
    }
    val rowModifier = Modifier
        .fillMaxWidth()
    val rowPadding = Modifier.padding(horizontal = spacing.gutter, vertical = spacing.xs)
    if (LocalDensity.current.fontScale >= CommunisTheme.sizes.chipWrapFontScale) {
        // Large font (#117): wrap onto more lines, so every active chip and Clear stays visible.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalArrangement = Arrangement.spacedBy(spacing.xs),
            modifier = rowModifier.then(rowPadding),
        ) { chipContent() }
    } else {
        val scroll = rememberScrollState()
        val reducedMotion = rememberReducedMotion()
        // Active chips now lead the row; bring its start back into view when a filter changes.
        LaunchedEffect(filters) {
            if (reducedMotion) scroll.scrollTo(0) else scroll.animateScrollTo(0)
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            modifier = rowModifier.horizontalScroll(scroll).then(rowPadding),
        ) { chipContent() }
    }
}

/** Filter chip: Raised with the chip stroke; active = accent stroke and accent text (DESIGN.md → Search). */
@Composable
private fun FilterChip(
    label: String,
    active: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    role: Role,
    state: String?,
    onClick: () -> Unit,
) {
    val palette = CommunisTheme.palette
    val sizes = CommunisTheme.sizes
    val content = if (active) palette.accentText else palette.muted
    Surface(
        onClick = onClick,
        shape = CommunisTheme.shapeTokens.chip,
        color = if (active) palette.background else palette.raised,
        contentColor = content,
        border = BorderStroke(sizes.hairline, if (active) palette.accentText else palette.chipStroke),
        modifier = Modifier
            .heightIn(min = sizes.touchTarget - CommunisTheme.spacing.xs)
            .semantics {
                this.role = role
                state?.let { stateDescription = it }
            },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = CommunisTheme.spacing.sm),
        ) {
            icon?.let {
                Icon(it, contentDescription = null, modifier = Modifier.size(sizes.icon - CommunisTheme.spacing.xxs))
                Spacer(Modifier.width(CommunisTheme.spacing.xxs + CommunisTheme.spacing.xxs / 2))
            }
            Text(label, style = CommunisTheme.type.action, maxLines = 1)
        }
    }
}

@Composable
private fun ResultRow(item: SearchResultUi, onClick: () -> Unit) {
    val palette = CommunisTheme.palette
    val sizes = CommunisTheme.sizes
    val spacing = CommunisTheme.spacing
    val title = item.title ?: stringResource(R.string.entry_untitled)
    val date = item.opensOn?.let { stringResource(R.string.letter_opens_on, rememberDateFormatter().format(it)) }
        ?: rememberShortDateFormatter().format(item.experiencedOn)
    val pinnedLabel = stringResource(R.string.search_pinned_mark)
    val unfinishedLabel = stringResource(R.string.details_unfinished)
    val match = SpanStyle(fontWeight = FontWeight.SemiBold, color = palette.ink)
    val excerpt = remember(item.excerpt, match) { ExcerptText.annotate(item.excerpt, match) }
    val plainExcerpt = remember(item.excerpt) { item.excerpt.filterNot { it == SearchExcerpt.MATCH_START || it == SearchExcerpt.MATCH_END } }
    val interaction = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .openEntry(item.id, CoverSection.SEARCH, title, interaction, onClick)
            .heightIn(min = sizes.thumbHeight + spacing.md)
            .padding(horizontal = spacing.gutter, vertical = spacing.xs)
            .semantics(mergeDescendants = true) {
                contentDescription = listOfNotNull(title, date, unfinishedLabel.takeIf { item.unfinished }, pinnedLabel.takeIf { item.pinned }, plainExcerpt.takeIf { it.isNotBlank() })
                    .joinToString(", ")
            },
    ) {
        EntryCover(
            cover = item.cover,
            titleSize = CoverTitle.Initial,
            modifier = Modifier
                .sharedCover(coverKey(CoverSection.SEARCH, item.id))
                .size(sizes.thumbWidth, sizes.thumbHeight)
                .coverFrame(CommunisTheme.shapeTokens.coverSmall),
        )
        Spacer(Modifier.width(spacing.sm))
        Column(Modifier.weight(1f)) {
            Text(title, style = CommunisTheme.type.cardTitle, color = palette.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(date, style = CommunisTheme.type.meta, color = palette.faint, maxLines = 1)
                if (item.unfinished) {
                    Text(" · $unfinishedLabel", style = CommunisTheme.type.meta, color = palette.faint, maxLines = 1)
                }
                if (item.pinned) {
                    Text(" · ", style = CommunisTheme.type.meta, color = palette.faint)
                    Icon(CommunisIcons.Pin, contentDescription = null, tint = palette.accentText, modifier = Modifier.size(spacing.md))
                }
            }
            if (excerpt.isNotEmpty()) {
                Text(excerpt, style = CommunisTheme.type.metaLarge, color = palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text = text,
        style = CommunisTheme.type.metaLarge,
        color = CommunisTheme.palette.faint,
        modifier = Modifier
            .padding(horizontal = CommunisTheme.spacing.gutter, vertical = CommunisTheme.spacing.md)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** No results (#213): one line, plus Clear filters only when a filter is on ([EmptyStateRules]). */
@Composable
private fun NothingMatches(filtersOn: Boolean, onClearFilters: () -> Unit) {
    EmptyNote(
        text = stringResource(R.string.search_nothing),
        action = stringResource(R.string.search_clear_filters).takeIf { EmptyStateRules.searchOffersClearFilters(noResults = true, filtersOn = filtersOn) },
        onAction = onClearFilters,
        padding = PaddingValues(horizontal = CommunisTheme.spacing.gutter, vertical = CommunisTheme.spacing.md),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
/**
 * The picker's headline as one text that wraps between words. Material's default puts start and
 * end in a squeezed row, which broke the end date into one letter per line at 200% font.
 */
private fun String.keepTogether(): String = replace(' ', '\u00A0')

@Composable
private fun RangeHeadline(startMillis: Long?, endMillis: Long?) {
    val format = rememberDateFormatter()
    val start = startMillis?.let { format.format(LocalDate.ofEpochDay(it / MILLIS_PER_DAY)) } ?: stringResource(R.string.search_date_start)
    val end = endMillis?.let { format.format(LocalDate.ofEpochDay(it / MILLIS_PER_DAY)) } ?: stringResource(R.string.search_date_end)
    // Each date stays on one line; the headline may only break around the dash.
    val shown = stringResource(R.string.search_date_range, start.keepTogether(), end.keepTogether())
    val spoken = stringResource(R.string.search_date_headline_a11y, start, end)
    Text(
        text = shown,
        style = CommunisTheme.typography.titleLarge,
        modifier = Modifier
            .padding(start = CommunisTheme.spacing.lg, end = CommunisTheme.spacing.sm, bottom = CommunisTheme.spacing.sm)
            .semantics {
                contentDescription = spoken
                liveRegion = LiveRegionMode.Polite
            },
    )
}

@Composable
private fun DateRangeDialog(
    from: LocalDate?,
    to: LocalDate?,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate?, LocalDate?) -> Unit,
) {
    val palette = CommunisTheme.palette
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = from?.toEpochDay()?.times(MILLIS_PER_DAY),
        initialSelectedEndDateMillis = to?.toEpochDay()?.times(MILLIS_PER_DAY),
    )
    val colors = DatePickerDefaults.colors(
        containerColor = palette.background,
        titleContentColor = palette.muted,
        headlineContentColor = palette.ink,
        weekdayContentColor = palette.faint,
        subheadContentColor = palette.muted,
        dayContentColor = palette.ink,
        selectedDayContainerColor = palette.accent,
        selectedDayContentColor = palette.onAccent,
        todayContentColor = palette.accentText,
        todayDateBorderColor = palette.accentText,
        dayInSelectionRangeContainerColor = palette.accent.copy(alpha = RANGE_ALPHA),
        dayInSelectionRangeContentColor = palette.ink,
        dividerColor = palette.hairline,
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        colors = colors,
        shape = CommunisTheme.shapes.large,
        confirmButton = {
            TextButton(onClick = {
                onConfirm(
                    state.selectedStartDateMillis?.let { LocalDate.ofEpochDay(it / MILLIS_PER_DAY) },
                    state.selectedEndDateMillis?.let { LocalDate.ofEpochDay(it / MILLIS_PER_DAY) },
                )
            }) { Text(stringResource(R.string.editor_date_ok), color = palette.accentText) }
        },
        dismissButton = {
            Row {
                if (from != null || to != null) {
                    TextButton(onClick = { onConfirm(null, null) }) { Text(stringResource(R.string.search_date_clear), color = palette.muted) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.editor_date_cancel), color = palette.muted) }
            }
        },
    ) {
        DateRangePicker(
            state = state,
            colors = colors,
            title = {
                Text(
                    stringResource(R.string.search_date_title),
                    style = CommunisTheme.type.sectionLabel,
                    modifier = Modifier.padding(start = CommunisTheme.spacing.lg, top = CommunisTheme.spacing.md),
                )
            },
            headline = { RangeHeadline(state.selectedStartDateMillis, state.selectedEndDateMillis) },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun FolderSheet(folders: List<FolderOption>, selected: String?, onSelect: (String?) -> Unit) {
    val spacing = CommunisTheme.spacing
    Column(Modifier.padding(bottom = spacing.lg).navigationBarsPadding()) {
        Text(
            stringResource(R.string.search_filter_folder),
            style = CommunisTheme.typography.headlineSmall,
            modifier = Modifier
                .padding(horizontal = spacing.lg, vertical = spacing.sm)
                .semantics { heading() },
        )
        FolderOptionRow(stringResource(R.string.search_folder_any), selected == null) { onSelect(null) }
        folders.forEach { folder ->
            FolderOptionRow(folder.name, selected == folder.id, if (folder.builtIn) CommunisIcons.Comfort else CommunisIcons.Folder) { onSelect(folder.id) }
        }
        if (folders.isEmpty()) {
            Text(
                stringResource(R.string.archive_folders_empty),
                style = CommunisTheme.type.metaLarge,
                color = CommunisTheme.palette.faint,
                modifier = Modifier.padding(horizontal = spacing.lg, vertical = spacing.xs),
            )
        }
    }
}

@Composable
private fun FolderOptionRow(name: String, selected: Boolean, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, onClick: () -> Unit) {
    val palette = CommunisTheme.palette
    val sizes = CommunisTheme.sizes
    Surface(
        selected = selected,
        onClick = onClick,
        color = palette.raised,
        contentColor = palette.ink,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .heightIn(min = sizes.touchTarget + CommunisTheme.spacing.xs)
                .padding(horizontal = CommunisTheme.spacing.lg),
        ) {
            icon?.let {
                Icon(it, contentDescription = null, tint = palette.muted, modifier = Modifier.size(sizes.icon))
                Spacer(Modifier.width(CommunisTheme.spacing.md))
            }
            Text(name, style = CommunisTheme.type.chipTitle, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (selected) Icon(CommunisIcons.Check, contentDescription = null, tint = palette.accentText, modifier = Modifier.size(sizes.icon))
        }
    }
}

private const val MILLIS_PER_DAY = 86_400_000L

/** Days inside the chosen range: a light wash of the accent behind Ink text. */
private const val RANGE_ALPHA = 0.22f

// --- Previews (realistic data, light and dark) ---------------------------------------------------

private fun previewState(content: SearchContent, filters: SearchFilters = SearchFilters(hasPhoto = true, folderId = "f1")) = SearchUiState(
    query = "quiet",
    filters = filters,
    folders = listOf(FolderOption("comfort", "Comfort pile", builtIn = true), FolderOption("f1", "Anime"), FolderOption("f2", "Films")),
    content = content,
)

private fun previewResults() = SearchContent.Results(
    listOf(
        SearchResultUi(
            id = "1",
            title = "Frieren, episode 10",
            experiencedOn = LocalDate.of(2026, 1, 10),
            pinned = true,
            cover = CoverUi.Default(CoverPalettes.forEntry(null, "1"), "Frieren, episode 10"),
            excerpt = "The \u0002quiet\u0003 journey after the hero's party, and what Himmel left…",
        ),
        SearchResultUi(
            id = "2",
            title = "Perfect Days",
            experiencedOn = LocalDate.of(2026, 2, 3),
            pinned = false,
            unfinished = true,
            cover = CoverUi.Default(CoverPalettes.forEntry(null, "2"), "Perfect Days"),
            excerpt = "…trees and Lou Reed. A \u0002quiet\u0003 morning routine…",
        ),
    ),
)

@Composable
private fun PreviewScreen(state: SearchUiState) {
    SearchScreen(
        state = state, focusRequested = false, onFocusConsumed = {}, onQueryChange = {}, onClearQuery = {},
        onDateRange = { _, _ -> }, onFolder = {}, onPinnedToggle = {}, onHasPhotoToggle = {}, onClearFilters = {}, onOpenEntry = {},
    )
}

@Preview(showBackground = true, heightDp = 640)
@Composable
private fun SearchResultsPreview() {
    CommunisTheme(darkTheme = false) { PreviewScreen(previewState(previewResults())) }
}

@Preview(showBackground = true, heightDp = 640, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SearchResultsDarkPreview() {
    CommunisTheme(darkTheme = true) { PreviewScreen(previewState(previewResults())) }
}

@Preview(showBackground = true, heightDp = 400, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SearchNothingDarkPreview() {
    CommunisTheme(darkTheme = true) { PreviewScreen(previewState(SearchContent.Results(emptyList()))) }
}

@Preview(showBackground = true, heightDp = 400, fontScale = 2f)
@Composable
private fun SearchIdleLargeFontPreview() {
    CommunisTheme(darkTheme = false) { PreviewScreen(SearchUiState()) }
}

/** #117: at 200% font two active chips and Clear lead the row, visible without scrolling. */
@Preview(showBackground = true, heightDp = 640, fontScale = 2f, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SearchTwoFiltersLargeFontPreview() {
    val filters = SearchFilters(from = LocalDate.of(2026, 1, 1), to = LocalDate.of(2026, 3, 31), pinnedOnly = true)
    CommunisTheme(darkTheme = true) { PreviewScreen(previewState(previewResults(), filters)) }
}
