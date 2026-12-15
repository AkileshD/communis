package io.github.akileshd.communis.core.designsystem.component

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.View
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import java.util.WeakHashMap

/**
 * Status bar icons for a screen with its own background (entry view, drawing, quote card). During a
 * crossfade two such screens overlap and the old one leaves last, so it must not put the theme's
 * icons back over the new one: the screen that asked last is on top and decides, and the theme's own
 * setting returns when the last one is gone ([StatusBarRule.resolve]). A screen may change what it
 * wants while it is shown (the entry view as it scrolls, #180): that changes its request in place, so
 * it never jumps above a screen opened after it.
 */
@Composable
fun LightStatusBarIcons(light: Boolean = true) {
    val view = LocalView.current
    if (view.isInEditMode) return
    val mine = remember { Request(light) }
    DisposableEffect(view) {
        val window = view.context.findActivity()?.window
        if (window == null) return@DisposableEffect onDispose {}
        val requests = statusBarRequests.getOrPut(window) {
            StatusBarRequests(WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars.not())
        }
        requests.active += mine
        apply(window, view, requests)
        onDispose {
            requests.active.removeAll { it === mine }
            apply(window, view, requests)
            if (requests.active.isEmpty()) statusBarRequests.remove(window)
        }
    }
    SideEffect {
        if (mine.light != light) {
            mine.light = light
            val window = view.context.findActivity()?.window ?: return@SideEffect
            statusBarRequests[window]?.let { apply(window, view, it) }
        }
    }
}

private fun apply(window: Window, view: View, requests: StatusBarRequests) {
    val light = StatusBarRule.resolve(requests.active.map { it.light }, requests.themeLight)
    WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !light
}

private class Request(var light: Boolean)

/** [themeLight]: whether the window had light icons when the first screen asked (the theme's own). */
private class StatusBarRequests(val themeLight: Boolean) {
    val active = mutableListOf<Request>()
}

/** Touched on the main thread only (composition effects); windows are held weakly. */
private val statusBarRequests = WeakHashMap<Window, StatusBarRequests>()

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
