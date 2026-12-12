package io.github.akileshd.communis.core.designsystem.component

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import java.util.WeakHashMap

/**
 * Status bar icons for a screen with its own background in both themes (entry view, drawing, quote
 * card). During a crossfade two such screens overlap and the old one leaves last, so it must not put
 * the theme's icons back over the new one: the latest request on the window wins, and the theme's
 * own setting returns when the last one is gone.
 */
@Composable
fun LightStatusBarIcons(light: Boolean = true) {
    val view = LocalView.current
    if (view.isInEditMode) return
    DisposableEffect(view, light) {
        val window = view.context.findActivity()?.window
        if (window == null) return@DisposableEffect onDispose {}
        val controller = WindowCompat.getInsetsController(window, view)
        val requests = statusBarRequests.getOrPut(window) { StatusBarRequests(controller.isAppearanceLightStatusBars) }
        val mine = Request(light)
        requests.active += mine
        controller.isAppearanceLightStatusBars = !light
        onDispose {
            requests.active.removeAll { it === mine }
            val top = requests.active.lastOrNull()
            controller.isAppearanceLightStatusBars = if (top != null) !top.light else requests.before
            if (top == null) statusBarRequests.remove(window)
        }
    }
}

private class Request(val light: Boolean)

/** [before]: the window's own setting when the first screen asked. */
private class StatusBarRequests(val before: Boolean) {
    val active = mutableListOf<Request>()
}

/** Touched on the main thread only (composition effects); windows are held weakly. */
private val statusBarRequests = WeakHashMap<Window, StatusBarRequests>()

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
