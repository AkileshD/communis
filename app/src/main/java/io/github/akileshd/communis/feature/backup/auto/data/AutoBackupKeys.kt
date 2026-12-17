package io.github.akileshd.communis.feature.backup.auto.data

import android.content.Context
import android.util.AtomicFile
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.akileshd.communis.core.crypto.KeyWrapException
import io.github.akileshd.communis.core.crypto.KeyWrapper
import io.github.akileshd.communis.core.crypto.KeystoreKeyWrapper
import io.github.akileshd.communis.core.crypto.WrappedKeyCodec
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Slot (a) of #236: the backup data key wrapped by the Keystore key `communis_backup_kek`, in the
 * strict CMK v1 file `noBackupFilesDir/communis_backup.key`. Writing snapshots uses only this slot.
 */
interface DeviceKeySlot {
    /** The data key, or null when the file or the Keystore key is gone or unusable. The caller wipes it. */
    fun read(): ByteArray?

    /** Stores [dataKey] (the caller still owns and wipes it). */
    fun write(dataKey: ByteArray)

    fun clear()
}

@Singleton
class KeystoreDeviceKeySlot internal constructor(private val file: File, private val wrapper: KeyWrapper) : DeviceKeySlot {
    @Inject constructor(@ApplicationContext context: Context) :
        this(File(context.noBackupFilesDir, FILE), KeystoreKeyWrapper(ALIAS))

    @Synchronized
    override fun read(): ByteArray? {
        if (!file.exists()) return null
        return try {
            val wrapped = WrappedKeyCodec.decode(AtomicFile(file).readFully()) ?: return null
            wrapper.unwrap(wrapped).takeIf { it.size == WrappedKeyCodec.KEY_BYTES }
        } catch (e: IOException) {
            null
        } catch (e: KeyWrapException) {
            null
        }
    }

    @Synchronized
    override fun write(dataKey: ByteArray) {
        val encoded = WrappedKeyCodec.encode(wrapper.wrap(dataKey))
        file.parentFile?.mkdirs()
        val atomic = AtomicFile(file)
        val out = atomic.startWrite()
        try {
            out.write(encoded)
            atomic.finishWrite(out)
        } catch (e: IOException) {
            atomic.failWrite(out)
            throw e
        }
    }

    @Synchronized
    override fun clear() {
        AtomicFile(file).delete()
    }

    companion object {
        const val ALIAS = "communis_backup_kek"
        const val FILE = "communis_backup.key"
    }
}

@dagger.Module
@dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
abstract class AutoBackupModule {
    @dagger.Binds abstract fun deviceKeySlot(impl: KeystoreDeviceKeySlot): DeviceKeySlot

    @dagger.Binds abstract fun openHooks(impl: PreUpdateCopy): io.github.akileshd.communis.core.database.OpenHooks

    @dagger.Binds abstract fun imageEncoder(impl: BitmapBackupImageEncoder): BackupImageEncoder
}
