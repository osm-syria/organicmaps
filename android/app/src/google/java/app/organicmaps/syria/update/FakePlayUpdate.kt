package app.organicmaps.syria.update

import android.content.Context
import android.os.Handler
import android.os.Looper
import app.organicmaps.BuildConfig
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.testing.FakeAppUpdateManager
import com.google.android.play.core.install.model.AppUpdateType
import java.io.File

/**
 * Debug builds only: Play's [FakeAppUpdateManager] instead of Play, to see the update on an emulator. Switched on
 * by a file in the app's files, `fake-play-update`, containing "flexible", "required", "fail" (the download
 * fails half-way), "cancel" (the user cancels it half-way) or "install-fail" (the install after "Restart" fails):
 * `adb shell run-as <package> sh -c 'echo flexible > files/fake-play-update'`.
 * Play's sheet is accepted at once, then the download takes about 15 s; its size is unknown for the first 1.5 s.
 */
internal object FakePlayUpdate {
    private const val FLAG = "fake-play-update"
    private const val REQUIRED_PRIORITY = 5
    private const val TOTAL_BYTES = 30_000_000L
    private const val STEPS = 10
    private const val STOP_STEP = 5
    private const val STEP_MS = 1500L
    private const val INSTALL_MS = 4000L

    /** The fake made for the emulator; tests bring their own, which this leaves alone. */
    private var simulated: FakeAppUpdateManager? = null
    private var mode = ""

    fun enabled(context: Context): Boolean = BuildConfig.DEBUG && File(context.filesDir, FLAG).exists()

    /** The fake offers the next version code; null when not switched on. */
    fun manager(context: Context): AppUpdateManager? {
        if (!enabled(context)) return null
        mode = File(context.filesDir, FLAG).readText().trim()
        val required = mode == "required"
        return FakeAppUpdateManager(context.applicationContext).also { simulated = it }.apply {
            val type = if (required) AppUpdateType.IMMEDIATE else AppUpdateType.FLEXIBLE
            setUpdateAvailable(BuildConfig.VERSION_CODE + 1, type)
            if (required) setUpdatePriority(REQUIRED_PRIORITY)
        }
    }

    fun onFlowStarted(manager: AppUpdateManager, type: Int) {
        val fake = simulated?.takeIf { it === manager } ?: return
        fake.userAcceptsUpdate()
        if (type == AppUpdateType.IMMEDIATE) return
        fake.downloadStarts()
        val handler = Handler(Looper.getMainLooper())
        for (step in 1..STEPS) {
            handler.postDelayed({
                when {
                    step == STOP_STEP && mode == "fail" -> fake.downloadFails()

                    step == STOP_STEP && mode == "cancel" -> fake.userCancelsDownload()

                    step > STOP_STEP && (mode == "fail" || mode == "cancel") -> Unit

                    else -> {
                        fake.setTotalBytesToDownload(TOTAL_BYTES)
                        fake.setBytesDownloaded(TOTAL_BYTES * (step - 1) / (STEPS - 1))
                        if (step == STEPS) fake.downloadCompletes()
                    }
                }
            }, STEP_MS * step)
        }
    }

    /** "Restart": Play would install and restart the app; the fake shows "Installing" for a few seconds. */
    fun onComplete(manager: AppUpdateManager) {
        val fake = simulated?.takeIf { it === manager } ?: return
        Handler(Looper.getMainLooper()).postDelayed({
            if (mode == "install-fail") fake.installFails() else fake.installCompletes()
        }, INSTALL_MS)
    }
}
