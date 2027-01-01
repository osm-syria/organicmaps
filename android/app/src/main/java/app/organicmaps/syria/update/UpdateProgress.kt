package app.organicmaps.syria.update

import android.content.Context
import android.view.View
import app.organicmaps.R
import com.google.android.material.progressindicator.LinearProgressIndicator

/** The progress of an update in words and on a progress line, the same on the map and in About. */
internal object UpdateProgress {
    private const val MB = 1024 * 1024

    /** "12 of 30 MB", or null while the size is not known. */
    fun size(context: Context, state: UpdateStatus.Install.Downloading): String? {
        if (state.total <= 0) return null
        return context.getString(R.string.syria_update_megabytes, state.done / MB, (state.total + MB - 1) / MB)
    }

    /**
     * Shows [state] on [line]: how much is downloaded, or a moving line while the size is not known and while
     * installing; hidden otherwise.
     */
    fun show(line: LinearProgressIndicator, state: UpdateStatus.Install?) {
        val percent = (state as? UpdateStatus.Install.Downloading)?.percent
        when {
            percent != null -> {
                line.visibility = View.VISIBLE
                // Leaves the moving line by itself once it has run its course.
                line.setProgressCompat(percent, true)
            }

            state is UpdateStatus.Install.Downloading || state == UpdateStatus.Install.Installing -> {
                // A visible line cannot switch to the moving one.
                if (!line.isIndeterminate) {
                    line.visibility = View.GONE
                    line.isIndeterminate = true
                }
                line.visibility = View.VISIBLE
            }

            else -> line.visibility = View.GONE
        }
    }
}
