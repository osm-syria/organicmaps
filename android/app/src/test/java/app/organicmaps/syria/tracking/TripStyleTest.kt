package app.organicmaps.syria.tracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TripStyleTest {
    private val t0 = 1_700_000_000_000L

    // 0.001 deg of latitude is ~111.2 m.
    private fun point(seconds: Int, lat: Double, speedMps: Float? = null, segment: String = "s1") = TrackPoint(
        "p$seconds", "trip", segment, t0 + seconds * 1000L, lat, 36.3, null, null, speedMps, null, null, false, null,
    )

    @Test
    fun bandsFollowTheAdminColours() {
        assertEquals(0, TripStyle.bandOf(0.0))
        assertEquals(0, TripStyle.bandOf(9.9))
        assertEquals(1, TripStyle.bandOf(10.0))
        assertEquals(2, TripStyle.bandOf(30.0))
        assertEquals(3, TripStyle.bandOf(60.0))
        assertEquals(3, TripStyle.bandOf(140.0))
        assertEquals(listOf("#C1272D", "#E07A2E", "#D4A72C", "#1E9E5A"), TripStyle.BANDS.map { it.color })
    }

    @Test
    fun speedIsThePhonesOwnWhenItHasOne() {
        val kmh = TripStyle.speedsKmh(listOf(point(0, 33.5, 10f), point(5, 33.6, 20f)))
        assertEquals(36.0, kmh[0], 1e-6)
        assertEquals(72.0, kmh[1], 1e-6)
    }

    @Test
    fun speedComesFromDistanceAndTimeOtherwise() {
        // ~111.2 m in 10 s: ~40 km/h. The first point has nothing before it.
        val kmh = TripStyle.speedsKmh(listOf(point(0, 33.500), point(10, 33.501), point(10, 33.502)))
        assertEquals(0.0, kmh[0], 1e-6)
        assertEquals(40.0, kmh[1], 0.1)
        // No time between the points: no speed rather than an infinite one.
        assertEquals(0.0, kmh[2], 1e-6)
    }

    @Test
    fun breaksAtAPauseAndALongGap() {
        assertFalse(TripStyle.isBreak(point(0, 33.5), point(60, 33.5)))
        assertTrue(TripStyle.isBreak(point(0, 33.5), point(61, 33.5)))
        assertTrue(TripStyle.isBreak(point(0, 33.5), point(5, 33.5, segment = "s2")))
    }

    @Test
    fun runsChangeColourWithTheAverageSpeedOfEachStretch() {
        val points =
            listOf(point(0, 33.500, 1f), point(5, 33.501, 1f), point(10, 33.502, 20f), point(15, 33.503, 20f))
        val runs = TripStyle.runs(points, TripStyle.speedsKmh(points))
        // 3.6 km/h, then (3.6 + 72) / 2 = 37.8 km/h, then 72 km/h.
        assertEquals(listOf(0, 2, 3), runs.map { it.band })
        // Consecutive runs share their end point, so the line has no hole.
        assertEquals(runs[0].points.last(), runs[1].points.first())
        assertEquals(runs[1].points.last(), runs[2].points.first())
    }

    @Test
    fun runsAndLinesStopAtBreaks() {
        val points = listOf(
            point(0, 33.500, 5f),
            point(5, 33.501, 5f),
            point(10, 33.502, 5f, segment = "s2"),
            point(15, 33.503, 5f, segment = "s2"),
            // Alone after a gap of more than a minute: nothing to draw.
            point(200, 33.504, 5f, segment = "s2"),
        )
        val runs = TripStyle.runs(points, TripStyle.speedsKmh(points))
        assertEquals(2, runs.size)
        assertEquals(listOf("p0", "p5"), runs[0].points.map { it.id })
        assertEquals(listOf("p10", "p15"), runs[1].points.map { it.id })
        val lines = TripStyle.lines(points).map { line -> line.map { it.id } }
        assertEquals(listOf(listOf("p0", "p5"), listOf("p10", "p15")), lines)
    }

    @Test
    fun aTripWithOnePointHasNoLine() {
        assertTrue(TripStyle.lines(listOf(point(0, 33.5))).isEmpty())
        assertTrue(TripStyle.lines(emptyList()).isEmpty())
    }
}
