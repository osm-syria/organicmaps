package app.organicmaps.syria.roads

import android.content.Context
import android.text.format.DateUtils
import androidx.annotation.MainThread
import app.organicmaps.R
import app.organicmaps.sdk.bookmarks.data.BookmarkManager
import java.text.NumberFormat

/**
 * The active reports on the map, as the marks of a list of their own ("Road reports"), like the places received
 * from other devices. The app owns the list: it is emptied when the app starts and follows the reports; the list
 * sync never uploads it.
 */
object RoadReportMarks {
    private const val FILE = "syria_road_reports"
    private const val KEY_LIST_FILE = "marks_list_file"

    /** Report id to its mark, with the text it shows. */
    private val marks = mutableMapOf<String, Pair<Long, String>>()
    private var catId = BookmarkManager.INVALID_CATEGORY_ID

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** The list's file, left out of the list sync. */
    @MainThread
    fun currentListFile(context: Context): String? {
        if (catId != BookmarkManager.INVALID_CATEGORY_ID) {
            BookmarkManager.getCategoryFileName(catId)?.takeIf { it.isNotEmpty() }?.let { return it }
        }
        return prefs(context).getString(KEY_LIST_FILE, null)
    }

    /** The mark of a report, to show it on the map. */
    fun markOf(reportId: String): Long? = marks[reportId]?.first

    /** Reports that came before the lists were loaded from disk. */
    private var pending: List<RoadReport>? = null

    @MainThread
    fun showIfPending(context: Context) {
        pending?.let { show(context, it) }
    }

    @MainThread
    fun show(context: Context, reports: List<RoadReport>) {
        val manager = BookmarkManager.INSTANCE
        if (manager.loadingGeneration == 0 || manager.isAsyncBookmarksLoadingInProgress) {
            pending = reports
            return
        }
        pending = null
        val list = ensureList(context)
        val now = System.currentTimeMillis()
        val wanted = reports.associate { it.id to (it to title(context, it, now)) }
        val gone = marks.filter { (id, mark) -> wanted[id]?.second != mark.second }
        for ((id, mark) in gone) {
            BookmarkManager.INSTANCE.deleteBookmark(mark.first)
            marks.remove(id)
        }
        for ((id, entry) in wanted) {
            if (id in marks) continue
            val (report, title) = entry
            val bookmark = BookmarkManager.addBookmarkToCategory(list, report.lat, report.lon, title, "")
            marks[id] = bookmark to title
        }
    }

    /** "💥 Accident · 12 min · ✓3": the type, the age since the last confirmation, the confirmations. */
    fun title(context: Context, report: RoadReport, now: Long): String {
        val age = DateUtils.getRelativeTimeSpanString(
            report.lastConfirmedAtMs,
            now,
            DateUtils.MINUTE_IN_MILLIS,
            DateUtils.FORMAT_ABBREV_RELATIVE,
        )
        val parts = mutableListOf("${report.type.emoji} ${context.getString(report.type.label)}", age.toString())
        if (report.confirmations > 0) {
            parts += context.getString(
                R.string.syria_road_confirmed,
                NumberFormat.getInstance().format(report.confirmations),
            )
        }
        return parts.joinToString(" · ")
    }

    /** The list, emptied the first time in this run: the reports of the last run are old. */
    @MainThread
    private fun ensureList(context: Context): Long {
        val manager = BookmarkManager.INSTANCE
        // The user may have deleted it.
        if (catId != BookmarkManager.INVALID_CATEGORY_ID && manager.categories.any { it.id == catId }) return catId
        val name = context.getString(R.string.syria_road_list)
        prefs(context).getString(KEY_LIST_FILE, null)?.let { file ->
            val old = BookmarkManager.getCategoryByFileName(file)
            if (old != BookmarkManager.INVALID_CATEGORY_ID) manager.deleteCategory(old)
        }
        manager.categories.filter { it.name == name }.forEach { manager.deleteCategory(it.id) }
        marks.clear()
        catId = manager.createCategory(name)
        // Naming it saves it, so it gets its file (left out of the list sync) right away.
        manager.getCategoryById(catId).setName(name)
        BookmarkManager.getCategoryFileName(catId)?.takeIf { it.isNotEmpty() }?.let {
            prefs(context).edit().putString(KEY_LIST_FILE, it).apply()
        }
        return catId
    }
}
