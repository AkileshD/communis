package io.github.akileshd.communis.feature.share

import io.github.akileshd.communis.core.common.ApplicationScope
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Process-scoped hand-off between the exported share activity and the app (DECISIONS.md #110).
 * Holds at most one pending file (copied into `cacheDir/import`, never decoded here). Only this
 * in-memory object can make the app open an editor with an image; `MainActivity` reads no extras.
 *
 * Flow: [hold] (share activity) → the app shell sees [arrivals] and calls [routeTo] with an
 * editor's key → that editor [claim]s the file and imports it. An editor that launched "Find on
 * the web" registers with [awaitWeb] so the next share goes to it instead of a new entry.
 * Every file this object drops is deleted (on [scope], off the main thread).
 */
@Singleton
class PendingShareHolder @Inject constructor(
    @ApplicationScope private val scope: CoroutineScope,
) {
    data class Delivery(val editorKey: String, val file: File, val kind: ShareKind = ShareKind.Image)

    private val lock = Any()
    private var pending: File? = null
    private var pendingKind: ShareKind = ShareKind.Image

    private val _arrivals = MutableStateFlow(0)

    /** Bumped on every [hold]; the app shell routes the pending file when it changes. */
    val arrivals: StateFlow<Int> = _arrivals.asStateFlow()

    private val _delivery = MutableStateFlow<Delivery?>(null)

    /** A file routed to one editor and not yet claimed. */
    val delivery: StateFlow<Delivery?> = _delivery.asStateFlow()

    private val _webWaiter = MutableStateFlow<String?>(null)

    /** The editor that launched "Find on the web" and is still open, if any. */
    val webWaiter: StateFlow<String?> = _webWaiter.asStateFlow()

    val hasPending: Boolean get() = synchronized(lock) { pending != null }

    /** Audio always opens a new entry (#124); images may go to an editor waiting on the web. */
    val pendingIsAudio: Boolean get() = synchronized(lock) { pending != null && pendingKind == ShareKind.Audio }

    /** A new share replaces (and deletes) any earlier pending file. */
    fun hold(file: File, kind: ShareKind = ShareKind.Image) {
        val old = synchronized(lock) {
            pendingKind = kind
            pending.also { pending = file }
        }
        delete(old)
        _arrivals.update { it + 1 }
    }

    /** Moves the pending file to editor [editorKey]. False if nothing was pending. */
    fun routeTo(editorKey: String): Boolean {
        val dropped = synchronized(lock) {
            val file = pending ?: return false
            pending = null
            val previous = _delivery.value?.file
            _delivery.value = Delivery(editorKey, file, pendingKind)
            previous
        }
        delete(dropped)
        return true
    }

    /** The file routed to [editorKey], once; the caller must import and delete it. */
    fun claim(editorKey: String): File? = claimDelivery(editorKey)?.file

    /** Like [claim], with what kind of file it is. */
    fun claimDelivery(editorKey: String): Delivery? = synchronized(lock) {
        val d = _delivery.value?.takeIf { it.editorKey == editorKey } ?: return null
        _delivery.value = null
        if (d.kind == ShareKind.Image && _webWaiter.value == editorKey) _webWaiter.value = null
        d
    }

    fun awaitWeb(editorKey: String) {
        _webWaiter.value = editorKey
    }

    /** The editor closed: stop waiting, and drop anything routed to it that it never claimed. */
    fun release(editorKey: String) {
        val dropped = synchronized(lock) {
            if (_webWaiter.value == editorKey) _webWaiter.value = null
            _delivery.value?.takeIf { it.editorKey == editorKey }?.also { _delivery.value = null }?.file
        }
        delete(dropped)
    }

    /** Key-loss screen (and anywhere the app can't open an editor): delete everything held. */
    fun discardAll() {
        val dropped = synchronized(lock) {
            val files = listOfNotNull(pending, _delivery.value?.file)
            pending = null
            _delivery.value = null
            _webWaiter.value = null
            files
        }
        dropped.forEach(::delete)
    }

    private fun delete(file: File?) {
        if (file != null) scope.launch { file.delete() }
    }
}
