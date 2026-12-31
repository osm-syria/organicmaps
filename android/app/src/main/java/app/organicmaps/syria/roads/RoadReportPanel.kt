package app.organicmaps.syria.roads

import android.content.Intent
import android.location.Location
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.widget.TextViewCompat
import app.organicmaps.MwmApplication
import app.organicmaps.R
import app.organicmaps.sdk.Framework
import app.organicmaps.sdk.bookmarks.data.BookmarkManager
import app.organicmaps.sdk.routing.RoutingController
import app.organicmaps.syria.account.LoginActivity
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText

/**
 * The panel of the road reports button, made for drivers: big buttons, one tap sends (with a few seconds to undo),
 * a note only when (nearly) stopped, and the reports near the user, nearest first.
 */
object RoadReportPanel {
    private const val MAX_NEAR = 10
    private const val EMOJI_SP = 30f
    private const val BUTTON_DP = 104
    private const val BEHIND_DEG = 90.0

    fun show(activity: AppCompatActivity) {
        val view = LayoutInflater.from(activity).inflate(R.layout.syria_road_panel, null)
        val dialog = BottomSheetDialog(activity)
        dialog.setContentView(view)
        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        dialog.behavior.skipCollapsed = true

        val location = MwmApplication.from(activity).locationHelper.savedLocation
        val speedKmh = location?.takeIf { it.hasSpeed() }?.let { it.speed * RoadReports.MS_TO_KMH }
        val status = view.findViewById<TextView>(R.id.syria_road_status)
        val signIn = view.findViewById<MaterialButton>(R.id.syria_road_sign_in)
        val signedIn = RoadReports.signedIn(activity)
        val usable = location != null
        when {
            !signedIn -> {
                status.setText(R.string.syria_road_sign_in)
                status.visibility = View.VISIBLE
                signIn.visibility = View.VISIBLE
                signIn.setOnClickListener {
                    dialog.dismiss()
                    activity.startActivity(Intent(activity, LoginActivity::class.java))
                }
            }

            !usable -> {
                status.setText(R.string.syria_road_no_fix)
                status.visibility = View.VISIBLE
            }
        }
        val otherSide = view.findViewById<SwitchCompat>(R.id.syria_road_other_side)
        val note = view.findViewById<TextInputEditText>(R.id.syria_road_note)
        // No typing while moving.
        if (RoadReportRules.mayType(speedKmh)) {
            view.findViewById<View>(R.id.syria_road_note_box).visibility =
                View.VISIBLE
        }

        val grid = view.findViewById<GridLayout>(R.id.syria_road_types)
        for (type in RoadReportType.entries) {
            grid.addView(
                typeButton(activity, type, signedIn && usable) {
                    val here = location ?: return@typeButton
                    val navigating = RoutingController.get().isNavigating
                    val choice = RoadReportChoice(type, otherSide.isChecked, navigating, note.text?.toString())
                    val id = RoadReports.report(activity, choice, here, RoadReportWatcher.heading())
                    dialog.dismiss()
                    sent(activity, type, id)
                },
            )
        }
        showNear(activity, view.findViewById(R.id.syria_road_near), dialog)
        dialog.show()
    }

    private fun typeButton(
        activity: AppCompatActivity,
        type: RoadReportType,
        enabled: Boolean,
        send: () -> Unit,
    ): View {
        val density = activity.resources.displayMetrics.density
        val label = activity.getString(type.label)
        val button = LayoutInflater.from(activity)
            .inflate(R.layout.syria_road_type_button, null) as LinearLayout
        button.findViewById<TextView>(R.id.syria_road_type_emoji).apply {
            text = type.emoji
            setTextSize(TypedValue.COMPLEX_UNIT_SP, EMOJI_SP)
        }
        button.findViewById<TextView>(R.id.syria_road_type_label).text = label
        button.contentDescription = label
        button.isEnabled = enabled
        button.alpha = if (enabled) 1f else DISABLED_ALPHA
        button.setOnClickListener { send() }
        button.layoutParams = GridLayout.LayoutParams(
            GridLayout.spec(GridLayout.UNDEFINED, 1f),
            GridLayout.spec(GridLayout.UNDEFINED, 1f),
        ).apply {
            width = 0
            height = (BUTTON_DP * density).toInt()
        }
        return button
    }

