package app.organicmaps.syria.tracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TripGapTest {
    private val t0 = 1_700_000_000_000L
    private val minute = 60_000L
    private val limit = TripGap.LIMIT_MS

    private fun session(status: String = TrackingDb.STATUS_ACTIVE) =
        Session("s", status, t0, null, null, 12_000.0, 900, 180, false, t0)

    private val firstSegment = Segment("g1", "s", 0, t0, t0 + 20 * minute)
    private val openSegment = Segment("g2", "s", 1, t0 + 30 * minute, null)

    @Test
    fun limitIsTheAutoStopTime() {
        assertEquals(10 * minute, limit)
    }

    @Test
    fun recentTripIsRestored() {
        val lastPoint = t0 + 50 * minute
        assertNull(TripGap.stale(session(), listOf(firstSegment, openSegment), lastPoint, lastPoint + 2 * minute))
    }

    @Test
    fun tripLeftOpenOvernightEndsAtItsLastPoint() {
        val lastPoint = t0 + 50 * minute
        val now = lastPoint + 20 * 60 * minute
        val ending = TripGap.stale(session(), listOf(firstSegment, openSegment), lastPoint, now)!!
        assertEquals("g2", ending.segmentId)
        assertEquals(lastPoint, ending.endedAt)
        // 20 minutes in the closed segment and 20 in the open one, none of the night.
        assertEquals(40 * 60L, ending.movingTimeS)
        assertEquals(20 * 60 * minute, ending.gapMs)
    }

    @Test
    fun segmentWithoutPointsEndsAtItsStart() {
        val now = openSegment.startedAt + 60 * minute
        val ending = TripGap.stale(session(), listOf(firstSegment, openSegment), null, now)!!
        assertEquals(openSegment.startedAt, ending.endedAt)
        assertEquals(20 * 60L, ending.movingTimeS)
    }

    @Test
    fun pausedTripIsLeftAsItIs() {
        val closed = openSegment.copy(endedAt = t0 + 40 * minute)
        val now = t0 + 30 * 60 * minute
        assertNull(TripGap.stale(session(TrackingDb.STATUS_PAUSED), listOf(firstSegment, closed), null, now))
        // An active trip whose last segment is closed is restored as paused, so it is left too.
        assertNull(TripGap.stale(session(), listOf(firstSegment, closed), null, now))
    }

    @Test
    fun endsAtExactlyTheLimit() {
        val lastPoint = t0 + 50 * minute
        val segments = listOf(firstSegment, openSegment)
        assertNull(TripGap.stale(session(), segments, lastPoint, lastPoint + limit - 1))
        assertEquals(lastPoint, TripGap.stale(session(), segments, lastPoint, lastPoint + limit)!!.endedAt)
    }

    @Test
    fun clockMovedBackCountsAsAGap() {
        val lastPoint = t0 + 50 * minute
        assertEquals(lastPoint, TripGap.endOf(lastPoint, lastPoint, lastPoint - 365 * 24 * 60 * minute))
        assertNull(TripGap.endOf(lastPoint, lastPoint, lastPoint - minute))
    }

    @Test
    fun runningServiceEndsAtTheLastRecordedPointAfterASleep() {
        val recorded = t0 + 5 * minute
        val heard = t0 + 7 * minute
        // Positions kept coming without being stored (inaccurate indoors): no gap.
        assertNull(TripGap.endOf(heard, recorded, heard + 5 * minute))
        // The car screen slept: the trip ends at the last stored point, not at the last position heard.
        assertEquals(recorded, TripGap.endOf(heard, recorded, heard + 8 * 60 * minute))
    }

    @Test
    fun engineStoppedAtTheLastPointCountsNoTimeAfterIt() {
        val engine = TrackingEngine()
        engine.start("s", "g", t0)
        assertEquals(t0, engine.lastRecordedMs())
        engine.offer(TrackingEngine.Fix(36.2, 37.15, null, 5f, 10f, null, t0 + minute, "gps", false))
        assertEquals(t0 + minute, engine.lastRecordedMs())
        val result = engine.stop(engine.lastRecordedMs())
        assertEquals(60L, result.movingTimeS)
    }
}
