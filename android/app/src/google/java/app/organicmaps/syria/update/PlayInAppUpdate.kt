package app.organicmaps.syria.update

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.VisibleForTesting
import app.organicmaps.sdk.util.log.Logger
import app.organicmaps.util.Utils
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallState
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability

/**
 * Google Play's in-app update for an app installed from Play. At start Play is only asked: a newer version shows
 * the dot on the map and the line in About, and the user starts the update from that line. The download runs in
 * the background with its progress on the line; once it is done, the bar on the map offers the restart. A release
 * published with update priority 4 or 5 in Play Console keeps the full-screen update at start, which must be
 * completed before using the app.
 */
object PlayInAppUpdate {
    private const val REQUEST_CODE = 0x5359
    private const val IMMEDIATE_PRIORITY = 4
    private const val PLAY_STORE = "com.android.vending"
    private const val TAG = "SyriaPlayUpdate"

    private var checkedThisRun = false
    private var manager: AppUpdateManager? = null
    private var listening = false

    private val installListener = InstallStateUpdatedListener { state -> UpdateStatus.onInstall(install(state)) }

    /** Asks Play once per app start; falls back to our server if Play cannot answer. */
    fun check(activity: Activity): Boolean {
        if (checkedThisRun) return true
        checkedThisRun = true
        val manager = manager(activity)
        manager.appUpdateInfo
            .addOnSuccessListener { info ->
                UpdateStatus.onPlay(activity, offered(info), isRequired(info))
                // A download started before (this run or the last one) goes on showing its progress.
                listen(manager)
                UpdateStatus.onInstall(install(info))
                if (activity.isFinishing || activity.isDestroyed) return@addOnSuccessListener
                if (info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE && isRequired(info) &&
                    info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)
                ) {
                    start(activity, manager, info, AppUpdateType.IMMEDIATE)
                }
            }
            .addOnFailureListener { ServerUpdateCheck.check(activity) }
        return true
    }

    fun onResume(activity: Activity) {
        val manager = manager ?: return
        manager.appUpdateInfo.addOnSuccessListener { info ->
            UpdateStatus.onInstall(install(info))
            if (activity.isFinishing || activity.isDestroyed) return@addOnSuccessListener
            // A required update that was left half-way continues.
            if (info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS) {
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

    /** The version line in About: Play's update, or the app's Play Store page when Play cannot start it. */
    fun startUpdate(activity: Activity) {
        val manager = manager(activity)
        manager.appUpdateInfo
            .addOnSuccessListener { info ->
                if (activity.isFinishing || activity.isDestroyed) return@addOnSuccessListener
                when {
                    info.installStatus() == InstallStatus.DOWNLOADED -> completeUpdate()

                    info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE &&
                        info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE) && !isRequired(info) -> {
                        listen(manager)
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

    /**
     * "Restart" on the bar: Play installs the downloaded version and starts the app again. "Installing" shows at once,
     * so nothing offers the update again meanwhile.
     */
    fun completeUpdate() {
        val manager = manager ?: return
        UpdateStatus.onInstall(UpdateStatus.Install.Installing)
        manager.completeUpdate().addOnFailureListener { e ->
            Logger.w(TAG, "Play could not install the update", e)
            UpdateStatus.onInstall(UpdateStatus.Install.Failed())
        }
        FakePlayUpdate.onComplete(manager)
    }

    /** A debug build switched to Play's fake update (see [FakePlayUpdate]) behaves as a Play install. */
    fun simulated(context: Context): Boolean = FakePlayUpdate.enabled(context)

    /** The state of a download from what Play reports when asked. */
    @VisibleForTesting
    internal fun install(info: AppUpdateInfo): UpdateStatus.Install =
        install(info.installStatus(), info.bytesDownloaded(), info.totalBytesToDownload())

    /** The state of a download from Play's progress events. */
    @VisibleForTesting
    internal fun install(state: InstallState): UpdateStatus.Install =
        install(state.installStatus(), state.bytesDownloaded(), state.totalBytesToDownload())

    /** Every state Play reports, see Syria/screenshots/update-progress/INVESTIGATION.md. */
    @VisibleForTesting
    internal fun install(status: Int, done: Long, total: Long): UpdateStatus.Install = when (status) {
        // Accepted, waiting for the network: no size yet.
        InstallStatus.PENDING -> UpdateStatus.Install.Downloading()

        InstallStatus.DOWNLOADING -> UpdateStatus.Install.Downloading(done, total)

        InstallStatus.DOWNLOADED -> UpdateStatus.Install.Ready

        InstallStatus.INSTALLING -> UpdateStatus.Install.Installing

        InstallStatus.FAILED -> UpdateStatus.Install.Failed()

        InstallStatus.CANCELED -> UpdateStatus.Install.Failed(canceled = true)

        // Nothing started, installed, or Play needs the user again: the line offers the update.
        else -> UpdateStatus.Install.Idle
    }

    private fun offered(info: AppUpdateInfo): Long? {
        if (info.updateAvailability() != UpdateAvailability.UPDATE_AVAILABLE) return null
        return info.availableVersionCode().toLong()
    }

    private fun isRequired(info: AppUpdateInfo): Boolean = info.updatePriority() >= IMMEDIATE_PRIORITY

    private fun listen(manager: AppUpdateManager) {
        if (listening) return
        listening = true
        manager.registerListener(installListener)
    }

    private fun openStore(activity: Activity) {
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${activity.packageName}"))
        try {
            activity.startActivity(market.setPackage(PLAY_STORE))
        } catch (e: ActivityNotFoundException) {
            Logger.w(TAG, "No Play Store app, opening its web page", e)
            Utils.openUrl(activity, "https://play.google.com/store/apps/details?id=${activity.packageName}")
        }
    }

    private fun manager(context: Context): AppUpdateManager = manager ?: (
        FakePlayUpdate.manager(context) ?: AppUpdateManagerFactory.create(context.applicationContext)
        ).also { manager = it }

    /** For tests: Play's fake manager, and a new app start. */
    @VisibleForTesting
    internal fun reset(manager: AppUpdateManager?) {
        this.manager?.unregisterListener(installListener)
        this.manager = manager
        checkedThisRun = false
        listening = false
    }

    private fun start(activity: Activity, manager: AppUpdateManager, info: AppUpdateInfo, type: Int) {
        manager.startUpdateFlowForResult(info, activity, AppUpdateOptions.defaultOptions(type), REQUEST_CODE)
        FakePlayUpdate.onFlowStarted(manager, type)
    }
}
