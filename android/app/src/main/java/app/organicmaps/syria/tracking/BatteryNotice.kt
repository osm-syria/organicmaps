package app.organicmaps.syria.tracking

import android.app.Activity
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.annotation.VisibleForTesting
import app.organicmaps.R
import app.organicmaps.syria.SyriaPrefs
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * Asks for "Unrestricted" battery use when it matters: a trip recording, live location or navigation starts.
 * At most once a week, and never once it is unrestricted. Says "Done" when the setting changed in the settings
 * opened from here.
 */
object BatteryNotice {
    private const val WEEK_MS = 7L * 24 * 60 * 60 * 1000

    /** The setting when the settings were opened from the app; null when nothing is pending. */
    private var modeBeforeSettings: BackgroundMode? = null

    @JvmStatic
    @VisibleForTesting
    fun shouldAsk(mode: BackgroundMode, lastAskedAt: Long, now: Long): Boolean {
        if (mode == BackgroundMode.UNRESTRICTED) return false
        // A clock set back counts as a week gone, so the notice is not lost for good.
        return lastAskedAt == 0L || now < lastAskedAt || now - lastAskedAt >= WEEK_MS
    }

    @JvmStatic
    fun askIfNeeded(activity: Activity) {
        val now = System.currentTimeMillis()
        if (!shouldAsk(BackgroundMode.current(activity), SyriaPrefs.batteryNoticeAskedAt(activity), now)) return
        SyriaPrefs.setBatteryNoticeAskedAt(activity, now)
        val view = LayoutInflater.from(activity).inflate(R.layout.syria_battery_notice, null)
        val maker = PhoneMaker.current()
        view.findViewById<TextView>(R.id.battery_notice_maker).apply {
            if (maker == PhoneMaker.OTHER) {
                visibility = View.GONE
            } else {
                setText(maker.steps)
            }
        }
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.syria_battery_notice_title)
            .setView(view)
            .setPositiveButton(R.string.syria_battery_open_settings) { _, _ -> openSettings(activity) }
            .setNegativeButton(R.string.not_now, null)
            .show()
    }

    /** Android's battery setting for the app (its info screen). */
    @JvmStatic
    fun openSettings(activity: Activity) {
        modeBeforeSettings = BackgroundMode.current(activity)
        BackgroundMode.openSettings(activity)
    }

    /** The phone maker's own switch, or the app's info screen. */
    @JvmStatic
    fun openMakerSettings(activity: Activity) {
        modeBeforeSettings = BackgroundMode.current(activity)
        PhoneMaker.current().open(activity)
    }

    /** From onResume of the screens that open the settings: reads the setting again. */
    @JvmStatic
    fun onResume(activity: Activity) {
        val before = modeBeforeSettings ?: return
        modeBeforeSettings = null
        val now = BackgroundMode.current(activity)
        if (now == before) return
        val text = activity.getString(R.string.syria_battery_done, activity.getString(statusOf(now)))
        Toast.makeText(activity, text, Toast.LENGTH_LONG).show()
    }

    @JvmStatic
    @StringRes
    fun statusOf(mode: BackgroundMode): Int = when (mode) {
        BackgroundMode.UNRESTRICTED -> R.string.syria_battery_unrestricted
        BackgroundMode.OPTIMIZED -> R.string.syria_battery_optimized
        BackgroundMode.RESTRICTED -> R.string.syria_battery_restricted
    }
}
