package io.github.akileshd.communis.debug.mockup

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.feature.profile.ui.DebugRow

/**
 * Debug only (src/debug): the inline-image layout mockups for the owner to choose from
 * (DECISIONS.md #127). Reached from a debug-only row in Profile; not exported. Nothing here is
 * compiled into release builds.
 */
class InlineImageMockupActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val systemDark = isSystemInDarkTheme()
            var dark by rememberSaveable { mutableStateOf(systemDark) }
            var page by rememberSaveable { mutableStateOf(MockupPage.A) }
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT) else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            CommunisTheme(darkTheme = dark) {
                MockupScreen(page, dark, onPage = { page = it }, onToggleTheme = { dark = !dark })
            }
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
object InlineImageMockupRowModule {
    @Provides
    @IntoSet
    fun inlineImageMockupRow(@ApplicationContext context: Context): DebugRow =
        DebugRow(context.getString(R.string.mockup_row)) { Intent(it, InlineImageMockupActivity::class.java) }
}
