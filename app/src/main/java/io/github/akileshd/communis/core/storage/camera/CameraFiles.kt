package io.github.akileshd.communis.core.storage.camera

import java.io.File
import java.time.Instant

/**
 * Temp files the system camera app writes its photo into (`cacheDir/camera/`, DECISIONS.md #141).
 * Each lives only until its photo went through the image pipeline; whoever creates one deletes it.
 */
interface CameraFiles {
    /** [name] is what to remember across process death; [uri] what the camera app may write to. */
    data class Capture(val name: String, val uri: String)

    suspend fun newCapture(): Capture

    /** Location of capture [name]. Refuses anything that isn't a name we made. */
    fun fileFor(name: String): File

    /** A missing file is ignored. */
    suspend fun delete(name: String)

    /** Deletes captures last written before [before] (left behind by a dead process). Returns how many. */
    suspend fun deleteOlderThan(before: Instant): Int
}
