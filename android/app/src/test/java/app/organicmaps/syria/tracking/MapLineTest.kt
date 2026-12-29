package app.organicmaps.syria.tracking

import app.organicmaps.syria.tracking.MapLine.AtStart
import org.junit.Assert.assertEquals
import org.junit.Test

class MapLineTest {
    private fun decide(ours: Boolean, recording: Boolean, tripOpen: Boolean, widgetPlaced: Boolean = false) =
        MapLine.decide(ours, recording, tripOpen, widgetPlaced)

    @Test
    fun ourLineOfAnOpenTripIsKept() {
        assertEquals(AtStart.KEEP, decide(ours = true, recording = true, tripOpen = true))
        // Paused: the engine does not record, the points stay for the resumed trip.
        assertEquals(AtStart.KEEP, decide(ours = true, recording = false, tripOpen = true))
        assertEquals(AtStart.KEEP, decide(ours = true, recording = true, tripOpen = true, widgetPlaced = true))
    }

    @Test
    fun ourLineOfAnEndedTripIsDiscarded() {
        // The trip ended while the map engine was not loaded.
        assertEquals(AtStart.DISCARD, decide(ours = true, recording = true, tripOpen = false))
        // Ended while paused: the engine kept the points of the earlier segments.
        assertEquals(AtStart.DISCARD, decide(ours = true, recording = false, tripOpen = false))
        assertEquals(AtStart.DISCARD, decide(ours = true, recording = true, tripOpen = false, widgetPlaced = true))
    }

    @Test
    fun aRecordingLeftByAnOlderVersionIsOurs() {
        assertEquals(AtStart.DISCARD, decide(ours = false, recording = true, tripOpen = false))
        assertEquals(AtStart.KEEP, decide(ours = false, recording = true, tripOpen = true))
    }

    @Test
    fun theWidgetsRecordingIsLeftToOrganicMaps() {
        assertEquals(AtStart.NOT_OURS, decide(ours = false, recording = true, tripOpen = false, widgetPlaced = true))
        assertEquals(AtStart.NOT_OURS, decide(ours = false, recording = true, tripOpen = true, widgetPlaced = true))
    }

    @Test
    fun nothingRecordedIsNotOurs() {
        assertEquals(AtStart.NOT_OURS, decide(ours = false, recording = false, tripOpen = false))
        assertEquals(AtStart.NOT_OURS, decide(ours = false, recording = false, tripOpen = true))
    }
}
