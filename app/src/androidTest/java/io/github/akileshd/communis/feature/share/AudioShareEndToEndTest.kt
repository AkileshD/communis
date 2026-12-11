package io.github.akileshd.communis.feature.share

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.app.Instrumentation
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import io.github.akileshd.communis.R
import io.github.akileshd.communis.app.MainActivity
import io.github.akileshd.communis.core.database.appContext
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Shared audio end to end (DECISIONS.md #124): a foreign provider (TestAudioProvider, in the test
 * APK) → ShareReceiverActivity → MainActivity → a new editor that transcodes the file and shows
 * the voice note. Refusals say why; in every outcome the pending file is deleted.
 *
 * Needs the app with app lock off.
 */
@RunWith(AndroidJUnit4::class)
class AudioShareEndToEndTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val importDir = File(appContext.cacheDir, "import")
    private val audioDir = File(appContext.filesDir, "audio")
    private lateinit var monitor: Instrumentation.ActivityMonitor
    private val started = mutableListOf<Activity>()
    private lateinit var audioBefore: Set<String>

    @Before fun setUp() {
        finishAllActivities()
        // Connect the accessibility client before any Compose window exists, so Compose reports
        // its semantics tree to it (screenShows reads the editor through accessibility).
        val automation = instrumentation.uiAutomation
        automation.serviceInfo = automation.serviceInfo.apply {
            flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS or
                AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS
        }
        // This process learns asynchronously that accessibility is on; Compose windows created before that
        // expose no tree, so the first test of a class saw an empty screen.
        val a11y = appContext.getSystemService(android.view.accessibility.AccessibilityManager::class.java)
        assertTrue("accessibility never turned on", waitUntil(10_000) { a11y.isEnabled })
        monitor = instrumentation.addMonitor(MainActivity::class.java.name, null, false)
        audioBefore = audioNames()
        importDir.listFiles()?.forEach { it.delete() }
    }

    @After fun tearDown() {
        if (::monitor.isInitialized) instrumentation.removeMonitor(monitor)
        finishAllActivities()
    }

    /** Each test starts from no app activity, so a share always creates a fresh MainActivity. */
    private fun finishAllActivities() {
        fun alive(): List<Activity> {
            val list = mutableListOf<Activity>()
            instrumentation.runOnMainSync {
                val registry = ActivityLifecycleMonitorRegistry.getInstance()
                for (stage in listOf(Stage.PRE_ON_CREATE, Stage.CREATED, Stage.STARTED, Stage.RESUMED, Stage.PAUSED, Stage.STOPPED, Stage.RESTARTED)) {
                    list += registry.getActivitiesInStage(stage)
                }
            }
            return list
        }
        val open = alive() + started
        instrumentation.runOnMainSync { open.forEach { it.finish() } }
        started.clear()
        val clean = waitUntil(10_000) { alive().isEmpty() }
        assertTrue("activities left over: ${alive()}", clean)
    }

    private fun audioNames(): Set<String> = audioDir.listFiles().orEmpty().map { it.name }.toSet()

    private fun share(stream: Uri?, type: String = "audio/mp4", action: String = Intent.ACTION_SEND): Intent =
        Intent(action).apply {
            component = ComponentName(appContext, ShareReceiverActivity::class.java)
            setType(type)
            if (stream != null) {
                putExtra(Intent.EXTRA_STREAM, stream)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }

    /**
     * Shares the way another app does: startActivity with NEW_TASK from a foreign context (the
     * test package). Not ActivityScenario: its close() clears the task, which would also finish
     * the MainActivity the share just started.
     */
    private fun launchShare(intent: Intent): Activity? {
        instrumentation.context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val gone = waitUntil(10_000) { shareActivityGone() }
        assertTrue("share activity must finish", gone)
        return instrumentation.waitForMonitorWithTimeout(monitor, 3_000)?.also { started += it }
    }

    private fun shareActivityGone(): Boolean {
        var alive = false
        instrumentation.runOnMainSync {
            val registry = ActivityLifecycleMonitorRegistry.getInstance()
            alive = Stage.entries.filter { it != Stage.DESTROYED }
                .any { stage -> registry.getActivitiesInStage(stage).any { it is ShareReceiverActivity } }
        }
        return !alive
    }

    private fun waitUntil(timeoutMs: Long, condition: () -> Boolean): Boolean {
        val end = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < end) {
            if (condition()) return true
            SystemClock.sleep(100)
        }
        return condition()
    }

    /** Matches text or content description in any window (findAccessibilityNodeInfosByText skips Compose descriptions). */
    private fun screenShows(text: String): Boolean = screenText().contains(text)

    /** What the screen shows, for failure messages. */
    private fun screenText(): String {
        val out = mutableListOf<String>()
        fun walk(n: android.view.accessibility.AccessibilityNodeInfo?) {
            if (n == null) return
            n.text?.let { out += it.toString() }
            n.contentDescription?.let { out += "[" + it + "]" }
            for (i in 0 until n.childCount) walk(n.getChild(i))
        }
        // Only communis's own windows: never read other apps' screens into test output.
        appRoots().forEach(::walk)
        return out.joinToString(" | ")
    }

    /** communis's window roots; the active window too, as the window list can lag on the first test of a run. */
    private fun appRoots(): List<android.view.accessibility.AccessibilityNodeInfo> {
        val automation = instrumentation.uiAutomation
        return (automation.windows.map { it.root } + automation.rootInActiveWindow)
            .filterNotNull().filter { it.packageName == appContext.packageName }.distinct()
    }

    private fun importDirEmpty() = importDir.listFiles().orEmpty().isEmpty()

    /** Clicks the node showing exactly [text] (or its nearest clickable parent) in communis's windows. */
    private fun click(text: String): Boolean {
        fun find(n: android.view.accessibility.AccessibilityNodeInfo?): android.view.accessibility.AccessibilityNodeInfo? {
            if (n == null) return null
            if (n.text?.toString() == text) return n
            for (i in 0 until n.childCount) find(n.getChild(i))?.let { return it }
            return null
        }
        val roots = appRoots()
        var node = roots.firstNotNullOfOrNull { find(it) } ?: return false
        while (!node.isClickable) node = node.parent ?: return false
        return node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
    }

    /** Discards the draft the share created, so test runs leave no Keep writing bar (or stored file) behind. */
    private fun discardDraft() {
        assertTrue("Discard draft; screen: ${screenText()}", waitUntil(10_000) { click(appContext.getString(R.string.editor_discard)) })
        assertTrue("confirm discard; screen: ${screenText()}", waitUntil(5_000) { click(appContext.getString(R.string.editor_discard_confirm)) })
    }

    private fun accepted(name: String, type: String = "audio/mp4") {
        val main = launchShare(share(TestAudioProvider.uri(name), type))
        assertNotNull("MainActivity should start", main)
        assertTrue("editor should show the voice note; screen: ${screenText()}", waitUntil(30_000) { screenShows("Voice note,") })
        assertTrue("pending file must be deleted", waitUntil(5_000) { importDirEmpty() })
        assertEquals("exactly one stored voice note", 1, (audioNames() - audioBefore).size)
        discardDraft()
        assertTrue("the discarded draft's audio is deleted", waitUntil(5_000) { audioNames() == audioBefore })
    }

    private fun refused(name: String, type: String, message: Int) {
        val main = launchShare(share(TestAudioProvider.uri(name), type))
        if (main != null) {
            val text = appContext.getString(message)
            assertTrue("editor should say \"$text\"; screen: ${screenText()}", waitUntil(30_000) { screenShows(text) })
        }
        assertTrue("pending file must be deleted", waitUntil(5_000) { importDirEmpty() })
        assertEquals(audioBefore, audioNames())
    }

    @Test fun m4aOpensANewEntryWithTheVoiceNote() = accepted(TestAudioProvider.M4A)

    @Test fun taggedMp3OpensANewEntryWithTheVoiceNote() = accepted(TestAudioProvider.MP3, "audio/mpeg")

    /** DECISIONS.md #134: a video sent as audio/ keeps its audio track only. */
    @Test fun videoSentAsAudioKeepsItsAudio() = accepted(TestAudioProvider.VIDEO)

    @Test fun textSentAsAudioIsRefused() = refused(TestAudioProvider.TEXT, "audio/mpeg", R.string.error_audio_not_audio)

    @Test fun overLongAudioIsRefused() = refused(TestAudioProvider.LONG, "audio/mpeg", R.string.error_audio_too_long)

    @Test fun emptyFileIsRefused() = refused(TestAudioProvider.EMPTY, "audio/mp4", R.string.error_audio_not_audio)

    @Test fun truncatedGarbageIsRefused() = refused(TestAudioProvider.BROKEN, "audio/mp4", R.string.error_audio_not_audio)

    @Test fun videoTypeIsRefusedAtTheDoor() {
        assertNull(launchShare(share(TestAudioProvider.uri(TestAudioProvider.VIDEO), type = "video/mp4")))
        assertTrue(importDirEmpty())
        assertEquals(audioBefore, audioNames())
    }
}
