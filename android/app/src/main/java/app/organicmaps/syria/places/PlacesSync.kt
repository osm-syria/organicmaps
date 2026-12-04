package app.organicmaps.syria.places

import android.content.Context
import androidx.annotation.WorkerThread
import app.organicmaps.sdk.util.log.Logger
import app.organicmaps.syria.ApiException
import app.organicmaps.syria.account.ConsentActivity
import java.io.IOException
import java.util.concurrent.TimeoutException
import java.util.concurrent.locks.ReentrantLock
import org.json.JSONException

/**
 * Places from my other devices and the lists kept on the server, for phone accounts that agreed to the consent
 * screen. Runs after each upload of the sync worker (also when the app is closed: then the places are only fetched)
 * and every minute while the app runs (SyriaStatus). Never throws: a failed pass is retried by the next one.
 */
object PlacesSync {
    private const val TAG = "SyriaPlacesSync"
    private val running = ReentrantLock()

    @WorkerThread
    @JvmStatic
    fun run(context: Context) {
        if (!PhoneAccount.isSignedIn(context) || !ConsentActivity.isGiven(context)) return
        // One pass at a time: the worker and the one-minute tick may both start one.
        if (!running.tryLock()) return
        try {
            IncomingPlaces.fetch(context)
            if (!CoreAccess.bookmarksReady(context)) return
            CoreAccess.onMain { IncomingPlaces.apply(context) }
            ListSync.run(context)
        } catch (e: ApiException) {
            Logger.w(TAG, "Refused: HTTP ${e.status} ${e.message}")
        } catch (e: IOException) {
            Logger.w(TAG, "Server not reachable: ${e.message}")
        } catch (e: JSONException) {
            Logger.e(TAG, "Unexpected answer", e)
        } catch (e: TimeoutException) {
            Logger.w(TAG, "Main thread busy, next pass: ${e.message}")
        } catch (e: IllegalStateException) {
            Logger.e(TAG, "List not written", e)
        } finally {
            running.unlock()
        }
    }
}
