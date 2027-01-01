package app.organicmaps.syria.update

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import app.organicmaps.BuildConfig
import app.organicmaps.R
import app.organicmaps.syria.SyriaVersionHistory
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.snackbar.BaseTransientBottomBar
import com.google.android.material.snackbar.Snackbar

/**
 * The bar over the map while an update is under way, from the tap on "Update" until the new version opens: the
 * download with a thin progress line, then "Update ready" with "Restart" (Play) or "Install" (APK), then
 * "Installing the update…"; a short message when it stops. Not in the navigation layout, which has no bottom row:
 * the dot on the logo button stays there.
 */
object UpdateBar {
    private const val TRACK_DP = 4
    private const val TRACK_ALPHA = 0x40
    private const val UPDATED_MS = 8000

    /** The step of the update whose bar was swiped away (or pushed out by another message) this run. */
    private var dismissed: Class<*>? = null

    /** On the map buttons [frame], for as long as [owner] (its view) lives. */
    @JvmStatic
    fun bind(owner: LifecycleOwner, frame: View) {
        val row = frame.findViewById<View>(R.id.map_buttons_bottom) ?: return
        var bar: Snackbar? = null
        var line: LinearProgressIndicator? = null
        var last: UpdateStatus.Install? = null
        UpdateStatus.install().observe(owner) { state ->
            val previous = last
            last = state
            val text = text(frame.context, state)
            if (text == null || dismissed == state.javaClass) {
                bar?.dismiss()
                bar = null
                if (state is UpdateStatus.Install.Failed && previous.isUnderWay()) message(frame, row, state, previous)
                return@observe
            }
            dismissed = null
            val shown = bar ?: make(frame, row, text).also { snackbar ->
                bar = snackbar
                line = addLine(snackbar)
                snackbar.addCallback(object : BaseTransientBottomBar.BaseCallback<Snackbar>() {
                    override fun onDismissed(transientBottomBar: Snackbar, event: Int) {
                        if (bar !== transientBottomBar) return
                        bar = null
                        // Its action leaves the bar to the next step; a swipe or another message hides this step.
                        if (event == DISMISS_EVENT_SWIPE ||
                            event == DISMISS_EVENT_CONSECUTIVE
                        ) {
                            dismissed = last?.javaClass
                        }
                    }
                })
                snackbar.show()
            }
            shown.setText(text)
            if (state == UpdateStatus.Install.Ready) {
                val label = if (AppUpdates.restartsToInstall(frame.context)) {
                    R.string.syria_update_restart
                } else {
                    R.string.syria_update_install_button
                }
                shown.setAction(label) {
                    // Hides now: the next step gets its own bar, even before this one has slid away.
                    bar = null
                    frame.context.findActivity()?.let(AppUpdates::completeUpdate)
                }
            } else {
                shown.setAction(null, null)
            }
            line?.let { UpdateProgress.show(it, state) }
        }
        owner.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                bar?.dismiss()
                bar = null
            }
        })
    }

    /** Once after the update: "Updated to <version>", with the version history. */
    fun showUpdated(activity: Activity) {
        val version = WhatsNew.ltr(SyriaVersionHistory.coreVersion(BuildConfig.VERSION_NAME))
        val root = activity.findViewById<View>(R.id.coordinator) ?: return
        Snackbar.make(root, activity.getString(R.string.syria_updated_to, version), UPDATED_MS)
            .setAction(R.string.syria_updated_whats_new) { SyriaVersionHistory.show(activity) }
            .also { anchor(it, activity.findViewById(R.id.map_buttons_bottom)) }
            .show()
    }

    /** What the bar says in [state], or null for no bar. */
    private fun text(context: Context, state: UpdateStatus.Install): String? = when (state) {
        is UpdateStatus.Install.Downloading -> {
            val title = state.percent?.let { context.getString(R.string.syria_update_bar_downloading_percent, it) }
                ?: context.getString(R.string.syria_update_bar_downloading)
            UpdateProgress.size(context, state)?.let { "$title\n$it" } ?: title
        }

        UpdateStatus.Install.Ready -> context.getString(R.string.syria_update_ready)

        UpdateStatus.Install.Installing -> context.getString(R.string.syria_update_installing)

        else -> null
    }

    private fun UpdateStatus.Install?.isUnderWay() =
        this is UpdateStatus.Install.Downloading || this == UpdateStatus.Install.Installing

    /** The download or install stopped: said once, then About offers the update again. */
    private fun message(frame: View, row: View, state: UpdateStatus.Install.Failed, previous: UpdateStatus.Install?) {
        val text = when {
            state.canceled -> R.string.syria_update_canceled
            previous == UpdateStatus.Install.Installing -> R.string.syria_update_install_failed
            else -> R.string.syria_update_failed
        }
        Snackbar.make(frame, text, Snackbar.LENGTH_LONG).also { anchor(it, row) }.show()
    }

    private fun make(frame: View, row: View, text: String): Snackbar =
        Snackbar.make(frame, text, Snackbar.LENGTH_INDEFINITE).also { snackbar ->
            anchor(snackbar, row)
            snackbar.view.findViewById<TextView>(com.google.android.material.R.id.snackbar_text).maxLines = 3
        }

    /** Above the bottom row of buttons. Not isShown: the map may be coming back from another screen. */
    private fun anchor(snackbar: Snackbar, row: View?) {
        row?.takeIf { it.visibility == View.VISIBLE }?.let { snackbar.anchorView = it }
    }

    /** The thin progress line along the bottom edge of the bar. */
    private fun addLine(snackbar: Snackbar): LinearProgressIndicator {
        val layout = snackbar.view as ViewGroup
        val context = layout.context
        val line = LinearProgressIndicator(context).apply {
            trackThickness = (TRACK_DP * resources.displayMetrics.density).toInt()
            indicatorDirection = LinearProgressIndicator.INDICATOR_DIRECTION_START_TO_END
            setIndicatorColor(ContextCompat.getColor(context, R.color.syria_brand_teal_light))
            trackColor = ColorUtils.setAlphaComponent(indicatorColor.first(), TRACK_ALPHA)
            visibility = View.GONE
        }
        val params = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        layout.addView(line, params.apply { gravity = Gravity.BOTTOM })
        // The line follows the rounded corners of the bar.
        layout.clipToOutline = true
        return line
    }

    private fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}
