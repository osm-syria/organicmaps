package app.organicmaps.syria.messages

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.MainThread
import androidx.annotation.WorkerThread
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.organicmaps.BuildConfig
import app.organicmaps.R
import app.organicmaps.sdk.downloader.MapManager
import app.organicmaps.sdk.util.log.Logger
import app.organicmaps.syria.ApiClient
import app.organicmaps.syria.SyriaLocale
import app.organicmaps.syria.feedback.FeedbackSync
import app.organicmaps.syria.tracking.ActivityTrackingService
import app.organicmaps.syria.tracking.BackgroundMode
import app.organicmaps.syria.tracking.TrackingDb
import app.organicmaps.syria.update.AppUpdates
import java.io.IOException
import java.time.Instant
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** A message written by an admin in the dashboard, as the app receives it. */
data class AppMessage(
    val id: String,
    private val titleAr: String,
    private val titleEn: String,
    private val bodyAr: String,
    private val bodyEn: String,
    val tap: MessageAction,
    val buttons: List<Pair<Pair<String, String>, MessageAction>>,
    val rules: MessageRules,
    val expiresAtMs: Long,
) {
    /** The text in the app's language; Arabic when there is no English. */
    fun title(language: String): String = if (language == "en" && titleEn.isNotBlank()) titleEn else titleAr

    fun body(language: String): String = if (language == "en" && bodyEn.isNotBlank()) bodyEn else bodyAr

    fun buttonLabel(index: Int, language: String): String {
        val (ar, en) = buttons[index].first
        return if (language == "en" && en.isNotBlank()) en else ar
    }

    /** Shows during a recording only when it is about the recording. */
    val canInterruptRecording: Boolean
        get() = rules.forRecording || MessageTarget.of(tap.target).aboutRecording

    companion object {
        fun action(json: JSONObject): MessageAction = MessageAction(
            json.optString("target"),
            json.optString("value").takeIf { it.isNotEmpty() },
            if (json.has("lat")) json.optDouble("lat") else null,
            if (json.has("lon")) json.optDouble("lon") else null,
        )

        private fun toValue(v: Any?): Any? = when (v) {
            is JSONArray -> (0 until v.length()).map { toValue(v.get(it)) }
            is JSONObject -> v.keys().asSequence().associateWith { toValue(v.get(it)) }
            JSONObject.NULL -> null
            else -> v
        }

        @JvmStatic
        fun parse(json: JSONObject): AppMessage {
            val title = json.getJSONObject("title")
            val body = json.getJSONObject("body")
            val buttons = json.optJSONArray("buttons") ?: JSONArray()
            val rules = json.optJSONObject("rules") ?: JSONObject()
            return AppMessage(
                json.getString("id"),
                title.optString("ar"),
                title.optString("en"),
                body.optString("ar"),
                body.optString("en"),
                action(json.getJSONObject("tap")),
                (0 until buttons.length()).map { i ->
                    val b = buttons.getJSONObject(i)
                    Pair(b.optString("labelAr") to b.optString("labelEn"), action(b))
                },
                @Suppress("UNCHECKED_CAST")
                MessageRules(toValue(rules) as Map<String, Any?>),
                Instant.parse(json.getString("expiresAt")).toEpochMilli(),
            )
        }
    }
}

/**
 * Messages from the admins («رسائل التطبيق»). There is no push service: the app asks the server when it opens and
 * every half hour ([MessagesWorker]), checks the rules that came with each message on the phone, and shows at most
 * one a day as a notification on its own channel. Each message is shown once per install. Only counts go back to
 * the server (received, shown, opened, ...), with the next check.
 */
object AppMessages {
    private const val TAG = "SyriaMessages"
    const val CHANNEL_ID = "SYRIA_APP_MESSAGES"
    private const val FILE = "syria_app_messages"
    private const val KEY_DONE = "done" // {id: expiresAtMs}: shown, or never to be shown
    private const val KEY_COUNTED = "counted" // {id: [kinds]}: each kind is counted once per install
    private const val KEY_EVENTS = "events" // [{id, kind}] waiting to be sent
    private const val KEY_SHOWN_AT = "shown_at"
    private const val KEY_OPENED_AT = "opened_at"
    private const val KEY_CHECKED_AT = "checked_at"
    private const val KEY_MAP_OUTDATED = "map_outdated"
    private const val PREF_ENABLED = "app_messages_enabled"
    private const val DAY_MS = 24 * 60 * 60 * 1000L
    private const val OPEN_CHECK_MS = 5 * 60 * 1000L
    private const val NOTIFICATION_BASE = 7400
    private const val MAX_EVENTS = 200

    private val executor = Executors.newSingleThreadExecutor()
    private val lock = Any()

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** The switch in the settings; Android's own switch for the channel works too. */
    @JvmStatic
    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(PREF_ENABLED, true)

    @JvmStatic
    fun setEnabled(context: Context, enabled: Boolean) = prefs(context).edit().putBoolean(PREF_ENABLED, enabled).apply()

