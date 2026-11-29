package app.organicmaps.syria

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Rational
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.annotation.RequiresApi
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.children
import androidx.core.view.isVisible
import app.organicmaps.R
import app.organicmaps.routing.NavigationService
import app.organicmaps.sdk.Framework
import app.organicmaps.sdk.routing.RoutingController
import app.organicmaps.sdk.routing.RoutingInfo
import app.organicmaps.sdk.sound.TtsPlayer
import app.organicmaps.sdk.util.log.Logger
import app.organicmaps.syria.tracking.ActivityTrackingService
import app.organicmaps.util.Utils

/**
 * Picture-in-picture while driving: when the user leaves the app during car navigation, the map stays on screen in
 * a small window with the next turn, the time left, a green lamp while recording, and buttons to mute the voice and
 * to stop navigation.
 * While the window shows, the navigation notification is reduced to one silent line (Android requires one for the
 * navigation service), and the whole trip comes back in it when the window closes or the phone locks.
 * Not with Android Auto, which shows the map in the car. Owned by MwmActivity, which forwards its lifecycle.
 */
class DrivingPip(private val activity: AppCompatActivity, private val isCarDisplayUsed: () -> Boolean) {
    private val isSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
        activity.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    private var trip: View? = null
    private var started = false
    private var recording = false

    init {
        ActivityTrackingService.state().observe(activity) {
            recording = SyriaMapButtons.isRecording(it?.status)
            showRecording()
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            Logger.i(TAG, "Action ${intent.action}")
            when (intent.action) {
                ACTION_VOICE -> TtsPlayer.setEnabled(!TtsPlayer.isEnabled())

                ACTION_STOP -> {
                    RoutingController.get().cancel()
                    // Without the trip, the window has nothing to show: close it.
                    if (isInPip) activity.moveTaskToBack(false)
                }
            }
        }
    }

    private val ttsListener = Runnable { update() }

    val isInPip
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && activity.isInPictureInPictureMode

    /** Space for the time left at the bottom of the window, above which the map shows the position arrow. */
    val mapBottomOffset
        get() = activity.resources.getDimensionPixelSize(R.dimen.syria_pip_map_bottom_offset)

    private fun isWanted() = isSupported && RoutingController.get().isVehicleNavigation && !isCarDisplayUsed()

    /** Call when navigation starts or stops, and on resume: turns the automatic window on or off. */
    fun update() {
        if (!isSupported) return
        activity.setPictureInPictureParams(params())
        if (!RoutingController.get().isNavigating) trip?.isVisible = false
    }

    /** Android 8 to 11 have no automatic window: open it when the user leaves the app. */
    fun onUserLeaveHint() {
        if (Build.VERSION.SDK_INT !in Build.VERSION_CODES.O until Build.VERSION_CODES.S || !isWanted()) return
        try {
            activity.enterPictureInPictureMode(params())
        } catch (e: IllegalStateException) {
            // Turned off for the app in the Android settings.
            Logger.w(TAG, "Picture-in-picture is not allowed", e)
        }
    }

    fun onModeChanged(inPip: Boolean) {
        Logger.i(TAG, "In picture-in-picture: $inPip")
        showTripOnly(inPip)
        showShortNotification(inPip && started)
    }

