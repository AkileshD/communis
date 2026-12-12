package io.github.akileshd.communis.feature.export.ui

import android.content.ContentResolver
import android.content.Context
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.common.ApplicationScope
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.domain.repository.AudioRepository
import io.github.akileshd.communis.domain.repository.EntryRepository
import io.github.akileshd.communis.domain.repository.ImageRefRepository
import io.github.akileshd.communis.domain.text.BodyTokens
import io.github.akileshd.communis.feature.export.data.EntryPdfWriter
import io.github.akileshd.communis.feature.export.data.PdfWriter
import io.github.akileshd.communis.feature.export.domain.PdfContent
import java.io.IOException
import java.io.OutputStream
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The file the user picked: opened for writing, or removed again if writing failed. */
interface PickedFile {
    @Throws(IOException::class)
    fun open(uri: String): OutputStream
    fun delete(uri: String)
}

class ResolverPickedFile @Inject constructor(@ApplicationContext context: Context) : PickedFile {
    private val resolver: ContentResolver = context.contentResolver

    override fun open(uri: String): OutputStream = try {
        resolver.openOutputStream(uri.toUri(), "wt") ?: throw IOException("the file can't be opened")
    } catch (e: SecurityException) {
        throw IOException(e)
    }

    override fun delete(uri: String) {
        // Best effort: some providers don't allow it, and the user was told it failed either way.
        runCatching { DocumentsContract.deleteDocument(resolver, uri.toUri()) }
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class ExportModule {
    @Binds abstract fun bindWriter(impl: EntryPdfWriter): PdfWriter

    @Binds abstract fun bindPickedFile(impl: ResolverPickedFile): PickedFile
}

enum class ExportState { Hidden, Asking, Saving, Saved, Failed }

/**
 * Save as PDF (DECISIONS.md #161): only on the user's tap, only to the file they pick. Runs on the
 * application scope, so leaving the entry doesn't leave half a file.
 */
@HiltViewModel
class ExportViewModel @Inject constructor(
    private val entries: EntryRepository,
    private val images: ImageRefRepository,
    private val audio: AudioRepository,
    private val writer: PdfWriter,
    private val files: PickedFile,
    @ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {
    private val _state = MutableStateFlow(ExportState.Hidden)
    val state: StateFlow<ExportState> = _state.asStateFlow()

    fun ask() {
        _state.value = ExportState.Asking
    }

    fun dismiss() {
        if (_state.value != ExportState.Saving) _state.value = ExportState.Hidden
    }

    fun save(entryId: String, uri: String) {
        if (_state.value == ExportState.Saving) return
        _state.value = ExportState.Saving
        appScope.launch {
            _state.value = try {
                val entry = entries.getEntry(entryId) ?: throw IOException("the entry is gone")
                val content = PdfContent.of(entry, images.inline(BodyTokens.imageIds(entry.body)), audio.observeNotes(BodyTokens.voiceIds(entry.body)).first())
                files.open(uri).use { writer.write(content, it) }
                ExportState.Saved
            } catch (e: IOException) {
                files.delete(uri)
                ExportState.Failed
            }
        }
    }
}

/** The dialog and the system file picker. [entryId], [title] and [date] describe the entry on screen. */
@Composable
fun ExportPdf(entryId: String, title: String?, date: LocalDate, viewModel: ExportViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(MIME_PDF)) { uri ->
        if (uri == null) viewModel.dismiss() else viewModel.save(entryId, uri.toString())
    }
    ExportDialog(state, onChoose = { picker.launch(PdfContent.fileName(title, date)) }, onDismiss = viewModel::dismiss)
}

@Composable
fun ExportDialog(state: ExportState, onChoose: () -> Unit, onDismiss: () -> Unit) {
    if (state == ExportState.Hidden) return
    val text = stringResource(
        when (state) {
            ExportState.Saving -> R.string.pdf_saving
            ExportState.Saved -> R.string.pdf_saved
            ExportState.Failed -> R.string.pdf_failed
            else -> R.string.pdf_not_encrypted
        },
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.pdf_title)) },
        text = { Text(text, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) },
        confirmButton = {
            when (state) {
                ExportState.Asking -> TextButton(onClick = onChoose) { Text(stringResource(R.string.pdf_choose)) }
                ExportState.Saving -> Unit
                else -> TextButton(onClick = onDismiss) { Text(stringResource(R.string.pdf_close)) }
            }
        },
        dismissButton = { if (state == ExportState.Asking) TextButton(onClick = onDismiss) { Text(stringResource(R.string.editor_date_cancel)) } },
        containerColor = CommunisTheme.colors.background,
        shape = CommunisTheme.shapes.large,
    )
}

private const val MIME_PDF = "application/pdf"

@Preview
@Composable
private fun ExportDialogPreview() = CommunisTheme { ExportDialog(ExportState.Asking, {}, {}) }
