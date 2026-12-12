package io.github.akileshd.communis.feature.drawing.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisColors
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.DrawingColors
import io.github.akileshd.communis.core.designsystem.component.LightStatusBarIcons
import io.github.akileshd.communis.core.designsystem.icon.CommunisIcons
import io.github.akileshd.communis.core.storage.drawing.toPath
import io.github.akileshd.communis.domain.drawing.Eraser
import io.github.akileshd.communis.domain.drawing.PageMath
import io.github.akileshd.communis.domain.model.DrawPage
import io.github.akileshd.communis.domain.model.DrawLimits
import io.github.akileshd.communis.domain.model.Stroke
import io.github.akileshd.communis.feature.drawing.domain.DrawingHost
import io.github.akileshd.communis.feature.drawing.domain.DrawingSession
import kotlin.math.hypot

/** Opens [session] in [viewModel] and shows it; [host] (the editor) gets the result (DECISIONS.md #142). */
@Composable
fun DrawingRoute(session: DrawingSession, host: DrawingHost, viewModel: DrawingViewModel) {
    LaunchedEffect(session) { viewModel.open(session, host) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onStop() }
    LightStatusBarIcons()
    if (state.session != session) return
    DrawingScreen(
        state = state,
        onStroke = viewModel::addStroke,
        onErased = viewModel::setErased,
        onUndo = viewModel::undo,
        onRedo = viewModel::redo,
        onBrush = viewModel::selectBrush,
        onEraser = viewModel::selectEraser,
        onColor = viewModel::selectColor,
        onDone = viewModel::onDone,
        onDiscard = viewModel::onDiscard,
        onErrorShown = viewModel::onErrorShown,
    )
}

/**
 * The drawing screen (DESIGN.md → Drawing screen, #143): Night in both themes. Close · Undo · Redo ·
 * Done on top, the page in the middle, then a tool row and a colour row. The page keeps the stroke
 * being drawn to itself ([LiveStroke]) and reports it on pointer up.
 */
@Composable
fun DrawingScreen(
    state: DrawingUiState,
    onStroke: (FloatArray) -> Unit,
    onErased: (List<Stroke>) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onBrush: (BrushSize) -> Unit,
    onEraser: () -> Unit,
    onColor: (Int) -> Unit,
    onDone: () -> Unit,
    onDiscard: () -> Unit,
    onErrorShown: () -> Unit,
) = CommunisTheme(darkTheme = true) {
    val spacing = CommunisTheme.spacing
    val palette = CommunisTheme.palette
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    val close = { if (state.changed) confirmDiscard = true else onDiscard() }
    BackHandler(onBack = close)
    val snackbar = remember { SnackbarHostState() }
    val errorText = state.error?.let {
        stringResource(
            when (it) {
                DrawingError.SaveFailed -> R.string.drawing_failed
                DrawingError.OpenFailed -> R.string.drawing_open_failed
                DrawingError.Full -> R.string.drawing_full
            },
        )
    }
    LaunchedEffect(errorText) {
        if (errorText != null) {
            snackbar.showSnackbar(errorText)
            onErrorShown()
        }
    }
    Box(Modifier.fillMaxSize().background(palette.background)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = spacing.xs, vertical = spacing.xxs), verticalAlignment = Alignment.CenterVertically) {
                ToolIcon(CommunisIcons.Close, stringResource(R.string.drawing_close), onClick = close)
                Spacer(Modifier.weight(1f))
                ToolIcon(CommunisIcons.Undo, stringResource(R.string.drawing_undo), enabled = state.canUndo, onClick = onUndo)
                ToolIcon(CommunisIcons.Redo, stringResource(R.string.drawing_redo), enabled = state.canRedo, onClick = onRedo)
                Spacer(Modifier.size(spacing.xs))
                Surface(
                    onClick = onDone,
                    enabled = !state.isLoading && !state.isSaving,
                    shape = CommunisTheme.shapes.small,
                    color = palette.accent,
                    contentColor = palette.onAccent,
                    modifier = Modifier.heightIn(min = CommunisTheme.sizes.touchTarget),
                ) {
                    Box(Modifier.padding(horizontal = spacing.md), contentAlignment = Alignment.Center) {
                        Text(stringResource(if (state.isSaving) R.string.drawing_saving else R.string.drawing_done), style = CommunisTheme.typography.labelLarge)
                    }
                }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = spacing.md, vertical = spacing.xs), contentAlignment = Alignment.Center) {
                val aspect = state.session?.aspect ?: DrawLimits.BLANK_ASPECT
                Page(state, aspect, onStroke, onErased, Modifier.aspectRatio(aspect, matchHeightConstraintsFirst = maxWidth / maxHeight > aspect))
            }
            Tools(state, onBrush, onEraser, onColor)
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(R.string.drawing_discard_title)) },
            text = { Text(stringResource(R.string.drawing_discard_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    onDiscard()
                }) { Text(stringResource(R.string.drawing_discard_confirm), color = CommunisTheme.colors.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text(stringResource(R.string.drawing_keep)) } },
            containerColor = CommunisTheme.colors.background,
            shape = CommunisTheme.shapes.large,
        )
    }
}

