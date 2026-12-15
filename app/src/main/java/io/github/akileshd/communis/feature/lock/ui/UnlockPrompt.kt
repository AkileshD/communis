package io.github.akileshd.communis.feature.lock.ui

import android.app.Activity
import android.app.KeyguardManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.activity.compose.LocalActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.res.stringResource
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.common.LocalOwnScreens
import io.github.akileshd.communis.core.common.OwnScreens
import io.github.akileshd.communis.core.common.rememberOwnScreenLauncher
import io.github.akileshd.communis.feature.lock.data.UnlockAuthenticators

/** The system's own unlock (DECISIONS.md #183). No app PIN; Android throttles and locks out. */
fun interface UnlockPrompt {
    fun show()
}

/**
 * API 30+: the platform `BiometricPrompt` (strong biometric or device credential). API 26–29:
 * the keyguard's confirm-credential screen. [onResult] gets true only on success; a cancel or an
 * error is false. Both count as a screen of our own for the lock (#191).
 */
@Composable
fun rememberUnlockPrompt(onResult: (Boolean) -> Unit): UnlockPrompt {
    val activity = LocalActivity.current
    val screens = LocalOwnScreens.current
    val title = stringResource(R.string.lock_prompt_title)
    val latest = rememberUpdatedState(onResult)
    val credential = rememberOwnScreenLauncher(ActivityResultContracts.StartActivityForResult()) {
        latest.value(it.resultCode == Activity.RESULT_OK)
    }
    return remember(activity, screens, title, credential) {
        UnlockPrompt {
            if (activity == null) {
                latest.value(false)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                showBiometricPrompt(activity, title, screens) { latest.value(it) }
            } else {
                val keyguard = activity.getSystemService(KeyguardManager::class.java)
                // Deprecated in API 29 for BiometricPrompt, which can't fall back to the PIN before 30.
                @Suppress("DEPRECATION")
                val intent = keyguard?.createConfirmDeviceCredentialIntent(title, null)
                if (intent == null) latest.value(false) else credential.launch(intent)
            }
        }
    }
}

@RequiresApi(Build.VERSION_CODES.R)
private fun showBiometricPrompt(activity: Activity, title: String, screens: OwnScreens, onResult: (Boolean) -> Unit) {
    val prompt = BiometricPrompt.Builder(activity)
        .setTitle(title)
        .setAllowedAuthenticators(UnlockAuthenticators.ALLOWED)
        .build()
    screens.opening()
    prompt.authenticate(
        CancellationSignal(),
        activity.mainExecutor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                screens.closed()
                onResult(true)
            }

            // A wrong finger is not the end: the prompt stays and says so. Cancel and lockout end here.
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                screens.closed()
                onResult(false)
            }
        },
    )
}
