package app.nolauncher.data

import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * "Focus" = Android's Do Not Disturb (priority only). Needs the user to grant policy access once.
 * The Do Not Disturb API only exists on Android 6.0+; on older phones Focus is simply unavailable.
 */
class FocusMode(context: Context) {
    private val nm = ContextCompat.getSystemService(context, NotificationManager::class.java)!!

    val isSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M

    val hasAccess: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && nm.isNotificationPolicyAccessGranted

    val isOn: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && when (nm.currentInterruptionFilter) {
            NotificationManager.INTERRUPTION_FILTER_ALL,
            NotificationManager.INTERRUPTION_FILTER_UNKNOWN -> false
            else -> true
        }

    fun set(on: Boolean): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return false
        return runCatching {
            nm.setInterruptionFilter(
                if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY
                else NotificationManager.INTERRUPTION_FILTER_ALL
            )
        }.isSuccess
    }
}
