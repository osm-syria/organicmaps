package app.organicmaps.syria.roads

import android.location.Location
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import app.organicmaps.MwmApplication
import app.organicmaps.R
import app.organicmaps.sdk.location.LocationListener
import app.organicmaps.sdk.routing.RoutingController
import app.organicmaps.sdk.sound.TtsPlayer
import app.organicmaps.sdk.util.log.Logger
import app.organicmaps.syria.feedback.FeedbackButton
import app.organicmaps.syria.tracking.ActivityTrackingService

/** The road reports button on the map: opens the panel, with a badge counting the active reports near the user. */
object RoadReportButton {
    @JvmStatic
    fun bind(activity: AppCompatActivity, button: View) {
        button.setOnClickListener { RoadReportPanel.show(activity) }
        val badge = FeedbackButton.CountBadge(
            ContextCompat.getColor(activity, R.color.syria_battery_amber),
            activity.resources.displayMetrics.density,
        )
        val inset = activity.resources.getDimensionPixelSize(R.dimen.margin_quarter)
        val place = {
            val size = badge.intrinsicWidth
            val left = if (button.layoutDirection == View.LAYOUT_DIRECTION_RTL) inset else button.width - inset - size
            badge.setBounds(left, inset, left + size, inset + badge.intrinsicHeight)
        }
        button.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> place() }
        RoadReports.near().observe(activity) { reports ->
            val here = RoadReportWatcher.lastLocation
            val count = if (here == null) {
                0
            } else {
                reports.count {
                    RoadReportRules.distanceM(here.latitude, here.longitude, it.lat, it.lon) <=
                        RoadReports.NEAR_M
                }
            }
            button.overlay.remove(badge)
            badge.count = count
            if (count > 0) {
                place()
                button.overlay.add(badge)
            }
            button.contentDescription = if (count > 0) {
                activity.getString(R.string.syria_road_button_near, count)
            } else {
                activity.getString(R.string.syria_road_button)
            }
            ViewCompat.setTooltipText(button, button.contentDescription)
        }
        RoadReportWatcher.attach(activity)
    }
}

/**
 * Follows the user's position while the map is in front: fetches the reports around, puts them on the map, asks the
 * driver about a report just passed, and announces one ahead during navigation. Once per map screen, though its
 * buttons are bound again with each layout (navigation, rotation).
 */
object RoadReportWatcher : LocationListener, DefaultLifecycleObserver {
    private const val TAG = "SyriaRoads"
    var lastLocation: Location? = null
        private set
    private var activity: AppCompatActivity? = null
    private var watch: RoadReportWatch? = null
    private var previous: LatLon? = null
    private var track: Double? = null
    private var heading: Double? = null

    /** The driver's direction from the last fixes, for the reports they send. */
    fun heading(): Double? = heading

    fun attach(activity: AppCompatActivity) {
        if (this.activity === activity) return
        this.activity?.lifecycle?.removeObserver(this)
        this.activity = activity
        activity.lifecycle.addObserver(this)
        RoadReports.near().observe(activity) { RoadReportMarks.show(activity, it) }
        RoadReports.resend(activity)
    }

    override fun onStart(owner: LifecycleOwner) {
        val context = activity ?: return
        watch = RoadReportWatch(RoadReports.asked(context), RoadReports.announced)
        MwmApplication.from(context).locationHelper.addListener(this)
    }

    override fun onStop(owner: LifecycleOwner) {
        val context = activity ?: return
        MwmApplication.from(context).locationHelper.removeListener(this)
    }

    override fun onDestroy(owner: LifecycleOwner) {
        if (activity === owner) activity = null
        RoadQuestion.dismiss()
    }

    override fun onLocationUpdated(location: Location) {
        val context = activity ?: return
        val speedKmh = if (location.hasSpeed()) location.speed * RoadReports.MS_TO_KMH else null
        val here = LatLon(location.latitude, location.longitude)
        // The direction comes from points a few metres apart: the previous point moves on only then.
        val last = previous
        val newTrack = RoadReportRules.track(here, last)
        if (last == null || newTrack != null) previous = here
        newTrack?.let { track = it }
        val fixBearing = if (location.hasBearing()) location.bearing.toDouble() else null
        RoadReportRules.heading(fixBearing, speedKmh, track)?.let { heading = it }
        RoadReportMarks.showIfPending(context)
        lastLocation = location
        RoadReports.refresh(context, location.latitude, location.longitude)
        val fix = DriverFix(location.latitude, location.longitude, heading, speedKmh, System.currentTimeMillis())
        val navigating = RoutingController.get().isNavigating
        val onTrip = navigating || ActivityTrackingService.isRecording()
        val action = watch?.onFix(fix, RoadReports.near().value.orEmpty(), onTrip, navigating) ?: return
        when (action) {
            is RoadReportWatch.Action.Ask -> {
                Logger.i(TAG, "Asking about ${action.report.type.key} ${action.report.id}")
                RoadReports.markAsked(context, action.report.id)
                RoadQuestion.ask(context, action.report)
            }

            is RoadReportWatch.Action.Announce -> {
                Logger.i(TAG, "Announcing ${action.report.type.key} ${action.report.id}")
                val text = context.getString(action.report.type.ahead)
                Toast.makeText(context, "${action.report.type.emoji} $text", Toast.LENGTH_LONG).show()
                if (TtsPlayer.isEnabled()) TtsPlayer.INSTANCE.speak(text)
            }
        }
    }
}
