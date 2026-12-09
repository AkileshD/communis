package io.github.akileshd.communis.core.common

import android.content.Context
import android.os.Build
import android.view.accessibility.AccessibilityManager
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject

/**
 * How long a message with an action (like Undo) should stay, given the user's accessibility
 * settings (DECISIONS.md #106). Never shorter than [baseMillis].
 */
fun interface AccessibleTimeout {
    fun forActionMessage(baseMillis: Long): Long
}

class AndroidAccessibleTimeout @Inject constructor(
    @ApplicationContext private val context: Context,
) : AccessibleTimeout {
    override fun forActionMessage(baseMillis: Long): Long {
        val manager = context.getSystemService(AccessibilityManager::class.java) ?: return baseMillis
        val recommended = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // The user's "Time to take action" setting, and what TalkBack and others ask for.
            manager.getRecommendedTimeoutMillis(
                baseMillis.toInt(),
                AccessibilityManager.FLAG_CONTENT_TEXT or AccessibilityManager.FLAG_CONTENT_CONTROLS,
            ).toLong()
        } else if (manager.isTouchExplorationEnabled) {
            // Android 8–9 have no such setting; give screen-reader users double.
            baseMillis * 2
        } else {
            baseMillis
        }
        return maxOf(baseMillis, recommended)
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class AccessibleTimeoutModule {
    @Binds
    abstract fun bindAccessibleTimeout(impl: AndroidAccessibleTimeout): AccessibleTimeout
}
