package io.github.akileshd.communis.feature.backup.auto.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.akileshd.communis.core.common.ApplicationScope
import io.github.akileshd.communis.core.common.IoDispatcher
import io.github.akileshd.communis.core.database.UnreadableJournal
import io.github.akileshd.communis.core.storage.BackupImageCheck
import io.github.akileshd.communis.core.storage.ImageStore
import io.github.akileshd.communis.core.storage.SweepGate
import io.github.akileshd.communis.core.storage.audio.AudioStore
import io.github.akileshd.communis.core.storage.drawing.DrawingStore
import io.github.akileshd.communis.feature.backup.auto.domain.AutoFormatException
import io.github.akileshd.communis.feature.backup.auto.domain.AutoInterval
import io.github.akileshd.communis.feature.backup.auto.domain.AutoKeyring
import io.github.akileshd.communis.feature.backup.auto.domain.AutoKeys
import io.github.akileshd.communis.feature.backup.auto.domain.AutoNames
import io.github.akileshd.communis.feature.backup.auto.domain.AutoSchedule
import io.github.akileshd.communis.feature.backup.auto.domain.Ceiling
import io.github.akileshd.communis.feature.backup.auto.domain.toHex
import io.github.akileshd.communis.feature.backup.data.AudioFacts
import io.github.akileshd.communis.feature.backup.data.BackupMediaCheck
import io.github.akileshd.communis.feature.backup.data.BackupPaths
import io.github.akileshd.communis.feature.backup.data.BackupRepository
import io.github.akileshd.communis.feature.backup.data.BackupService
import io.github.akileshd.communis.feature.backup.data.ImageFacts
import io.github.akileshd.communis.feature.backup.data.MediaFacts
import io.github.akileshd.communis.feature.backup.data.MediaKind
import java.io.File
import java.io.IOException
import java.security.SecureRandom
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** How a run or a step ended, for the screens. */
sealed interface AutoResult {
    data class Saved(val atMillis: Long, val bytes: Long) : AutoResult
    data object Unchanged : AutoResult
    data object TooLarge : AutoResult
    data object FolderLost : AutoResult
    data object KeyLost : AutoResult
    data class Failed(val failure: AutoFailure) : AutoResult
}

sealed interface RestoreCommit {
    data class Restored(val entries: Int, val createdAt: Long, val leftOut: Int) : RestoreCommit
    data object Failed : RestoreCommit
    data object NotMoved : RestoreCommit
}

/**
 * Automatic backups (DECISIONS.md #235–#239). Every run, the safety copy and a restore hold the
 * one backup mutex ([SweepGate]) that Phase 5 export and import hold too. Writing uses only the
 * device key slot; the password is used for setup, Start over, Check, resuming and restore.
 */
