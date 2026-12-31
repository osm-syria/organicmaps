package app.organicmaps.syria.tracking

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.format.DateFormat
import android.view.View
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.TextView
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AlertDialog
import androidx.core.os.bundleOf
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentActivity
import app.organicmaps.BuildConfig
import app.organicmaps.R
import app.organicmaps.syria.SyriaFormat
import app.organicmaps.util.ThemeUtils
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.Date
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONObject

/**
 * A recorded trip in a popup: its figures, and its map coloured by speed with direction arrows, like the trip map of
 * the admin panel. The points come from the phone, so it also works offline and before the trip is synced.
 */
class TripDialog : DialogFragment() {
    private var web: WebView? = null
    private var pageLoaded = false
    private var trip: String? = null

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val view = layoutInflater.inflate(R.layout.dialog_syria_trip, null)
        val frame = view.findViewById<View>(R.id.trip_map_frame)
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val share = if (landscape) MAP_SHARE_OF_LANDSCAPE else MAP_SHARE_OF_SCREEN
        frame.layoutParams.height = (resources.displayMetrics.heightPixels * share).roundToInt()
        frame.clipToOutline = true
        val dialog = MaterialAlertDialogBuilder(requireContext())
            // Replaced by the trip's date once it is loaded.
            .setTitle(" ")
            .setView(view)
            .setPositiveButton(R.string.syria_close, null)
            .setNegativeButton(R.string.syria_delete, null)
            .create()
        dialog.setOnShowListener { dialog.getButton(DialogInterface.BUTTON_NEGATIVE).visibility = View.GONE }
        load(dialog, view)
        return dialog
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    override fun onDestroy() {
        web?.destroy()
        web = null
        super.onDestroy()
    }

    private fun load(dialog: AlertDialog, view: View) {
        val sessionId = requireArguments().getString(ARG_SESSION) ?: return
        // The screen's context: its strings and time format follow the app's language.
        val context = requireContext()
        val dark = ThemeUtils.isDarkTheme(context)
        val rtl = resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        Thread {
            val db = TrackingDb.get(context)
            val session = db.getSession(sessionId)
            val payload = session?.let { tripPayload(context, db.pointsOf(it.id), dark, rtl) }
            view.post {
                if (!isAdded) return@post
                if (session == null) {
                    dismissAllowingStateLoss()
                    return@post
                }
                show(dialog, view, session, payload)
            }
        }.start()
    }

    private fun show(dialog: AlertDialog, view: View, session: Session, payload: JSONObject?) {
        val context = requireContext()
        dialog.setTitle(TrackingActivity.startedText(context, session))
        val distance = ActivityTrackingService.formatKm(context, session.distanceM)
        figure(view, R.id.trip_distance, distance, R.string.syria_distance)
        val average =
            if (session.movingTimeS > 0) {
                val kmh = session.distanceM / session.movingTimeS * MPS_TO_KMH
                getString(R.string.syria_trip_kmh, kmh.roundToInt())
            } else {
                "–"
            }
        figure(view, R.id.trip_average, average, R.string.syria_trip_average_speed)
        figure(view, R.id.trip_moving, SyriaFormat.duration(context, session.movingTimeS), R.string.syria_moving_time)
        figure(
            view,
            R.id.trip_total,
            SyriaFormat.duration(context, TrackingActivity.totalSeconds(session)),
            R.string.syria_total_time,
        )
        view.findViewById<TextView>(R.id.trip_state).text = stateText(context, session)

        val finished = session.status == TrackingDb.STATUS_STOPPED
        dialog.getButton(DialogInterface.BUTTON_NEGATIVE)?.apply {
            visibility = if (finished) View.VISIBLE else View.GONE
            setOnClickListener {
                dismiss()
                (activity as? TrackingActivity)?.confirmDelete(session)
            }
        }

        if (payload == null) {
            view.findViewById<TextView>(R.id.trip_map_note).apply {
                setText(R.string.syria_trip_too_short)
                visibility = View.VISIBLE
            }
            return
        }
        view.findViewById<View>(R.id.trip_map_hint).visibility = View.VISIBLE
        trip = payload.toString()
        showMap(view.findViewById(R.id.trip_map))
    }

    private fun figure(root: View, id: Int, value: String, label: Int) {
        val cell = root.findViewById<View>(id)
        cell.findViewById<TextView>(R.id.figure_value).text = value
        cell.findViewById<TextView>(R.id.figure_label).setText(label)
    }

