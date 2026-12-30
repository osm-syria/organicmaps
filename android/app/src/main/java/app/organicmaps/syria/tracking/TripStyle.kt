package app.organicmaps.syria.tracking

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * How a recorded trip is drawn, the same as the trip map of the admin panel (`admin/src/components/map/speed.ts` and
 * `RouteMap.tsx` in syria-om-api): coloured by speed, and broken at pauses and gaps.
 */
object TripStyle {
    /** Speed bands in km/h with traffic colours: red when crawling, green when the road is free. */
    data class Band(val maxKmh: Double, val color: String, val label: String)

    val BANDS = listOf(
        Band(10.0, "#C1272D", "0–10"),
        Band(30.0, "#E07A2E", "10–30"),
        Band(60.0, "#D4A72C", "30–60"),
        Band(Double.POSITIVE_INFINITY, "#1E9E5A", "60+"),
    )

    /** A run of points drawn in one colour. */
    data class Run(val band: Int, val points: List<TrackPoint>)

    private const val EARTH_RADIUS_M = 6_371_000.0
    private const val MPS_TO_KMH = 3.6

    /** Longer than this between two points, the line between them is not a real path. */
    const val MAX_GAP_MS = 60_000L

    fun bandOf(kmh: Double): Int = BANDS.indexOfFirst { kmh < it.maxKmh }

    /** km/h at each point: the phone's own speed, or distance / time from the previous point when it has none. */
    fun speedsKmh(points: List<TrackPoint>): List<Double> = points.mapIndexed { i, p ->
        val own = p.speedMps
        when {
            own != null -> own * MPS_TO_KMH

            i == 0 -> 0.0

            else -> {
                val prev = points[i - 1]
                val dtS = (p.recordedAt - prev.recordedAt) / 1000.0
                if (dtS > 0) distanceM(prev, p) / dtS * MPS_TO_KMH else 0.0
            }
        }
    }

    /** A pause (a new segment), or a gap long enough that the line between the two points is not a real path. */
    fun isBreak(a: TrackPoint, b: TrackPoint): Boolean =
        a.segmentId != b.segmentId || b.recordedAt - a.recordedAt > MAX_GAP_MS

    /** The lines between breaks, in recording order: they carry the direction arrows. */
    fun lines(points: List<TrackPoint>): List<List<TrackPoint>> {
        val lines = mutableListOf<MutableList<TrackPoint>>()
        for ((i, p) in points.withIndex()) {
            if (i == 0 || isBreak(points[i - 1], p)) lines.add(mutableListOf())
            lines.last().add(p)
        }
        return lines.filter { it.size > 1 }
    }

    /** One run per stretch of points in the same band; a stretch takes the band of its average speed. */
    fun runs(points: List<TrackPoint>, kmh: List<Double>): List<Run> {
        val runs = mutableListOf<Run>()
        var run = mutableListOf<TrackPoint>()
        var band = -1
        fun flush() {
            if (run.size > 1) runs.add(Run(band, run))
        }
        for (i in 1 until points.size) {
            val a = points[i - 1]
            val b = points[i]
            if (isBreak(a, b)) {
                flush()
                run = mutableListOf()
                band = -1
                continue
            }
            val next = bandOf((kmh[i - 1] + kmh[i]) / 2)
            if (next != band) {
                flush()
                run = mutableListOf(a)
                band = next
            }
            run.add(b)
        }
        flush()
        return runs
    }

    fun distanceM(a: TrackPoint, b: TrackPoint): Double {
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLon = Math.toRadians(b.lon - a.lon)
        val h = sin(dLat / 2).let { it * it } +
            cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLon / 2).let { it * it }
        return 2 * EARTH_RADIUS_M * asin(sqrt(h))
    }
}