@Singleton
class AutoBackupRunner @Inject constructor(
    @ApplicationContext private val context: Context,
    private val prefs: AutoBackupPreferences,
    private val folders: BackupFolders,
    private val slot: DeviceKeySlot,
    private val engine: AutoBackupEngine,
    private val repository: BackupRepository,
    private val images: ImageStore,
    private val audio: AudioStore,
    private val drawings: DrawingStore,
    private val media: BackupMediaCheck,
    private val unreadable: UnreadableJournal,
    private val gate: SweepGate,
    private val clock: Clock,
    @ApplicationScope private val scope: CoroutineScope,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    private val random = SecureRandom()
    private val _progress = MutableStateFlow<AutoProgress?>(null)

    /** Non-null while a run, the safety copy or a restore is working. */
    val progress: StateFlow<AutoProgress?> = _progress.asStateFlow()

    /** Set by the gate once the journal is open; no background run touches a journal that isn't. */
    @Volatile var journalReady: Boolean = false

    /** `ON_STOP` (#237): a background run when it is due. Nothing runs while the app is closed. */
    fun onAppStop() {
        if (!journalReady) return
        scope.launch {
            val s = prefs.current()
            if (!s.enabled || s.folderUri == null) return@launch
            if (!AutoSchedule.due(clock.millis(), s.lastSnapshotAt, s.interval, s.updateRunPending)) return@launch
            if (gate.mutex.isLocked) return@launch
            run(force = false)
        }
    }

    /** Back up now. Same rules as a background run, but not waiting for How often. */
    suspend fun backUpNow(): AutoResult = run(force = false)

    private suspend fun run(force: Boolean): AutoResult = withContext(io) {
        gate.mutex.withLock { runLocked(force, beforeRestore = false) }
    }

    private suspend fun runLocked(force: Boolean, beforeRestore: Boolean): AutoResult {
        val s = prefs.current()
        val uri = s.folderUri ?: return AutoResult.FolderLost
        val keyIdHex = s.keyIdHex ?: return AutoResult.KeyLost
        val folder = try {
            folders.open(uri, create = false)
        } catch (e: FolderUnreachable) {
            null
        } ?: return report(AutoResult.FolderLost)
        val dataKey = slot.read() ?: return report(AutoResult.KeyLost)
        return try {
            val keyring = keyringFor(folder, keyIdHex) ?: return report(AutoResult.Failed(AutoFailure.Damaged))
            val keys = AutoKeys(dataKey, keyring.second)
            try {
                val outcome = engine.write(folder, keys, keyring.first, s.includeVoice, s.lastFingerprint, force, beforeRestore) { _progress.value = it }
                when (outcome) {
                    WriteOutcome.Unchanged -> report(AutoResult.Unchanged)
                    WriteOutcome.TooLarge -> report(AutoResult.TooLarge)
                    is WriteOutcome.Written -> {
                        prefs.recordSnapshot(outcome.atMillis, outcome.fingerprint, statusOf(outcome))
                        AutoResult.Saved(outcome.atMillis, outcome.folderBytes)
                    }
                }
            } finally {
                keys.wipe()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            report(AutoResult.Failed(failureOf(e)))
        } finally {
            dataKey.fill(0)
            _progress.value = null
        }
    }

    /** The folder's key ring, checked against the key id this phone uses; else one from the newest snapshot. */
    private fun keyringFor(folder: BackupFolder, keyIdHex: String): Pair<ByteArray, ByteArray>? {
        val candidates = buildList {
            if (folder.list(Area.Root).any { it.name == AutoNames.KEYRING }) add { folder.openRead(Area.Root, AutoNames.KEYRING).use { it.readBytes() } }
            folder.list(Area.Root).map { it.name }.filter(AutoNames::isSnapshot).sortedDescending().forEach { n -> add { engine.keyringOf(folder, n) } }
        }
        for (read in candidates) {
            val bytes = try {
                read()
            } catch (e: IOException) {
                continue
            }
            val parsed = try {
                AutoKeyring.parse(bytes)
            } catch (e: AutoFormatException) {
                continue
            }
            if (parsed.keyId.toHex() == keyIdHex) return bytes to parsed.keyId
        }
        return null
    }

    private suspend fun report(result: AutoResult): AutoResult {
        val now = clock.millis()
        val s = prefs.current()
        val status = when (result) {
            AutoResult.Unchanged -> AutoStatus(AutoStatusKind.Unchanged, s.lastSnapshotAt ?: now)
            AutoResult.TooLarge -> AutoStatus(AutoStatusKind.TooLarge, now)
            AutoResult.FolderLost -> AutoStatus(AutoStatusKind.FolderLost, now)
            AutoResult.KeyLost -> AutoStatus(AutoStatusKind.KeyLost, now)
            is AutoResult.Failed -> AutoStatus(AutoStatusKind.Failed, now, failure = result.failure)
            is AutoResult.Saved -> return result
        }
        prefs.setStatus(status)
        return result
    }

    private fun statusOf(w: WriteOutcome.Written): AutoStatus = when {
        w.voiceOverCeiling > 0 -> AutoStatus(AutoStatusKind.LeftOutVoice, w.atMillis, w.voiceOverCeiling, w.folderBytes)
        w.photosOverCeiling > 0 -> AutoStatus(AutoStatusKind.LeftOutPhotos, w.atMillis, w.photosOverCeiling, w.folderBytes)
        w.folderBytes >= Ceiling.WARNING -> AutoStatus(AutoStatusKind.NearCeiling, w.atMillis, 0, w.folderBytes)
        else -> AutoStatus(AutoStatusKind.Saved, w.atMillis, w.voiceOff, w.folderBytes)
    }

    // ── Setup, Start over, Check, Resume, Folder, Off ────────────────────────────────────────

    /** Turning on (B4): a new key in [treeUri], wrapped by [password], and the first snapshot, verified. */
    suspend fun setUp(treeUri: String, password: CharArray): AutoResult = newKey(treeUri, password, dropOtherKeys = false)

    /** A new password means a new key (#236): old snapshots and blobs go only once the new snapshot verifies. */
    suspend fun startOver(password: CharArray): AutoResult {
        val uri = prefs.current().folderUri ?: return AutoResult.FolderLost
        return newKey(uri, password, dropOtherKeys = true)
    }

    private suspend fun newKey(treeUri: String, password: CharArray, dropOtherKeys: Boolean): AutoResult = withContext(io) {
        gate.mutex.withLock {
            val dataKey = ByteArray(AutoKeyring.KEY_BYTES).also(random::nextBytes)
            val keyId = ByteArray(AutoKeyring.KEY_ID_BYTES).also(random::nextBytes)
            val keyring = try {
                AutoKeyring.create(dataKey, keyId, password, random)
            } finally {
                password.fill('\u0000')
            }
            val keys = AutoKeys(dataKey, keyId)
            try {
                if (!folders.hasGrant(treeUri) && !folders.persist(treeUri)) return@withLock AutoResult.FolderLost
                val folder = folders.open(treeUri, create = true) ?: return@withLock AutoResult.FolderLost
                val s = prefs.current()
                val outcome = engine.write(folder, keys, keyring, s.includeVoice, null, force = true, dropOtherKeys = dropOtherKeys) { _progress.value = it }
                if (outcome !is WriteOutcome.Written) return@withLock if (outcome == WriteOutcome.TooLarge) AutoResult.TooLarge else AutoResult.Failed(AutoFailure.Other)
                folder.write(Area.Root, AutoNames.KEYRING) { it.write(keyring) }
                slot.write(dataKey)
                prefs.turnOn(treeUri, keyId.toHex())
                prefs.recordSnapshot(outcome.atMillis, outcome.fingerprint, statusOf(outcome))
                AutoResult.Saved(outcome.atMillis, outcome.folderBytes)
            } catch (e: CancellationException) {
                throw e
            } catch (e: FolderUnreachable) {
                AutoResult.FolderLost
            } catch (e: Exception) {
                AutoResult.Failed(failureOf(e))
            } finally {
                keys.wipe()
                dataKey.fill(0)
                _progress.value = null
            }
        }
    }

    /** True: the right password; false: not; null: the key ring can't be read (folder gone). */
    suspend fun checkPassword(password: CharArray): Boolean? = withContext(io) {
        try {
            val bytes = readFolderKeyring() ?: return@withContext null
            AutoKeyring.open(AutoKeyring.parse(bytes), password).fill(0)
            true
        } catch (e: AutoFormatException.WrongPassword) {
            false
        } catch (e: IOException) {
            null
        } finally {
            password.fill('\u0000')
        }
    }

    /** Keystore slot lost (#236): the password re-wraps the data key under a new Keystore key. */
    suspend fun resume(password: CharArray): Boolean? = withContext(io) {
        try {
            val bytes = readFolderKeyring() ?: return@withContext null
            val parsed = AutoKeyring.parse(bytes)
            if (parsed.keyId.toHex() != prefs.current().keyIdHex) return@withContext false
            val key = AutoKeyring.open(parsed, password)
            try {
                slot.clear()
                slot.write(key)
            } finally {
                key.fill(0)
            }
            prefs.setStatus(AutoStatus())
            prefs.setUpdateRunPending(true)
            true
        } catch (e: AutoFormatException.WrongPassword) {
            false
        } catch (e: IOException) {
            null
        } finally {
            password.fill('\u0000')
        }
    }

    private suspend fun readFolderKeyring(): ByteArray? {
        val uri = prefs.current().folderUri ?: return null
        val folder = try {
            folders.open(uri, create = false)
        } catch (e: FolderUnreachable) {
            null
        } ?: return null
        return if (folder.list(Area.Root).any { it.name == AutoNames.KEYRING }) folder.openRead(Area.Root, AutoNames.KEYRING).use { it.readBytes() } else null
    }

    /** "Paused: pick the folder again": the same folder (or one holding the same backups) comes back. */
    suspend fun pickFolderAgain(treeUri: String): Boolean = withContext(io) {
        if (!folders.persist(treeUri)) return@withContext false
        val old = prefs.current().folderUri
        prefs.setFolder(treeUri)
        if (old != null && old != treeUri) folders.release(old)
        prefs.setStatus(AutoStatus())
        true
    }

    suspend fun setInterval(interval: AutoInterval) = prefs.setInterval(interval)

    suspend fun setIncludeVoice(on: Boolean) = prefs.setIncludeVoice(on)

    /** Turning off (B4): the files stay unless [deleteFiles]. The device key and the grant go either way. */
    suspend fun turnOff(deleteFiles: Boolean): Boolean = withContext(io) {
        gate.mutex.withLock {
            val uri = prefs.current().folderUri
            var deleted = true
            if (deleteFiles && uri != null) {
                deleted = try {
                    folders.open(uri, create = false)?.let { folder ->
                        Area.entries.forEach { area ->
                            folder.list(area).filter { ours(area, it.name) }.forEach { folder.delete(area, it.name) }
                        }
                    }
                    true
                } catch (e: IOException) {
                    false
                }
            }
            slot.clear()
            uri?.let(folders::release)
            prefs.turnOff()
            deleted
        }
    }

    private fun ours(area: Area, name: String) = when (area) {
        Area.Root -> AutoNames.isSnapshot(name) || name == AutoNames.KEYRING || AutoNames.isTemp(name)
        Area.Blobs -> AutoNames.isBlob(name) || AutoNames.isTemp(name)
    }

    // ── Restore (#239) ───────────────────────────────────────────────────────────────────────

    /** A folder to restore from: the one in use, or [treeUri] the user just picked. */
    suspend fun restoreFolder(treeUri: String?): BackupFolder? = withContext(io) {
        val uri = treeUri ?: prefs.current().folderUri ?: return@withContext null
        if (treeUri != null && !folders.hasGrant(treeUri)) folders.persist(treeUri)
        try {
            folders.open(uri, create = false)
        } catch (e: FolderUnreachable) {
            null
        }
    }

    /** Keys from this phone's slot, when its key id matches the folder's backups; else null (ask the password). */
    suspend fun deviceKeys(folder: BackupFolder): AutoKeys? = withContext(io) {
        val hex = prefs.current().keyIdHex ?: return@withContext null
        val dataKey = slot.read() ?: return@withContext null
        try {
            keyringFor(folder, hex)?.let { AutoKeys(dataKey, it.second) }
        } finally {
            dataKey.fill(0)
        }
    }

    /** Keys from the password: the folder's key ring, else the newest snapshot's. Throws WrongPassword. */
    suspend fun passwordKeys(folder: BackupFolder, password: CharArray): AutoKeys = withContext(io) {
        try {
            val rings = buildList {
                if (folder.list(Area.Root).any { it.name == AutoNames.KEYRING }) add(folder.openRead(Area.Root, AutoNames.KEYRING).use { it.readBytes() })
                folder.list(Area.Root).map { it.name }.filter(AutoNames::isSnapshot).sortedDescending().firstOrNull()?.let { add(engine.keyringOf(folder, it)) }
            }
            if (rings.isEmpty()) throw AutoFormatException.NotOurs()
            var wrong: AutoFormatException? = null
            for (bytes in rings) {
                val parsed = try {
                    AutoKeyring.parse(bytes)
                } catch (e: AutoFormatException) {
                    wrong = e
                    continue
                }
                try {
                    val key = AutoKeyring.open(parsed, password)
                    try {
                        return@withContext AutoKeys(key, parsed.keyId)
                    } finally {
                        key.fill(0)
                    }
                } catch (e: AutoFormatException.WrongPassword) {
                    wrong = e
                }
            }
            throw wrong ?: AutoFormatException.WrongPassword()
        } finally {
            password.fill('\u0000')
        }
    }

    suspend fun list(folder: BackupFolder, keys: AutoKeys): List<SnapshotInfo> = withContext(io) { engine.list(folder, keys) }

    private val restoreDir: File get() = File(context.filesDir, BackupService.TEMP_DIR)

    /** Checks a snapshot from end to end; nothing on the phone changes. Throws on any problem. */
    /**
     * Checks snapshot [name] into `backup-import/`. Files it left out stay when this phone has them, except
     * after key loss, when the phone's media move aside with the journal (#195).
     */
    suspend fun prepare(folder: BackupFolder, keys: AutoKeys, name: String, keyLoss: Boolean = false): PreparedRestore = withContext(io) {
        gate.mutex.withLock {
            try {
                engine.prepareRestore(folder, keys, name, restoreDir, onPhone = { path -> if (keyLoss) null else targetOf(path) }) { _progress.value = it }
            } catch (e: Exception) {
                restoreDir.deleteRecursively()
                throw e
            } finally {
                _progress.value = null
            }
        }
    }

    /** The "before restore" copy (#239), when automatic backups are on and the journal isn't empty. */
    suspend fun safetyCopy(): Boolean = withContext(io) {
        val s = prefs.current()
        if (!s.enabled) return@withContext true
        gate.mutex.withLock {
            if (repository.phoneState().entryIds.isEmpty()) return@withLock true
            runLocked(force = true, beforeRestore = true) is AutoResult.Saved
        }
    }

    suspend fun discard() = withContext(io) { gate.mutex.withLock { restoreDir.deleteRecursively() } }

    /**
     * Replaces the journal with [prepared] (#239). Media move first (a file already on the phone is
     * kept: it is the full-size original), then one transaction. A failure rolls back and removes
     * every file this restore moved in. [keyLoss]: the unreadable journal is set aside first (#195).
     */
    suspend fun commit(prepared: PreparedRestore, keyLoss: Boolean): RestoreCommit = withContext(io) {
        gate.mutex.withLock {
            _progress.value = AutoProgress.Restoring
            val moved = ArrayList<File>()
            try {
                if (keyLoss && !unreadable.moveAside()) return@withLock RestoreCommit.NotMoved
                val facts = factsOf(prepared) ?: return@withLock RestoreCommit.Failed
                repository.replaceAll(prepared.journal, facts) {
                    prepared.files.forEach { (path, file) ->
                        val target = targetOf(path) ?: throw IOException("bad path")
                        if (target.exists()) return@forEach
                        target.parentFile?.mkdirs()
                        if (!file.renameTo(target)) throw IOException("cannot move file into place")
                        moved += target
                    }
                }
                prefs.setUpdateRunPending(true)
                RestoreCommit.Restored(prepared.journal.entries.size, prepared.createdAt, prepared.leftOut)
            } catch (e: CancellationException) {
                moved.forEach { it.delete() }
                throw e
            } catch (e: Exception) {
                moved.forEach { it.delete() }
                RestoreCommit.Failed
            } finally {
                restoreDir.deleteRecursively()
                _progress.value = null
            }
        }
    }

    private fun targetOf(path: String): File? {
        val (kind, id) = BackupPaths.parse(path) ?: return null
        return when (kind) {
            MediaKind.Image -> images.fileFor(id)
            MediaKind.Audio -> audio.fileFor(id)
            MediaKind.Strokes -> drawings.fileFor(id)
        }
    }

    /** What each file is, checked as #198 c / #199 c: the phone's own file when it has one, else the snapshot's. */
    private suspend fun factsOf(prepared: PreparedRestore): MediaFacts? {
        val imageFacts = HashMap<String, ImageFacts>()
        val audioFacts = HashMap<String, AudioFacts>()
        val strokes = HashMap<String, Int>()
        for ((path, incoming) in prepared.files) {
            val (kind, id) = BackupPaths.parse(path) ?: return null
            val file = targetOf(path)?.takeIf { it.exists() } ?: incoming
            when (kind) {
                MediaKind.Image -> when (val c = media.image(file)) {
                    is BackupImageCheck.Ok -> imageFacts[id] = ImageFacts(c.width, c.height, MIME_JPEG, c.byteSize)
                    else -> return null
                }
                MediaKind.Audio -> audioFacts[id] = media.audio(file) ?: return null
                MediaKind.Strokes -> strokes[id] = media.strokes(file) ?: return null
            }
        }
        return MediaFacts(imageFacts, audioFacts, strokes)
    }

    private companion object {
        const val MIME_JPEG = "image/jpeg"

        fun failureOf(e: Throwable): AutoFailure = when (e) {
            is FolderUnreachable -> AutoFailure.FolderUnreachable
            is MissingMediaFile -> AutoFailure.MissingFile
            is AutoFormatException -> AutoFailure.Damaged
            is IOException -> if (e.message?.contains("ENOSPC") == true || e.message?.contains("No space") == true) AutoFailure.NoSpace else AutoFailure.Other
            else -> AutoFailure.Other
        }
    }
}
