package io.github.akileshd.communis.feature.profile.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import io.github.akileshd.communis.core.designsystem.component.rememberDateFormatter
import java.time.Instant
import java.time.ZoneId
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleStartEffect
import io.github.akileshd.communis.core.datastore.LockAfter
import io.github.akileshd.communis.core.designsystem.component.CommunisSheet
import io.github.akileshd.communis.core.designsystem.component.SheetTitle
import io.github.akileshd.communis.core.designsystem.icon.CommunisIcons
import io.github.akileshd.communis.feature.lock.ui.rememberUnlockPrompt
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.component.SectionLabel
import io.github.akileshd.communis.feature.updates.domain.UpdateStatus
import io.github.akileshd.communis.feature.updates.ui.UpdateSettingsUi
import io.github.akileshd.communis.feature.updates.ui.UpdateSettingsViewModel
import io.github.akileshd.communis.feature.updates.ui.openInBrowser
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion

@Composable
fun ProfileRoute(
    modifier: Modifier = Modifier,
    onBackUp: () -> Unit = {},
    onRestore: () -> Unit = {},
    onAbout: () -> Unit = {},
    onAutoFlow: (io.github.akileshd.communis.feature.backup.auto.ui.AutoFlowMode) -> Unit = {},
    onAutoRestore: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
    updatesViewModel: UpdateSettingsViewModel = hiltViewModel(),
    autoViewModel: io.github.akileshd.communis.feature.backup.auto.ui.AutoBackupSettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val auto by autoViewModel.uiState.collectAsStateWithLifecycle()
    val updates by updatesViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var pendingLock by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val prompt = rememberUnlockPrompt { success ->
        pendingLock?.let { viewModel.onAppLockPromptResult(turnOn = it, success = success) }
        pendingLock = null
    }
    LifecycleStartEffect(viewModel) {
        viewModel.refreshScreenLock()
        autoViewModel.refresh()
        onStopOrDispose {}
    }
    ProfileScreen(
        state = state,
        onVoiceNotesChange = { viewModel.setVoiceNotesEnabled(it) },
        onAppLockChange = { turnOn ->
            pendingLock = turnOn
            prompt.show()
        },
        onLockAfterChange = viewModel::setLockAfter,
        onBackUp = onBackUp,
        onRestore = onRestore,
        updates = updates,
        onDailyCheckChange = updatesViewModel::setDailyCheck,
        onCheckNow = updatesViewModel::checkNow,
        onReleasesPage = { openInBrowser(context) },
        onAbout = onAbout,
        auto = auto,
        autoActions = AutoBackupActions(
            open = onAutoFlow,
            restore = onAutoRestore,
            setInterval = { autoViewModel.setInterval(it) },
            setIncludeVoice = { autoViewModel.setIncludeVoice(it) },
            backUpNow = { autoViewModel.backUpNow() },
            pickFolderAgain = { autoViewModel.pickFolderAgain(it) },
            turnOff = { autoViewModel.turnOff(it) },
        ),
        debugRows = viewModel.debugRows.map { row -> row.label to { context.startActivity(row.intent(context)) } },
        modifier = modifier,
    )
}

