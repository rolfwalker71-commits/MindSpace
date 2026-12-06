package ch.rolfwalker.mindspace.core

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import android.view.WindowManager
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/** App lock (Etappe 13): fingerprint or device PIN via BiometricPrompt, no own PIN. State lives in memory only. */
object AppLock {
    private const val AUTH = BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL

    /** True while the whole app is covered by the lock screen. */
    var locked by mutableStateOf(false)

    /** True after the user unlocked the entries of the category "Support" in this visit. */
    var supportUnlocked by mutableStateOf(false)

    private var leftAt = 0L

    fun init(ctx: Context) {
        locked = Settings.lockEnabled(ctx)
    }

    /** The device has a fingerprint or a screen lock that BiometricPrompt can use. */
    fun available(ctx: Context): Boolean = BiometricManager.from(ctx).canAuthenticate(AUTH) == BiometricManager.BIOMETRIC_SUCCESS

    fun onStop(activity: Activity) {
        if (activity.isChangingConfigurations) return
        leftAt = SystemClock.elapsedRealtime()
        supportUnlocked = false
    }

    fun onStart(ctx: Context) {
        if (!Settings.lockEnabled(ctx) || leftAt == 0L) return
        val away = SystemClock.elapsedRealtime() - leftAt
        if (away >= Settings.lockMinutes(ctx) * 60_000L) locked = true
    }

    /** Entry hidden behind the extra "Support" lock. */
    fun hides(ctx: Context, e: Entry): Boolean =
        e.category == SUPPORT && Settings.supportLocked(ctx) && !supportUnlocked

    fun authenticate(activity: FragmentActivity, title: String, onOk: () -> Unit, onFail: (String) -> Unit = {}) {
        val prompt = BiometricPrompt(
            activity, ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onOk()
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = onFail(errString.toString())
            },
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder().setTitle(title).setAllowedAuthenticators(AUTH).build(),
        )
    }

    /** FLAG_SECURE: no preview in the app switcher, no screenshots, while the lock and the setting are on. */
    fun applyWindow(activity: Activity) {
        val on = Settings.lockEnabled(activity) && Settings.secureWindow(activity)
        if (on) activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
}

fun Context.fragmentActivity(): FragmentActivity? {
    var c: Context = this
    while (c is ContextWrapper) {
        if (c is FragmentActivity) return c
        c = c.baseContext
    }
    return null
}
