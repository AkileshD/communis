package io.github.akileshd.communis.feature.drawing.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.akileshd.communis.core.common.ApplicationScope
import io.github.akileshd.communis.core.designsystem.DrawingColors
import io.github.akileshd.communis.core.storage.drawing.DrawingStore
import io.github.akileshd.communis.domain.drawing.DrawHistory
import io.github.akileshd.communis.domain.model.DrawLimits
import io.github.akileshd.communis.domain.model.DrawPage
import io.github.akileshd.communis.domain.model.DrawingContent
import io.github.akileshd.communis.domain.model.Stroke
import io.github.akileshd.communis.feature.drawing.domain.DrawingHost
import io.github.akileshd.communis.feature.drawing.domain.DrawingSession
import io.github.akileshd.communis.feature.drawing.domain.SaveDrawing
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class DrawingError { SaveFailed, OpenFailed, Full }

/** Brush widths as fractions of the page width (#143). */
enum class BrushSize(val width: Float) { Fine(0.005f), Medium(0.012f), Bold(0.03f) }

@Immutable
data class DrawingUiState(
    val session: DrawingSession? = null,
    val isLoading: Boolean = true,
    val page: DrawPage = DrawPage.Paper,
    val strokes: List<Stroke> = emptyList(),
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val brush: BrushSize = BrushSize.Medium,
    val erasing: Boolean = false,
    val color: Int = DrawingColors.INK,
    /** Strokes differ from when the screen opened: closing asks first. */
    val changed: Boolean = false,
    val isSaving: Boolean = false,
    val error: DrawingError? = null,
)

/**
 * The drawing screen (DECISIONS.md #142, #143). Finished strokes arrive here on pointer up; the live
 * one stays in the screen. Done and `ON_STOP` both store the drawing and hand it to the [DrawingHost]
 * on the application scope, in order.
 */
@HiltViewModel
class DrawingViewModel @Inject constructor(
    private val save: SaveDrawing,
    private val files: DrawingStore,
    @ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {
    private val _uiState = MutableStateFlow(DrawingUiState())
    val uiState: StateFlow<DrawingUiState> = _uiState.asStateFlow()

    private var history = DrawHistory()
    private var host: DrawingHost? = null

    /** The strokes when the screen opened, and those last stored (null: nothing stored this visit). */
    private var opened: List<Stroke> = emptyList()
    private var stored: List<Stroke>? = null
    private val saves = Mutex()

    /** Starts [session]; a second call for the same one (rotation) changes nothing. */
    fun open(session: DrawingSession, host: DrawingHost) {
        if (_uiState.value.session == session) return
        this.host = host
        stored = null
        opened = emptyList()
        history = DrawHistory()
        _uiState.value = DrawingUiState(session = session, page = session.page, color = DrawingColors.startFor(session.page))
        if (session.isNew) {
            _uiState.update { it.copy(isLoading = false) }
            return
        }
        viewModelScope.launch {
            val content = files.read(session.id)
            if (content == null) {
                _uiState.update { it.copy(error = DrawingError.OpenFailed) }
                return@launch
            }
            opened = content.strokes
            history = DrawHistory(content.strokes)
            _uiState.update { it.copy(isLoading = false, page = content.page, color = DrawingColors.startFor(content.page)) }
            show()
        }
    }

    private fun show() = _uiState.update {
        it.copy(strokes = history.current, canUndo = history.canUndo, canRedo = history.canRedo, changed = history.current != opened)
    }

    private val locked: Boolean get() = _uiState.value.let { it.isLoading || it.isSaving }

    /** A brush stroke ended: page fractions, as x, y pairs. */
    fun addStroke(points: FloatArray) {
        val s = _uiState.value
        if (locked || points.size < 2) return
        step(history.current + Stroke(s.color, s.brush.width, points))
    }

    /** An eraser movement ended with these strokes left. */
    fun setErased(strokes: List<Stroke>) {
        if (!locked) step(strokes)
    }

    private fun step(next: List<Stroke>) {
        if (!DrawLimits.fits(next)) {
            _uiState.update { it.copy(error = DrawingError.Full) }
            return
        }
        history = history.push(next)
        show()
    }

    fun undo() {
        if (locked) return
        history = history.undo()
        show()
    }

    fun redo() {
        if (locked) return
        history = history.redo()
        show()
    }

    fun selectBrush(size: BrushSize) = _uiState.update { it.copy(brush = size, erasing = false) }
    fun selectEraser() = _uiState.update { it.copy(erasing = true) }

    /** Picking a colour goes back to the brush. */
    fun selectColor(index: Int) = _uiState.update { it.copy(color = index.coerceIn(0, DrawLimits.COLORS - 1), erasing = false) }

    fun onErrorShown() {
        val failedToOpen = _uiState.value.error == DrawingError.OpenFailed
        _uiState.update { it.copy(error = null) }
        if (failedToOpen) close()
    }

    /** Done: store what is there, then close. A new drawing without a stroke is no drawing. */
    fun onDone() {
        val s = _uiState.value
        if (locked || s.session == null) return
        if (nothingToStore()) {
            if (s.session.isNew && history.current.isEmpty() && stored != null) onDiscard() else close()
            return
        }
        _uiState.update { it.copy(isSaving = true) }
        appScope.launch {
            val ok = store()
            _uiState.update { it.copy(isSaving = false) }
            if (ok) close()
        }
    }

    /** The app goes to the background: commit the drawing as it is, like a recording. It stays open. */
    fun onStop() {
        if (locked || _uiState.value.session == null || nothingToStore()) return
        appScope.launch { store() }
    }

    private fun nothingToStore(): Boolean {
        val now = history.current
        if (_uiState.value.session?.isNew == true && now.isEmpty()) return true
        return now == (stored ?: opened.takeIf { _uiState.value.session?.isNew == false })
    }

    private suspend fun store(): Boolean = saves.withLock {
        val s = _uiState.value
        val session = s.session ?: return@withLock false
        write(session, s.page, history.current)
    }

    /** Call with [saves] held. */
    private suspend fun write(session: DrawingSession, page: DrawPage, strokes: List<Stroke>): Boolean {
        val saved = save(session.id, session.baseImageId, session.aspect, DrawingContent(page, strokes))
        if (saved == null) {
            _uiState.update { it.copy(error = DrawingError.SaveFailed) }
            return false
        }
        stored = strokes
        host?.drawingSaved(session, saved)
        return true
    }

    /** Discard (asked first): back to how it was when the screen opened, even after an `ON_STOP` commit. */
    fun onDiscard() {
        val s = _uiState.value
        val session = s.session ?: return
        if (s.isSaving) return
        _uiState.update { it.copy(isSaving = true) }
        appScope.launch {
            saves.withLock {
                if (stored != null) {
                    if (session.isNew) host?.drawingWithdrawn(session) else if (stored != opened) write(session, s.page, opened)
                }
            }
            _uiState.update { it.copy(isSaving = false) }
            close()
        }
    }

    private fun close() {
        val session = _uiState.value.session ?: return
        val h = host
        host = null
        _uiState.value = DrawingUiState()
        h?.drawingClosed(session)
    }
}
