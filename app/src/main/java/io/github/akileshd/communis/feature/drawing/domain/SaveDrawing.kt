package io.github.akileshd.communis.feature.drawing.domain

import io.github.akileshd.communis.core.storage.ImageStore
import io.github.akileshd.communis.core.storage.ImportImageResult
import io.github.akileshd.communis.core.storage.drawing.DrawingRenderer
import io.github.akileshd.communis.core.storage.drawing.DrawingStore
import io.github.akileshd.communis.domain.model.DrawingContent
import io.github.akileshd.communis.domain.model.ImageSource
import io.github.akileshd.communis.domain.repository.DrawingRepository
import io.github.akileshd.communis.domain.repository.ImageRefRepository
import java.io.IOException
import javax.inject.Inject

/** A stored drawing as the editor needs it: the id for a body token, the render for a cover. */
data class SavedDrawing(val id: String, val renderImageId: String, val accentColor: Int)

/**
 * Stores a drawing (DECISIONS.md #142): renders it through the image pipeline, writes the strokes
 * file, then registers it, or points the existing drawing at the new render. Null if anything
 * failed; then a new drawing leaves nothing behind and an existing one keeps its old picture.
 */
class SaveDrawing @Inject constructor(
    private val drawings: DrawingRepository,
    private val files: DrawingStore,
    private val renderer: DrawingRenderer,
    private val images: ImageStore,
    private val imageRefs: ImageRefRepository,
) {
    suspend operator fun invoke(id: String, baseImageId: String?, aspect: Float, content: DrawingContent): SavedDrawing? {
        val existing = drawings.get(id)
        val rendered = try {
            images.importFile(renderer.render(content, aspect, baseImageId), ImageSource.DRAWING)
        } catch (e: IOException) {
            return null
        }
        val render = rendered as? ImportImageResult.Success ?: return null
        try {
            files.write(id, content)
            if (existing == null) {
                drawings.create(id, baseImageId, render.image.id, aspect, content.strokes.size)
            } else {
                drawings.replaceRender(id, render.image.id, content.strokes.size)?.let { images.delete(listOf(it)) }
            }
        } catch (e: IOException) {
            return undo(id, existing == null, render.image.id)
        } catch (e: IllegalStateException) {
            return undo(id, existing == null, render.image.id)
        }
        return SavedDrawing(id, render.image.id, render.accentColor)
    }

    private suspend fun undo(id: String, isNew: Boolean, renderId: String): SavedDrawing? {
        if (isNew) files.delete(listOf(id))
        if (imageRefs.deleteIfUnreferenced(renderId)) images.delete(listOf(renderId))
        return null
    }
}
