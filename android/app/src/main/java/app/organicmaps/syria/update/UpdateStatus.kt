package app.organicmaps.syria.update

import android.content.Context
import android.content.SharedPreferences
import android.os.Looper
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import app.organicmaps.BuildConfig
import app.organicmaps.syria.SyriaLocale
import app.organicmaps.syria.SyriaServer
import app.organicmaps.syria.SyriaVersionHistory
import java.util.concurrent.Executors
import org.json.JSONException

/**
 * The newer app version, if one is out: About highlights it, and the logo button on the map has a dot until its
 * "what's new" was opened (always for a required update). APK installs learn it from our website
 * (`apps/version.json`); Play installs from Play only, so they are never offered the APK. What is new in each
 * version comes from `apps/version_history.json` on the website, published with the release.
 */
object UpdateStatus {
    /**
     * A newer version; [apkUrl] is null when Play installs it. [apkSize] (0: unknown) and [apkSha256] (empty:
     * unknown) check the downloaded APK.
     */
    data class Update(
        val code: Long,
        val name: String,
        val required: Boolean,
        val apkUrl: String?,
        val apkSize: Long = 0,
        val apkSha256: String = "",
    )

    /**
     * The download and install of the new version (Play's in-app update, or the APK from our website downloaded by
     * [ApkUpdate]), shown on the version line in About and by the bar on the map.
     */
    sealed interface Install {
        /** Nothing downloaded: a tap on the version line starts the update. */
        data object Idle : Install

        /** [done] of [total] bytes; [total] is 0 until the size is known. */
        data class Downloading(val done: Long = 0, val total: Long = 0) : Install {
            val percent: Int? get() = UpdateRules.percent(done, total)
        }

        /** Downloaded: a restart (Play) or Android's installer (APK) installs it. */
        data object Ready : Install

        /** After "Restart": Play installs the update, then opens the app again. */
        data object Installing : Install

        /** The download or install stopped, or the user [canceled] it: a tap on the version line tries again. */
        data class Failed(val canceled: Boolean = false) : Install
    }

    private const val PREFS = "syria_update_status"
    private const val KEY_RELEASE = "release"
    private const val KEY_HISTORY = "history"
    private const val KEY_FETCHED_AT = "fetched_at"
    private const val KEY_SEEN_CODE = "seen_code"
    private const val MAX_AGE_MS = 3600_000L

    private val executor = Executors.newSingleThreadExecutor()
    private val update = MutableLiveData<Update?>()
    private val dot = MutableLiveData(false)
    private val install = MutableLiveData<Install>(Install.Idle)

    // Only touched on the executor.
    private var playUpdate: Update? = null

    @JvmStatic
    fun update(): LiveData<Update?> = update

    @JvmStatic
    fun dot(): LiveData<Boolean> = dot

    @JvmStatic
    fun install(): LiveData<Install> = install

    /**
     * From [PlayInAppUpdate] and [ApkUpdate], on any thread. At once on the main thread, so a step is not lost
     * behind the next one (the bar says so when a download stops).
     */
    internal fun onInstall(state: Install) {
        if (Looper.myLooper() == Looper.getMainLooper()) install.value = state else install.postValue(state)
    }

    /** Shows the last known release of an APK install, without asking the website. */
    @JvmStatic
    fun load(context: Context) {
        val app = context.applicationContext
        executor.execute { publish(app) }
    }

    /** Shows the last known release, then asks again when it is older than an hour. Called when About opens. */
    @JvmStatic
    fun refresh(context: Context) {
        val app = context.applicationContext
        if (AppUpdates.installedFromPlay(app)) {
            PlayInAppUpdate.availableUpdate(app) { code, required -> onPlay(app, code, required) }
            return
        }
        executor.execute {
            publish(app)
            if (System.currentTimeMillis() - prefs(app).getLong(KEY_FETCHED_AT, 0) >= MAX_AGE_MS) {
                ServerUpdateCheck.get(SyriaServer.appVersionUrl)?.let { store(app, it) }
            }
        }
    }

