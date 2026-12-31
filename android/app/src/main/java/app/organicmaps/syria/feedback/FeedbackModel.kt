package app.organicmaps.syria.feedback

/** A message of the feedback chat, as kept on the phone. */
data class FeedbackMessage(
    val id: String,
    /** The order on the server; null while the message waits in the outbox. */
    val seq: Int?,
    val fromTeam: Boolean,
    val kind: Kind,
    val text: String?,
    /** The voice note or photo on the phone, once recorded or downloaded. */
    val mediaPath: String?,
    val mediaType: String?,
    val durationMs: Long?,
    val lat: Double?,
    val lon: Double?,
    val accuracy: Float?,
    val createdAtMs: Long,
    /** A user message: seen by the team. A reply: read on this phone. */
    val seenAtMs: Long?,
    val state: State,
    val adminName: String?,
) {
    enum class Kind(val wire: String) {
        TEXT("text"),
        VOICE("voice"),
        IMAGE("image"),
        ;

        companion object {
            fun of(wire: String): Kind = entries.firstOrNull { it.wire == wire } ?: TEXT
        }
    }

    /** Where a message of the user is: waiting to be sent, sent, or refused for good. */
    enum class State { QUEUED, SENT, FAILED }

    val located: Boolean
        get() = lat != null && lon != null
}

/** The marks under a message of the user, like WhatsApp. */
enum class Ticks { CLOCK, FAILED, SENT, SEEN }

object FeedbackRules {
    /** Above this speed (about 10 km/h) the chat is made for a driver: voice only. */
    const val DRIVING_MPS = 10f / 3.6f

    /** A speed older than this is not trusted to say the car moves. */
    const val FRESH_FIX_MS = 15_000L

    const val MAX_VOICE_MS = 2 * 60 * 1000L
    const val MIN_VOICE_MS = 700L

    fun ticks(m: FeedbackMessage): Ticks? = when {
        m.fromTeam -> null
        m.state == FeedbackMessage.State.FAILED -> Ticks.FAILED
        m.state == FeedbackMessage.State.QUEUED -> Ticks.CLOCK
        m.seenAtMs != null -> Ticks.SEEN
        else -> Ticks.SENT
    }

    /** Replies of the team not read on this phone. */
    fun unread(messages: List<FeedbackMessage>): Int = messages.count { it.fromTeam && it.seenAtMs == null }

    /** The newest reply that is not read yet, to tell the server "read up to here". */
    fun readUpTo(messages: List<FeedbackMessage>): Int? =
        messages.filter { it.fromTeam && it.seenAtMs == null }.mapNotNull { it.seq }.maxOrNull()

    /**
     * Voice only while the car moves, unless the user said they are not driving. [fixAgeMs] is how old the last
     * position is; [speedMps] null when the phone does not know.
     */
    fun drivingMode(speedMps: Float?, fixAgeMs: Long, notDriving: Boolean): Boolean =
        !notDriving && speedMps != null && fixAgeMs <= FRESH_FIX_MS && speedMps > DRIVING_MPS
}

/** Web addresses and phone numbers in a message, to make them clickable (the same rules as the dashboard). */
object FeedbackLinks {
    data class Link(val start: Int, val end: Int, val url: String)

    private val LINK = Regex("""(https?://[^\s<>"]+|www\.[^\s<>"]+)|(\+?\d[\d\s-]{5,}\d)""", RegexOption.IGNORE_CASE)
    private val TRAILING = Regex("""[.,;:!?…)\]}'"،؛؟]+$""")

    fun find(text: String): List<Link> = LINK.findAll(text).mapNotNull { m ->
        if (m.groups[1] != null) {
            val value = m.value.replace(TRAILING, "")
            val url = if (value.startsWith("http", ignoreCase = true)) value else "https://$value"
            Link(m.range.first, m.range.first + value.length, url)
        } else {
            val digits = m.value.replace(Regex("[\\s-]"), "")
            if (digits.removePrefix("+").length < 7) null else Link(m.range.first, m.range.last + 1, "tel:$digits")
        }
    }.toList()
}
