package app.organicmaps.syria.roads

import androidx.annotation.StringRes
import app.organicmaps.R
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** What a driver can report; [key] is the API's name. Checkpoints are left out on purpose (users' safety). */
enum class RoadReportType(val key: String, val emoji: String, @StringRes val label: Int, @StringRes val ahead: Int) {
    JAM("jam", "🚗", R.string.syria_road_jam, R.string.syria_road_jam_ahead),
    ACCIDENT("accident", "💥", R.string.syria_road_accident, R.string.syria_road_accident_ahead),
    CLOSED("closed", "⛔", R.string.syria_road_closed, R.string.syria_road_closed_ahead),
    WORKS("works", "🚧", R.string.syria_road_works, R.string.syria_road_works_ahead),
    POTHOLE("pothole", "🕳️", R.string.syria_road_pothole, R.string.syria_road_pothole_ahead),
    FLOOD("flood", "🌊", R.string.syria_road_flood, R.string.syria_road_flood_ahead),
    OBJECT("object", "📦", R.string.syria_road_object, R.string.syria_road_object_ahead),
    BREAKDOWN("breakdown", "🔧", R.string.syria_road_breakdown, R.string.syria_road_breakdown_ahead),
    FUEL_QUEUE("fuel_queue", "⛽", R.string.syria_road_fuel_queue, R.string.syria_road_fuel_queue_ahead),
    ;

    companion object {
        fun of(key: String): RoadReportType? = entries.firstOrNull { it.key == key }
    }
}

/** An active report as the API shows it: never who sent it. */
data class RoadReport(
    val id: String,
    val type: RoadReportType,
    val lat: Double,
    val lon: Double,
    /** The reporter's direction of travel, 0-360 from north; null when unknown. */
    val bearing: Double?,
    val otherSide: Boolean,
    val lastConfirmedAtMs: Long,
    val confirmations: Int,
    val mine: Boolean,
    val answered: Boolean,
)

data class LatLon(val lat: Double, val lon: Double)

/** A position of the driver: [heading] null when the phone cannot tell the direction yet. */
data class DriverFix(val lat: Double, val lon: Double, val heading: Double?, val speedKmh: Double?, val atMs: Long)

/**
 * When a report is "on my way" (ahead, same direction of traffic), when the driver has passed it, and when to ask
 * them about it. Pure, so it is tested without a phone.
 */
object RoadReportRules {
    const val SAME_DIRECTION_DEG = 45.0
    const val ASK_WITHIN_M = 300.0
    const val ANNOUNCE_WITHIN_M = 500.0
    const val MIN_ASK_SPEED_KMH = 15.0
    const val ASK_COOLDOWN_MS = 2 * 60 * 1000L
    const val NOTE_MAX_SPEED_KMH = 10.0

    /** Behind the driver and still this close: just passed. */
    private const val PASSED_WITHIN_M = 150.0

    /** Closer than this, the report is "here": its bearing from the driver means nothing. */
    private const val AT_IT_M = 20.0
    private const val BEHIND_DEG = 90.0

    /** Below this speed the fix's own bearing is noise; the last points tell the direction instead. */
    private const val BEARING_MIN_SPEED_KMH = 5.0

    /** The last point must be at least this far for its direction to mean something. */
    private const val HEADING_MIN_MOVE_M = 15.0
    private const val EARTH_M = 6371000.0
    private const val FULL_TURN = 360.0
    private const val HALF_TURN = 180.0

    fun distanceM(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * EARTH_M * asin(min(1.0, sqrt(a)))
    }