    /** The release [ServerUpdateCheck] read from the website. */
    internal fun onServerRelease(context: Context, text: String) {
        val app = context.applicationContext
        executor.execute { store(app, text) }
    }

    /** What Play offers: its version code, or null for none. */
    internal fun onPlay(context: Context, code: Long?, required: Boolean) {
        val app = context.applicationContext
        executor.execute {
            playUpdate = code?.takeIf { it > BuildConfig.VERSION_CODE }?.let {
                Update(it, UpdateRules.versionName(it), required, null)
            }
            publish(app)
        }
    }

    /** About or "what's new" was opened for [update]: the dot hides until the next version. */
    fun markSeen(context: Context, update: Update) {
        val app = context.applicationContext
        executor.execute {
            prefs(app).edit().putLong(KEY_SEEN_CODE, update.code).apply()
            publish(app)
        }
    }

    /**
     * What is new in each version after the installed one up to [update], newest first, in the UI language of
     * [context]. Without its entry in the published history, the newest version shows the notes of version.json.
     */
    fun newerVersions(context: Context, update: Update): List<SyriaVersionHistory.Version> {
        val prefs = prefs(context)
        val language = SyriaLocale.currentLanguage(context)
        val installed = SyriaVersionHistory.coreVersion(BuildConfig.VERSION_NAME)
        val newer = UpdateRules.newerVersions(history(prefs, update.name, language), installed, update.name)
        if (newer.any { it.name == update.name }) return newer
        val notes = prefs.getString(KEY_RELEASE, null)?.let { ServerUpdateCheck.parse(it, language) }
            ?.takeIf { it.code == update.code }?.notes.orEmpty()
            .lines().map { it.trim().removePrefix("•").trim() }.filter { it.isNotEmpty() }
        return listOf(SyriaVersionHistory.version(update.name, notes)) + newer
    }

    private fun store(context: Context, text: String) {
        prefs(context).edit().putString(KEY_RELEASE, text).putLong(KEY_FETCHED_AT, System.currentTimeMillis()).apply()
        publish(context)
    }

    /** On the executor: posts the newer version and the dot, and fetches its notes when they are not here yet. */
    private fun publish(context: Context) {
        val prefs = prefs(context)
        val value = if (AppUpdates.installedFromPlay(context)) playUpdate else serverUpdate(prefs)
        update.postValue(value)
        dot.postValue(UpdateRules.showDot(value?.code, value?.required == true, prefs.getLong(KEY_SEEN_CODE, 0)))
        if (value != null && history(prefs, value.name, "en").none { it.name == value.name }) {
            ServerUpdateCheck.get(SyriaServer.appHistoryUrl)?.let { prefs.edit().putString(KEY_HISTORY, it).apply() }
        }
    }

    private fun serverUpdate(prefs: SharedPreferences): Update? {
        val text = prefs.getString(KEY_RELEASE, null) ?: return null
        // Only the code, name and link are used here: the notes are read in the UI language when shown.
        val release = ServerUpdateCheck.parse(text, "en") ?: return null
        val installed = BuildConfig.VERSION_CODE.toLong()
        if (!UpdateRules.isNewer(release, installed)) return null
        return update(release, installed)
    }

    /** The APK [release] from our website for the build of version code [installed]. */
    internal fun update(release: UpdateRules.Release, installed: Long) = Update(
        release.code,
        release.name,
        UpdateRules.isRequired(release, installed),
        release.url,
        release.size,
        release.sha256,
    )

    /** The published history; an entry without a version (not expected there) is taken as [latest]. */
    private fun history(prefs: SharedPreferences, latest: String, language: String): List<SyriaVersionHistory.Version> {
        val text = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return try {
            SyriaVersionHistory.parse(text, latest, language)
        } catch (e: JSONException) {
            emptyList()
        } catch (e: IllegalArgumentException) {
            emptyList()
        }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
