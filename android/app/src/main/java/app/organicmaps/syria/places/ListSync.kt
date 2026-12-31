package app.organicmaps.syria.places

import android.content.Context
import androidx.annotation.WorkerThread
import androidx.core.util.AtomicFile
import app.organicmaps.R
import app.organicmaps.sdk.bookmarks.data.BookmarkManager
import app.organicmaps.sdk.util.log.Logger
import app.organicmaps.syria.ApiClient
import app.organicmaps.syria.ApiException
import app.organicmaps.syria.SyriaPrefs
import app.organicmaps.syria.places.ListSyncPlan.Action
import app.organicmaps.syria.roads.RoadReportMarks
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.security.MessageDigest
import org.json.JSONObject

/**
 * Keeps the bookmark lists (their KML files, with bookmarks and tracks) the same on all the devices of a phone
 * account, through the server. Lists are named by their file, which stays when a list is renamed; a list changed
 * here goes up, a list changed on another device comes down and is reloaded in place, as the iOS iCloud sync of
 * Organic Maps does. [ListSyncPlan] decides what to do with each list. The "Incoming locations" list stays on
 * each device.
 */
object ListSync {
    private const val TAG = "SyriaListSync"
    private const val STATE_FILE = "syria_list_sync.json"
    private const val PART_SUFFIX = ".part"
    private const val MAX_BYTES = 10 * 1024 * 1024
    private const val LOAD_WAIT_MS = 15_000L
    private const val SAVE_SETTLE_MS = 2_000L
    private const val POLL_MS = 250L

    private class LocalFile(val file: File, val text: String, val info: ListSyncPlan.Local)

    private class RemoteList(val info: ListSyncPlan.Remote, val modifiedByName: String?)

    /** The lists as one pass found them, here and on the server, and what this device last synced. */
    private class Pass(
        val context: Context,
        val dir: File,
        val local: Map<String, LocalFile>,
        val remote: Map<String, RemoteList>,
        val state: State,
    )

    /** What this device last synced, per account: another account starts afresh. */
    private class State(val userId: String, val lists: MutableMap<String, ListSyncPlan.Synced>) {
        fun toJson(): JSONObject {
            val json = JSONObject()
            lists.forEach { (name, s) ->
                json.put(name, JSONObject().put("hash", s.hash ?: JSONObject.NULL).put("version", s.version))
            }
            return JSONObject().put("userId", userId).put("lists", json)
        }
    }

    /** One pass over all the lists. Throws IOException when the server cannot be reached. */
    @WorkerThread
    @Synchronized
    fun run(context: Context) {
        val userId = SyriaPrefs.userId(context) ?: return
        val dir = File(CoreAccess.onMain { BookmarkManager.getBookmarksDirectory() })
        // The incoming list and the road reports are never uploaded. They are looked up after the scan, so a file
        // they get in between is left out too; without a file (the core does not save while the bookmarks screen is
        // open) they are not on disk.
        val files = scan(dir)
        val excluded = CoreAccess.onMain {
            listOfNotNull(IncomingPlaces.currentListFile(context), RoadReportMarks.currentListFile(context))
        }.map { File(it).name }.toSet()
        val stateFile = AtomicFile(File(context.filesDir, STATE_FILE))
        val state = loadState(stateFile, userId)
        val local = files.filterKeys { it !in excluded }
        val pass = Pass(context, dir, local = local, remote = fetchRemote(context), state = state)

        var downloaded = false
        val names = (pass.local.keys + pass.remote.keys + state.lists.keys).filter { it !in excluded }
        for (name in names.sorted()) {
            val action =
                ListSyncPlan.plan(pass.local[name]?.info, state.lists[name], pass.remote[name]?.info) ?: continue
            try {
                downloaded = pass.execute(name, action) || downloaded
            } catch (e: ApiException) {
                // Another device was quicker (409) or the list is too large (413): the next pass looks again.
                if (e.status != HttpURLConnection.HTTP_CONFLICT && e.status != HTTP_PAYLOAD_TOO_LARGE) throw e
                Logger.w(TAG, "List $name not synced: HTTP ${e.status}")
            }
            saveState(stateFile, state)
        }
        if (downloaded) adoptDownloads(dir, state, stateFile)
        SyriaPrefs.setListsSyncedAt(context, System.currentTimeMillis())
    }

