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
 * by a file in the app's files, `fake-play-update`, containing "flexible" or "required":
 * `adb shell run-as <package> sh -c 'echo flexible > files/fake-play-update'`.
 * Play's sheet is accepted at once, then the download takes a few seconds.
 */
internal object FakePlayUpdate {
    private const val FLAG = "fake-play-update"
    private const val REQUIRED_PRIORITY = 5
    private const val TOTAL_BYTES = 30_000_000L
    private const val STEPS = 10
    private const val STEP_MS = 700L

    /** The fake made for the emulator; tests bring their own, which this leaves alone. */
    private var simulated: FakeAppUpdateManager? = null

    fun enabled(context: Context): Boolean = BuildConfig.DEBUG && File(context.filesDir, FLAG).exists()

    /** The fake offers the next version code; null when not switched on. */
    fun manager(context: Context): AppUpdateManager? {
        if (!enabled(context)) return null
        val required = File(context.filesDir, FLAG).readText().trim() == "required"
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
        fake.setTotalBytesToDownload(TOTAL_BYTES)
        val handler = Handler(Looper.getMainLooper())
        for (step in 1..STEPS) {
            handler.postDelayed({
                fake.setBytesDownloaded(TOTAL_BYTES * step / STEPS)
                if (step == STEPS) fake.downloadCompletes()
            }, STEP_MS * step)
        }
    }
}
