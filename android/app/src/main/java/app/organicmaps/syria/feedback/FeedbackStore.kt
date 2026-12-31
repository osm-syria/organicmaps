package app.organicmaps.syria.feedback

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import java.io.File
import java.time.Instant
import org.json.JSONObject

/**
 * The feedback chat on the phone: the user's messages waiting to be sent (the outbox, like the trips) and a copy
 * of the conversation, so the panel opens offline. It belongs to one phone account: another account signing in
 * starts from an empty chat ([ensureOwner]).
 */
class FeedbackStore private constructor(private val app: Context) :
    SQLiteOpenHelper(app, "syria_feedback.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE messages (
                id TEXT PRIMARY KEY,
                seq INTEGER,
                from_team INTEGER NOT NULL,
                kind TEXT NOT NULL,
                text TEXT,
                media_path TEXT,
                media_type TEXT,
                duration_ms INTEGER,
                lat REAL,
                lon REAL,
                accuracy REAL,
                located_at INTEGER,
                created_at INTEGER NOT NULL,
                seen_at INTEGER,
                state TEXT NOT NULL,
                admin_name TEXT
            )""",
        )
        db.execSQL("CREATE INDEX messages_seq ON messages (seq)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    /** Voice notes and photos of the chat. */
    val mediaDir: File
        get() = File(app.filesDir, "feedback").apply { mkdirs() }

    private val prefs = app.getSharedPreferences("syria_feedback", Context.MODE_PRIVATE)

    /** Clears the chat when the phone account changed (sign-out, another number). */
    @Synchronized
    fun ensureOwner(userId: String?) {
        if (userId == null || prefs.getString(KEY_OWNER, null) == userId) return
        clear()
        prefs.edit().putString(KEY_OWNER, userId).apply()
    }

    @Synchronized
    fun clear() {
        writableDatabase.delete("messages", null, null)
        mediaDir.listFiles()?.forEach { it.delete() }
        prefs.edit().clear().apply()
        changed()
    }

    @Synchronized
    fun all(): List<FeedbackMessage> = readableDatabase.rawQuery(
        // Sent messages in the server's order, then the outbox in the order it was written.
        "SELECT * FROM messages ORDER BY seq IS NULL, seq, created_at",
        null,
    ).use { c -> generateSequence { if (c.moveToNext()) read(c) else null }.toList() }

    @Synchronized
    fun get(id: String): FeedbackMessage? =
        readableDatabase.rawQuery("SELECT * FROM messages WHERE id = ?", arrayOf(id))
            .use { c -> if (c.moveToFirst()) read(c) else null }

    @Synchronized
    fun outbox(): List<FeedbackMessage> = all().filter { it.state == FeedbackMessage.State.QUEUED }

    /**
     * The last message fetched from the conversation. Not the highest seq here: a message just sent gets a seq
     * after replies that were not fetched yet.
     */
    fun fetchedUpTo(): Int = prefs.getInt(KEY_FETCHED, 0)

    fun setFetchedUpTo(seq: Int) = prefs.edit().putInt(KEY_FETCHED, seq).apply()

    /** A new message of the user, waiting to be sent. */
    @Synchronized
    fun add(m: FeedbackMessage, locatedAtMs: Long?) {
        val v = ContentValues().apply {
            put("id", m.id)
            put("from_team", 0)
            put("kind", m.kind.wire)
            put("text", m.text)
            put("media_path", m.mediaPath)
            put("media_type", m.mediaType)
            put("duration_ms", m.durationMs)
            put("lat", m.lat)
            put("lon", m.lon)
            put("accuracy", m.accuracy)
            put("located_at", locatedAtMs)
            put("created_at", m.createdAtMs)
            put("state", FeedbackMessage.State.QUEUED.name)
        }
        writableDatabase.insertWithOnConflict("messages", null, v, SQLiteDatabase.CONFLICT_IGNORE)
        changed()
    }

    /** When the message was located, to send with it. */
    @Synchronized
    fun locatedAt(id: String): Long? =
        readableDatabase.rawQuery("SELECT located_at FROM messages WHERE id = ?", arrayOf(id))
            .use { c -> if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null }

    @Synchronized
    fun setState(id: String, state: FeedbackMessage.State) {
        writableDatabase.update("messages", ContentValues().apply { put("state", state.name) }, "id = ?", arrayOf(id))
        changed()
    }

    /**
     * A message as the server has it: a sent message of the user gets its seq and seen status; a reply of the team
     * is added. A reply read here keeps its local read time until the server knows it.
     */
    @Synchronized
    fun upsert(json: JSONObject, mediaPath: String?): Boolean {
        val id = json.getString("id")
        val fromTeam = json.getString("sender") == "admin"
        val serverSeen = json.text("seenAt")?.let { Instant.parse(it).toEpochMilli() }
        val v = ContentValues().apply {
            put("seq", json.getInt("seq"))
            put("state", FeedbackMessage.State.SENT.name)
            if (serverSeen != null || !fromTeam) put("seen_at", serverSeen)
            json.text("adminName")?.let { put("admin_name", it) }
            if (mediaPath != null) put("media_path", mediaPath)
        }
        val db = writableDatabase
        val updated = db.update("messages", v, "id = ?", arrayOf(id))
        if (updated == 0) {
            v.put("id", id)
            v.put("from_team", if (fromTeam) 1 else 0)
            v.put("kind", json.getString("kind"))
            v.put("text", json.text("text"))
            v.put("media_type", json.text("mediaType"))
            if (!json.isNull("durationMs")) v.put("duration_ms", json.getLong("durationMs"))
            if (!json.isNull("lat")) v.put("lat", json.getDouble("lat"))
            if (!json.isNull("lon")) v.put("lon", json.getDouble("lon"))
            if (!json.isNull("accuracy")) v.put("accuracy", json.getDouble("accuracy"))
            v.put("created_at", Instant.parse(json.getString("createdAt")).toEpochMilli())
            db.insert("messages", null, v)
        }
        changed()
        return updated == 0
    }

    @Synchronized
    fun setMedia(id: String, path: String) {
        writableDatabase.update("messages", ContentValues().apply { put("media_path", path) }, "id = ?", arrayOf(id))
        changed()
    }

    /** The replies up to [upTo] were shown in the open panel; the server is told with the next sync. */
    @Synchronized
    fun markRead(upTo: Int) {
        writableDatabase.execSQL(
            "UPDATE messages SET seen_at = ? WHERE from_team = 1 AND seen_at IS NULL AND seq <= ?",
            arrayOf<Any>(System.currentTimeMillis(), upTo),
        )
        prefs.edit().putInt(KEY_READ_UP_TO, maxOf(upTo, pendingReadUpTo() ?: 0)).apply()
        changed()
    }

    /** The team has seen the user's messages up to [upTo]: their ticks turn blue. */
    @Synchronized
    fun markSeenByTeam(upTo: Int) {
        val updated = writableDatabase.compileStatement(
            "UPDATE messages SET seen_at = ? WHERE from_team = 0 AND seen_at IS NULL AND seq <= ?",
        ).use {
            it.bindLong(1, System.currentTimeMillis())
            it.bindLong(2, upTo.toLong())
            it.executeUpdateDelete()
        }
        if (updated > 0) changed()
    }

    /** "Read up to" not told to the server yet. */
    fun pendingReadUpTo(): Int? = prefs.getInt(KEY_READ_UP_TO, 0).takeIf { it > 0 }

    fun readSent(upTo: Int) {
        if (prefs.getInt(KEY_READ_UP_TO, 0) <= upTo) prefs.edit().remove(KEY_READ_UP_TO).apply()
    }

    private fun changed() {
        val unread = FeedbackRules.unread(all())
        unreadLive.postValue(unread)
        version.postValue((version.value ?: 0) + 1)
    }

    private fun read(c: Cursor): FeedbackMessage {
        fun str(name: String) = c.getColumnIndexOrThrow(name).let { if (c.isNull(it)) null else c.getString(it) }
        fun long(name: String) = c.getColumnIndexOrThrow(name).let { if (c.isNull(it)) null else c.getLong(it) }
        fun double(name: String) = c.getColumnIndexOrThrow(name).let { if (c.isNull(it)) null else c.getDouble(it) }
        return FeedbackMessage(
            id = str("id")!!,
            seq = long("seq")?.toInt(),
            fromTeam = long("from_team") == 1L,
            kind = FeedbackMessage.Kind.of(str("kind")!!),
            text = str("text"),
            mediaPath = str("media_path"),
            mediaType = str("media_type"),
            durationMs = long("duration_ms"),
            lat = double("lat"),
            lon = double("lon"),
            accuracy = double("accuracy")?.toFloat(),
            createdAtMs = long("created_at")!!,
            seenAtMs = long("seen_at"),
            state = FeedbackMessage.State.valueOf(str("state")!!),
            adminName = str("admin_name"),
        )
    }

    companion object {
        private const val KEY_OWNER = "owner"
        private const val KEY_READ_UP_TO = "read_up_to"
        private const val KEY_FETCHED = "fetched_up_to"

        @Volatile
        private var instance: FeedbackStore? = null

        /** Replies not read, for the badge on the chat button. */
        private val unreadLive = MutableLiveData<Int>()

        /** Changes of the chat, for the open panel. */
        private val version = MutableLiveData(0)

        @JvmStatic
        fun get(context: Context): FeedbackStore = instance ?: synchronized(this) {
            instance ?: FeedbackStore(context.applicationContext).also { instance = it }
        }

        @JvmStatic
        fun unread(context: Context): LiveData<Int> {
            if (unreadLive.value == null) {
                val store = get(context)
                Thread { unreadLive.postValue(FeedbackRules.unread(store.all())) }.start()
            }
            return unreadLive
        }

        fun changes(): LiveData<Int> = version

        private fun JSONObject.text(key: String): String? = if (isNull(key)) null else optString(key).ifEmpty { null }
    }
}
