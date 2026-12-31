package app.organicmaps.syria.search

import android.os.Handler
import android.os.Looper
import android.view.View
import app.organicmaps.sdk.downloader.MapManager
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.math.roundToLong

/**
 * Whether a point is outside the app's Syria border (`data/packed_polygons.bin`, which has Syria and the neighbouring
 * maps: the country lookup gives "Syria" inside, a neighbour's map id or nothing outside). The lookup is cached per
 * point and runs off the main thread.
 */
object OutsideSyria {
    private const val SYRIA = "Syria"
    private const val PRECISION = 1e5 // About a metre.

    private val cache = ConcurrentHashMap<Long, Boolean>()
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "OutsideSyria").apply { isDaemon = true } }
    private val main = Handler(Looper.getMainLooper())

    /** True or false when known, null while it has not been checked yet. */
    fun cached(lat: Double, lon: Double): Boolean? = cache[key(lat, lon)]

    /** Checks the point off the main thread; [done] runs on the main thread. */
    fun check(lat: Double, lon: Double, done: (Boolean) -> Unit) {
        cached(lat, lon)?.let {
            done(it)
            return
        }
        worker.execute {
            val outside = cache.getOrPut(key(lat, lon)) { MapManager.nativeFindCountry(lat, lon) != SYRIA }
            main.post { done(outside) }
        }
    }

    /** Shows [badge] when the point is outside Syria; a recycled view keeps only its latest point. */
    @JvmStatic
    fun bindBadge(badge: View, lat: Double, lon: Double) {
        val point = key(lat, lon)
        badge.tag = point
        val known = cached(lat, lon)
        badge.visibility = if (known == true) View.VISIBLE else View.GONE
        if (known != null) return
        check(lat, lon) { outside ->
            if (badge.tag == point) badge.visibility = if (outside) View.VISIBLE else View.GONE
        }
    }

    private fun key(lat: Double, lon: Double): Long =
        (lat * PRECISION).roundToLong() * 40_000_000L + (lon * PRECISION).roundToLong()
}
