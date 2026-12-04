package app.organicmaps.syria.places

import android.content.Context
import android.text.format.DateUtils
import android.widget.TextView
import androidx.core.view.isVisible
import app.organicmaps.R
import app.organicmaps.syria.SyriaPrefs

/**
 * The line on the bookmarks screen of a phone account: when its lists were last synced with the server. Read again
 * every half minute while the screen shows, so it follows the sync and its age stays right while offline.
 */
class ListsSyncLine(private val text: TextView) {
    private val tick = object : Runnable {
        override fun run() {
            show()
            text.postDelayed(this, REFRESH_MS)
        }
    }

    fun start() = tick.run()

    fun stop() = text.removeCallbacks(tick)

    private fun show() {
        val context = text.context
        text.isVisible = PhoneAccount.isSignedIn(context)
        if (!text.isVisible) return
        val at = SyriaPrefs.listsSyncedAt(context)
        text.text = if (at == 0L) {
            context.getString(R.string.syria_lists_sync_never)
        } else {
            context.getString(R.string.syria_lists_sync_last, relativeTime(context, at, System.currentTimeMillis()))
        }
    }

    private companion object {
        const val REFRESH_MS = 30_000L
    }
}

/** "3 minutes ago"; DateUtils says "0 minutes ago" within the first minute, so that is "just now". */
internal fun relativeTime(context: Context, time: Long, now: Long): CharSequence =
    if (now - time < DateUtils.MINUTE_IN_MILLIS) {
        context.getString(R.string.syria_just_now)
    } else {
        DateUtils.getRelativeTimeSpanString(time, now, DateUtils.MINUTE_IN_MILLIS)
    }