/** Profile tab with Settings inside it (DECISIONS.md #57). Profile contents are open (#3). */
@Composable
fun ProfileScreen(
    state: SettingsUiState,
    onVoiceNotesChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onAppLockChange: (Boolean) -> Unit = {},
    onLockAfterChange: (LockAfter) -> Unit = {},
    onBackUp: () -> Unit = {},
    onRestore: () -> Unit = {},
    updates: UpdateSettingsUi = UpdateSettingsUi(),
    onDailyCheckChange: (Boolean) -> Unit = {},
    onCheckNow: () -> Unit = {},
    onReleasesPage: () -> Unit = {},
    onAbout: () -> Unit = {},
    auto: io.github.akileshd.communis.feature.backup.auto.ui.AutoSettingsUi = io.github.akileshd.communis.feature.backup.auto.ui.AutoSettingsUi(),
    autoActions: AutoBackupActions = AutoBackupActions(),
    debugRows: List<Pair<String, () -> Unit>> = emptyList(),
) {
    val spacing = CommunisTheme.spacing
    val palette = CommunisTheme.palette
    var choosingLockAfter by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = spacing.lg),
    ) {
        Spacer(Modifier.height(spacing.xl))
        Text(
            stringResource(R.string.screen_profile),
            style = CommunisTheme.typography.headlineMedium,
            color = palette.ink,
            modifier = Modifier.semantics { heading() },
        )
        if (state.loaded) {
            Section(stringResource(R.string.settings_section_editor))
            SwitchRow(
                title = stringResource(R.string.settings_voice_notes),
                hint = stringResource(R.string.settings_voice_notes_hint),
                checked = state.voiceNotesEnabled,
                onChange = onVoiceNotesChange,
            )
            HorizontalDivider(thickness = CommunisTheme.sizes.hairline, color = palette.hairline)
            Section(stringResource(R.string.settings_section_privacy))
            SwitchRow(
                title = stringResource(R.string.settings_app_lock),
                hint = stringResource(
                    if (state.hasScreenLock || state.appLockEnabled) R.string.settings_app_lock_hint else R.string.settings_app_lock_needs_screen_lock,
                ),
                checked = state.appLockEnabled,
                onChange = onAppLockChange,
                // Off stays possible without a screen lock; on needs one (#183).
                enabled = state.hasScreenLock || state.appLockEnabled,
            )
            HorizontalDivider(thickness = CommunisTheme.sizes.hairline, color = palette.hairline)
            if (state.appLockEnabled) {
                ValueRow(
                    title = stringResource(R.string.settings_lock_after),
                    value = stringResource(state.lockAfter.label()),
                    onClick = { choosingLockAfter = true },
                )
                HorizontalDivider(thickness = CommunisTheme.sizes.hairline, color = palette.hairline)
            }
            Section(stringResource(R.string.settings_section_backup))
            LinkRow(stringResource(R.string.settings_back_up_now), onBackUp)
            HorizontalDivider(thickness = CommunisTheme.sizes.hairline, color = palette.hairline)
            LinkRow(stringResource(R.string.settings_restore), onRestore)
            HorizontalDivider(thickness = CommunisTheme.sizes.hairline, color = palette.hairline)
            if (auto.loaded) AutoBackupSection(auto, autoActions)
            Spacer(Modifier.height(spacing.sm))
            val dates = rememberDateFormatter()
            Text(
                state.lastBackupAtMillis?.let {
                    stringResource(R.string.settings_last_backup, dates.format(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())))
                } ?: stringResource(R.string.settings_no_backup),
                style = CommunisTheme.type.meta,
                color = palette.faint,
            )
            UpdatesSection(updates, onDailyCheckChange, onCheckNow, onReleasesPage)
            Section(stringResource(R.string.settings_section_about))
            LinkRow(stringResource(R.string.settings_about), onAbout)
            HorizontalDivider(thickness = CommunisTheme.sizes.hairline, color = palette.hairline)
        }
        debugRows.forEach { (label, open) ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = CommunisTheme.sizes.touchTarget + spacing.sm)
                    .clickable(role = Role.Button, onClick = open),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, style = CommunisTheme.typography.titleMedium, color = palette.muted)
            }
            HorizontalDivider(thickness = CommunisTheme.sizes.hairline, color = palette.hairline)
        }
        Spacer(Modifier.height(spacing.xxl))
    }
    if (choosingLockAfter) {
        LockAfterSheet(
            selected = state.lockAfter,
            onSelect = {
                onLockAfterChange(it)
                choosingLockAfter = false
            },
            onDismiss = { choosingLockAfter = false },
        )
    }
}

/** Settings → Updates (DECISIONS.md #208, DESIGN.md → Phase 6). */
@Composable
private fun UpdatesSection(updates: UpdateSettingsUi, onDailyCheckChange: (Boolean) -> Unit, onCheckNow: () -> Unit, onReleasesPage: () -> Unit) {
    val palette = CommunisTheme.palette
    val spacing = CommunisTheme.spacing
    val divider = @Composable { HorizontalDivider(thickness = CommunisTheme.sizes.hairline, color = palette.hairline) }
    Section(stringResource(R.string.settings_section_updates))
    SwitchRow(
        title = stringResource(R.string.settings_update_daily),
        hint = stringResource(R.string.settings_update_daily_hint),
        checked = updates.dailyCheck,
        onChange = onDailyCheckChange,
    )
    divider()
    if (updates.checking) {
        ValueRow(stringResource(R.string.settings_check_now), stringResource(R.string.settings_checking), onClick = {})
    } else {
        LinkRow(stringResource(R.string.settings_check_now), onCheckNow)
    }
    divider()
    Spacer(Modifier.height(spacing.sm))
    if (updates.checkNowFailed) {
        Text(
            stringResource(R.string.settings_check_failed),
            style = CommunisTheme.type.metaLarge,
            color = palette.muted,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    } else {
        val dates = rememberDateFormatter()
        val v = updates.version
        Text(
            when (val status = updates.status) {
                UpdateStatus.NeverChecked -> stringResource(R.string.settings_version, v)
                UpdateStatus.UpToDate -> stringResource(R.string.settings_version_up_to_date, v)
                is UpdateStatus.Available -> stringResource(R.string.settings_version_available, v, status.version.toString())
                is UpdateStatus.LastChecked -> stringResource(
                    R.string.settings_version_last_checked,
                    v,
                    dates.format(Instant.ofEpochMilli(status.atMillis).atZone(ZoneId.systemDefault())),
                )
            },
            style = CommunisTheme.type.meta,
            color = palette.faint,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    Spacer(Modifier.height(spacing.sm))
    divider()
    LinkRow(stringResource(R.string.settings_releases_page), onReleasesPage)
    divider()
}

private fun LockAfter.label(): Int = when (this) {
    LockAfter.IMMEDIATELY -> R.string.lock_after_immediately
    LockAfter.ONE_MINUTE -> R.string.lock_after_one_minute
    LockAfter.FIVE_MINUTES -> R.string.lock_after_five_minutes
}

@Composable
private fun Section(title: String) {
    Spacer(Modifier.height(CommunisTheme.spacing.xl))
    SectionLabel(title)
    Spacer(Modifier.height(CommunisTheme.spacing.xs))
    HorizontalDivider(thickness = CommunisTheme.sizes.hairline, color = CommunisTheme.palette.hairline)
}

/** A setting whose value is chosen elsewhere: title, the value in Muted, a quiet Arrow. */
@Composable
internal fun ValueRow(title: String, value: String, onClick: () -> Unit) {
    val palette = CommunisTheme.palette
    val spacing = CommunisTheme.spacing
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = CommunisTheme.sizes.touchTarget + spacing.md)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = CommunisTheme.typography.titleMedium, color = palette.ink, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(spacing.md))
        Text(value, style = CommunisTheme.type.metaLarge, color = palette.muted)
        Spacer(Modifier.width(spacing.sm))
        Icon(CommunisIcons.Arrow, contentDescription = null, tint = palette.faint, modifier = Modifier.size(CommunisTheme.sizes.icon))
    }
}

