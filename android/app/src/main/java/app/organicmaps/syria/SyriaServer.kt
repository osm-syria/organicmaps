package app.organicmaps.syria

import android.app.Activity
import android.content.Context
import android.net.Uri
import app.organicmaps.BuildConfig
import app.organicmaps.sdk.OrganicMaps
import app.organicmaps.syria.abroad.OwnMaps
import app.organicmaps.syria.tracking.ActivityTrackingService
import app.organicmaps.syria.tracking.LiveLocationService
import java.io.File

/**
 * The Syria Organic Maps server the app talks to: tracking API and map files. Public builds (Google Play, APK)
 * always use organicmaps.openstreetmap.sy; development builds (BuildConfig.SYRIA_DEV_SETTINGS) can switch to the
 * local server in Settings. The choice is read once at start: switching signs out and restarts the app.
 */
object SyriaServer {
    const val PRODUCTION = "production"
    const val LOCAL = "local"
    private const val APPS_URL_FILE = "apps-url"

    @Volatile
    private var current = PRODUCTION

    /** Debug builds: where to read app releases instead, from the file `apps-url` in the app's files (for tests). */
    @Volatile
    private var appsOverride: String? = null

    /** Whether Settings offers the choice (development builds only). */
    @JvmStatic
    val isSelectable: Boolean
        get() = BuildConfig.SYRIA_DEV_SETTINGS

    /** Reads the choice and points the map downloader at that server. Call before the core starts. */
    @JvmStatic
    fun init(context: Context) {
        current = if (isSelectable) SyriaPrefs.server(context) ?: LOCAL else PRODUCTION
        if (BuildConfig.DEBUG) {
            appsOverride =
                File(context.filesDir, APPS_URL_FILE).takeIf { it.exists() }?.readText()?.trim()
        }
        // Our server for Syria and the neighbours, the Organic Maps servers for the other countries.
        OrganicMaps.nativeSetDefaultUrls(OwnMaps.serversJson(mapsUrl()))
    }

    @JvmStatic
    fun current(): String = current

    val apiUrl: String
        get() = (if (current == LOCAL) BuildConfig.SYRIA_LOCAL_API_URL else BuildConfig.SYRIA_API_URL).trimEnd('/')

    /** Latest app release for [app.organicmaps.syria.update.ServerUpdateCheck]: on the website, or the local map server. */
    val appVersionUrl: String
        get() = appsUrl() + "version.json"

    /** What is new in each published version, for [app.organicmaps.syria.update.UpdateStatus]. */
    val appHistoryUrl: String
        get() = appsUrl() + "version_history.json"

    /** The newest map data version we publish, for [app.organicmaps.syria.update.MapUpdateNotice]. */
    val mapsDataVersionUrl: String
        get() = mapsUrl() + "data_version.json"

    private fun appsUrl(): String = appsOverride
        ?: ((if (current == LOCAL) BuildConfig.SYRIA_LOCAL_MAPS_URL else BuildConfig.SYRIA_WEBSITE_URL) + "apps/")

    private fun mapsUrl(): String = if (current ==
        LOCAL
    ) {
        BuildConfig.SYRIA_LOCAL_MAPS_URL
    } else {
        BuildConfig.SYRIA_MAPS_URL
    }

    /** Host shown in Settings next to each choice. */
    @JvmStatic
    fun host(server: String): String =
        Uri.parse(if (server == LOCAL) BuildConfig.SYRIA_LOCAL_API_URL else BuildConfig.SYRIA_API_URL).host.orEmpty()

    /**
     * Switches to the other server: the account belongs to the server it was created on, so the user is signed
     * out (unsynced recordings stay on the phone and go to the new server once signed in there), then the app
     * restarts so the map downloader uses the new server too. Refused (false) while a recording runs.
     */
    @JvmStatic
    fun switchTo(activity: Activity, server: String): Boolean {
        if (server == current) return true
        if (ActivityTrackingService.isActive()) return false
        LiveLocationService.disable(activity)
        SyriaPrefs.switchServer(activity, server)
        SyriaLocale.restart(activity)
        return true
    }
}
