package io.github.akileshd.communis.feature.about.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.feature.about.data.LicenceEntry
import io.github.akileshd.communis.feature.about.data.LicencesSource
import io.github.akileshd.communis.feature.backup.ui.BackupPage
import io.github.akileshd.communis.feature.profile.ui.LinkRow
import io.github.akileshd.communis.feature.updates.data.InstalledVersion
import io.github.akileshd.communis.feature.updates.data.WhatsNewSource
import io.github.akileshd.communis.feature.updates.ui.WhatsNewSheet
import io.github.akileshd.communis.feature.updates.ui.openInBrowser
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The repository's pages, constants like the releases page (#206). */
object AboutLinks {
    const val SOURCE = "https://github.com/AkileshD/communis"
    const val PRIVACY = "https://github.com/AkileshD/communis/blob/main/PRIVACY.md"
}

@Immutable
data class AboutUiState(val version: String = "", val whatsNew: String = "", val licences: List<LicenceEntry> = emptyList())

@HiltViewModel
class AboutViewModel @Inject constructor(
    installed: InstalledVersion,
    private val whatsNew: WhatsNewSource,
    private val licences: LicencesSource,
) : ViewModel() {
    private val _state = MutableStateFlow(AboutUiState(version = installed.name))
    val state: StateFlow<AboutUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch { _state.value = _state.value.copy(whatsNew = whatsNew.text(), licences = licences.load()) }
    }
}

/** Profile → About communis (DECISIONS.md #209, DESIGN.md → Phase 6 → About). */
@Composable
fun AboutRoute(onBack: () -> Unit, onLicences: () -> Unit, modifier: Modifier = Modifier, viewModel: AboutViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showWhatsNew by rememberSaveable { mutableStateOf(false) }
    AboutScreen(
        version = state.version,
        onBack = onBack,
        onWhatsNew = { showWhatsNew = true },
        onLicences = onLicences,
        onSource = { openInBrowser(context, AboutLinks.SOURCE) },
        onPrivacy = { openInBrowser(context, AboutLinks.PRIVACY) },
        modifier = modifier,
    )
    if (showWhatsNew) WhatsNewSheet(state.version, state.whatsNew, onDone = { showWhatsNew = false })
}

@Composable
fun AboutScreen(
    version: String,
    onBack: () -> Unit,
    onWhatsNew: () -> Unit,
    onLicences: () -> Unit,
    onSource: () -> Unit,
    onPrivacy: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = CommunisTheme.spacing
    val palette = CommunisTheme.palette
    val sizes = CommunisTheme.sizes
    BackupPage(stringResource(R.string.about_title), onBack, modifier) {
        Image(
            painter = painterResource(R.drawable.communis_logo),
            contentDescription = stringResource(R.string.app_name),
            contentScale = ContentScale.Fit,
            alignment = Alignment.CenterStart,
            modifier = Modifier.heightIn(max = minOf(sizes.logoMaxHeight, sizes.headerHeight - spacing.md)),
        )
        Spacer(Modifier.height(spacing.lg))
        Text(stringResource(R.string.settings_version, version), style = CommunisTheme.type.meta, color = palette.faint)
        Spacer(Modifier.height(spacing.xxs))
        Text(stringResource(R.string.about_licence), style = CommunisTheme.type.meta, color = palette.faint)
        Spacer(Modifier.height(spacing.lg))
        HorizontalDivider(thickness = sizes.hairline, color = palette.hairline)
        listOf(
            R.string.about_whats_new to onWhatsNew,
            R.string.about_licences to onLicences,
            R.string.about_source to onSource,
            R.string.about_privacy to onPrivacy,
        ).forEach { (label, action) ->
            LinkRow(stringResource(label), action)
            HorizontalDivider(thickness = sizes.hairline, color = palette.hairline)
        }
        Spacer(Modifier.height(spacing.lg))
        Text(stringResource(R.string.about_note), style = CommunisTheme.typography.bodyMedium, color = palette.muted)
    }
}

/** About → Open-source licences: one row per entry; tap opens its licence (#209). */
@Composable
fun LicencesRoute(onBack: () -> Unit, modifier: Modifier = Modifier, viewModel: AboutViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LicencesScreen(state.licences, onBack, onOpen = { openInBrowser(context, it.url) }, modifier)
}

@Composable
fun LicencesScreen(entries: List<LicenceEntry>, onBack: () -> Unit, onOpen: (LicenceEntry) -> Unit, modifier: Modifier = Modifier) {
    val spacing = CommunisTheme.spacing
    val palette = CommunisTheme.palette
    BackupPage(stringResource(R.string.licences_title), onBack, modifier) {
        HorizontalDivider(thickness = CommunisTheme.sizes.hairline, color = palette.hairline)
        entries.forEach { entry ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = CommunisTheme.sizes.touchTarget + spacing.md)
                    .clickable(role = Role.Button) { onOpen(entry) }
                    .padding(vertical = spacing.sm),
            ) {
                Text(entry.name, style = CommunisTheme.type.cardTitle, color = palette.ink)
                Spacer(Modifier.height(spacing.xxs))
                Text(entry.licence, style = CommunisTheme.type.meta, color = palette.faint)
            }
            HorizontalDivider(thickness = CommunisTheme.sizes.hairline, color = palette.hairline)
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun AboutPreview() {
    CommunisTheme(darkTheme = false) {
        Surface(color = CommunisTheme.palette.background) { AboutScreen("1.0.0", {}, {}, {}, {}, {}) }
    }
}

@Preview(showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES, fontScale = 2f)
@Composable
private fun AboutDarkLargePreview() {
    CommunisTheme(darkTheme = true) {
        Surface(color = CommunisTheme.palette.background) { AboutScreen("1.0.0", {}, {}, {}, {}, {}) }
    }
}

private val previewLicences = listOf(
    LicenceEntry("AndroidX", "Apache License 2.0", "https://www.apache.org/licenses/LICENSE-2.0"),
    LicenceEntry("Literata", "SIL Open Font License 1.1", "https://openfontlicense.org"),
)

@Preview(showBackground = true)
@Composable
private fun LicencesPreview() {
    CommunisTheme(darkTheme = false) {
        Surface(color = CommunisTheme.palette.background) { LicencesScreen(previewLicences, {}, {}) }
    }
}

@Preview(showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LicencesDarkPreview() {
    CommunisTheme(darkTheme = true) {
        Surface(color = CommunisTheme.palette.background) { LicencesScreen(previewLicences, {}, {}) }
    }
}
