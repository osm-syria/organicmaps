package app.organicmaps.syria.messages

import android.app.Application
import app.organicmaps.syria.messages.AppMessages.Decision
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Robolectric provides the real org.json that the parser uses.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AppMessagesTest {
    private val now = 1_800_000_000_000L
    private val phone = PhoneFacts(
        installedAtMs = now - 100_000_000L,
        lastOpenedAtMs = now,
        unrestrictedBattery = true,
        appRelease = "2026.12.30-6",
        build = "apk",
        mapOutdated = false,
        trips = 0,
        recording = false,
        sdk = 34,
        model = "Pixel",
        carScreen = false,
        language = "en",
    )

    private fun message(rules: String = "{}", target: String = "map", expires: String = "2027-12-31T00:00:00Z") =
        AppMessage.parse(
            JSONObject(
                """
                {"id": "8f0c8c5e-7f1e-4d55-9d0f-5f0a2b9a1c11",
                 "title": {"ar": "عنوان", "en": ""}, "body": {"ar": "نص", "en": "Text"},
                 "tap": {"target": "$target"},
                 "buttons": [{"labelAr": "افتح", "labelEn": "Open", "target": "place", "lat": 33.5, "lon": 36.3,
                              "value": "Square"}],
                 "rules": $rules, "expiresAt": "$expires"}
                """,
            ),
        )

    @Test
    fun parse_takesTextActionsAndRules() {
        val m = message("""{"builds": ["apk"], "tripsAtLeast": 1}""")
        // Arabic when there is no English.
        assertEquals("عنوان", m.title("en"))
        assertEquals("Text", m.body("en"))
        assertEquals("نص", m.body("ar"))
        assertEquals("Open", m.buttonLabel(0, "en"))
        assertEquals(MessageAction("place", "Square", 33.5, 36.3), m.buttons[0].second)
        assertEquals(false, m.rules.matches(phone, now))
        assertEquals(true, m.rules.matches(phone.copy(trips = 2), now))
    }

    @Test
    fun decide_showsOnceADay_waitsForRules_andNeverDuringARecordingUnlessAboutIt() {
        fun decide(m: AppMessage, facts: PhoneFacts = phone, shownToday: Boolean = false, canNotify: Boolean = true) =
            AppMessages.decide(m, facts, now, shownToday, canNotify)
        assertEquals(Decision.SHOW, decide(message()))
        assertEquals(Decision.WAIT, decide(message(), shownToday = true))
        assertEquals(Decision.NOTIFICATIONS_OFF, decide(message(), canNotify = false))
        assertEquals(Decision.EXPIRED, decide(message(expires = "2020-01-01T00:00:00Z")))
        assertEquals(Decision.NOT_MATCHING, decide(message("""{"battery": "limited"}""")))
        val recording = phone.copy(recording = true)
        assertEquals(Decision.WAIT, decide(message(), recording))
        assertEquals(Decision.SHOW, decide(message(target = "battery_setting"), recording))
        assertEquals(Decision.SHOW, decide(message("""{"recordingNow": true}"""), recording))
    }
}
