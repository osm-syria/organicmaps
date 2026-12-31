package app.organicmaps.syria.feedback

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Base64
import androidx.annotation.WorkerThread
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.organicmaps.R
import app.organicmaps.sdk.routing.RoutingController
import app.organicmaps.sdk.util.log.Logger
import app.organicmaps.syria.ApiClient
import app.organicmaps.syria.ApiException
import app.organicmaps.syria.SyriaPrefs
import app.organicmaps.syria.places.PhoneAccount
import java.io.File
import java.io.IOException
import java.time.Instant
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

/**
 * Sends the outbox of the feedback chat and fetches the team's replies. There is no push (no Firebase on Huawei
 * and APK installs): replies are fetched when the app opens, with the background check of app messages, after
 * sending, and every 15 seconds while the panel is open.
 */
object FeedbackSync {
    private const val TAG = "SyriaFeedback"
    const val CHANNEL_ID = "SYRIA_FEEDBACK"
    private const val NOTIFICATION_ID = 7310
    private const val PAGE = 200

    /** The panel is in front: replies are shown there, not as a notification. */
    @Volatile
    var panelOpen = false

    private val lock = Any()

    /** Sends and fetches in the background, retried when offline. */
    @JvmStatic
    fun enqueue(context: Context) {
        if (!PhoneAccount.isSignedIn(context)) return
        val request = OneTimeWorkRequestBuilder<FeedbackWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(FeedbackWorker.UNIQUE, ExistingWorkPolicy.REPLACE, request)
    }

    @WorkerThread
    fun syncQuietly(context: Context) {
        try {
            sync(context)
        } catch (e: IOException) {
            Logger.w(TAG, "Feedback not synced: ${e.message}")
        } catch (e: JSONException) {
            Logger.w(TAG, "Feedback not understood: ${e.message}")
        }
    }

    /** Throws IOException when offline, after keeping what was done. */
    @WorkerThread
    fun sync(context: Context) = synchronized(lock) {
        val app = context.applicationContext
        if (!PhoneAccount.isSignedIn(app)) return
        val store = FeedbackStore.get(app)
        store.ensureOwner(SyriaPrefs.userId(app))
        sendOutbox(app, store)
        store.pendingReadUpTo()?.let { upTo ->
            ApiClient.feedbackRead(app, upTo)
            store.readSent(upTo)
        }
        val replies = fetch(app, store)
        downloadMedia(app, store)
        if (replies.isNotEmpty()) announce(app, replies)
    }

    private fun sendOutbox(app: Context, store: FeedbackStore) {
        for (m in store.outbox()) {
            val body = JSONObject()
                .put("id", m.id)
                .put("kind", m.kind.wire)
                .put("clientAt", Instant.ofEpochMilli(m.createdAtMs).toString())
                .put("deviceId", SyriaPrefs.deviceId(app))
            m.text?.let { body.put("text", it) }
            m.durationMs?.let { body.put("durationMs", it) }
            m.mediaPath?.let { body.put("media", Base64.encodeToString(File(it).readBytes(), Base64.NO_WRAP)) }
            if (m.lat != null && m.lon != null) {
                body.put("lat", m.lat).put("lon", m.lon)
                m.accuracy?.let { body.put("accuracy", it.toDouble()) }
                store.locatedAt(m.id)?.let { body.put("locatedAt", Instant.ofEpochMilli(it).toString()) }
            }
            try {
                store.upsert(ApiClient.sendFeedback(app, body), null)
            } catch (e: ApiException) {
                // Refused for good (too large, wrong type, ...): shown with a retry button. Busy or signed out: later.
                if (e.status in 400..499 && e.status !in listOf(401, 408, 429)) {
                    Logger.w(TAG, "Feedback message refused: ${e.status} ${e.message}")
                    store.setState(m.id, FeedbackMessage.State.FAILED)
                } else {
                    throw e
                }
            }
        }
    }