    /** When the map screen comes to the front: remembers the visit and looks for messages (not more than every 5 min). */
    @JvmStatic
    @MainThread
    fun onAppOpened(context: Context) {
        val app = context.applicationContext
        val now = System.currentTimeMillis()
        val p = prefs(app)
        // Only known while the map is open (the core is running); kept for the checks in the background.
        val update = MapManager.nativeGetUpdateInfo(null)
        p.edit()
            .putLong(KEY_OPENED_AT, now)
            .putBoolean(KEY_MAP_OUTDATED, update != null && update.filesCount > 0)
            .apply()
        MessagesWorker.schedule(app)
        if (now - p.getLong(KEY_CHECKED_AT, 0) < OPEN_CHECK_MS) return
        executor.execute { checkQuietly(app) }
    }

    @WorkerThread
    fun checkQuietly(context: Context) {
        try {
            check(context)
        } catch (e: IOException) {
            Logger.w(TAG, "Messages not checked: ${e.message}")
        } catch (e: JSONException) {
            Logger.w(TAG, "Messages not understood: ${e.message}")
        }
    }

    @WorkerThread
    fun check(context: Context) = synchronized(lock) {
        val app = context.applicationContext
        val p = prefs(app)
        val now = System.currentTimeMillis()
        p.edit().putLong(KEY_CHECKED_AT, now).apply()
        sendCounts(app)
        val answer = ApiClient.notifications(app)
        val list = answer.optJSONArray("notifications") ?: JSONArray()
        val done = JSONObject(p.getString(KEY_DONE, "{}") ?: "{}")
        // Forget messages that can no longer come back.
        done.keys().asSequence().toList().forEach { if (done.getLong(it) < now - DAY_MS) done.remove(it) }
        val facts by lazy { facts(app) }
        var shownToday = now - p.getLong(KEY_SHOWN_AT, 0) < DAY_MS
        for (i in 0 until list.length()) {
            val message = parseOrNull(list.getJSONObject(i)) ?: continue
            if (done.has(message.id)) continue
            count(app, message.id, "received")
            val decision = decide(message, facts, now, shownToday, canNotify(app))
            act(app, message, decision, done) { show(app, message, facts.language) }
            if (decision == Decision.SHOW) {
                p.edit().putLong(KEY_SHOWN_AT, now).apply()
                shownToday = true
            }
        }
        p.edit().putString(KEY_DONE, done.toString()).apply()
        sendCounts(app)
    }

    private fun parseOrNull(json: JSONObject): AppMessage? = try {
        AppMessage.parse(json)
    } catch (e: JSONException) {
        Logger.w(TAG, "Message skipped: ${e.message}")
        null
    }

    /** Counts what happened to [message]; [done] gets the messages that must not come back. */
    private fun act(app: Context, message: AppMessage, decision: Decision, done: JSONObject, show: () -> Unit) {
        when (decision) {
            Decision.EXPIRED -> done.put(message.id, message.expiresAtMs)

            Decision.NOTIFICATIONS_OFF -> {
                count(app, message.id, "notifications_off")
                done.put(message.id, message.expiresAtMs)
            }

            Decision.NOT_MATCHING -> count(app, message.id, "not_matching")

            Decision.WAIT -> Unit

            Decision.SHOW -> {
                show()
                count(app, message.id, "shown")
                done.put(message.id, message.expiresAtMs)
            }
        }
    }

    enum class Decision { SHOW, WAIT, NOT_MATCHING, NOTIFICATIONS_OFF, EXPIRED }

    /**
     * What to do with a message not shown yet. Rules that do not hold now may hold later (the battery setting, a
     * finished recording), so it waits until it expires; so does a second message on the same day.
     */
    @JvmStatic
    fun decide(message: AppMessage, facts: PhoneFacts, now: Long, shownToday: Boolean, canNotify: Boolean): Decision =
        when {
            message.expiresAtMs <= now -> Decision.EXPIRED
            !canNotify -> Decision.NOTIFICATIONS_OFF
            facts.recording && !message.canInterruptRecording -> Decision.WAIT
            !message.rules.matches(facts, now) -> Decision.NOT_MATCHING
            shownToday -> Decision.WAIT
            else -> Decision.SHOW
        }

    private fun canNotify(context: Context): Boolean {
        if (!isEnabled(context)) return false
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return false
        val channel = manager.getNotificationChannelCompat(CHANNEL_ID)
        return channel == null || channel.importance != NotificationManagerCompat.IMPORTANCE_NONE
    }

