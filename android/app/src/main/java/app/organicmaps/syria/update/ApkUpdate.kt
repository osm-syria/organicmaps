package app.organicmaps.syria.update

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.MainThread
import androidx.annotation.VisibleForTesting
import androidx.annotation.WorkerThread
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import app.organicmaps.BuildConfig
import app.organicmaps.sdk.util.log.Logger
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.lang.ref.WeakReference
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.Executors

/**
 * The APK from our website, downloaded by the app with its progress into its own files, checked, then handed to
 * Android's installer. Only builds that declare REQUEST_INSTALL_PACKAGES (Huawei and web) can open the installer;
 * Google Play forbids that permission, so a Google build installed from the website leaves the APK to the browser.
 * The checked APK stays until its version runs: leaving the installer offers "Install" again without a new download.
 */
object ApkUpdate {
    private const val TAG = "ApkUpdate"
    private const val DIR = "update"
    private const val PREFIX = "update-"
    private const val APK = ".apk"
    private const val PART = ".part"
    private const val MIME = "application/vnd.android.package-archive"
    private const val TIMEOUT_MS = 30_000
    private const val BUFFER_BYTES = 64 * 1024
    private const val PROGRESS_EVERY_MS = 250L

    private val executor = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    // Main thread only.
    private var downloading = false
    private var openWhenReady = false

    /** Where the update was started (About, "what's new") and the map: the installer opens over one in front. */
    private var starter = WeakReference<Activity>(null)
    private var map = WeakReference<Activity>(null)

    @Volatile
    private var supported: Boolean? = null

    /** Whether this build may open Android's installer (its manifest asks for REQUEST_INSTALL_PACKAGES). */
    fun supported(context: Context): Boolean = supported ?: run {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions.orEmpty().contains(Manifest.permission.REQUEST_INSTALL_PACKAGES)
    }.also { supported = it }

    /** At start: an APK downloaded before is offered for install again; one of this version or older is deleted. */
    fun restore(context: Context) {
        if (!supported(context)) return
        val app = context.applicationContext
        executor.execute {
            val dir = dir(app)
            dir.listFiles()?.filter { (code(it) ?: 0) <= BuildConfig.VERSION_CODE }?.forEach { it.delete() }
            if (downloaded(dir) != null) UpdateStatus.onInstall(UpdateStatus.Install.Ready)
        }
    }

    /** Downloads the APK of [update] (going on from a partial one), then opens the installer if still in front. */
    @MainThread
    fun start(activity: Activity, update: UpdateStatus.Update) {
        val url = update.apkUrl ?: return
        openWhenReady = true
        starter = WeakReference(activity)
        if (downloading) return
        downloading = true
        val app = activity.applicationContext
        UpdateStatus.onInstall(UpdateStatus.Install.Downloading())
        executor.execute {
            var shownAt = 0L
            val state = download(dir(app), url, update) { done, total ->
                val now = SystemClock.elapsedRealtime()
                if (now - shownAt >= PROGRESS_EVERY_MS) {
                    shownAt = now
                    UpdateStatus.onInstall(UpdateStatus.Install.Downloading(done, total))
                }
            }.let { if (it == UpdateStatus.Install.Ready) checkArchive(app, update) else it }
            UpdateStatus.onInstall(state)
            main.post {
                downloading = false
                if (state == UpdateStatus.Install.Ready) {
                    listOfNotNull(starter.get(), map.get()).firstOrNull(::isInFront)?.let(::install)
                }
            }
        }
    }

    /** On the map's resume: an APK that finished downloading while the app was away opens the installer. */
    @MainThread
    fun onResume(activity: Activity) {
        map = WeakReference(activity)
        if (!openWhenReady || downloading || UpdateStatus.install().value != UpdateStatus.Install.Ready) return
        install(activity)
    }