    /** New messages of the conversation; returns the team's replies that were not here yet. */
    private fun fetch(app: Context, store: FeedbackStore): List<JSONObject> {
        val replies = ArrayList<JSONObject>()
        while (true) {
            val res = ApiClient.feedback(app, store.fetchedUpTo())
            val messages = res.getJSONArray("messages")
            for (i in 0 until messages.length()) {
                val m = messages.getJSONObject(i)
                if (store.upsert(m, null) && m.getString("sender") == "admin") replies.add(m)
                store.setFetchedUpTo(m.getInt("seq"))
            }
            if (messages.length() < PAGE) {
                // Seen marks of messages fetched before.
                store.markSeenByTeam(res.optInt("seenUpTo"))
                return replies
            }
        }
    }

    /** Voice notes and photos of the team, and the user's own from another phone or before a reinstall. */
    private fun downloadMedia(app: Context, store: FeedbackStore) {
        val missing = store.all().filter {
            it.kind != FeedbackMessage.Kind.TEXT && it.mediaPath == null &&
                it.seq != null
        }
        for (m in missing) {
            try {
                val file = File(store.mediaDir, m.id + extension(m.mediaType))
                file.writeBytes(ApiClient.feedbackMedia(app, m.id))
                store.setMedia(m.id, file.path)
            } catch (e: ApiException) {
                Logger.w(TAG, "Feedback media not downloaded: ${e.status}")
            }
        }
    }

    private fun extension(type: String?): String = when (type) {
        "image/jpeg" -> ".jpg"
        "image/png" -> ".png"
        "image/webp" -> ".webp"
        "audio/webm" -> ".webm"
        "audio/ogg" -> ".ogg"
        "audio/aac" -> ".aac"
        else -> ".m4a"
    }

    /**
     * New replies: shown in the open panel; during navigation only the badge and a short chime, so nothing covers
     * the map; otherwise a notification that opens the panel.
     */
    private fun announce(app: Context, replies: List<JSONObject>) {
        if (panelOpen) return
        val navigating = runCatching { RoutingController.get().isNavigating }.getOrDefault(false)
        if (navigating) {
            Handler(Looper.getMainLooper()).post { chime() }
        } else {
            notify(app, replies.last())
        }
    }

    private fun chime() {
        runCatching {
            val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 70)
            tone.startTone(ToneGenerator.TONE_PROP_ACK, 250)
            Handler(Looper.getMainLooper()).postDelayed({ tone.release() }, 600)
        }
    }

    @SuppressLint("MissingPermission") // Checked just before.
    private fun notify(app: Context, reply: JSONObject) {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        val manager = NotificationManagerCompat.from(app)
        if (!granted || !manager.areNotificationsEnabled()) return
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(app.getString(R.string.syria_feedback_channel))
                .build(),
        )
        val text = when (reply.getString("kind")) {
            "voice" -> app.getString(R.string.syria_feedback_voice_note)
            "image" -> app.getString(R.string.syria_feedback_photo)
            else -> reply.optString("text")
        }
        val open = PendingIntent.getActivity(
            app,
            NOTIFICATION_ID,
            Intent(app, FeedbackActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(app, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_syria_feedback)
            .setContentTitle(app.getString(R.string.syria_feedback_new_reply))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setContentIntent(open)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }

    /** The panel was opened: its notification is no longer needed. */
    fun cancelNotification(context: Context) = NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
}

class FeedbackWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            FeedbackSync.sync(applicationContext)
            Result.success()
        } catch (e: IOException) {
            Logger.w("SyriaFeedback", "Feedback sync will retry: ${e.message}")
            Result.retry()
        } catch (e: JSONException) {
            Logger.e("SyriaFeedback", "Unexpected feedback answer", e)
            Result.failure()
        }
    }

    companion object {
        const val UNIQUE = "SyriaFeedbackSync"
    }
}
