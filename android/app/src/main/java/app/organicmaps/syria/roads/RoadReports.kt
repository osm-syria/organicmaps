package app.organicmaps.syria.roads

import android.content.Context
import android.location.Location
import androidx.annotation.WorkerThread
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.organicmaps.sdk.util.log.Logger
import app.organicmaps.syria.ApiClient
import app.organicmaps.syria.ApiException
import app.organicmaps.syria.SyriaPrefs
import java.io.IOException
import java.time.Instant
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** What the user chose in the panel. */
data class RoadReportChoice(
    val type: RoadReportType,
    val otherSide: Boolean,
    val navigating: Boolean,
    val note: String?,
)

/**
 * The road reports of the app: the outbox of the user's reports (sent after the few seconds of "Undo", or later when
 * offline, like trips), the active reports near the user (asked for at most every 30 seconds, or after moving), the
 * answers of the drivers who passed one, and the reports already asked about.
 */
object RoadReports {
    private const val TAG = "SyriaRoads"
    private const val FILE = "syria_road_reports"
    private const val KEY_OUTBOX = "outbox"
    private const val KEY_ASKED = "asked"
    const val UNDO_MS = 5000L
    private const val REFRESH_MS = 30_000L
    private const val REFRESH_MOVE_M = 1000.0

    /** Half the side of the box asked for around the user, in degrees (about 5.5 km). */
    private const val BOX_DEG = 0.05

    /** Reports within this distance count in the badge of the button. */
    const val NEAR_M = 5000.0
    private const val ASKED_KEEP_MS = 24 * 60 * 60 * 1000L
    private const val HTTP_UNAUTHORIZED = 401
    private val HTTP_CLIENT_ERRORS = 400..499

    private val lock = Any()
    private val executor = Executors.newSingleThreadExecutor()
    private val reports = MutableLiveData<List<RoadReport>>(emptyList())

    @Volatile private var fetchedAtMs = 0L

    @Volatile private var fetchedLat = 0.0

    @Volatile private var fetchedLon = 0.0

    /** Reports announced ahead during navigation in this run of the app. */
    val announced: MutableSet<String> = mutableSetOf()

    fun near(): LiveData<List<RoadReport>> = reports

    /** Reports need an account (phone or anonymous), like trips. */
    fun signedIn(context: Context): Boolean = SyriaPrefs.accessToken(context) != null

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /**
     * Queues a report at [location], heading [heading]; it is sent after [UNDO_MS] unless [undo] takes it back.
     * Returns its id.
     */
    fun report(context: Context, choice: RoadReportChoice, location: Location, heading: Double?): String {
        val type = choice.type
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val body = JSONObject()
            .put("id", id)
            .put("type", type.key)
            .put("lat", location.latitude)
            .put("lon", location.longitude)
            .put("reportedAt", Instant.ofEpochMilli(now).toString())
            .put("otherSide", choice.otherSide)
            .put("navigating", choice.navigating)
            .put("deviceId", SyriaPrefs.deviceId(context))
        if (location.hasAccuracy()) body.put("accuracy", location.accuracy.toDouble())
        if (location.hasSpeed()) body.put("speed", location.speed * MS_TO_KMH)
        heading?.let { body.put("bearing", it) }
        choice.note?.trim()?.takeIf { it.isNotEmpty() }?.let { body.put("note", it) }
        synchronized(lock) {
            val outbox = outbox(context).put(JSONObject().put("sendAfter", now + UNDO_MS).put("report", body))
            prefs(context).edit().putString(KEY_OUTBOX, outbox.toString()).apply()
        }
        enqueue(context, UNDO_MS)
        // Shown right away as the user's own.
        val mine = RoadReport(
            id = id,
            type = type,
            lat = location.latitude,
            lon = location.longitude,
            bearing = heading,
            otherSide = choice.otherSide,
            lastConfirmedAtMs = now,
            confirmations = 0,
            mine = true,
            answered = false,
        )
        reports.value = listOf(mine) + reports.value.orEmpty()
        return id
    }

