package io.github.akileshd.communis.app

import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import io.github.akileshd.communis.core.common.LocalOwnScreens
import io.github.akileshd.communis.core.datastore.ThemeMode
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.component.LocalThemeSwitch
import io.github.akileshd.communis.core.designsystem.component.ThemeSwitchState
import io.github.akileshd.communis.feature.lock.data.AppLock
import io.github.akileshd.communis.feature.lock.domain.LockSetting
import javax.inject.Inject
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * The launcher. It reads **no** intent data or extras (ARCHITECTURE.md → Share target): a shared
 * image reaches the app only through the in-memory PendingShareHolder, routed by the app shell.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var appLock: AppLock
    @Inject lateinit var autoBackups: io.github.akileshd.communis.feature.backup.auto.data.AutoBackupRunner

    override fun onCreate(savedInstanceState: Bundle?) {
        // Drop whatever the caller sent (incl. Navigation's deep-link extras) before anything reads it.
        intent = cleanLaunchIntent()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // FLAG_SECURE and a blank recents card while the lock is on (#189); also while unknown.
        lifecycleScope.launch {
            appLock.setting.map { it !is LockSetting.Known || it.enabled }.distinctUntilChanged().collect(::setSecure)
        }
        setContent {
            val themeModel: ThemeViewModel = hiltViewModel()
            val mode by themeModel.mode.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            // Until the saved choice is read (a few ms) the window background shows, as on a cold start.
            val current = mode ?: return@setContent
            val dark = when (current) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            // Status/navigation bar icons follow the app's theme, not only the system's.
            DisposableEffect(dark) {
                val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            val switch = remember(dark) { ThemeSwitchState(isDark = dark, toggle = { themeModel.setDark(!dark) }) }
            CompositionLocalProvider(LocalThemeSwitch provides switch, LocalOwnScreens provides appLock) {
                CommunisTheme(darkTheme = dark) {
                    CommunisApp()
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        appLock.onStart()
    }

    override fun onStop() {
        super.onStop()
        // Rotation and dark mode recreate the activity: that isn't leaving the app (#191).
        appLock.onStop(changingConfigurations = isChangingConfigurations)
        // Leaving the app is when an automatic backup may run (#237); it runs whether or not the lock is up.
        if (!isChangingConfigurations) autoBackups.onAppStop()
    }

    private fun setSecure(secure: Boolean) {
        if (secure) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setRecentsScreenshotEnabled(!secure)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(cleanLaunchIntent())
    }

    private fun cleanLaunchIntent(): Intent =
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClass(this, MainActivity::class.java)
}
