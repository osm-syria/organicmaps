package app.organicmaps.syria.tracking

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.core.content.edit
import app.organicmaps.MwmApplication
import app.organicmaps.sdk.location.TrackRecorder
import app.organicmaps.widget.TrackRecordingWidget

/**
 * The line drawn on the map while a trip is recorded, made with Organic Maps' recorder. It is only drawn: the trip is
 * kept in our outbox and shown in the recordings page, so the line is discarded at the end, never saved as a track.
 *
 * The engine keeps its recording, and its points, across restarts. A trip can also end while the engine is not loaded
 * (Android restarted only our service), so the line is marked as ours until it is discarded, and the next app start
 * finishes the job ([atAppStart]). The mark keeps it apart from a recording started with Organic Maps' widget.
 */
object MapLine {
    enum class AtStart {
        /** Nothing recorded by the engine, or Organic Maps' own recording: its usual handling applies. */
        NOT_OURS,

        /** Our trip is still open: keep the line and bring the trip's service back. */
        KEEP,

        /** Left by a trip that has ended: discard it. */
        DISCARD,
    }

    private const val FILE = "syria_map_line"
    private const val KEY_OURS = "ours"

    /** Draws the line while recording ([on]), and stops drawing it while paused. */
    fun follow(context: Context, on: Boolean) {
        if (!coreReady(context)) return
        val enabled = TrackRecorder.nativeIsTrackRecordingEnabled()
        if (on) {
            setOurs(context, true)
            if (!enabled) TrackRecorder.nativeStartTrackRecording()
        } else if (enabled) {
            TrackRecorder.nativeStopTrackRecording()
        }
    }

    /** A new trip starts with an empty line, without what an earlier trip may have left. */
    fun clearBeforeTrip(context: Context) {
        if (!coreReady(context)) return
        // A recording that is on and not ours is Organic Maps' own: leave it.
        val othersRecording = TrackRecorder.nativeIsTrackRecordingEnabled() && !isOurs(context)
        if (!othersRecording) TrackRecorder.nativeDiscardTrackRecording()
    }

    /** At the end of a trip. Waits for the next app start when the engine is not loaded. */
    fun discard(context: Context) {
        if (!isOurs(context) || !coreReady(context)) return
        TrackRecorder.nativeDiscardTrackRecording()
        setOurs(context, false)
    }

    /**
     * Called once the map engine runs. Returns whether the engine's recording is ours, in which case Organic Maps'
     * recording screen must not take it over.
     */
    @JvmStatic
    fun atAppStart(context: Context): Boolean {
        val decision = decide(
            ours = isOurs(context),
            recording = TrackRecorder.nativeIsTrackRecordingEnabled(),
            tripOpen = TrackingDb.get(context).getOpenSession() != null,
            widgetPlaced = widgetPlaced(context),
        )
        when (decision) {
            AtStart.NOT_OURS -> return false

            AtStart.KEEP -> ActivityTrackingService.resumeIfNeeded(context)

            AtStart.DISCARD -> {
                TrackRecorder.nativeDiscardTrackRecording()
                setOurs(context, false)
            }
        }
        return true
    }

    /**
     * [ours]: marked by [follow]. Versions before the mark left no trace: without Organic Maps' widget on the home
     * screen, nothing else can start the engine's recording, so a recording that is on is ours too.
     */
    fun decide(ours: Boolean, recording: Boolean, tripOpen: Boolean, widgetPlaced: Boolean): AtStart = when {
        !ours && !(recording && !widgetPlaced) -> AtStart.NOT_OURS
        tripOpen -> AtStart.KEEP
        else -> AtStart.DISCARD
    }

    private fun coreReady(context: Context) = MwmApplication.from(context).organicMaps.arePlatformAndCoreInitialized()

    private fun widgetPlaced(context: Context): Boolean {
        val component = ComponentName(context, TrackRecordingWidget::class.java)
        return AppWidgetManager.getInstance(context).getAppWidgetIds(component).isNotEmpty()
    }

    private fun isOurs(context: Context) = prefs(context).getBoolean(KEY_OURS, false)

    private fun setOurs(context: Context, ours: Boolean) = prefs(context).edit { putBoolean(KEY_OURS, ours) }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}
