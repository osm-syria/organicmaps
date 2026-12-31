package app.organicmaps.syria.messages

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** What the phone knows about itself, for the rules that come with a message. None of it leaves the phone. */
data class PhoneFacts(
    val installedAtMs: Long,
    val lastOpenedAtMs: Long,
    val unrestrictedBattery: Boolean,
    /** The release of the app ("2026.12.30-6"), null for a build without one. */
    val appRelease: String?,
    /** play, apk (from the website) or huawei. */
    val build: String,
    /** A newer map than the one on the phone is published. */
    val mapOutdated: Boolean,
    val trips: Int,
    val recording: Boolean,
    val sdk: Int,
    val model: String,
    val carScreen: Boolean,
    val language: String,
    val zone: ZoneId = ZoneId.systemDefault(),
)

/**
 * The rules an admin chose for a message, checked on the phone (all must hold). A rule this version of the app
 * does not know keeps the message from showing: it was meant for phones that can check it.
 */
class MessageRules(private val rules: Map<String, Any?>) {
    fun matches(facts: PhoneFacts, nowMs: Long): Boolean =
        rules.all { (key, value) -> CHECKS[key]?.invoke(value, facts, nowMs) ?: false }

    /** The message asked for phones that are recording right now (it is about the recording). */
    val forRecording: Boolean
        get() = rules["recordingNow"] == true

    companion object {
        private const val DAY_MS = 24 * 60 * 60 * 1000L
        private val RELEASE = Regex("""^\d{4}\.\d{2}\.\d{2}-\d+""")

        /** Whether each rule of the dashboard holds on this phone, for its value. An unknown rule never holds. */
        private val CHECKS: Map<String, (value: Any?, f: PhoneFacts, nowMs: Long) -> Boolean> = mapOf(
            "installedAfter" to { v, f, _ -> date(v)?.let { !installDate(f).isBefore(it) } ?: false },
            "installedBefore" to { v, f, _ -> date(v)?.let { installDate(f).isBefore(it) } ?: false },
            "installedWithinDays" to { v, f, now -> days(v)?.let { now - f.installedAtMs <= it * DAY_MS } ?: false },
            "notOpenedForDays" to { v, f, now -> days(v)?.let { now - f.lastOpenedAtMs >= it * DAY_MS } ?: false },
            "battery" to { v, f, _ ->
                (v == "unrestricted" && f.unrestrictedBattery) || (v == "limited" && !f.unrestrictedBattery)
            },
            "appOlderThan" to { v, f, _ -> v is String && f.appRelease?.let { compareReleases(it, v) < 0 } == true },
            "builds" to { v, f, _ -> v is List<*> && f.build in v },
            "mapOutdated" to { v, f, _ -> f.mapOutdated == (v == true) },
            "tripsNever" to { v, f, _ -> (f.trips == 0) == (v == true) },
            "tripsAtLeast" to { v, f, _ -> days(v)?.let { f.trips >= it } ?: false },
            "recordingNow" to { v, f, _ -> f.recording == (v == true) },
            "androidMin" to { v, f, _ -> days(v)?.let { f.sdk >= it } ?: false },
            "androidMax" to { v, f, _ -> days(v)?.let { f.sdk <= it } ?: false },
            "modelContains" to { v, f, _ ->
                v is String && v.isNotBlank() && f.model.contains(v.trim(), ignoreCase = true)
            },
            "carScreen" to { v, f, _ -> f.carScreen == (v == true) },
            "language" to { v, f, _ -> f.language == v },
        )

        private fun installDate(f: PhoneFacts): LocalDate =
            Instant.ofEpochMilli(f.installedAtMs).atZone(f.zone).toLocalDate()

        private fun date(value: Any?): LocalDate? = (value as? String)?.let {
            runCatching { LocalDate.parse(it) }.getOrNull()
        }

        private fun days(value: Any?): Long? = (value as? Number)?.toLong()?.takeIf { it >= 0 }

        /** The release in a version name: "2026.12.30-6-Google-debug" is 2026.12.30-6. */
        @JvmStatic
        fun releaseOf(name: String?): String? = name?.let { RELEASE.find(it)?.value }

        /** Orders releases by date, then by the number of the build that day (-10 after -9). */
        @JvmStatic
        fun compareReleases(a: String, b: String): Int {
            val (dateA, buildA) = a.split('-', limit = 2)
            val (dateB, buildB) = b.split('-', limit = 2)
            return if (dateA == dateB) {
                (buildA.toIntOrNull() ?: 0) - (buildB.toIntOrNull() ?: 0)
            } else {
                dateA.compareTo(dateB)
            }
        }
    }
}
