package io.github.akileshd.communis.feature.backup.auto.data

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.akileshd.communis.feature.backup.auto.domain.AutoNames
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import javax.inject.Inject

/** `communis-backups/` itself, or its `blobs/` folder. */
enum class Area { Root, Blobs }

data class FolderFile(val name: String, val size: Long)

/** The folder could not be reached: the grant is gone, or the storage isn't there. */
class FolderUnreachable(why: String, cause: Throwable? = null) : IOException(why, cause)

/**
 * `communis-backups/` in the folder the user picked (#235). Only names this app writes are ever
 * read or deleted; every write goes to a temp name first and is renamed when complete.
 */
interface BackupFolder {
    fun list(area: Area): List<FolderFile>

    fun openRead(area: Area, name: String): InputStream

    /** Writes [block]'s bytes under a temp name, then renames to [name], replacing a file of that name. */
    fun write(area: Area, name: String, block: (OutputStream) -> Unit)

    fun delete(area: Area, name: String): Boolean
}

/** Opens folders from persisted tree grants. */
class BackupFolders @Inject constructor(@ApplicationContext private val context: Context) {
    /** Keeps the read + write grant across restarts. False when the provider refused it. */
    fun persist(treeUri: String): Boolean = try {
        context.contentResolver.takePersistableUriPermission(treeUri.toUri(), FLAGS)
        true
    } catch (e: SecurityException) {
        false
    }

    fun release(treeUri: String) {
        try {
            context.contentResolver.releasePersistableUriPermission(treeUri.toUri(), FLAGS)
        } catch (e: SecurityException) {
            // Already gone: nothing to release.
        }
    }

    fun hasGrant(treeUri: String): Boolean = context.contentResolver.persistedUriPermissions.any {
        it.uri.toString() == treeUri && it.isReadPermission && it.isWritePermission
    }

    /** The picked folder's own name, for the Folder row. */
    fun displayName(treeUri: String): String? = try {
        val tree = treeUri.toUri()
        val doc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        context.contentResolver.query(doc, arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    } catch (e: Exception) {
        // Any provider failure only hides the name.
        null
    }

    /** Opens (and, when [create], makes) `communis-backups/` and `blobs/`. Throws [FolderUnreachable]. */
    fun open(treeUri: String, create: Boolean): BackupFolder? {
        if (!hasGrant(treeUri)) throw FolderUnreachable("no grant")
        return SafBackupFolder.open(context.contentResolver, treeUri.toUri(), create)
    }

    private companion object {
        const val FLAGS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    }
}

private class SafBackupFolder(
    private val resolver: ContentResolver,
    private val tree: Uri,
    private val rootId: String,
    private val blobsId: String,
) : BackupFolder {
    private val random = SecureRandom()

    private fun dirId(area: Area) = if (area == Area.Root) rootId else blobsId

    override fun list(area: Area): List<FolderFile> = children(resolver, tree, dirId(area))
        .filter { it.mime != Document.MIME_TYPE_DIR }
        .map { FolderFile(it.name, it.size) }

    private fun docUri(area: Area, name: String): Uri {
        val child = children(resolver, tree, dirId(area)).firstOrNull { it.name == name && it.mime != Document.MIME_TYPE_DIR }
            ?: throw FileNotFoundException("missing")
        return DocumentsContract.buildDocumentUriUsingTree(tree, child.id)
    }

    override fun openRead(area: Area, name: String): InputStream = guarded {
        resolver.openInputStream(docUri(area, name)) ?: throw FolderUnreachable("cannot read")
    }

    override fun write(area: Area, name: String, block: (OutputStream) -> Unit) = guarded {
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, dirId(area))
        val temp = AutoNames.temp(random)
        val doc = DocumentsContract.createDocument(resolver, parent, MIME, temp) ?: throw FolderUnreachable("cannot create")
        try {
            (resolver.openOutputStream(doc, "wt") ?: throw FolderUnreachable("cannot write")).use { out ->
                block(out)
                out.flush()
            }
            // Rename never overwrites (providers add " (1)"), so the old file goes first.
            if (children(resolver, tree, dirId(area)).any { it.name == name }) delete(area, name)
            val renamed = DocumentsContract.renameDocument(resolver, doc, name) ?: doc
            val finalName = displayName(renamed)
            if (finalName != name) {
                DocumentsContract.deleteDocument(resolver, renamed)
                throw IOException("rename refused")
            }
        } catch (e: Exception) {
            try {
                DocumentsContract.deleteDocument(resolver, doc)
            } catch (ignored: Exception) {
                // The temp file is deleted on the next run (#235).
            }
            throw e
        }
    }

    override fun delete(area: Area, name: String): Boolean = try {
        DocumentsContract.deleteDocument(resolver, docUri(area, name))
    } catch (e: FileNotFoundException) {
        false
    }

    private fun displayName(doc: Uri): String? =
        resolver.query(doc, arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }

    private inline fun <T> guarded(block: () -> T): T = try {
        block()
    } catch (e: SecurityException) {
        throw FolderUnreachable("grant refused", e)
    } catch (e: IllegalArgumentException) {
        throw FolderUnreachable("provider refused", e)
    } catch (e: IllegalStateException) {
        throw FolderUnreachable("provider refused", e)
    }

    companion object {
        const val MIME = "application/octet-stream"

        fun open(resolver: ContentResolver, tree: Uri, create: Boolean): BackupFolder? = try {
            val top = DocumentsContract.getTreeDocumentId(tree)
            // The folder that holds communis-backups, or communis-backups itself when that is what was picked.
            val root = childDir(resolver, tree, top, AutoNames.FOLDER, create = false)
                ?: top.takeIf { nameOf(resolver, tree, top) == AutoNames.FOLDER }
                ?: childDir(resolver, tree, top, AutoNames.FOLDER, create)
                ?: return null
            val blobs = childDir(resolver, tree, root, AutoNames.BLOBS, create = true) ?: throw FolderUnreachable("no blobs folder")
            SafBackupFolder(resolver, tree, root, blobs)
        } catch (e: SecurityException) {
            throw FolderUnreachable("grant refused", e)
        } catch (e: IllegalArgumentException) {
            throw FolderUnreachable("provider refused", e)
        } catch (e: FileNotFoundException) {
            throw FolderUnreachable("folder gone", e)
        }

        private fun childDir(resolver: ContentResolver, tree: Uri, parentId: String, name: String, create: Boolean): String? {
            children(resolver, tree, parentId).firstOrNull { it.name == name && it.mime == Document.MIME_TYPE_DIR }?.let { return it.id }
            if (!create) return null
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, parentId)
            val made = DocumentsContract.createDocument(resolver, parent, Document.MIME_TYPE_DIR, name) ?: throw FolderUnreachable("cannot create folder")
            return DocumentsContract.getDocumentId(made)
        }

        private fun nameOf(resolver: ContentResolver, tree: Uri, id: String): String? =
            resolver.query(DocumentsContract.buildDocumentUriUsingTree(tree, id), arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }

        private data class Child(val id: String, val name: String, val mime: String, val size: Long)

        private fun children(resolver: ContentResolver, tree: Uri, parentId: String): List<Child> {
            val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
            val cols = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE)
            val cursor = resolver.query(uri, cols, null, null, null) ?: throw FolderUnreachable("cannot list")
            return cursor.use { c ->
                buildList {
                    while (c.moveToNext()) {
                        val name = c.getString(1) ?: continue
                        add(Child(c.getString(0), name, c.getString(2).orEmpty(), if (c.isNull(3)) 0 else c.getLong(3)))
                    }
                }
            }
        }
    }
}