    fun onStart() {
        started = true
        if (!isSupported) return
        ContextCompat.registerReceiver(
            activity,
            receiver,
            IntentFilter().apply {
                addAction(ACTION_VOICE)
                addAction(ACTION_STOP)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        TtsPlayer.addStateChangedListener(ttsListener)
        if (isInPip) {
            // Recreated in the window, for example when the system switches to the dark theme.
            if (trip == null) showTripOnly(true)
            // Back on screen after the phone was locked with the window open.
            showShortNotification(true)
        }
    }

    fun onStop() {
        started = false
        if (!isSupported) return
        activity.unregisterReceiver(receiver)
        TtsPlayer.removeStateChangedListener(ttsListener)
        // The window was closed or the phone locked while navigation goes on.
        showShortNotification(false)
    }

    private fun showShortNotification(show: Boolean) {
        NavigationService.setShortNotification(if (show) activity.getString(R.string.syria_pip_notification) else null)
    }

    /** Called on every location update while navigating. */
    fun onRoutingInfo(info: RoutingInfo?) {
        val view = trip ?: return
        if (info == null) return
        view.isVisible = true
        view.findViewById<ImageView>(R.id.syria_pip_turn).setImageResource(info.carDirection.getTurnRes(info.exitNum))
        view.findViewById<TextView>(R.id.syria_pip_distance).text = info.distToTurn.toString(activity)
        view.findViewById<TextView>(R.id.syria_pip_street).apply {
            text = info.nextStreet
            isVisible = !info.nextStreet.isNullOrEmpty()
        }
        val timeLeft = TripNotification.formatTimeLeft(activity, info.totalTimeInSeconds)
        // The one row of landscape has room for the time left only, next to the street.
        view.findViewById<TextView>(R.id.syria_pip_eta).text = if (isLandscape()) {
            timeLeft
        } else {
            val arrival = Utils.formatArrivalTime(activity, info.totalTimeInSeconds)
            activity.getString(R.string.syria_pip_eta, timeLeft, arrival)
        }
    }

    /** In the window only the map and the trip are shown; the other views are made transparent, not hidden, so
     * their own visibility stays as navigation set it, even if it ends meanwhile. */
    private fun showTripOnly(inPip: Boolean) {
        val coordinator = activity.findViewById<ViewGroup>(R.id.coordinator)
        val mapContainer = activity.findViewById<ViewGroup>(R.id.map_container)
        trip?.let { mapContainer.removeView(it) }
        trip = null
        val alpha = if (inPip) 0f else 1f
        coordinator.children.filter { it !== mapContainer }.forEach { it.alpha = alpha }
        mapContainer.children.filter { it.id != R.id.map }.forEach { it.alpha = alpha }
        if (!inPip) return
        trip = LayoutInflater.from(activity).inflate(R.layout.syria_pip_trip, mapContainer, false).also {
            mapContainer.addView(it)
            it.isVisible = false
        }
        showRecording()
        if (RoutingController.get().isNavigating) onRoutingInfo(Framework.nativeGetRouteFollowingInfo())
    }

    private fun showRecording() {
        trip?.findViewById<View>(R.id.syria_pip_recording)?.isVisible = recording
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun params(): PictureInPictureParams {
        val wanted = isWanted()
        val builder = PictureInPictureParams.Builder()
            // Taller than wide in portrait, to see more of the road ahead. In landscape wider than tall: keeping the
            // orientation spares recreating the activity, which handles size changes but not orientation ones.
            .setAspectRatio(if (isLandscape()) Rational(4, 3) else Rational(3, 4))
            .setActions(if (wanted) actions() else emptyList())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(wanted).setSeamlessResizeEnabled(false)
        }
        return builder.build()
    }

    private fun isLandscape() = activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    @RequiresApi(Build.VERSION_CODES.O)
    private fun actions(): List<RemoteAction> {
        val voiceOn = TtsPlayer.isEnabled()
        return listOf(
            action(
                if (voiceOn) R.drawable.ic_syria_pip_voice_off else R.drawable.ic_syria_pip_voice_on,
                if (voiceOn) R.string.syria_pip_mute else R.string.syria_pip_unmute,
                ACTION_VOICE,
            ),
            action(R.drawable.ic_syria_pip_stop, R.string.syria_pip_stop, ACTION_STOP),
        )
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun action(@DrawableRes icon: Int, @StringRes title: Int, action: String): RemoteAction {
        val intent = Intent(action).setPackage(activity.packageName)
        val pendingIntent = PendingIntent.getBroadcast(
            activity,
            action.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = activity.getString(title)
        return RemoteAction(Icon.createWithResource(activity, icon), text, text, pendingIntent)
    }

    private companion object {
        const val TAG = "DrivingPip"
        const val ACTION_VOICE = "app.organicmaps.syria.PIP_VOICE"
        const val ACTION_STOP = "app.organicmaps.syria.PIP_STOP"
    }
}