    /** "Reported: Accident", with Undo for a few seconds: it is sent only then. */
    private fun sent(activity: AppCompatActivity, type: RoadReportType, id: String) {
        val root = activity.findViewById<View>(android.R.id.content)
        // Above the bottom row of buttons (not there during navigation).
        val row = activity.findViewById<View>(R.id.map_buttons_bottom)?.takeIf { it.visibility == View.VISIBLE }
        val text = activity.getString(R.string.syria_road_sent, "${type.emoji} ${activity.getString(type.label)}")
        Snackbar.make(root, text, RoadReports.UNDO_MS.toInt())
            .setAnchorView(row)
            .setAction(R.string.syria_road_undo) {
                if (RoadReports.undo(activity, id)) {
                    Snackbar.make(root, R.string.syria_road_undone, Snackbar.LENGTH_SHORT).setAnchorView(row).show()
                }
            }
            .show()
    }

    private fun showNear(activity: AppCompatActivity, list: LinearLayout, dialog: BottomSheetDialog) {
        val here = RoadReportWatcher.lastLocation ?: MwmApplication.from(activity).locationHelper.savedLocation
        val reports = RoadReports.near().value.orEmpty()
        val now = System.currentTimeMillis()
        val withDistance = reports.map { r ->
            r to (here?.let { RoadReportRules.distanceM(it.latitude, it.longitude, r.lat, r.lon) })
        }.sortedBy { it.second ?: Double.MAX_VALUE }.take(MAX_NEAR)
        if (withDistance.isEmpty()) {
            list.addView(row(activity, activity.getString(R.string.syria_road_near_none)))
            return
        }
        val heading = RoadReportWatcher.heading()
        for ((report, distance) in withDistance) {
            val parts = mutableListOf(RoadReportMarks.title(activity, report, now))
            if (here != null) parts.add(1, formatDistance(activity, here, report))
            if (here != null && heading != null && distance != null) {
                val to = RoadReportRules.bearingDeg(here.latitude, here.longitude, report.lat, report.lon)
                val behind = RoadReportRules.bearingDiff(to, heading) > BEHIND_DEG
                parts.add(2, activity.getString(if (behind) R.string.syria_road_behind else R.string.syria_road_ahead))
            }
            if (report.mine) parts += activity.getString(R.string.syria_road_mine)
            val row = row(activity, parts.joinToString(" · "))
            row.setOnClickListener {
                dialog.dismiss()
                RoadReportMarks.markOf(report.id)?.let { BookmarkManager.INSTANCE.showBookmarkOnMap(it) }
            }
            list.addView(row)
        }
    }

    /** "1.2 km" in the app's units and language. */
    private fun formatDistance(activity: AppCompatActivity, here: Location, report: RoadReport): String =
        Framework.nativeGetDistanceAndAzimuthFromLatLon(report.lat, report.lon, here.latitude, here.longitude, 0.0)
            .distance.toString(activity)

    private fun row(activity: AppCompatActivity, text: String): TextView {
        val padding = activity.resources.getDimensionPixelSize(R.dimen.margin_half)
        return TextView(activity).apply {
            this.text = text
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            minHeight = (MIN_ROW_DP * activity.resources.displayMetrics.density).toInt()
            setPadding(0, padding, 0, padding)
            TextViewCompat.setTextAppearance(this, R.style.MwmTextAppearance_Body1)
            val outValue = TypedValue()
            activity.theme.resolveAttribute(android.R.attr.selectableItemBackground, outValue, true)
            setBackgroundResource(outValue.resourceId)
        }
    }

    private const val DISABLED_ALPHA = 0.4f
    private const val MIN_ROW_DP = 48
}
