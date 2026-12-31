package app.organicmaps.syria.update

import android.app.Activity
import android.content.Context
import android.os.Build

/**
 * Tells users about a new app version. An app installed from Google Play uses Play's in-app update (the Google
 * build only, [PlayInAppUpdate]); any other install (Huawei build, APK from the website, development builds) reads
 * the latest release from our server ([ServerUpdateCheck]). Map data is not touched: maps update on their own.
 */
object AppUpdates {
    private const val PLAY_STORE = "com.android.vending"

    @Volatile
    private var fromPlay: Boolean? = null

    /** Once the map is ready: looks for a new version, at most every few hours. */
    @JvmStatic
    fun check(activity: Activity) {
        if (installedFromPlay(activity) && PlayInAppUpdate.check(activity)) return
        // The dot on the map shows at once for a version found before.
        UpdateStatus.load(activity)
        ServerUpdateCheck.check(activity)
    }

    /**
     * The version line in About and "Download and update" in "what's new": the APK from our website, or Play's
     * own update.
     */
    @JvmStatic
    fun install(activity: Activity, update: UpdateStatus.Update) {
        val url = update.apkUrl
        if (url == null) PlayInAppUpdate.startUpdate(activity) else ServerUpdateCheck.download(activity, url)
    }

    /** On every resume: an update Play downloaded in the background is offered for install. */
    @JvmStatic
    fun onResume(activity: Activity) {
        if (installedFromPlay(activity)) PlayInAppUpdate.onResume(activity)
    }

    /** "Restart" on the bar on the map: Play installs the downloaded update. */
    @JvmStatic
    fun completeUpdate() = PlayInAppUpdate.completeUpdate()

    internal fun installedFromPlay(context: Context): Boolean {
        val known = fromPlay
        if (known != null) return known
        return (findInstaller(context) || PlayInAppUpdate.simulated(context)).also { fromPlay = it }
    }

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
