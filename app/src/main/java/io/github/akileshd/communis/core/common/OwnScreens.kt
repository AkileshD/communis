package io.github.akileshd.communis.core.common

import android.content.ActivityNotFoundException
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * A system screen we open ourselves and wait for (Photo Picker, camera app, SAF documents, the
 * app's settings page, the mic permission dialog, the unlock prompt) doesn't count as leaving the
 * app for the lock, for up to 5 minutes (DECISIONS.md #191).
 */
interface OwnScreens {
    /** Call right before opening the screen. */
    fun opening()

    /** Call when its result arrives (or it couldn't open). */
    fun closed()
}

val LocalOwnScreens = staticCompositionLocalOf<OwnScreens> {
    object : OwnScreens {
        override fun opening() = Unit
        override fun closed() = Unit
    }
}

/** [rememberLauncherForActivityResult] that marks the screen it opens as one of ours. */
@Composable
fun <I, O> rememberOwnScreenLauncher(
    contract: ActivityResultContract<I, O>,
    onResult: (O) -> Unit,
): OwnScreenLauncher<I> {
    val screens = LocalOwnScreens.current
    val latest = rememberUpdatedState(onResult)
    val launcher = rememberLauncherForActivityResult(contract) {
        screens.closed()
        latest.value(it)
    }
    return remember(launcher, screens) { OwnScreenLauncher(launcher, screens) }
}

class OwnScreenLauncher<I>(
    private val launcher: ManagedActivityResultLauncher<I, *>,
    private val screens: OwnScreens,
) {
    /** Throws [ActivityNotFoundException] like the launcher it wraps. */
    fun launch(input: I) {
        screens.opening()
        try {
            launcher.launch(input)
        } catch (e: ActivityNotFoundException) {
            screens.closed()
            throw e
        }
    }
}
