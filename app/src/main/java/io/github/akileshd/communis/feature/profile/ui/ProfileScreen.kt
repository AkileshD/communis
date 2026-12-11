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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.component.SectionLabel

@Composable
fun ProfileRoute(modifier: Modifier = Modifier, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    ProfileScreen(
        state = state,
        onVoiceNotesChange = { viewModel.setVoiceNotesEnabled(it) },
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
    debugRows: List<Pair<String, () -> Unit>> = emptyList(),
) {
    val spacing = CommunisTheme.spacing
    val palette = CommunisTheme.palette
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
        Spacer(Modifier.height(spacing.xl))
        SectionLabel(stringResource(R.string.profile_settings))
        Spacer(Modifier.height(spacing.xs))
        HorizontalDivider(thickness = CommunisTheme.sizes.hairline, color = palette.hairline)
        if (state.loaded) {
            SwitchRow(
                title = stringResource(R.string.settings_voice_notes),
                hint = stringResource(R.string.settings_voice_notes_hint),
                checked = state.voiceNotesEnabled,
                onChange = onVoiceNotesChange,
            )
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
}

@Composable
private fun SwitchRow(title: String, hint: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val palette = CommunisTheme.palette
    val spacing = CommunisTheme.spacing
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = CommunisTheme.sizes.touchTarget + spacing.md)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = CommunisTheme.typography.titleMedium, color = palette.ink)
            Spacer(Modifier.height(spacing.xxs))
            Text(hint, style = CommunisTheme.type.metaLarge, color = palette.faint)
        }
        Spacer(Modifier.width(spacing.md))
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = palette.onAccent,
                checkedTrackColor = palette.accent,
                checkedBorderColor = palette.accent,
                uncheckedThumbColor = palette.faint,
                uncheckedTrackColor = palette.raised,
                uncheckedBorderColor = palette.chipStroke,
            ),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ProfileScreenPreview() {
    CommunisTheme(darkTheme = false) {
        Surface(color = CommunisTheme.palette.background) { ProfileScreen(SettingsUiState(loaded = true), {}) }
    }
}

@Preview(showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES, fontScale = 2f)
@Composable
private fun ProfileScreenDarkLargePreview() {
    CommunisTheme(darkTheme = true) {
        Surface(color = CommunisTheme.palette.background) { ProfileScreen(SettingsUiState(loaded = true, voiceNotesEnabled = false), {}) }
    }
}