    /** Returns true when a file was written here from the server. */
    private fun Pass.execute(name: String, action: Action): Boolean {
        Logger.i(TAG, "$name: $action")
        val file = File(dir, name)
        when (action) {
            is Action.Upload -> {
                val mine = local.getValue(name)
                if (mine.file.length() > MAX_BYTES) return false
                val version = ApiClient.putList(context, name, action.baseVersion, mine.text).getInt("version")
                state.lists[name] = ListSyncPlan.Synced(mine.info.hash, version)
            }

            is Action.DeleteRemote -> {
                ApiClient.deleteList(context, name, action.baseVersion)
                state.lists.remove(name)
            }

            is Action.Download -> {
                val res = ApiClient.listKml(context, name)
                writeAndLoad(file, res.getString("kml"))
                state.lists[name] = ListSyncPlan.Synced(null, res.getInt("version"))
                return true
            }

            Action.DeleteLocal -> {
                CoreAccess.onMain {
                    val id = BookmarkManager.getCategoryByFileName(file.path)
                    if (id == BookmarkManager.INVALID_CATEGORY_ID) {
                        file.delete()
                    } else {
                        BookmarkManager.INSTANCE.deleteCategory(id)
                    }
                }
                state.lists.remove(name)
            }

            is Action.KeepBoth -> {
                val mine = local.getValue(name)
                if (mine.file.length() > MAX_BYTES) return false
                // The other device's version becomes a new list here, named after that device; it goes up as a new
                // list in the next pass. Then this device's version replaces it on the server.
                val theirs = ApiClient.listKml(context, name).getString("kml")
                val device = remote[name]?.modifiedByName ?: context.getString(R.string.syria_send_devices_unknown)
                val taken = (dir.list()?.toSet() ?: emptySet()) + remote.keys
                val copy = File(dir, ListSyncPlan.copyFileName(name, device, taken))
                val title = ListSyncPlan.listName(theirs) ?: name.removeSuffix(".kml")
                writeAndLoad(
                    copy,
                    ListSyncPlan.renameList(theirs, context.getString(R.string.syria_list_copy_name, title, device)),
                )
                val version = ApiClient.putList(context, name, action.remoteVersion, mine.text).getInt("version")
                state.lists[name] = ListSyncPlan.Synced(mine.info.hash, version)
                return true
            }

            is Action.Adopt -> state.lists[name] = ListSyncPlan.Synced(action.hash, action.version)

            Action.Forget -> state.lists.remove(name)
        }
        return false
    }

    /** Replaces the file in one step (no half-written list is ever read), then the core loads it again. */
    private fun writeAndLoad(file: File, kml: String) {
        val part = File(file.parentFile, file.name + PART_SUFFIX)
        part.writeText(kml)
        if (!part.renameTo(file)) {
            file.delete()
            check(part.renameTo(file)) { "Cannot write ${file.name}" }
        }
        CoreAccess.onMain { BookmarkManager.reloadBookmarksFile(file.path) }
    }

    /**
     * A list that came from the server is saved again by the core when it is new here, so its file differs from
     * the server's text. Once the core is done, the file is taken as the synced version, so it is not sent back.
     */
    private fun adoptDownloads(dir: File, state: State, stateFile: AtomicFile) {
        val deadline = System.currentTimeMillis() + LOAD_WAIT_MS
        while (CoreAccess.onMain { BookmarkManager.INSTANCE.isAsyncBookmarksLoadingInProgress } &&
            System.currentTimeMillis() < deadline
        ) {
            Thread.sleep(POLL_MS)
        }
        Thread.sleep(SAVE_SETTLE_MS)
        // Only lists in the state are looked at, and the incoming list is never there.
        val local = scan(dir)
        for ((name, synced) in state.lists) {
            if (synced.hash != null) continue
            local[name]?.let { state.lists[name] = ListSyncPlan.Synced(it.info.hash, synced.version) }
        }
        saveState(stateFile, state)
    }

    private fun fetchRemote(context: Context): Map<String, RemoteList> {
        val lists = ApiClient.lists(context).getJSONArray("lists")
        return (0 until lists.length()).associate { i ->
            val l = lists.getJSONObject(i)
            val info = ListSyncPlan.Remote(l.getInt("version"), l.getBoolean("deleted"), l.text("sha256"))
            l.getString("fileName") to RemoteList(info, l.text("modifiedByName"))
        }
    }

    private fun scan(dir: File): Map<String, LocalFile> {
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".kml", ignoreCase = true) } ?: return emptyMap()
        return files.associate { file ->
            val text = file.readText()
            file.name to LocalFile(file, text, ListSyncPlan.Local(sha256(text), !ListSyncPlan.hasPlacemarks(text)))
        }
    }

    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun loadState(file: AtomicFile, userId: String): State {
        val json = runCatching { JSONObject(String(file.readFully())) }.getOrNull()
        if (json == null || json.optString("userId") != userId) return State(userId, HashMap())
        val lists = HashMap<String, ListSyncPlan.Synced>()
        val entries = json.getJSONObject("lists")
        for (name in entries.keys()) {
            val e = entries.getJSONObject(name)
            lists[name] = ListSyncPlan.Synced(e.text("hash"), e.getInt("version"))
        }
        return State(userId, lists)
    }

    private fun saveState(file: AtomicFile, state: State) {
        val out = file.startWrite()
        try {
            out.write(state.toJson().toString().toByteArray())
            file.finishWrite(out)
        } catch (e: IOException) {
            file.failWrite(out)
            throw e
        }
    }

    private const val HTTP_PAYLOAD_TOO_LARGE = 413
}