/** A folder-style row: the name and an Arrow at the end (DESIGN.md → Phase 5 → Settings). */
@Composable
internal fun LinkRow(title: String, onClick: () -> Unit) {
    val palette = CommunisTheme.palette
    val spacing = CommunisTheme.spacing
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = CommunisTheme.sizes.touchTarget + spacing.md)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = CommunisTheme.typography.titleMedium, color = palette.ink, modifier = Modifier.weight(1f))
        Icon(CommunisIcons.Arrow, contentDescription = null, tint = palette.faint, modifier = Modifier.size(CommunisTheme.sizes.icon))
    }
}

@Composable
private fun LockAfterSheet(selected: LockAfter, onSelect: (LockAfter) -> Unit, onDismiss: () -> Unit) {
    val palette = CommunisTheme.palette
    val spacing = CommunisTheme.spacing
    CommunisSheet(onDismiss) {
        SheetTitle(stringResource(R.string.settings_lock_after))
        Column(Modifier.selectableGroup()) {
            LockAfter.entries.forEach { option ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = CommunisTheme.sizes.touchTarget + spacing.xs)
                        .selectable(selected = option == selected, role = Role.RadioButton, onClick = { onSelect(option) })
                        .padding(horizontal = spacing.lg),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(option.label()), style = CommunisTheme.typography.bodyLarge, color = palette.ink, modifier = Modifier.weight(1f))
                    if (option == selected) {
                        Icon(CommunisIcons.Check, contentDescription = null, tint = palette.accentText, modifier = Modifier.size(CommunisTheme.sizes.icon))
                    }
                }
            }
        }
    }
}

@Composable
internal fun SwitchRow(title: String, hint: String, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    val palette = CommunisTheme.palette
    val spacing = CommunisTheme.spacing
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = CommunisTheme.sizes.touchTarget + spacing.md)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = CommunisTheme.typography.titleMedium, color = if (enabled) palette.ink else palette.faint)
            Spacer(Modifier.height(spacing.xxs))
            Text(hint, style = CommunisTheme.type.metaLarge, color = palette.faint)
        }
        Spacer(Modifier.width(spacing.md))
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = palette.onAccent,
                checkedTrackColor = palette.accent,
                checkedBorderColor = palette.accent,
                uncheckedThumbColor = palette.faint,
                uncheckedTrackColor = palette.raised,
                uncheckedBorderColor = palette.chipStroke,
                disabledUncheckedThumbColor = palette.faint,
                disabledUncheckedTrackColor = palette.raised,
                disabledUncheckedBorderColor = palette.hairline,
            ),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ProfileScreenPreview() {
    CommunisTheme(darkTheme = false) {
        Surface(color = CommunisTheme.palette.background) { ProfileScreen(SettingsUiState(loaded = true, appLockEnabled = true, lockAfter = LockAfter.ONE_MINUTE, lastBackupAtMillis = 1_797_000_000_000L), {}, updates = UpdateSettingsUi(loaded = true, dailyCheck = true, version = "1.0.0", status = UpdateStatus.UpToDate), auto = previewAuto) }
    }
}

@Preview(showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES, fontScale = 2f)
@Composable
private fun ProfileScreenDarkLargePreview() {
    CommunisTheme(darkTheme = true) {
        Surface(color = CommunisTheme.palette.background) { ProfileScreen(SettingsUiState(loaded = true, voiceNotesEnabled = false, hasScreenLock = false), {}, updates = UpdateSettingsUi(loaded = true, version = "1.0.0", checkNowFailed = true)) }
    }
}

private val previewAuto = io.github.akileshd.communis.feature.backup.auto.ui.AutoSettingsUi(
    loaded = true,
    enabled = true,
    folderName = "Documents",
    status = io.github.akileshd.communis.feature.backup.auto.data.AutoStatus(
        io.github.akileshd.communis.feature.backup.auto.data.AutoStatusKind.Saved, 1_797_000_000_000L, 0, 182_000_000L,
    ),
)
