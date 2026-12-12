package io.github.akileshd.communis.feature.drawing.domain

import io.github.akileshd.communis.domain.model.DrawPage
import java.io.File

/** One visit to the drawing screen, opened by the editor (DECISIONS.md #142, #150). */
data class DrawingSession(
    /** The drawing's id, chosen up front for a new one. */
    val id: String,
    val isNew: Boolean,
    /** What a new drawing is drawn on; an existing one keeps the page stored with its strokes. */
    val page: DrawPage,
    val aspect: Float,
    val baseImageId: String? = null,
    val baseFile: File? = null,
)

/**
 * Where the drawing goes: implemented by the editor, which lives as long as the drawing screen.
 * Called directly (not through UI state), because a commit on `ON_STOP` must reach the draft while
 * nothing is being composed.
 */
interface DrawingHost {
    /** The drawing was stored: show it in its place. May be called more than once per session. */
    suspend fun drawingSaved(session: DrawingSession, saved: SavedDrawing)

    /** A new drawing that had been placed was discarded after all: put back what was there. */
    suspend fun drawingWithdrawn(session: DrawingSession)

    /** The drawing screen closes. */
    fun drawingClosed(session: DrawingSession)
}