/**
 * The stroke being drawn (or what an eraser movement has left so far). Plain fields plus [frame],
 * which only the drawing phase reads: moving a finger redraws one canvas and recomposes nothing.
 */
private class LiveStroke {
    private val points = ArrayList<Float>()
    var frame by mutableIntStateOf(0)
        private set

    /** Non-null while erasing: drawn instead of the stored strokes. */
    var erased by mutableStateOf<List<Stroke>?>(null)

    val isEmpty: Boolean get() = points.isEmpty()
    val last: Offset? get() = if (points.isEmpty()) null else Offset(points[points.size - 2], points[points.size - 1])

    /** Skips points too close to the last one to matter; keeps strokes small. */
    fun add(x: Float, y: Float, aspect: Float) {
        val l = last
        if (l != null && hypot(x - l.x, (y - l.y) / aspect) < MIN_STEP) return
        points.add(x)
        points.add(y)
        frame++
    }

    fun toArray(): FloatArray = points.toFloatArray()

    fun clear() {
        points.clear()
        erased = null
        frame++
    }

    private companion object {
        const val MIN_STEP = 0.0015f
    }
}

@Composable
private fun Page(state: DrawingUiState, aspect: Float, onStroke: (FloatArray) -> Unit, onErased: (List<Stroke>) -> Unit, modifier: Modifier) {
    val shape = CommunisTheme.shapeTokens.coverSmall
    val live = remember(state.session) { LiveStroke() }
    val latest by rememberUpdatedState(state)
    val latestOnStroke by rememberUpdatedState(onStroke)
    val latestOnErased by rememberUpdatedState(onErased)
    val label = pluralStringResource(R.plurals.drawing_page_a11y, state.strokes.size, state.strokes.size)
    Box(
        modifier
            .clip(shape)
            .background(DrawingColors.background(state.page))
            .border(BorderStroke(CommunisTheme.sizes.hairline, CommunisTheme.palette.chipStroke), shape)
            .systemGestureExclusion()
            .semantics { contentDescription = label },
    ) {
        state.session?.baseFile?.let { AsyncImage(it, contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize()) }
        // Stored strokes: redrawn only when one is added, taken back or erased.
        val paths = remember(state.session) { PathCache() }
        Canvas(Modifier.fillMaxSize()) {
            (live.erased ?: state.strokes).forEach { s -> stroke(paths.path(s, size), DrawingColors.on(s.color, state.page), s.width) }
        }
        val liveColor = DrawingColors.on(state.color, state.page)
        val ringWidth = CommunisTheme.sizes.hairline
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(aspect) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val now = latest
                        if (now.isLoading || now.isSaving) return@awaitEachGesture
                        val erasing = now.erasing
                        live.clear()
                        var left = now.strokes
                        fun move(position: Offset) {
                            val x = PageMath.toPage(position.x, size.width.toFloat())
                            val y = PageMath.toPage(position.y, size.height.toFloat())
                            val from = live.last ?: Offset(x, y)
                            live.add(x, y, aspect)
                            if (erasing) {
                                left = Eraser.erase(left, from.x, from.y, x, y, ERASER_RADIUS, aspect)
                                if (left !== now.strokes) live.erased = left
                            }
                        }
                        move(down.position)
                        down.consume()
                        var change: PointerInputChange = down
                        while (change.pressed) {
                            // One finger draws; others are ignored.
                            change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            change.historical.forEach { move(it.position) }
                            move(change.position)
                            change.consume()
                        }
                        if (erasing) latestOnErased(left) else latestOnStroke(live.toArray())
                        live.clear()
                    }
                },
        ) {
            live.frame
            if (live.isEmpty) return@Canvas
            if (state.erasing) {
                live.last?.let { p ->
                    val c = Offset(PageMath.toPixels(p.x, size.width), PageMath.toPixels(p.y, size.height))
                    val r = PageMath.toPixels(ERASER_RADIUS, size.width)
                    val ring = ringWidth.toPx()
                    // A light ring on a dark one, so it shows on any picture.
                    drawCircle(CommunisColors.Night, r, c, style = androidx.compose.ui.graphics.drawscope.Stroke(ring * 2))
                    drawCircle(CommunisColors.FieldInk, r, c, style = androidx.compose.ui.graphics.drawscope.Stroke(ring))
                }
            } else {
                stroke(Stroke(state.color, state.brush.width, live.toArray()).toPath(size.width, size.height).asComposePath(), liveColor, state.brush.width)
            }
        }
    }
}