    private fun stateText(context: Context, session: Session): String {
        val parts = mutableListOf(context.getString(R.string.syria_points) + " " + session.pointCount)
        if (session.isAutoStopped) parts.add(context.getString(R.string.syria_auto_stopped_detail))
        if (session.isDeviceOff) parts.add(context.getString(R.string.syria_device_off_detail))
        parts.add(
            context.getString(
                when {
                    session.status != TrackingDb.STATUS_STOPPED -> R.string.syria_status_active
                    session.synced -> R.string.syria_sync_status_synced
                    else -> R.string.syria_sync_status_pending
                },
            ),
        )
        return parts.joinToString(" · ")
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun showMap(view: WebView) {
        web = view
        view.visibility = View.VISIBLE
        view.settings.javaScriptEnabled = true
        // OpenStreetMap's tile policy asks apps to say who they are.
        view.settings.userAgentString = view.settings.userAgentString + " SyriaOrganicMaps/" + BuildConfig.VERSION_NAME
        view.webViewClient = object : WebViewClient() {
            override fun onPageFinished(page: WebView, url: String?) {
                pageLoaded = true
                drawTrip()
            }

            override fun shouldOverrideUrlLoading(page: WebView, request: WebResourceRequest): Boolean =
                openOutside(request.url)

            // Android kills the web view's drawing process when memory runs short: keep the popup, drop the map.
            @RequiresApi(Build.VERSION_CODES.O)
            override fun onRenderProcessGone(page: WebView, detail: RenderProcessGoneDetail): Boolean {
                mapGone(page)
                return true
            }

            @Deprecated("Android 6 and older")
            override fun shouldOverrideUrlLoading(page: WebView, url: String): Boolean = openOutside(Uri.parse(url))
        }
        view.loadUrl(PAGE)
    }

    private fun mapGone(page: WebView) {
        val frame = page.parent as? ViewGroup ?: return
        frame.removeView(page)
        page.destroy()
        web = null
        frame.findViewById<TextView>(R.id.trip_map_note).apply {
            setText(R.string.syria_trip_map_unavailable)
            visibility = View.VISIBLE
        }
    }

    private fun drawTrip() {
        val json = trip ?: return
        if (pageLoaded) web?.evaluateJavascript("showTrip($json)", null)
    }

    /** The attribution's links open in the browser, not in the map. */
    private fun openOutside(uri: Uri): Boolean {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (ignored: ActivityNotFoundException) {
            // No browser: the link just does nothing.
        }
        return true
    }

    companion object {
        private const val ARG_SESSION = "session"
        private const val TAG = "syria_trip"
        private const val PAGE = "file:///android_asset/syria/trip_map/trip_map.html"
        private const val MAP_SHARE_OF_SCREEN = 0.32f

        // A short screen leaves the dialog little else to show beside the map.
        private const val MAP_SHARE_OF_LANDSCAPE = 0.4f
        private const val MPS_TO_KMH = 3.6

        fun show(activity: FragmentActivity, sessionId: String) {
            if (activity.supportFragmentManager.findFragmentByTag(TAG) != null) return
            TripDialog().apply { arguments = bundleOf(ARG_SESSION to sessionId) }
                .show(activity.supportFragmentManager, TAG)
        }

        /** What the page draws ([trip_map.js] `showTrip`), or null when the trip has no line to draw. */
        fun tripPayload(context: Context, points: List<TrackPoint>, dark: Boolean, rtl: Boolean): JSONObject? {
            val lines = TripStyle.lines(points)
            if (lines.isEmpty()) return null
            val kmh = TripStyle.speedsKmh(points)
            val time = DateFormat.getTimeFormat(context)
            fun latLon(p: TrackPoint) = JSONArray().put(p.lat).put(p.lon)
            val runs = JSONArray()
            for (run in TripStyle.runs(points, kmh)) {
                val coords = JSONArray()
                run.points.forEach { coords.put(latLon(it)) }
                runs.put(JSONObject().put("color", TripStyle.BANDS[run.band].color).put("points", coords))
            }
            val lineArray = JSONArray()
            for (line in lines) {
                val coords = JSONArray()
                line.forEach { coords.put(latLon(it)) }
                lineArray.put(coords)
            }
            val pointArray = JSONArray()
            points.forEachIndexed { i, p ->
                pointArray.put(
                    JSONArray()
                        .put(p.lat)
                        .put(p.lon)
                        .put(context.getString(R.string.syria_trip_kmh, kmh[i].roundToInt()))
                        .put(TripStyle.BANDS[TripStyle.bandOf(kmh[i])].color)
                        .put(time.format(Date(p.recordedAt))),
                )
            }
            val bands = JSONArray()
            TripStyle.BANDS.forEach { bands.put(JSONObject().put("color", it.color).put("label", it.label)) }
            return JSONObject()
                .put("dark", dark)
                .put("rtl", rtl)
                .put("legend", context.getString(R.string.syria_trip_speed_legend))
                .put("bands", bands)
                .put("runs", runs)
                .put("lines", lineArray)
                .put("points", pointArray)
        }
    }
}
