package app.organicmaps.syria.feedback

import app.organicmaps.syria.feedback.FeedbackLinks.Link
import app.organicmaps.syria.feedback.FeedbackMessage.Kind
import app.organicmaps.syria.feedback.FeedbackMessage.State
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedbackRulesTest {
    private fun message(seq: Int?, fromTeam: Boolean = false, state: State = State.SENT, seenAtMs: Long? = null) =
        FeedbackMessage(
            "id-$seq",
            seq,
            fromTeam,
            Kind.TEXT,
            "hi",
            null,
            null,
            null,
            null,
            null,
            null,
            0L,
            seenAtMs,
            state,
            null,
        )

    @Test
    fun webAddressesAndPhoneNumbersAreLinks() {
        val text = "See https://example.org/a?b=1. Call +963 944 123 456"
        assertEquals(
            listOf(
                Link(4, 29, "https://example.org/a?b=1"),
                Link(36, 52, "tel:+963944123456"),
            ),
            FeedbackLinks.find(text),
        )
        assertEquals(listOf(Link(0, 11, "https://www.osm.org")), FeedbackLinks.find("www.osm.org، شكراً"))
    }

    @Test
    fun shortNumbersAndPlainTextAreNotLinks() {
        assertEquals(emptyList<Link>(), FeedbackLinks.find("Road 12345 km 40"))
        assertEquals(emptyList<Link>(), FeedbackLinks.find("الطريق مغلق"))
    }

    @Test
    fun ticksFollowTheOutboxAndTheTeam() {
        assertEquals(Ticks.CLOCK, FeedbackRules.ticks(message(null, state = State.QUEUED)))
        assertEquals(Ticks.FAILED, FeedbackRules.ticks(message(null, state = State.FAILED)))
        assertEquals(Ticks.SENT, FeedbackRules.ticks(message(3)))
        assertEquals(Ticks.SEEN, FeedbackRules.ticks(message(3, seenAtMs = 10L)))
        // Replies of the team have no ticks.
        assertNull(FeedbackRules.ticks(message(4, fromTeam = true)))
    }

    @Test
    fun unreadCountsOnlyTheTeamRepliesNotRead() {
        val messages = listOf(
            message(1),
            message(2, fromTeam = true, seenAtMs = 5L),
            message(3, fromTeam = true),
            message(5, fromTeam = true),
            message(null, state = State.QUEUED),
        )
        assertEquals(2, FeedbackRules.unread(messages))
        assertEquals(5, FeedbackRules.readUpTo(messages))
        assertNull(FeedbackRules.readUpTo(messages.take(2)))
    }

    @Test
    fun voiceOnlyWhileTheCarMoves() {
        assertTrue(FeedbackRules.drivingMode(speedMps = 8f, fixAgeMs = 1_000, notDriving = false))
        // Walking pace, an old position, no speed, or a passenger who said so.
        assertFalse(FeedbackRules.drivingMode(speedMps = 1.5f, fixAgeMs = 1_000, notDriving = false))
        assertFalse(FeedbackRules.drivingMode(speedMps = 8f, fixAgeMs = 60_000, notDriving = false))
        assertFalse(FeedbackRules.drivingMode(speedMps = null, fixAgeMs = 1_000, notDriving = false))
        assertFalse(FeedbackRules.drivingMode(speedMps = 8f, fixAgeMs = 1_000, notDriving = true))
    }
}
