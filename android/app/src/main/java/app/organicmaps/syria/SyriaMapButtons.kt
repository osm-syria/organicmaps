package app.organicmaps.syria

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.res.ColorStateList
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.ImageView
import androidx.annotation.ColorRes
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import app.organicmaps.MwmActivity
import app.organicmaps.R
import app.organicmaps.syria.abroad.MapSuggestion
import app.organicmaps.syria.account.LoginActivity
import app.organicmaps.syria.feedback.FeedbackButton
import app.organicmaps.syria.roads.RoadReportButton
import app.organicmaps.syria.search.SyriaSearchBar
import app.organicmaps.syria.tracking.ActivityTrackingService
import app.organicmaps.syria.tracking.BackgroundMode
import app.organicmaps.syria.tracking.LiveLocationService
import app.organicmaps.syria.tracking.TrackingActivity
import app.organicmaps.syria.tracking.TrackingEngine
import app.organicmaps.syria.update.UpdateReadyBar
import app.organicmaps.syria.update.UpdateStatus

/**
 * Recording button and internet indicator on the map. The button is a traffic light: green while recording,
 * red otherwise. It pulses gently in both states: red invites the user to start a recording, green shows that
 * the recording is running.
 */
object SyriaMapButtons {
    @JvmStatic
    @ColorRes
    fun colorOf(state: SyriaStatus.SyncState): Int = when (state) {
        SyriaStatus.SyncState.SYNCED -> R.color.syria_sync_green
        SyriaStatus.SyncState.PENDING, SyriaStatus.SyncState.SYNCING -> R.color.syria_sync_orange
        SyriaStatus.SyncState.FAILED, SyriaStatus.SyncState.SIGNED_OUT -> R.color.syria_sync_red
    }

    /** Binds the views of the map buttons layouts (regular and navigation); each has only some of them. */
    @JvmStatic
    fun bind(owner: LifecycleOwner, frame: View) {
        frame.findViewById<ImageView>(R.id.syria_north_button)?.let { NorthButton.bind(it) }
        frame.findViewById<ImageView>(R.id.syria_recording_button)?.let { button ->
            owner.lifecycle.addObserver(Pulse(button))
            owner.lifecycle.addObserver(BatteryMark(button))
            renderRecording(button, null)
            ActivityTrackingService.state().observe(owner) { renderRecording(button, it?.status) }
        }
        val activity = frame.context.findActivity()
        frame.findViewById<View>(R.id.syria_live_indicator)?.let { live ->
            LiveLocationService.running().observe(owner) {
                live.visibility = if (it ==
                    true
                ) {
                    View.VISIBLE
                } else {
                    View.GONE
                }
            }
            live.setOnClickListener {
                val context = it.context
                val screen = if (SyriaPrefs.isLoggedIn(
                        context,
                    )
                ) {
                    TrackingActivity::class.java
                } else {
                    LoginActivity::class.java
                }
                context.startActivity(Intent(context, screen))
            }
        }
        frame.findViewById<View>(R.id.syria_help_button)?.let { help ->
            if (activity != null) {
                help.setOnClickListener { SyriaTutorial.show(activity, frame) }
                SyriaTutorial.showOnFirstVisits(activity, frame)
            }
        }
        frame.findViewById<ImageView>(R.id.syria_connectivity)?.let { icon ->
            SyriaStatus.online().observe(owner) { renderOnline(icon, it == true) }
        }
        frame.findViewById<View>(R.id.help_button)?.let { bindUpdateDot(owner, it) }
        UpdateReadyBar.bind(owner, frame)
        frame.findViewById<View>(R.id.syria_feedback_button)?.let { FeedbackButton.bind(owner, it) }
        val road = frame.findViewById<View>(R.id.syria_road_button)
        if (road != null && activity is AppCompatActivity) RoadReportButton.bind(activity, road)
        if (activity is MwmActivity) bindMapScreen(owner, frame, activity)
    }

    /** What only the map screen has: the Syria search bar and the card suggesting the map of where the user is. */
    private fun bindMapScreen(owner: LifecycleOwner, frame: View, activity: MwmActivity) {
        MapSuggestion.attach(activity)
        activity.syriaSearch?.let { SyriaSearchBar.attach(owner, frame, activity, it) }
    }

