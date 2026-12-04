package app.organicmaps.syria.update

import android.app.Activity
import android.widget.TextView
import androidx.core.text.BidiFormatter
import androidx.core.text.TextDirectionHeuristicsCompat
import androidx.core.widget.NestedScrollView
import androidx.core.widget.TextViewCompat
import app.organicmaps.R
import app.organicmaps.syria.SyriaVersionHistory
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/** "What's new" from About: what each version after the installed one brings, and the button to update. */
object WhatsNew {
    @JvmStatic
    fun show(activity: Activity, update: UpdateStatus.Update) {
        UpdateStatus.markSeen(activity, update)
        val list = SyriaVersionHistory.versionList(activity, UpdateStatus.newerVersions(activity, update), -1)
        val intro = TextView(activity).apply {
            TextViewCompat.setTextAppearance(this, R.style.MwmTextAppearance_Body2)
            text = activity.getString(R.string.syria_update_message, ltr(update.name))
            setPadding(0, 0, 0, resources.getDimensionPixelSize(R.dimen.margin_base))
        }
        list.addView(intro, 0)
        MaterialAlertDialogBuilder(activity)
            .setTitle(if (update.required) R.string.syria_update_required_title else R.string.syria_update_title)
            .setView(NestedScrollView(activity).apply { addView(list) })
            .setPositiveButton(R.string.syria_update_install) { _, _ -> AppUpdates.install(activity, update) }
            .setNegativeButton(R.string.syria_update_later, null)
            .show()
    }

    /** A version name that reads left to right inside Arabic text: "1-2026.12.05" otherwise. */
    @JvmStatic
    fun ltr(name: String): String = BidiFormatter.getInstance().unicodeWrap(name, TextDirectionHeuristicsCompat.LTR)
}
