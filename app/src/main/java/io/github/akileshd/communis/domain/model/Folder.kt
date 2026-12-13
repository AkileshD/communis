package io.github.akileshd.communis.domain.model

import java.time.Instant

/** A user-created collection. Entries can be in several folders (DECISIONS.md #28). */
data class Folder(
    val id: String,
    val name: String,
    val createdAt: Instant,
    val sortOrder: Int,
    /** Set for a folder the app keeps (#171): it is first everywhere and can't be renamed or deleted. */
    val builtIn: BuiltInFolder? = null,
)

/** Folders the app keeps; stored by [key] in `folders.builtIn`. */
enum class BuiltInFolder(val key: String) {
    /** The Comfort pile (#171). */
    COMFORT("COMFORT"),
    ;

    companion object {
        fun ofKey(key: String?): BuiltInFolder? = entries.firstOrNull { it.key == key }
    }
}

/** A folder with how many entries it holds, for the Archive list. */
data class FolderSummary(val folder: Folder, val entryCount: Int)