    private fun facts(context: Context): PhoneFacts {
        val p = prefs(context)
        val installedAt = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime
        }.getOrDefault(0L)
        val build = when {
            BuildConfig.FLAVOR == "huawei" -> "huawei"
            AppUpdates.installedFromPlay(context) -> "play"
            else -> "apk"
        }
        return PhoneFacts(
            installedAtMs = installedAt,
            lastOpenedAtMs = p.getLong(KEY_OPENED_AT, installedAt),
            unrestrictedBattery = BackgroundMode.current(context) == BackgroundMode.UNRESTRICTED,
            appRelease = MessageRules.releaseOf(BuildConfig.VERSION_NAME),
            build = build,
            mapOutdated = p.getBoolean(KEY_MAP_OUTDATED, false),
            trips = TrackingDb.get(context).countSessions(),
            recording = ActivityTrackingService.isActive(),
            sdk = Build.VERSION.SDK_INT,
            model = "${Build.MANUFACTURER} ${Build.MODEL}",
            carScreen = context.packageManager.hasSystemFeature(PackageManager.FEATURE_AUTOMOTIVE),
            language = SyriaLocale.currentLanguage(context),
        )
    }

    private fun createChannel(context: Context) {
        val channel = NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_DEFAULT)
            .setName(context.getString(R.string.syria_app_messages_channel))
            .setDescription(context.getString(R.string.syria_app_messages_channel_description))
            .build()
        NotificationManagerCompat.from(context).createNotificationChannel(channel)
    }

    private fun notificationId(id: String) = NOTIFICATION_BASE + (id.hashCode() and 0xFF)

    @SuppressLint("MissingPermission") // Checked in canNotify().
    private fun show(context: Context, message: AppMessage, language: String) {
        createChannel(context)
        val body = message.body(language)
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_syria_app_message)
            .setContentTitle(message.title(language))
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setContentIntent(open(context, message, "tap", message.tap))
        message.buttons.forEachIndexed { i, (_, action) ->
            builder.addAction(0, message.buttonLabel(i, language), open(context, message, "button${i + 1}", action))
        }
        NotificationManagerCompat.from(context).notify(notificationId(message.id), builder.build())
    }

    private fun open(context: Context, message: AppMessage, kind: String, action: MessageAction): PendingIntent {
        val intent = Intent(context, MessageActionActivity::class.java)
            .putExtra(MessageActionActivity.EXTRA_ID, message.id)
            .putExtra(MessageActionActivity.EXTRA_KIND, kind)
            .putExtra(MessageActionActivity.EXTRA_TARGET, action.target)
            .putExtra(MessageActionActivity.EXTRA_VALUE, action.value)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        action.lat?.let { intent.putExtra(MessageActionActivity.EXTRA_LAT, it) }
        action.lon?.let { intent.putExtra(MessageActionActivity.EXTRA_LON, it) }
        val request = notificationId(message.id) * 4 + listOf("tap", "button1", "button2").indexOf(kind)
        return PendingIntent.getActivity(
            context,
            request,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** A tap on the notification or one of its buttons. */
    @JvmStatic
    fun onOpened(context: Context, id: String, kind: String) {
        NotificationManagerCompat.from(context).cancel(notificationId(id))
        count(context, id, kind)
        val app = context.applicationContext
        executor.execute {
            try {
                synchronized(lock) { sendCounts(app) }
            } catch (e: IOException) {
                Logger.w(TAG, "Counts kept for later: ${e.message}")
            }
        }
    }

    /** Queues a count, once per kind and message. */
    private fun count(context: Context, id: String, kind: String) {
        val p = prefs(context)
        val counted = JSONObject(p.getString(KEY_COUNTED, "{}") ?: "{}")
        val kinds = counted.optJSONArray(id) ?: JSONArray()
        if ((0 until kinds.length()).any { kinds.getString(it) == kind }) return
        counted.put(id, kinds.put(kind))
        val events = JSONArray(p.getString(KEY_EVENTS, "[]") ?: "[]")
        if (events.length() < MAX_EVENTS) events.put(JSONObject().put("id", id).put("kind", kind))
        p.edit().putString(KEY_COUNTED, counted.toString()).putString(KEY_EVENTS, events.toString()).apply()
    }

    @WorkerThread
    private fun sendCounts(context: Context) {
        val p = prefs(context)
        val events = JSONArray(p.getString(KEY_EVENTS, "[]") ?: "[]")
        if (events.length() == 0) return
        ApiClient.notificationEvents(context, events)
        // Counts added while sending stay for the next time.
        val now = JSONArray(p.getString(KEY_EVENTS, "[]") ?: "[]")
        val rest = JSONArray()
        for (i in events.length() until now.length()) rest.put(now.get(i))
        p.edit().putString(KEY_EVENTS, rest.toString()).apply()
    }
}

/** Looks for messages every half hour, signed in or not, and for replies in the feedback chat. */
class MessagesWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        AppMessages.checkQuietly(applicationContext)
        // Replies of the team in the feedback chat, with the same check (there is no push).
        FeedbackSync.syncQuietly(applicationContext)
        Result.success()
    }

    companion object {
        private const val UNIQUE = "SyriaAppMessages"

        @JvmStatic
        fun schedule(context: Context) {
            val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            val request = PeriodicWorkRequestBuilder<MessagesWorker>(30, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(UNIQUE, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