    /** Takes back a report not sent yet; false when it is already sent. */
    fun undo(context: Context, id: String): Boolean {
        val removed = synchronized(lock) {
            val outbox = outbox(context)
            val index = (0 until outbox.length()).firstOrNull {
                outbox.getJSONObject(it).getJSONObject("report").getString("id") == id
            } ?: return@synchronized false
            outbox.remove(index)
            prefs(context).edit().putString(KEY_OUTBOX, outbox.toString()).apply()
            true
        }
        if (removed) reports.value = reports.value.orEmpty().filterNot { it.id == id }
        return removed
    }

    private fun outbox(context: Context): JSONArray =
        prefs(context).getString(KEY_OUTBOX, null)?.let { JSONArray(it) } ?: JSONArray()

    fun pending(context: Context): Int = synchronized(lock) { outbox(context).length() }

    private fun enqueue(context: Context, delayMs: Long) {
        val request = OneTimeWorkRequestBuilder<RoadReportsWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(
            context,
        ).enqueueUniqueWork(RoadReportsWorker.UNIQUE, ExistingWorkPolicy.REPLACE, request)
    }

    /** Sends the reports past their "Undo" time; returns how long until the next one, or null when none is left. */
    @WorkerThread
    fun send(context: Context): Long? {
        val now = System.currentTimeMillis()
        val due = synchronized(lock) {
            val outbox = outbox(context)
            (0 until outbox.length()).map { outbox.getJSONObject(it) }.filter { it.getLong("sendAfter") <= now }
        }
        for (entry in due) {
            val report = entry.getJSONObject("report")
            try {
                val res = ApiClient.sendRoadReport(context, report)
                Logger.i(TAG, "Report sent: ${res.optString("status")}")
            } catch (e: ApiException) {
                // Refused (too many reports, not valid): sending it again would not help.
                if (e.status == HTTP_UNAUTHORIZED || e.status !in HTTP_CLIENT_ERRORS) throw e
                Logger.w(TAG, "Report refused: ${e.status} ${e.message}")
            }
            removeFromOutbox(context, report.getString("id"))
        }
        val next = synchronized(lock) {
            val outbox = outbox(context)
            (0 until outbox.length()).minOfOrNull { outbox.getJSONObject(it).getLong("sendAfter") }
        }
        return next?.let { maxOf(0L, it - System.currentTimeMillis()) }
    }

    private fun removeFromOutbox(context: Context, id: String) = synchronized(lock) {
        val outbox = outbox(context)
        val kept = JSONArray()
        for (i in 0 until outbox.length()) {
            val entry = outbox.getJSONObject(i)
            if (entry.getJSONObject("report").getString("id") != id) kept.put(entry)
        }
        prefs(context).edit().putString(KEY_OUTBOX, kept.toString()).apply()
    }

    /** Sends what waits in the outbox (after a restart, or when back online). */
    fun resend(context: Context) {
        if (pending(context) > 0) enqueue(context, 0)
    }

    /** Asks for the reports around [lat], [lon] when the last answer is old, or far from here. */
    fun refresh(context: Context, lat: Double, lon: Double, force: Boolean = false) {
        if (!signedIn(context)) return
        val now = System.currentTimeMillis()
        val moved = RoadReportRules.distanceM(fetchedLat, fetchedLon, lat, lon)
        if (!force && now - fetchedAtMs < REFRESH_MS && moved < REFRESH_MOVE_M) return
        fetchedAtMs = now
        fetchedLat = lat
        fetchedLon = lon
        val app = context.applicationContext
        executor.execute {
            try {
                val res = ApiClient.roadReports(app, lat - BOX_DEG, lon - BOX_DEG, lat + BOX_DEG, lon + BOX_DEG)
                val list = parse(res.getJSONArray("reports"))
                // The user's reports still in the outbox are not on the server yet.
                val waiting = reports.value.orEmpty().filter { it.mine && it.id !in list.map(RoadReport::id) }
                    .filter { isQueued(app, it.id) }
                reports.postValue(waiting + list)
            } catch (e: IOException) {
                fetchedAtMs = 0
                Logger.w(TAG, "Reports not fetched: ${e.message}")
            } catch (e: JSONException) {
                Logger.e(TAG, "Unexpected reports answer", e)
            }
        }
    }