    /** A dot on the logo button, which opens About, while a newer app version waits to be looked at. */
    private fun bindUpdateDot(owner: LifecycleOwner, button: View) {
        val context = button.context
        val dot = requireNotNull(AppCompatResources.getDrawable(context, R.drawable.syria_update_dot))
        val inset = context.resources.getDimensionPixelSize(R.dimen.margin_quarter)
        val place = {
            // At the top end corner, inside the button so nothing clips it.
            val size = dot.intrinsicWidth
            val left = if (button.layoutDirection == View.LAYOUT_DIRECTION_RTL) inset else button.width - inset - size
            dot.setBounds(left, inset, left + size, inset + size)
        }
        button.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> place() }
        UpdateStatus.dot().observe(owner) { show ->
            button.overlay.remove(dot)
            if (show == true) {
                place()
                button.overlay.add(dot)
            }
            ViewCompat.setStateDescription(
                button,
                if (show == true) context.getString(R.string.syria_update_title) else null,
            )
        }
    }

    /**
     * Keeps the help + traffic light stack below the top panels: [margin] is where navigation wants the
     * top-end buttons (below the street name), or -1 when no panel is shown.
     */
    @JvmStatic
    fun placeBelowTopPanel(frame: View?, margin: Int, statusButton: View?) {
        val stack = frame?.findViewById<View>(R.id.syria_buttons_stack) ?: return
        val params = stack.layoutParams as? ViewGroup.MarginLayoutParams ?: return
        // Organic Maps' own recording status button sits at that margin when it is shown.
        val status = statusButton?.takeIf { it.visibility == View.VISIBLE }?.height ?: 0
        // Right below the search box and its chips when they are shown, and the status button.
        val bar = SyriaSearchBar.offset(frame)
        val defaultTop = if (bar > 0) bar + status else frame.resources.getDimensionPixelSize(R.dimen.syria_buttons_top)
        val top = if (margin < 0) defaultTop else maxOf(defaultTop, margin + status)
        if (params.topMargin == top) return
        params.topMargin = top
        stack.layoutParams = params
    }

    private fun Context.findActivity(): Activity? {
        var context: Context? = this
        while (context is ContextWrapper) {
            if (context is Activity) return context
            context = context.baseContext
        }
        return null
    }

    @JvmStatic
    fun isRecording(status: TrackingEngine.Status?): Boolean = status == TrackingEngine.Status.ACTIVE

    private fun renderRecording(button: ImageView, status: TrackingEngine.Status?) {
        val lamp = if (isRecording(status)) R.drawable.ic_syria_lamp_green else R.drawable.ic_syria_lamp_red
        button.setImageResource(lamp)
        button.contentDescription = button.context.getString(
            when (status ?: TrackingEngine.Status.IDLE) {
                TrackingEngine.Status.ACTIVE -> R.string.syria_status_active
                TrackingEngine.Status.PAUSED -> R.string.syria_status_paused
                TrackingEngine.Status.IDLE -> R.string.syria_status_idle
            },
        )
    }

    /**
     * Amber mark on the recording button while battery use is not Unrestricted; read again whenever the map
     * comes back (after the settings, for example). The button then opens the recordings page at the battery card.
     */
    private class BatteryMark(private val button: View) : DefaultLifecycleObserver {
        private val dot = requireNotNull(AppCompatResources.getDrawable(button.context, R.drawable.syria_battery_dot))

        init {
            button.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> place() }
        }

        override fun onResume(owner: LifecycleOwner) {
            val show = BackgroundMode.current(button.context) != BackgroundMode.UNRESTRICTED
            button.overlay.remove(dot)
            if (show) {
                place()
                button.overlay.add(dot)
            }
            ViewCompat.setStateDescription(
                button,
                if (show) button.context.getString(R.string.syria_battery_mark) else null,
            )
        }

        /** At the top end corner, over the housing, so nothing clips it. */
        private fun place() {
            val size = dot.intrinsicWidth
            val left = if (button.layoutDirection == View.LAYOUT_DIRECTION_RTL) 0 else button.width - size
            dot.setBounds(left, 0, left + size, size)
        }
    }

    /** Slow "breathing" of the light; runs only while the map is visible. */
    private class Pulse(private val view: View) : DefaultLifecycleObserver {
        private var animator: ObjectAnimator? = null

        override fun onStart(owner: LifecycleOwner) {
            if (animator == null) {
                animator = ObjectAnimator.ofPropertyValuesHolder(
                    view,
                    PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, PULSE_SCALE),
                    PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, PULSE_SCALE),
                ).apply {
                    duration = PULSE_MS
                    repeatCount = ValueAnimator.INFINITE
                    repeatMode = ValueAnimator.REVERSE
                    interpolator = AccelerateDecelerateInterpolator()
                    start()
                }
            }
        }

        override fun onStop(owner: LifecycleOwner) {
            animator?.cancel()
            animator = null
            view.scaleX = 1f
            view.scaleY = 1f
        }
    }

    private const val PULSE_SCALE = 1.12f
    private const val PULSE_MS = 900L

    private fun renderOnline(icon: ImageView, online: Boolean) {
        icon.setImageResource(if (online) R.drawable.ic_syria_online else R.drawable.ic_syria_offline)
        val color = if (online) R.color.syria_sync_green else R.color.syria_sync_red
        icon.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(icon.context, color))
        icon.contentDescription = icon.context.getString(if (online) R.string.syria_online else R.string.syria_offline)
    }
}