    /** "Install": Android's installer for the downloaded APK, which asks to allow installs from this app once. */
    @MainThread
    fun install(activity: Activity) {
        openWhenReady = false
        val apk = downloaded(dir(activity))
        if (apk == null) {
            UpdateStatus.onInstall(UpdateStatus.Install.Idle)
            return
        }
        // The installer of Android 5 and 6 does not read content:// links.
        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            FileProvider.getUriForFile(activity, BuildConfig.FILE_PROVIDER_AUTHORITY, apk)
        } else {
            Uri.fromFile(apk)
        }
        val intent = Intent(
            Intent.ACTION_VIEW,
        ).setDataAndType(uri, MIME).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            activity.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Logger.w(TAG, "No installer for $apk", e)
        }
        // The bar offers "Install" again for when the user leaves the installer.
        UpdateStatus.onInstall(UpdateStatus.Install.Ready)
    }

    /**
     * Downloads [url] into [dir] as the APK of [update], going on from a partial file, and checks its size and
     * SHA-256 when [update] has them: [UpdateStatus.Install.Ready] or [UpdateStatus.Install.Failed].
     */
    @WorkerThread
    @VisibleForTesting
    internal fun download(
        dir: File,
        url: String,
        update: UpdateStatus.Update,
        progress: (Long, Long) -> Unit,
    ): UpdateStatus.Install {
        val apk = File(dir, "$PREFIX${update.code}$APK")
        val part = File(dir, apk.name + PART)
        // Only one version is kept: an older download is of no use.
        dir.listFiles()?.filter { it != apk && it != part }?.forEach { it.delete() }
        if (apk.exists()) return UpdateStatus.Install.Ready
        try {
            fetch(url, part, progress)
        } catch (e: IOException) {
            Logger.w(TAG, "Download of $url stopped: ${e.message}")
            return UpdateStatus.Install.Failed()
        }
        val problem = problem(part, update.apkSize, update.apkSha256)
        if (problem != null || !part.renameTo(apk)) {
            Logger.w(TAG, "Bad download of $url: $problem")
            part.delete()
            return UpdateStatus.Install.Failed()
        }
        return UpdateStatus.Install.Ready
    }

    @WorkerThread
    private fun fetch(url: String, part: File, progress: (Long, Long) -> Unit) {
        part.parentFile?.mkdirs()
        val have = if (part.exists()) part.length() else 0L
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        connection.useCaches = false
        if (have > 0) connection.setRequestProperty("Range", "bytes=$have-")
        try {
            val status = connection.responseCode
            val resumed = status == HttpURLConnection.HTTP_PARTIAL
            if (status != HttpURLConnection.HTTP_OK && !resumed) {
                // 416: the partial file is not a part of the published APK (any more).
                part.delete()
                throw IOException("HTTP $status")
            }
            val start = if (resumed) have else 0L
            // contentLengthLong needs API 24.
            val length = connection.getHeaderField("Content-Length")?.toLongOrNull() ?: -1L
            val total = if (length >= 0) start + length else 0L
            connection.inputStream.use { input ->
                FileOutputStream(part, resumed).use { output -> copy(input, output, start, total, progress) }
            }
        } finally {
            connection.disconnect()
        }
    }

    /** Copies [input] to [output], reporting the bytes done from [start] of [total] (0: unknown). */
    @VisibleForTesting
    internal fun copy(
        input: InputStream,
        output: OutputStream,
        start: Long,
        total: Long,
        progress: (Long, Long) -> Unit,
    ): Long {
        val buffer = ByteArray(BUFFER_BYTES)
        var done = start
        progress(done, total)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            output.write(buffer, 0, read)
            done += read
            progress(done, total)
        }
        if (total > 0 && done != total) throw IOException("Got $done of $total bytes")
        return done
    }

    /** Why [file] is not the published APK of [size] bytes (0: unknown) and [sha256] (empty: unknown), or null. */
    @VisibleForTesting
    internal fun problem(file: File, size: Long, sha256: String): String? {
        if (size > 0 && file.length() != size) return "size ${file.length()} instead of $size"
        if (sha256.isNotEmpty() && sha256(file) != sha256) return "SHA-256 differs"
        return null
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(BUFFER_BYTES)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(Locale.ROOT, it) }
    }

    /** The downloaded APK must be this app in the announced version (Android checks its signature itself). */
    @WorkerThread
    private fun checkArchive(context: Context, update: UpdateStatus.Update): UpdateStatus.Install {
        val apk = File(dir(context), "$PREFIX${update.code}$APK")

        @Suppress("DEPRECATION")
        val info = context.packageManager.getPackageArchiveInfo(apk.path, 0)
        if (info?.packageName == context.packageName && PackageInfoCompat.getLongVersionCode(info) == update.code) {
            return UpdateStatus.Install.Ready
        }
        Logger.w(TAG, "$apk is ${info?.packageName} ${info?.let(PackageInfoCompat::getLongVersionCode)}")
        apk.delete()
        return UpdateStatus.Install.Failed()
    }

    /** The checked APK of a version newer than this one, or null. */
    private fun downloaded(dir: File): File? = dir.listFiles()
        ?.filter { it.name.endsWith(APK) && (code(it) ?: 0) > BuildConfig.VERSION_CODE }
        ?.maxByOrNull { code(it) ?: 0 }

    /** The version code in the name of a downloaded (or partial) APK. */
    private fun code(file: File): Long? = file.name.removePrefix(PREFIX).substringBefore('.').toLongOrNull()

    /** App-specific external storage, which the installer of Android 5 and 6 can read; internal without it. */
    private fun dir(context: Context): File = File(context.getExternalFilesDir(null) ?: context.filesDir, DIR)

    private fun isInFront(activity: Activity): Boolean = !activity.isFinishing &&
        (activity as? LifecycleOwner)?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) == true
}
