package app.organicmaps.syria.roads

import kotlin.math.cos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoadReportRulesTest {
    // A straight road going east through Damascus.
    private val lat = 33.5
    private val lon = 36.3
    private val east = 90.0
    private val west = 270.0

    private fun eastOf(metres: Double) = lon + metres / (111_320.0 * cos(Math.toRadians(lat)))

    private fun northOf(metres: Double) = lat + metres / 111_320.0

    private val base = RoadReport("r1", RoadReportType.ACCIDENT, lat, lon, east, false, 0, 0, false, false)

    private fun report(id: String = "r1", bearing: Double? = east, otherSide: Boolean = false) =
        base.copy(id = id, bearing = bearing, otherSide = otherSide)

    /** The driver [metres] east of the report (negative: before it), going [heading]. */
    private fun fix(metres: Double, heading: Double? = east, speed: Double? = 50.0, at: Long = 0) =
        DriverFix(lat, eastOf(metres), heading, speed, at)

    @Test
    fun distancesAndBearings() {
        assertEquals(100.0, RoadReportRules.distanceM(lat, lon, lat, eastOf(100.0)), 0.5)
        assertEquals(east, RoadReportRules.bearingDeg(lat, lon, lat, eastOf(100.0)), 0.1)
        assertEquals(0.0, RoadReportRules.bearingDeg(lat, lon, northOf(100.0), lon), 0.1)
        assertEquals(20.0, RoadReportRules.bearingDiff(350.0, 10.0), 1e-9)
        assertEquals(180.0, RoadReportRules.bearingDiff(east, west), 1e-9)
    }

    @Test
    fun headingFromTheFixWhenItAgreesWithTheTrack() {
        val start = LatLon(lat, lon)
        assertEquals(east, RoadReportRules.track(LatLon(lat, eastOf(30.0)), start)!!, 0.1)
        // Moved too little to tell.
        assertNull(RoadReportRules.track(LatLon(lat, eastOf(5.0)), start))
        assertNull(RoadReportRules.track(start, null))
        assertEquals(42.0, RoadReportRules.heading(42.0, 30.0, null)!!, 1e-9)
        // Slow: the fix's bearing is noise, the track tells.
        assertEquals(east, RoadReportRules.heading(42.0, 2.0, east)!!, 1e-9)
        assertNull(RoadReportRules.heading(null, null, null))
        // A bearing of 0 while the track goes east: the track wins; a close one is kept.
        assertEquals(east, RoadReportRules.heading(0.0, 50.0, east)!!, 1e-9)
        assertEquals(100.0, RoadReportRules.heading(100.0, 50.0, east)!!, 1e-9)
    }

    @Test
    fun onMyWayAheadInMyDirectionWithin300m() {
        val r = report()
        assertTrue(RoadReportRules.onMyWay(fix(-200.0), r, RoadReportRules.ASK_WITHIN_M))
        assertTrue(RoadReportRules.onMyWay(fix(-290.0), r, RoadReportRules.ASK_WITHIN_M))
        assertFalse(RoadReportRules.onMyWay(fix(-320.0), r, RoadReportRules.ASK_WITHIN_M))
        // Behind the driver.
        assertFalse(RoadReportRules.onMyWay(fix(100.0), r, RoadReportRules.ASK_WITHIN_M))
        // The other direction of the road.
        assertFalse(RoadReportRules.onMyWay(fix(200.0, west), r, RoadReportRules.ASK_WITHIN_M))
        // Without a direction nothing is on the way.
        assertFalse(RoadReportRules.onMyWay(fix(-200.0, null), r, RoadReportRules.ASK_WITHIN_M))
    }

    @Test
    fun sameDirectionWithin45Degrees() {
        assertTrue(RoadReportRules.onMyWay(fix(-100.0), report(bearing = east + 44), RoadReportRules.ASK_WITHIN_M))
        assertFalse(RoadReportRules.onMyWay(fix(-100.0), report(bearing = east + 50), RoadReportRules.ASK_WITHIN_M))
        // A report without a direction concerns both directions.
        assertTrue(RoadReportRules.onMyWay(fix(100.0, west), report(bearing = null), RoadReportRules.ASK_WITHIN_M))
        // The report is ahead, but 50° off the driver's heading.
        val off = DriverFix(northOf(-100.0), lon, 50.0, 50.0, 0)
        assertFalse(RoadReportRules.onMyWay(off, report(bearing = 50.0), RoadReportRules.ASK_WITHIN_M))
    }

    @Test
    fun otherSideOfTheRoadIsTheOtherDirection() {
        // Sent by a driver going east about the westbound side.
        val r = report(bearing = east, otherSide = true)
        assertTrue(RoadReportRules.onMyWay(fix(200.0, west), r, RoadReportRules.ASK_WITHIN_M))
        assertFalse(RoadReportRules.onMyWay(fix(-200.0, east), r, RoadReportRules.ASK_WITHIN_M))
    }

    @Test
    fun passedJustBehindOnMySide() {
        val r = report()
        assertTrue(RoadReportRules.passed(fix(60.0), r))
        assertFalse(RoadReportRules.passed(fix(-60.0), r)) // still ahead
        assertFalse(RoadReportRules.passed(fix(400.0), r)) // long gone
        assertFalse(RoadReportRules.passed(fix(-60.0, west), r)) // behind, but the other direction
    }

    @Test
    fun whenToAsk() {
        val r = report()
        val now = 10 * 60 * 1000L
        val asked = setOf<String>()
        val longAgo = 0L
        assertTrue(RoadReportRules.mayAsk(fix(60.0, at = now), true, r, asked, longAgo))
        assertFalse(RoadReportRules.mayAsk(fix(60.0, at = now), false, r, asked, longAgo)) // no trip, no navigation
        assertFalse(RoadReportRules.mayAsk(fix(60.0, speed = 12.0, at = now), true, r, asked, longAgo))
        assertFalse(RoadReportRules.mayAsk(fix(60.0, speed = null, at = now), true, r, asked, longAgo))
        assertFalse(RoadReportRules.mayAsk(fix(60.0, at = now), true, base.copy(mine = true), asked, longAgo))
        assertFalse(RoadReportRules.mayAsk(fix(60.0, at = now), true, base.copy(answered = true), asked, longAgo))
        assertFalse(RoadReportRules.mayAsk(fix(60.0, at = now), true, r, setOf("r1"), longAgo))
        // One question every 2 minutes.
        assertFalse(RoadReportRules.mayAsk(fix(60.0, at = now), true, r, asked, now - 60_000))
        assertTrue(RoadReportRules.mayAsk(fix(60.0, at = now), true, r, asked, now - 120_000))
    }

    @Test
    fun noteOnlyWhenNearlyStopped() {
        assertTrue(RoadReportRules.mayType(null))
        assertTrue(RoadReportRules.mayType(5.0))
        assertFalse(RoadReportRules.mayType(30.0))
    }

    /** Drives east (or west) along the road from [from] to [to] metres, a fix every 20 m and second. */
    private data class Trip(val heading: Double = 90.0, val startMs: Long = 0, val navigating: Boolean = false)

    private fun drive(
        watch: RoadReportWatch,
        reports: List<RoadReport>,
        metres: IntProgression,
        trip: Trip = Trip(),
    ): List<RoadReportWatch.Action> = metres.mapIndexedNotNull { i, m ->
        watch.onFix(fix(m.toDouble(), trip.heading, at = trip.startMs + i * 1000L), reports, true, trip.navigating)
    }

    @Test
    fun driverPassingIsAskedOnceAfterPassing() {
        val r = report()
        val watch = RoadReportWatch(mutableSetOf(), mutableSetOf())
        val actions = drive(watch, listOf(r), -500..300 step 20)
        assertEquals(listOf(RoadReportWatch.Action.Ask(r)), actions)
        // Coming the same way again later: never twice for the same report.
        assertEquals(
            emptyList<RoadReportWatch.Action>(),
            drive(watch, listOf(r), -500..300 step 20, Trip(startMs = 600_000)),
        )
    }

    @Test
    fun driverGoingTheOtherWayIsNotAsked() {
        val watch = RoadReportWatch(mutableSetOf(), mutableSetOf())
        assertEquals(
            emptyList<RoadReportWatch.Action>(),
            drive(watch, listOf(report()), 500 downTo -300 step 20, Trip(heading = west)),
        )
    }

    @Test
    fun ownAndAnsweredReportsAreNotAsked() {
        val watch = RoadReportWatch(mutableSetOf(), mutableSetOf())
        val reports = listOf(base.copy(id = "a", mine = true), base.copy(id = "b", answered = true))
        assertEquals(emptyList<RoadReportWatch.Action>(), drive(watch, reports, -500..300 step 20))
    }

    @Test
    fun twoReportsCloseTogetherOnlyOneQuestion() {
        val a = report("a")
        val b = base.copy(id = "b", type = RoadReportType.JAM, lon = eastOf(400.0))
        val watch = RoadReportWatch(mutableSetOf(), mutableSetOf())
        // 400 m apart at 72 km/h: the second comes 20 seconds after the first, inside the 2 minutes.
        assertEquals(listOf(RoadReportWatch.Action.Ask(a)), drive(watch, listOf(a, b), -500..700 step 20))
    }

    @Test
    fun announcedOnceAheadWhileNavigating() {
        val r = report()
        val announced = mutableSetOf<String>()
        val watch = RoadReportWatch(mutableSetOf(), announced)
        val actions = drive(watch, listOf(r), -700..-100 step 20, Trip(navigating = true))
        assertEquals(listOf(RoadReportWatch.Action.Announce(r)), actions)
        assertEquals(setOf("r1"), announced)
        // Not the user's own report.
        val own = RoadReportWatch(mutableSetOf(), mutableSetOf())
        val mine = listOf(base.copy(mine = true))
        assertEquals(emptyList<RoadReportWatch.Action>(), drive(own, mine, -700..-100 step 20, Trip(navigating = true)))
        // Not while just driving.
        val quiet = RoadReportWatch(mutableSetOf(), mutableSetOf())
        assertEquals(emptyList<RoadReportWatch.Action>(), drive(quiet, listOf(r), -700..-100 step 20))
    }
}
