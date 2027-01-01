package app.organicmaps.syria.update

import android.app.Activity
import android.app.Application
import android.os.Looper
import com.google.android.play.core.appupdate.testing.FakeAppUpdateManager
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Play's side of the update, with Play's own fake: asked quietly at start, then started from About. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class PlayInAppUpdateTest {
    private val offered = 26123105
    private lateinit var fake: FakeAppUpdateManager
    private lateinit var activity: Activity

    @Before
    fun setUp() {
        fake = FakeAppUpdateManager(RuntimeEnvironment.getApplication())
        PlayInAppUpdate.reset(fake)
        activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    }

    @After
    fun tearDown() {
        PlayInAppUpdate.reset(null)
        UpdateStatus.onInstall(UpdateStatus.Install.Idle)
        idle()
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun install() = UpdateStatus.install().value

    @Test
    fun availableAtStartOnlyAsksPlay() {
        fake.setUpdateAvailable(offered, AppUpdateType.FLEXIBLE)
        PlayInAppUpdate.check(activity)
        idle()
        assertFalse("No update sheet at start", fake.isConfirmationDialogVisible)
        assertFalse(fake.isImmediateFlowVisible)
        assertEquals(UpdateStatus.Install.Idle, install())
    }

    @Test
    fun requiredAtStartKeepsTheFullScreenUpdate() {
        fake.setUpdateAvailable(offered, AppUpdateType.IMMEDIATE)
        fake.setUpdatePriority(5)
        PlayInAppUpdate.check(activity)
        idle()
        assertTrue(fake.isImmediateFlowVisible)
    }

    @Test
    fun notAvailableNothingShown() {
        fake.setUpdateNotAvailable()
        PlayInAppUpdate.check(activity)
        idle()
        assertFalse(fake.isConfirmationDialogVisible)
        assertFalse(fake.isImmediateFlowVisible)
        var result: Pair<Long?, Boolean>? = null
        PlayInAppUpdate.availableUpdate(activity) { code, required -> result = code to required }
        idle()
        assertEquals(null to false, result)
    }

    @Test
    fun availableUpdateReportsTheCodeAndIfRequired() {
        fake.setUpdateAvailable(offered, AppUpdateType.FLEXIBLE)
        fake.setUpdatePriority(4)
        var result: Pair<Long?, Boolean>? = null
        PlayInAppUpdate.availableUpdate(activity) { code, required -> result = code to required }
        idle()
        assertEquals(offered.toLong() to true, result)
    }

    @Test
    fun startedFromAboutDownloadsWithProgressThenReady() {
        fake.setUpdateAvailable(offered, AppUpdateType.FLEXIBLE)
        PlayInAppUpdate.startUpdate(activity)
        idle()
        assertTrue("Play's flexible update", fake.isConfirmationDialogVisible)

        fake.userAcceptsUpdate()
        fake.downloadStarts()
        idle()
        assertTrue(install() is UpdateStatus.Install.Downloading)
        fake.setTotalBytesToDownload(200)
        fake.setBytesDownloaded(50)
        idle()
        assertEquals(UpdateStatus.Install.Downloading(50, 200), install())
        assertEquals(25, (install() as UpdateStatus.Install.Downloading).percent)

        fake.downloadCompletes()
        idle()
        assertEquals(UpdateStatus.Install.Ready, install())
    }

    @Test
    fun downloadedBeforeIsReadyAtTheNextStart() {
        fake.setUpdateAvailable(offered, AppUpdateType.FLEXIBLE)
        PlayInAppUpdate.startUpdate(activity)
        idle()
        fake.userAcceptsUpdate()
        fake.downloadStarts()
        fake.downloadCompletes()
        idle()
        // A new app start: the bar on the map offers the restart again.
        UpdateStatus.onInstall(UpdateStatus.Install.Idle)
        PlayInAppUpdate.reset(fake)
        PlayInAppUpdate.check(activity)
        idle()
        assertEquals(UpdateStatus.Install.Ready, install())
    }

    private fun downloading() {
        fake.setUpdateAvailable(offered, AppUpdateType.FLEXIBLE)
        PlayInAppUpdate.startUpdate(activity)
        idle()
        fake.userAcceptsUpdate()
        fake.downloadStarts()
        idle()
    }

    @Test
    fun failedDownloadIsFailedNotIdle() {
        downloading()
        fake.downloadFails()
        idle()
        assertEquals(UpdateStatus.Install.Failed(canceled = false), install())
    }

    @Test
    fun cancelledDownloadIsFailedAsCancelled() {
        downloading()
        fake.userCancelsDownload()
        idle()
        assertEquals(UpdateStatus.Install.Failed(canceled = true), install())
    }

    @Test
    fun restartShowsInstallingUntilPlayIsDone() {
        downloading()
        fake.downloadCompletes()
        idle()
        PlayInAppUpdate.completeUpdate()
        idle()
        assertEquals("Never offered again while installing", UpdateStatus.Install.Installing, install())
        assertTrue(fake.isInstallSplashScreenVisible)
        fake.installCompletes()
        idle()
        assertEquals(UpdateStatus.Install.Idle, install())
    }

    @Test
    fun failedInstallIsFailed() {
        downloading()
        fake.downloadCompletes()
        idle()
        PlayInAppUpdate.completeUpdate()
        idle()
        fake.installFails()
        idle()
        assertEquals(UpdateStatus.Install.Failed(canceled = false), install())
    }

    @Test
    fun everyPlayStateIsMapped() {
        val map = { status: Int -> PlayInAppUpdate.install(status, 30, 120) }
        assertEquals(UpdateStatus.Install.Idle, map(InstallStatus.UNKNOWN))
        assertEquals(UpdateStatus.Install.Downloading(), map(InstallStatus.PENDING))
        assertEquals(UpdateStatus.Install.Downloading(30, 120), map(InstallStatus.DOWNLOADING))
        assertEquals(UpdateStatus.Install.Ready, map(InstallStatus.DOWNLOADED))
        assertEquals(UpdateStatus.Install.Installing, map(InstallStatus.INSTALLING))
        assertEquals(UpdateStatus.Install.Idle, map(InstallStatus.INSTALLED))
        assertEquals(UpdateStatus.Install.Failed(canceled = false), map(InstallStatus.FAILED))
        assertEquals(UpdateStatus.Install.Failed(canceled = true), map(InstallStatus.CANCELED))
        assertEquals(UpdateStatus.Install.Idle, map(InstallStatus.REQUIRES_UI_INTENT))
    }

    @Test
    fun unknownSizeDownloadingWithoutPercent() {
        fake.setUpdateAvailable(offered, AppUpdateType.FLEXIBLE)
        PlayInAppUpdate.startUpdate(activity)
        idle()
        fake.userAcceptsUpdate()
        fake.setTotalBytesToDownload(0)
        fake.downloadStarts()
        idle()
        assertNull((install() as UpdateStatus.Install.Downloading).percent)
    }
}