private fun DrawScope.stroke(path: Path, color: Color, width: Float) = drawPath(
    path = path,
    color = color,
    style = androidx.compose.ui.graphics.drawscope.Stroke(PageMath.toPixels(width, size.width), cap = StrokeCap.Round, join = StrokeJoin.Round),
)

/** Paths per stroke instance at one page size; strokes are immutable, so identity is enough. */
private class PathCache {
    private var size: Size = Size.Unspecified
    private val paths = java.util.WeakHashMap<Stroke, Path>()

    fun path(stroke: Stroke, at: Size): Path {
        if (at != size) {
            paths.clear()
            size = at
        }
        return paths.getOrPut(stroke) { stroke.toPath(at.width, at.height).asComposePath() }
    }
}

/** Brush widths and the eraser, then the colours. Both rows scroll if they don't fit. */
@Composable
private fun Tools(state: DrawingUiState, onBrush: (BrushSize) -> Unit, onEraser: () -> Unit, onColor: (Int) -> Unit) {
    val spacing = CommunisTheme.spacing
    val palette = CommunisTheme.palette
    Column(Modifier.fillMaxWidth().padding(bottom = spacing.xs), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            Icon(CommunisIcons.Brush, contentDescription = null, tint = palette.faint, modifier = Modifier.padding(end = spacing.xxs).size(CommunisTheme.sizes.icon))
            BrushSize.entries.forEach { size ->
                val name = stringResource(
                    when (size) {
                        BrushSize.Fine -> R.string.drawing_brush_fine
                        BrushSize.Medium -> R.string.drawing_brush_medium
                        BrushSize.Bold -> R.string.drawing_brush_bold
                    },
                )
                val dot: Dp = when (size) {
                    BrushSize.Fine -> spacing.xxs
                    BrushSize.Medium -> spacing.xs
                    BrushSize.Bold -> spacing.md
                }
                Choice(stringResource(R.string.drawing_brush, name), selected = !state.erasing && state.brush == size, onClick = { onBrush(size) }) {
                    Box(Modifier.size(dot).background(if (!state.erasing && state.brush == size) palette.accent else palette.ink, CircleShape))
                }
            }
            Spacer(Modifier.size(spacing.md))
            Choice(stringResource(R.string.drawing_eraser), selected = state.erasing, onClick = onEraser) {
                Icon(CommunisIcons.Eraser, contentDescription = null, tint = if (state.erasing) palette.accent else palette.ink, modifier = Modifier.size(CommunisTheme.sizes.icon))
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = spacing.sm), horizontalArrangement = Arrangement.Center) {
            DrawingColors.ALL.forEachIndexed { i, swatch ->
                val selected = !state.erasing && state.color == i
                Choice(stringResource(R.string.drawing_colour, stringResource(swatch.label)), selected, onClick = { onColor(i) }) {
                    // The ring sits outside the colour, so it shows on every swatch.
                    if (selected) Box(Modifier.size(CommunisTheme.sizes.swatch + spacing.xs).border(BorderStroke(CommunisTheme.sizes.selectedOutline, palette.ink), CircleShape))
                    Box(
                        Modifier
                            .size(CommunisTheme.sizes.swatch)
                            .background(DrawingColors.on(i, state.page), CircleShape)
                            .border(BorderStroke(CommunisTheme.sizes.hairline, palette.faint), CircleShape),
                    )
                }
            }
        }
    }
}

/** A 48 dp radio choice. */
@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier
            .size(CommunisTheme.sizes.touchTarget)
            .clip(CommunisTheme.shapeTokens.chip)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun ToolIcon(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val palette = CommunisTheme.palette
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(icon, contentDescription = label, tint = if (enabled) palette.ink else palette.faint, modifier = Modifier.size(CommunisTheme.sizes.icon))
    }
}

/** Fraction of the page width. */
internal const val ERASER_RADIUS = 0.025f

@Preview(heightDp = 812, widthDp = 375)
@Composable
private fun DrawingScreenPreview() {
    val strokes = listOf(
        Stroke(DrawingColors.INK, BrushSize.Bold.width, floatArrayOf(0.2f, 0.3f, 0.4f, 0.2f, 0.6f, 0.4f, 0.8f, 0.3f)),
        Stroke(DrawingColors.MARIGOLD, BrushSize.Medium.width, floatArrayOf(0.2f, 0.6f, 0.5f, 0.7f, 0.8f, 0.6f)),
    )
    DrawingScreen(
        DrawingUiState(session = DrawingSession("preview", true, DrawPage.Paper, DrawLimits.BLANK_ASPECT), isLoading = false, strokes = strokes, canUndo = true),
        {}, {}, {}, {}, {}, {}, {}, {}, {}, {},
    )
}
