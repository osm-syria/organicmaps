package app.organicmaps.syria.roads

import android.animation.ObjectAnimator
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import app.organicmaps.MwmApplication
import app.organicmaps.R
import app.organicmaps.sdk.sound.TtsPlayer
import com.google.android.material.progressindicator.LinearProgressIndicator

/**
 * The card asking a driver who just passed a report whether it is still there: two big buttons, read aloud when the
 * voice is on, gone by itself after 10 seconds (no answer counts as nothing).
 */
object RoadQuestion {
    private const val SHOW_MS = 10_000L
    private const val PERCENT = 100

    /** Above the bottom row, and above the navigation panel while navigating. */
    private const val BOTTOM_DP = 132
    private const val SIDE_DP = 12
    private const val MAX_WIDTH_DP = 480
    private var card: View? = null

    fun ask(activity: AppCompatActivity, report: RoadReport) {
        dismiss()
        val root = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
        val view = LayoutInflater.from(activity).inflate(R.layout.syria_road_question, root, false)
        val label = activity.getString(report.type.label)
        val question = activity.getString(R.string.syria_road_question, "${report.type.emoji} $label")
        view.findViewById<TextView>(R.id.syria_road_question).text = question
        val answer = { stillThere: Boolean ->
            val here = MwmApplication.from(activity).locationHelper.savedLocation
            RoadReports.answer(activity, report, stillThere, here)
            dismiss()
        }
        view.findViewById<View>(R.id.syria_road_yes).setOnClickListener { answer(true) }
        view.findViewById<View>(R.id.syria_road_no).setOnClickListener { answer(false) }
        val density = activity.resources.displayMetrics.density
        val width = minOf(root.width - (2 * SIDE_DP * density).toInt(), (MAX_WIDTH_DP * density).toInt())
        root.addView(
            view,
            FrameLayout.LayoutParams(
                width,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,
            )
                .apply { bottomMargin = (BOTTOM_DP * density).toInt() },
        )
        card = view
        val timer = view.findViewById<LinearProgressIndicator>(R.id.syria_road_timer)
        ObjectAnimator.ofInt(timer, "progress", PERCENT, 0).apply {
            duration = SHOW_MS
            interpolator = LinearInterpolator()
            start()
        }
        view.postDelayed({ if (card === view) dismiss() }, SHOW_MS)
        if (TtsPlayer.isEnabled()) TtsPlayer.INSTANCE.speak(activity.getString(R.string.syria_road_question, label))
    }

    fun dismiss() {
        val view = card ?: return
        card = null
        (view.parent as? ViewGroup)?.removeView(view)
    }
}
