package app.organicmaps.syria.places

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.text.format.DateUtils
import androidx.annotation.MainThread
import androidx.annotation.WorkerThread
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.organicmaps.R
import app.organicmaps.sdk.bookmarks.data.BookmarkManager
import app.organicmaps.sdk.util.log.Logger
import app.organicmaps.syria.ApiClient
import java.time.Instant
import org.json.JSONArray
import org.json.JSONObject

/**
 * Places sent from the user's other devices. They are fetched with the sync, saved here, deleted from the server,
 * and added to the "Incoming locations" list («المواقع الواردة») as soon as the core runs (a sync can run while
 * the app is closed). Every phone account has that list: it is made again when the user deleted it.
 */
object IncomingPlaces {
    private const val TAG = "SyriaIncoming"
    private const val FILE = "syria_incoming_places"
    private const val KEY_PENDING = "pending"
    private const val KEY_LIST_FILE = "list_file"
    private const val CHANNEL_ID = "SYRIA_INCOMING_PLACES"
    private const val NOTIFICATION_ID = 7301

    /** Guards the places saved here: the sync adds to them on a worker thread, the main thread takes them. */
    private val lock = Any()

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** Fetches the places waiting for this device; true when new ones came. */
    @WorkerThread
    fun fetch(context: Context): Boolean {
        val places = ApiClient.incomingPlaces(context).optJSONArray("places") ?: return false
        if (places.length() == 0) return false
        val ids = (0 until places.length()).map { places.getJSONObject(it).getString("id") }
        synchronized(lock) {
            val pending = pending(context)
            val known = (0 until pending.length()).map { pending.getJSONObject(it).getString("id") }.toSet()
            for (i in 0 until places.length()) {
                if (ids[i] !in known) pending.put(places.getJSONObject(i))
            }
            // Saved here before the server deletes them, so a crash in between cannot lose a place.
            prefs(context).edit().putString(KEY_PENDING, pending.toString()).commit()
        }
        ApiClient.ackPlaces(context, ids)
        notify(context, places)
        return true
    }

    private fun pending(context: Context): JSONArray =
        prefs(context).getString(KEY_PENDING, null)?.let { JSONArray(it) } ?: JSONArray()

    private fun listFile(context: Context): String? = prefs(context).getString(KEY_LIST_FILE, null)

    /**
     * The file of the "Incoming locations" list, made first if needed, to leave it out of the lists kept on the
     * server. Null while a new list has no file yet.
     */
    @MainThread
    fun currentListFile(context: Context): String? = synchronized(lock) {
        ensureList(context)
        listFile(context)
    }

    /**
     * Makes sure the list exists and adds the places fetched so far to it. The list is found by its file, which
     * stays the same across restarts and renames (list ids do not); a list with its name is taken over.
     */
    @MainThread
    fun apply(context: Context) {
        synchronized(lock) {
            val catId = ensureList(context)
            val pending = pending(context)
            if (pending.length() == 0) return
            for (i in 0 until pending.length()) {
                val place = pending.getJSONObject(i)
                val from = place.text("fromDeviceName")
                    ?: context.getString(R.string.syria_send_devices_unknown)
                val name = place.text("name")
                    ?: context.getString(R.string.syria_incoming_unnamed)
                BookmarkManager.addBookmarkToCategory(
                    catId,
                    place.getDouble("lat"),
                    place.getDouble("lon"),
                    name,
                    description(context, from, place),
                )
            }
            prefs(context).edit().remove(KEY_PENDING).apply()
            Logger.i(TAG, "Added ${pending.length()} places to the incoming list")
        }
    }

    private fun description(context: Context, from: String, place: JSONObject): String {
        val sentAt = runCatching { Instant.parse(place.getString("createdAt")).toEpochMilli() }
            .getOrDefault(System.currentTimeMillis())
        val date = DateUtils.formatDateTime(
            context,
            sentAt,
            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH,
        )
        val note = place.text("note")
        val sent = context.getString(R.string.syria_incoming_description, from, date)
        return if (note == null) sent else "$note\n\n$sent"
    }

    @MainThread
    private fun ensureList(context: Context): Long {
        val stored = listFile(context)
        if (stored != null) {
            val id = BookmarkManager.getCategoryByFileName(stored)
            if (id != BookmarkManager.INVALID_CATEGORY_ID) return id
        }
        val name = context.getString(R.string.syria_incoming_list)
        val manager = BookmarkManager.INSTANCE
        val catId = manager.categories.firstOrNull { it.name == name }?.id ?: createList(name)
        // A list gets its file when it is first saved; until then it is looked up by name again.
        BookmarkManager.getCategoryFileName(catId)?.takeIf { it.isNotEmpty() }?.let {
            prefs(context).edit().putString(KEY_LIST_FILE, it).apply()
        }
        return catId
    }

    /**
     * An empty new list is saved only with the next change of any list. Setting its name is such a change: the core
     * saves it and gives it its file right away (once the bookmarks screen is closed), so the list sync can tell it.
     */
    @MainThread
    private fun createList(name: String): Long {
        val catId = BookmarkManager.INSTANCE.createCategory(name)
        BookmarkManager.INSTANCE.getCategoryById(catId).setName(name)
        return catId
    }

    @SuppressLint("MissingPermission") // areNotificationsEnabled() is checked.
    private fun notify(context: Context, places: JSONArray) {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        val channel = NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_DEFAULT)
            .setName(context.getString(R.string.syria_incoming_channel))
            .build()
        manager.createNotificationChannel(channel)

        val last = places.getJSONObject(places.length() - 1)
        val from = last.text("fromDeviceName")
            ?: context.getString(R.string.syria_send_devices_unknown)
        val name = last.text("name")
            ?: context.getString(R.string.syria_incoming_unnamed)
        val title = if (places.length() == 1) {
            context.getString(R.string.syria_incoming_notification_title, from)
        } else {
            context.getString(R.string.syria_incoming_notification_many, places.length())
        }
        // Opens the map on the last place (the Organic Maps API link), next to its bookmark in the list.
        val uri = Uri.parse("om://map?v=1&ll=${last.getDouble("lat")},${last.getDouble("lon")}&n=" + Uri.encode(name))
        val open = Intent(Intent.ACTION_VIEW, uri).setPackage(context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val immutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_syria_send_to_devices)
            .setColor(ContextCompat.getColor(context, R.color.notification))
            .setContentTitle(title)
            .setContentText(name)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(
                PendingIntent.getActivity(context, 2, open, PendingIntent.FLAG_UPDATE_CURRENT or immutable),
            )
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }
}

/** A string value, null when it is missing, JSON null or empty. */
internal fun JSONObject.text(key: String): String? = if (isNull(key)) null else optString(key).ifEmpty { null }
