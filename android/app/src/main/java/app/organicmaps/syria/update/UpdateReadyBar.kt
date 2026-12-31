package app.organicmaps.syria.update

import android.view.View
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import app.organicmaps.R
import com.google.android.material.snackbar.BaseTransientBottomBar
import com.google.android.material.snackbar.Snackbar

/**
 * "Update ready" with "Restart" over the map once Play has downloaded the update the user started from About. It
 * comes back at the next app start when it was swiped away.
 */
object UpdateReadyBar {
    private var dismissedThisRun = false

    /** On the map buttons [frame], for as long as [owner] (its view) lives. */
    @JvmStatic
    fun bind(owner: LifecycleOwner, frame: View) {
        var bar: Snackbar? = null
        UpdateStatus.install().observe(owner) { state ->
            if (state != UpdateStatus.Install.Ready) {
                bar?.dismiss()
                bar = null
                return@observe
            }
            if (bar != null || dismissedThisRun) return@observe
            bar = Snackbar.make(frame, R.string.syria_update_ready, Snackbar.LENGTH_INDEFINITE)
                .setAction(R.string.syria_update_restart) { AppUpdates.completeUpdate() }
                .also { snackbar ->
                    // Above the bottom row of buttons (not there during navigation). Not isShown: the bar can be
                    // made while the map comes back from another screen, before its window shows again.
                    frame.findViewById<View>(R.id.map_buttons_bottom)
                        ?.takeIf { it.visibility == View.VISIBLE }
                        ?.let { snackbar.anchorView = it }
                    snackbar.addCallback(object : BaseTransientBottomBar.BaseCallback<Snackbar>() {
                        override fun onDismissed(transientBottomBar: Snackbar, event: Int) {
                            if (event == DISMISS_EVENT_SWIPE) dismissedThisRun = true
                        }
                    })
                    snackbar.show()
                }
        }
        owner.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                bar?.dismiss()
                bar = null
            }
        })
    }
}
