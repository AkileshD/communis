package io.github.akileshd.communis.feature.lock.data

import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.os.Build
import androidx.annotation.RequiresApi
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject

/** Whether the phone has a secure screen lock the prompt can use (DECISIONS.md #183). */
fun interface ScreenLockCheck {
    fun hasScreenLock(): Boolean
}

class AndroidScreenLockCheck @Inject constructor(@ApplicationContext private val context: Context) : ScreenLockCheck {
    override fun hasScreenLock(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val manager = context.getSystemService(BiometricManager::class.java)
            manager?.canAuthenticate(UnlockAuthenticators.ALLOWED) == BiometricManager.BIOMETRIC_SUCCESS
        } else {
            context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true
        }
}

/** API 30+: a strong biometric or the device PIN, pattern or password. */
@RequiresApi(Build.VERSION_CODES.R)
object UnlockAuthenticators {
    const val ALLOWED: Int =
        BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
}

@Module
@InstallIn(SingletonComponent::class)
abstract class LockModule {
    @Binds abstract fun screenLockCheck(impl: AndroidScreenLockCheck): ScreenLockCheck
}
