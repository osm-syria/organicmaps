package app.organicmaps.syria.places

import android.content.Context
import android.os.Handler
import android.os.Looper
import app.organicmaps.MwmApplication
import app.organicmaps.sdk.bookmarks.data.BookmarkManager
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/** Bookmark lists are changed on the main thread only (the core checks it); the sync runs on a worker thread. */
internal object CoreAccess {
    private const val TIMEOUT_S = 30L

    /** Runs [block] on the main thread and waits for its result. */
    fun <T> onMain(block: () -> T): T {
        if (Looper.myLooper() == Looper.getMainLooper()) return block()
        val done = CountDownLatch(1)
        var result: Result<T>? = null
        Handler(Looper.getMainLooper()).post {
            result = runCatching(block)
            done.countDown()
        }
        if (!done.await(TIMEOUT_S, TimeUnit.SECONDS)) throw TimeoutException("Main thread busy")
        return checkNotNull(result).getOrThrow()
    }

    /** Whether the core runs and has loaded the lists from disk; a worker may run while the app is closed. */
    fun bookmarksReady(context: Context): Boolean {
        if (!MwmApplication.from(context).organicMaps.arePlatformAndCoreInitialized()) return false
        return onMain {
            BookmarkManager.INSTANCE.loadingGeneration > 0 &&
                !BookmarkManager.INSTANCE.isAsyncBookmarksLoadingInProgress
        }
    }
}
