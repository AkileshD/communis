package io.github.akileshd.communis.feature.entry.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisColors
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.component.InlineImageUi
import io.github.akileshd.communis.core.designsystem.icon.CommunisIcons

/**
 * Full-screen image viewer (DECISIONS.md #145): Night, the picture fit to the screen, pinch-zoom and
 * pan (`transformable`), double-tap to reset, the caption below, Close at the top. A drawing shows
 * its render. Back closes it.
 */
@Composable
fun ImageViewer(image: InlineImageUi, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        var scale by remember { mutableFloatStateOf(1f) }
        var offset by remember { mutableStateOf(Offset.Zero) }
        val state = rememberTransformableState { zoom, pan, _ ->
            scale = (scale * zoom).coerceIn(MIN_SCALE, MAX_SCALE)
            offset = if (scale <= MIN_SCALE) Offset.Zero else offset + pan
        }
        val label = image.caption ?: stringResource(if (image.drawing) R.string.inline_drawing_a11y else R.string.inline_image_a11y)
        Box(Modifier.fillMaxSize().background(CommunisColors.Night)) {
            AsyncImage(
                model = image.file,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(onDoubleTap = {
                            scale = 1f
                            offset = Offset.Zero
                        })
                    }
                    .transformable(state)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
                    .semantics { contentDescription = label },
            )
            IconButton(
                onClick = onClose,
                modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(CommunisTheme.spacing.xs),
            ) {
                Icon(CommunisIcons.Close, contentDescription = stringResource(R.string.viewer_close), tint = CommunisColors.FieldInk, modifier = Modifier.size(CommunisTheme.sizes.icon))
            }
            image.caption?.let { caption ->
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(CommunisColors.Night.copy(alpha = CAPTION_SCRIM))
                        .navigationBarsPadding()
                        .padding(horizontal = CommunisTheme.spacing.lg, vertical = CommunisTheme.spacing.md),
                ) {
                    Text(caption, style = CommunisTheme.type.metaLarge, color = CommunisColors.FieldInk)
                }
            }
        }
    }
}

private const val MIN_SCALE = 1f
private const val MAX_SCALE = 5f
private const val CAPTION_SCRIM = 0.85f