    private fun isQueued(context: Context, id: String): Boolean = synchronized(lock) {
        val outbox = outbox(context)
        (0 until outbox.length()).any { outbox.getJSONObject(it).getJSONObject("report").getString("id") == id }
    }

    fun parse(array: JSONArray): List<RoadReport> = (0 until array.length()).mapNotNull { i ->
        val o = array.getJSONObject(i)
        val type = RoadReportType.of(o.getString("type")) ?: return@mapNotNull null
        RoadReport(
            id = o.getString("id"),
            type = type,
            lat = o.getDouble("lat"),
            lon = o.getDouble("lon"),
            bearing = if (o.isNull("bearing")) null else o.getDouble("bearing"),
            otherSide = o.optBoolean("otherSide"),
            lastConfirmedAtMs = Instant.parse(o.getString("lastConfirmedAt")).toEpochMilli(),
            confirmations = o.optInt("confirmations"),
            mine = o.optBoolean("mine"),
            answered = o.optBoolean("answered"),
        )
    }

    /** The reports already asked about (answered or not), kept for a day, so nobody is asked twice. */
    fun asked(context: Context): MutableSet<String> = synchronized(lock) {
        val stored = prefs(context).getString(KEY_ASKED, null)?.let { JSONObject(it) } ?: JSONObject()
        val since = System.currentTimeMillis() - ASKED_KEEP_MS
        stored.keys().asSequence().filter { stored.getLong(it) >= since }.toMutableSet()
    }

    fun markAsked(context: Context, id: String) = synchronized(lock) {
        val stored = prefs(context).getString(KEY_ASKED, null)?.let { JSONObject(it) } ?: JSONObject()
        val since = System.currentTimeMillis() - ASKED_KEEP_MS
        stored.keys().asSequence().toList().filter { stored.getLong(it) < since }.forEach { stored.remove(it) }
        stored.put(id, System.currentTimeMillis())
        prefs(context).edit().putString(KEY_ASKED, stored.toString()).apply()
    }

    /** The driver's answer; a report they say is gone leaves their map at once. */
    fun answer(context: Context, report: RoadReport, stillThere: Boolean, location: Location?) {
        reports.value = reports.value.orEmpty().mapNotNull {
            when {
                it.id != report.id -> it
                stillThere -> it.copy(answered = true, confirmations = it.confirmations + 1)
                else -> null
            }
        }
        val app = context.applicationContext
        val body = JSONObject().put("stillThere", stillThere)
        location?.let { body.put("lat", it.latitude).put("lon", it.longitude) }
        executor.execute {
            try {
                ApiClient.answerRoadReport(app, report.id, body)
            } catch (e: IOException) {
                // Lost when offline: an answer is only useful now.
                Logger.w(TAG, "Answer not sent: ${e.message}")
            }
        }
    }

    /** Forgets everything of the account (signed out or deleted). */
    fun clear(context: Context) {
        synchronized(lock) { prefs(context).edit().clear().apply() }
        reports.postValue(emptyList())
        fetchedAtMs = 0
    }

    const val MS_TO_KMH = 3.6
}

class RoadReportsWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            // A report queued while this one waited for its "Undo" time.
            RoadReports.send(applicationContext)?.let { next ->
                val request = OneTimeWorkRequestBuilder<RoadReportsWorker>()
                    .setInitialDelay(next, TimeUnit.MILLISECONDS)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .build()
                WorkManager.getInstance(applicationContext)
                    .enqueueUniqueWork(UNIQUE, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
            }
            Result.success()
        } catch (e: IOException) {
            Logger.w("SyriaRoads", "Reports will be sent later: ${e.message}")
            Result.retry()
        } catch (e: JSONException) {
            Logger.e("SyriaRoads", "Unexpected answer to a report", e)
            Result.failure()
        }
    }

    companion object {
        const val UNIQUE = "SyriaRoadReports"
    }
}
