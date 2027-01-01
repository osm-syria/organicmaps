package app.organicmaps.syria.update

import android.app.Activity
import android.content.Context
import android.os.Build
import app.organicmaps.BuildConfig

/**
 * Tells users about a new app version. An app installed from Google Play uses Play's in-app update (the Google
 * build only, [PlayInAppUpdate]); any other install (Huawei build, APK from the website, development builds) reads
 * the latest release from our server ([ServerUpdateCheck]) and downloads its APK itself where the build may open
 * the installer ([ApkUpdate]), or in the browser. Map data is not touched: maps update on their own.
 */
object AppUpdates {
    private const val PLAY_STORE = "com.android.vending"
    private const val PREFS = "syria_app_update"
    private const val KEY_STARTED_FROM = "started_from_code"

    @Volatile
    private var fromPlay: Boolean? = null

    /** Once the map is ready: looks for a new version, at most every few hours. */
    @JvmStatic
    fun check(activity: Activity) {
        showUpdated(activity)
        if (installedFromPlay(activity) && PlayInAppUpdate.check(activity)) return
        // The dot on the map shows at once for a version found before.
        UpdateStatus.load(activity)
        ApkUpdate.restore(activity)
        ServerUpdateCheck.check(activity)
    }

    /**
     * The version line in About and "Download and update" in "what's new": the APK from our website, or Play's
     * own update.
     */
    @JvmStatic
    fun install(activity: Activity, update: UpdateStatus.Update) {
        markStarted(activity)
        val url = update.apkUrl
        when {
            url == null -> PlayInAppUpdate.startUpdate(activity)
            ApkUpdate.supported(activity) -> ApkUpdate.start(activity, update)
            else -> ServerUpdateCheck.download(activity, url)
        }
    }

    /** On every resume: an update Play downloaded in the background, or our APK, is offered for install. */
    @JvmStatic
    fun onResume(activity: Activity) {
        if (installedFromPlay(activity)) PlayInAppUpdate.onResume(activity) else ApkUpdate.onResume(activity)
    }

    /** "Restart" (Play) or "Install" (APK) on the bar on the map and in About, once the update is downloaded. */
    @JvmStatic
    fun completeUpdate(activity: Activity) {
        markStarted(activity)
        if (installedFromPlay(activity)) PlayInAppUpdate.completeUpdate() else ApkUpdate.install(activity)
    }

    /** Whether the downloaded update installs with a restart (Play) rather than Android's installer (APK). */
    @JvmStatic
    fun restartsToInstall(context: Context): Boolean = installedFromPlay(context)

    internal fun installedFromPlay(context: Context): Boolean {
        val known = fromPlay
        if (known != null) return known
        return (findInstaller(context) || PlayInAppUpdate.simulated(context)).also { fromPlay = it }
    }

    /** Remembers the running version, so the next start can tell that the update was installed. */
    private fun markStarted(context: Context) {
        prefs(context).edit().putLong(KEY_STARTED_FROM, BuildConfig.VERSION_CODE.toLong()).apply()
    }

    /** Once after an update started in the app: "Updated to <version>". */
    private fun showUpdated(activity: Activity) {
        val prefs = prefs(activity)
        val from = prefs.getLong(KEY_STARTED_FROM, 0)
        if (from == 0L || BuildConfig.VERSION_CODE <= from) return
        prefs.edit().remove(KEY_STARTED_FROM).apply()
        UpdateBar.showUpdated(activity)
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun findInstaller(context: Context): Boolean {
        val installer = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getInstallerPackageName(context.packageName)
            }
        } catch (e: Exception) {
            null
        }
        return installer == PLAY_STORE
    }
}
