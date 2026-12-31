package app.organicmaps.syria.tracking

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.text.format.DateUtils
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.organicmaps.R
import app.organicmaps.sdk.util.log.Logger

/**
 * Ends the recording and live location when the user has not moved for a while ([StillWatch]): they were
 * probably left on after the trip, using the battery and sending a parked position. A notification says
 * why and asks the user to record again when they next drive or ride in a car. The same notice, with its own text,
 * tells when a trip was ended because the device was off ([deviceWasOff]).
 */
object AutoStop {
    private const val TAG = "SyriaAutoStop"
    private const val CHANNEL_ID = "SYRIA_AUTO_STOP"
    private const val NOTIFICATION_ID = 54325

    @JvmStatic
    fun stopAll(context: Context) {
        val recording = ActivityTrackingService.isActive()
        val live = LiveLocationService.isRunning()
        if (!recording && !live) return
        Logger.i(TAG, "Not moving: stopping recording=$recording live=$live")
        if (recording) ActivityTrackingService.stopNotMoving(context)
        if (live) LiveLocationService.disable(context)
        val app = context.applicationContext
        notify(app, app.getString(R.string.syria_auto_stop_title), app.getString(R.string.syria_auto_stop_text))
    }

    /**
     * The car or phone was off, or asleep, since [endedAt], and the recording was ended there ([TripGap]): live
     * location stops too, as for a stop, and a notification says when the trip ended.
     */
    @JvmStatic
    fun deviceWasOff(context: Context, endedAt: Long) {
        Logger.i(TAG, "Device was off: trip ended at $endedAt")
        if (LiveLocationService.isRunning()) LiveLocationService.disable(context)
        val app = context.applicationContext
        var flags = DateUtils.FORMAT_SHOW_TIME
        if (!DateUtils.isToday(endedAt)) flags = flags or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY
        val time = DateUtils.formatDateTime(app, endedAt, flags)
        notify(app, app.getString(R.string.syria_device_off_title), app.getString(R.string.syria_device_off_text, time))
    }

    @SuppressLint("MissingPermission") // areNotificationsEnabled() is checked.
    private fun notify(context: Context, title: String, text: String) {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        val channel = NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_DEFAULT)
            .setName(context.getString(R.string.syria_auto_stop_channel))
            .build()
        manager.createNotificationChannel(channel)
        val open = Intent(context, TrackingActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val immutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_track_recording_off)
            .setColor(ContextCompat.getColor(context, R.color.notification))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setContentIntent(
                PendingIntent.getActivity(context, 1, open, PendingIntent.FLAG_UPDATE_CURRENT or immutable),
            )
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }

    /** A new recording makes the notice out of date. */
    @JvmStatic
    fun cancel(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }
}
