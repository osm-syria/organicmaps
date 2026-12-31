package app.organicmaps.syria.tracking

import kotlin.math.abs

/**
 * A trip left open while the device was off. A car screen loses power or sleeps without telling the app, and a car
 * that is off sends no position, so [StillWatch] never ends the trip. When nothing was heard for [LIMIT_MS], the trip
 * ends where it was last recorded, without time or distance for the hours the device was off.
 */
object TripGap {
    /** The same ten minutes as the automatic stop when not moving. */
    const val LIMIT_MS = StillWatch.STILL_MS

    /**
     * [lastHeardMs]: the last position received; [lastRecordedMs]: the last stored point, or the start of the segment
     * without points. Returns the trip's end time, or null to keep recording. A clock moved back by more than the
     * limit (a car screen without a clock battery) counts as a gap too.
     */
    fun endOf(lastHeardMs: Long, lastRecordedMs: Long, nowMs: Long, limitMs: Long = LIMIT_MS): Long? =
        if (abs(nowMs - lastHeardMs) >= limitMs) lastRecordedMs else null

    /** How an open trip found after a gap is closed. */
    data class Ending(val segmentId: String, val endedAt: Long, val movingTimeS: Long, val gapMs: Long)

    /**
     * Decides for an open trip in the outbox, before it is restored. [lastPointMs]: the last point of its open
     * segment. Paused trips stay as they are: the user paused them on purpose.
     */
    fun stale(session: Session, segments: List<Segment>, lastPointMs: Long?, nowMs: Long): Ending? {
        if (session.status != TrackingDb.STATUS_ACTIVE) return null
        val open = segments.lastOrNull()?.takeIf { it.endedAt == null } ?: return null
        val lastMs = lastPointMs ?: open.startedAt
        val endedAt = endOf(lastMs, lastMs, nowMs) ?: return null
        val completedMs = segments.sumOf { s -> s.endedAt?.let { it - s.startedAt } ?: 0L }
        val movingMs = completedMs + (endedAt - open.startedAt).coerceAtLeast(0)
        return Ending(open.id, endedAt, movingMs / 1000, nowMs - lastMs)
    }
}