    /** The initial bearing from the first point to the second, 0-360 from north. */
    fun bearingDeg(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val p1 = Math.toRadians(lat1)
        val p2 = Math.toRadians(lat2)
        val dLon = Math.toRadians(lon2 - lon1)
        val y = sin(dLon) * cos(p2)
        val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dLon)
        return (Math.toDegrees(atan2(y, x)) + FULL_TURN) % FULL_TURN
    }

    /** The difference between two bearings, 0 to 180. */
    fun bearingDiff(a: Double, b: Double): Double {
        val d = abs(((a - b) % FULL_TURN + FULL_TURN) % FULL_TURN)
        return if (d > HALF_TURN) FULL_TURN - d else d
    }

    /** The direction from [previous] to [here], when they are far enough apart to tell it; else null. */
    fun track(here: LatLon, previous: LatLon?): Double? = previous
        ?.takeIf { distanceM(it.lat, it.lon, here.lat, here.lon) >= HEADING_MIN_MOVE_M }
        ?.let { bearingDeg(it.lat, it.lon, here.lat, here.lon) }

    /**
     * The driver's direction: the fix's bearing when moving and it agrees with [track] (the direction of the last
     * points), else [track]. Some receivers (and the emulator) give a bearing of 0 whatever the direction: the track
     * wins over it.
     */
    fun heading(fixBearing: Double?, speedKmh: Double?, track: Double?): Double? {
        val trusted = fixBearing
            ?.takeIf { (speedKmh ?: 0.0) >= BEARING_MIN_SPEED_KMH }
            ?.takeIf { track == null || bearingDiff(it, track) <= SAME_DIRECTION_DEG }
        return trusted ?: track
    }

    /** The direction of the traffic the report is about: the other side of the road goes the other way. */
    fun trafficDirection(report: RoadReport): Double? =
        report.bearing?.let { if (report.otherSide) (it + HALF_TURN) % FULL_TURN else it }

    private fun sameDirection(fix: DriverFix, report: RoadReport): Boolean {
        val heading = fix.heading ?: return false
        val traffic = trafficDirection(report) ?: return true
        return bearingDiff(traffic, heading) <= SAME_DIRECTION_DEG
    }

    /** Ahead of the driver within [withinM], for the traffic in their direction. */
    fun onMyWay(fix: DriverFix, report: RoadReport, withinM: Double): Boolean {
        val heading = fix.heading ?: return false
        val d = distanceM(fix.lat, fix.lon, report.lat, report.lon)
        if (d > withinM || !sameDirection(fix, report)) return false
        if (d <= AT_IT_M) return true
        return bearingDiff(bearingDeg(fix.lat, fix.lon, report.lat, report.lon), heading) <= SAME_DIRECTION_DEG
    }

    /** Just behind the driver, on their side of the road. */
    fun passed(fix: DriverFix, report: RoadReport): Boolean {
        val heading = fix.heading ?: return false
        val d = distanceM(fix.lat, fix.lon, report.lat, report.lon)
        if (d > PASSED_WITHIN_M || d <= AT_IT_M || !sameDirection(fix, report)) return false
        return bearingDiff(bearingDeg(fix.lat, fix.lon, report.lat, report.lon), heading) > BEHIND_DEG
    }

    /** Whether the driver may be asked about [report] now. */
    fun mayAsk(fix: DriverFix, onTrip: Boolean, report: RoadReport, asked: Set<String>, lastAskMs: Long): Boolean =
        onTrip &&
            (fix.speedKmh ?: 0.0) > MIN_ASK_SPEED_KMH &&
            !report.mine &&
            !report.answered &&
            report.id !in asked &&
            fix.atMs - lastAskMs >= ASK_COOLDOWN_MS

    /** The note field is shown only when (nearly) stopped: no typing while driving. */
    fun mayType(speedKmh: Double?): Boolean = (speedKmh ?: 0.0) < NOTE_MAX_SPEED_KMH
}

/**
 * Follows the driver's fixes against the reports near: remembers the reports seen ahead on their way, and says when
 * to ask about one just passed, or (while navigating) to announce one ahead. One instance per map screen; the asked
 * and announced reports are kept by the caller across screens.
 */
class RoadReportWatch(private val asked: MutableSet<String>, private val announced: MutableSet<String>) {
    sealed interface Action {
        data class Ask(val report: RoadReport) : Action

        data class Announce(val report: RoadReport) : Action
    }

    private val ahead = mutableSetOf<String>()
    var lastAskMs = Long.MIN_VALUE / 2
        private set

    fun onFix(fix: DriverFix, reports: List<RoadReport>, onTrip: Boolean, navigating: Boolean): Action? {
        val byId = reports.associateBy { it.id }
        ahead.retainAll(byId.keys)
        for (report in reports) {
            if (RoadReportRules.onMyWay(fix, report, RoadReportRules.ASK_WITHIN_M)) ahead += report.id
        }
        if (navigating) {
            val next = reports.firstOrNull {
                !it.mine && it.id !in announced && RoadReportRules.onMyWay(fix, it, RoadReportRules.ANNOUNCE_WITHIN_M)
            }
            if (next != null) {
                announced += next.id
                return Action.Announce(next)
            }
        }
        val passed = ahead.mapNotNull { byId[it] }.firstOrNull { RoadReportRules.passed(fix, it) } ?: return null
        ahead -= passed.id
        if (!RoadReportRules.mayAsk(fix, onTrip, passed, asked, lastAskMs)) return null
        asked += passed.id
        lastAskMs = fix.atMs
        return Action.Ask(passed)
    }
}
