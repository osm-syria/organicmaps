package app.organicmaps.syria.update

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import app.organicmaps.R
import app.organicmaps.util.Utils
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import java.lang.ref.WeakReference

/**
 * Google Play in-app update for an app installed from Play: Play's own "Update available" sheet, then the download
 * runs in the background and the user is asked to restart once it is ready. A release published with update
 * priority 4 or 5 in Play Console uses the full-screen flow, which must be completed before using the app.
 */
object PlayInAppUpdate {
    private const val REQUEST_CODE = 0x5359
    private const val IMMEDIATE_PRIORITY = 4
    private const val PLAY_STORE = "com.android.vending"

    private var checkedThisRun = false
    private var manager: AppUpdateManager? = null
    private var resumed = WeakReference<Activity>(null)

    private val installListener = InstallStateUpdatedListener { state ->
        if (state.installStatus() == InstallStatus.DOWNLOADED) resumed.get()?.let { askToRestart(it) }
    }

    /** Asks Play once per app start; falls back to our server if Play cannot answer. */
    fun check(activity: Activity): Boolean {
        if (checkedThisRun) return true
        checkedThisRun = true
        val manager = manager(activity)
        manager.appUpdateInfo
            .addOnSuccessListener { info ->
                UpdateStatus.onPlay(activity, offered(info), isRequired(info))
                if (activity.isFinishing || activity.isDestroyed) return@addOnSuccessListener
                when {
                    info.installStatus() == InstallStatus.DOWNLOADED -> askToRestart(activity)

                    info.updateAvailability() != UpdateAvailability.UPDATE_AVAILABLE -> Unit

                    isRequired(info) && info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE) ->
                        start(activity, manager, info, AppUpdateType.IMMEDIATE)

                    info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE) -> {
                        manager.registerListener(installListener)
                        start(activity, manager, info, AppUpdateType.FLEXIBLE)
                    }
                }
            }
            .addOnFailureListener { ServerUpdateCheck.check(activity) }
        return true
    }

    fun onResume(activity: Activity) {
        resumed = WeakReference(activity)
        val manager = manager ?: return
        manager.appUpdateInfo.addOnSuccessListener { info ->
            if (activity.isFinishing || activity.isDestroyed) return@addOnSuccessListener
            when {
                info.installStatus() == InstallStatus.DOWNLOADED -> askToRestart(activity)

                // A required update that was left half-way continues.
                info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS ->
                    start(activity, manager, info, AppUpdateType.IMMEDIATE)
            }
        }
    }

    /** For About: the version code Play offers (null for none, also when Play cannot answer) and if it is required. */
    fun availableUpdate(context: Context, result: (Long?, Boolean) -> Unit) {
        manager(context).appUpdateInfo
            .addOnSuccessListener { info -> result(offered(info), isRequired(info)) }
            .addOnFailureListener { result(null, false) }
    }

    /** "Download and update" in About: Play's update, or the app's Play Store page when Play cannot start it. */
    fun startUpdate(activity: Activity) {
        val manager = manager(activity)
        manager.appUpdateInfo
            .addOnSuccessListener { info ->
                if (activity.isFinishing || activity.isDestroyed) return@addOnSuccessListener
                when {
                    info.installStatus() == InstallStatus.DOWNLOADED -> askToRestart(activity)

                    info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE &&
                        info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE) && !isRequired(info) -> {
                        manager.registerListener(installListener)
                        start(activity, manager, info, AppUpdateType.FLEXIBLE)
                    }

                    info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE &&
                        info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE) ->
                        start(activity, manager, info, AppUpdateType.IMMEDIATE)

                    else -> openStore(activity)
                }
            }
            .addOnFailureListener { openStore(activity) }
    }

    private fun offered(info: AppUpdateInfo): Long? {
        if (info.updateAvailability() != UpdateAvailability.UPDATE_AVAILABLE) return null
        return info.availableVersionCode().toLong()
    }

    private fun isRequired(info: AppUpdateInfo): Boolean = info.updatePriority() >= IMMEDIATE_PRIORITY

    private fun openStore(activity: Activity) {
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${activity.packageName}"))
        try {
            activity.startActivity(market.setPackage(PLAY_STORE))
        } catch (e: ActivityNotFoundException) {
            Utils.openUrl(activity, "https://play.google.com/store/apps/details?id=${activity.packageName}")
        }
    }

    private fun manager(context: Context): AppUpdateManager =
        manager ?: AppUpdateManagerFactory.create(context.applicationContext).also { manager = it }

    private fun start(activity: Activity, manager: AppUpdateManager, info: AppUpdateInfo, type: Int) {
        manager.startUpdateFlowForResult(info, activity, AppUpdateOptions.defaultOptions(type), REQUEST_CODE)
    }

    private fun askToRestart(activity: Activity) {
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.syria_update_downloaded_title)
            .setMessage(R.string.syria_update_downloaded_message)
            .setPositiveButton(R.string.syria_update_restart) { _, _ ->
                manager?.unregisterListener(installListener)
                manager?.completeUpdate()
            }
            .setNegativeButton(R.string.syria_update_later, null)
            .show()
    }
}
