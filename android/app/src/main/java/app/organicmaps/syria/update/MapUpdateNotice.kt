package app.organicmaps.syria.update

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.text.format.DateFormat
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import app.organicmaps.R
import app.organicmaps.downloader.MapManagerHelper
import app.organicmaps.sdk.downloader.MapManager
import app.organicmaps.sdk.util.StringUtils
import app.organicmaps.syria.SyriaServer
import com.google.android.material.snackbar.Snackbar
import java.util.Calendar
import java.util.Date
import org.json.JSONArray
import org.json.JSONException

/**
 * Tells users once per version that a newer map of Syria is out, with its date and size and an "Update" button.
 * Organic Maps only shows a number on the menu button, which is easy to miss.
 */
object MapUpdateNotice {
    private const val PREFS = "syria_map_update"
    private const val KEY_SHOWN_VERSION = "shown_version"
    private const val SYRIA = "Syria"

    // Main thread only. The version is looked up once per process: the update check runs at start.
    private var lookedUp = false

    /** After MapManager.nativeCheckForUpdates: its result arrives as a status change while the map is open. */
    @JvmStatic
    fun watch(activity: AppCompatActivity) {
        val slot = MapManager.nativeSubscribe(object : MapManager.StorageCallback {
            override fun onStatusChanged(data: List<MapManager.StorageCallbackData>) = check(activity)

            override fun onProgress(countryId: String, progress: MapManager.Progress) = Unit
        })
        activity.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) = MapManager.nativeUnsubscribe(slot)
        })
        check(activity)
    }

    private fun check(activity: AppCompatActivity) {
        if (lookedUp || activity.isFinishing) return
        val info = MapManager.nativeGetUpdateInfo(null)
        // Contour lines still to download also count as an update: only an older Syria map is news.
        if (info == null || info.filesCount == 0 || MapManager.nativeHasLatestVersion(SYRIA)) return
        lookedUp = true
        Thread {
            val version = ServerUpdateCheck.get(SyriaServer.mapsDataVersionUrl)?.let(::parseDataVersion)
            Handler(Looper.getMainLooper()).post {
                val prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                if (version == null || version <= prefs.getLong(KEY_SHOWN_VERSION, 0)) return@post
                if (activity.isFinishing || activity.isDestroyed) return@post
                show(activity, version, info.totalSize)
                prefs.edit().putLong(KEY_SHOWN_VERSION, version).apply()
            }
        }.start()
    }

    private fun show(activity: AppCompatActivity, version: Long, bytes: Long) {
        val dateFormat = DateFormat.getMediumDateFormat(activity)
        val date = versionDate(version)?.let(dateFormat::format) ?: version.toString()
        val size = StringUtils.getFileSizeString(activity, bytes)
        val message = activity.getString(R.string.syria_map_update_message, date, size)
        // Until Update or a swipe: a message that goes away by itself is easy to miss, and it shows once.
        val snackbar = Snackbar.make(activity.findViewById(R.id.coordinator), message, Snackbar.LENGTH_INDEFINITE)
            .setAction(R.string.syria_map_update_button) { update(activity) }
        activity.findViewById<View>(R.id.map_buttons_bottom)?.let { snackbar.setAnchorView(it) }
        snackbar.view.findViewById<TextView>(com.google.android.material.R.id.snackbar_text).maxLines = 3
        snackbar.show()
    }

    /** As "Update all" in the downloader, with its warning on mobile data. */
    private fun update(activity: AppCompatActivity) {
        val root = MapManager.nativeGetRoot()
        MapManagerHelper.warnOn3gUpdate(activity, root) { MapManagerHelper.startUpdate(activity, root) }
    }

    /** The newest version in data_version.json (`[{"<min app version>": <data version>}, ...]`), or null. */
    internal fun parseDataVersion(text: String): Long? = try {
        val items = JSONArray(text)
        (0 until items.length())
            .flatMap { i ->
                val item = items.getJSONObject(i)
                item.keys().asSequence().map(item::getLong).toList()
            }.maxOrNull()
    } catch (ignored: JSONException) {
        null
    }

    /** The date in a data version (YYMMDD, e.g. 261222), or null when it is not one. */
    internal fun versionDate(version: Long): Date? {
        val text = version.toString()
        if (text.length != 6) return null
        val month = text.substring(2, 4).toInt()
        val day = text.substring(4, 6).toInt()
        if (month !in 1..12 || day !in 1..31) return null
        return Calendar.getInstance().apply {
            clear()
            set(2000 + text.substring(0, 2).toInt(), month - 1, day)
        }.time
    }
}
