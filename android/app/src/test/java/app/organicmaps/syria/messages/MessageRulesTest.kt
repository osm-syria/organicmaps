package app.organicmaps.syria.messages

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageRulesTest {
    private val day = 24 * 60 * 60 * 1000L
    private val zone: ZoneId = ZoneOffset.ofHours(3)
    private val now = LocalDate.of(2026, 12, 30).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
    private val phone = PhoneFacts(
        installedAtMs = now - 10 * day,
        lastOpenedAtMs = now - 3 * day,
        unrestrictedBattery = false,
        appRelease = "2026.12.04-2",
        build = "apk",
        mapOutdated = true,
        trips = 4,
        recording = false,
        sdk = 33,
        model = "BYD Seal",
        carScreen = false,
        language = "ar",
        zone = zone,
    )

    private fun matches(vararg rules: Pair<String, Any?>, facts: PhoneFacts = phone) =
        MessageRules(mapOf(*rules)).matches(facts, now)

    @Test
    fun noRules_matchEveryPhone() = assertTrue(matches())

    @Test
    fun installDate_beforeAfterAndWithinDays() {
        // Installed on 2026-12-20.
        assertTrue(matches("installedAfter" to "2026-12-20"))
        assertFalse(matches("installedAfter" to "2026-12-21"))
        assertTrue(matches("installedBefore" to "2026-12-21"))
        assertFalse(matches("installedBefore" to "2026-12-20"))
        assertTrue(matches("installedWithinDays" to 10))
        assertFalse(matches("installedWithinDays" to 9))
    }

    @Test
    fun notOpenedForDays() {
        assertTrue(matches("notOpenedForDays" to 3))
        assertFalse(matches("notOpenedForDays" to 4))
    }

    @Test
    fun battery_versionBuildAndMap() {
        assertTrue(matches("battery" to "limited"))
        assertFalse(matches("battery" to "unrestricted"))
        assertTrue(matches("appOlderThan" to "2026.12.30-6"))
        assertFalse(matches("appOlderThan" to "2026.12.04-2"))
        assertFalse(matches("appOlderThan" to "2026.12.30-6", facts = phone.copy(appRelease = null)))
        assertTrue(matches("builds" to listOf("apk", "huawei")))
        assertFalse(matches("builds" to listOf("play")))
        assertTrue(matches("mapOutdated" to true))
        assertFalse(matches("mapOutdated" to true, facts = phone.copy(mapOutdated = false)))
    }

    @Test
    fun tripsRecordingDeviceAndLanguage() {
        assertFalse(matches("tripsNever" to true))
        assertTrue(matches("tripsNever" to true, facts = phone.copy(trips = 0)))
        assertTrue(matches("tripsAtLeast" to 4))
        assertFalse(matches("tripsAtLeast" to 5))
        assertFalse(matches("recordingNow" to true))
        assertTrue(matches("androidMin" to 33, "androidMax" to 34))
        assertFalse(matches("androidMin" to 34))
        assertTrue(matches("modelContains" to "byd"))
        assertFalse(matches("modelContains" to "Kia"))
        assertFalse(matches("carScreen" to true))
        assertTrue(matches("language" to "ar"))
        assertFalse(matches("language" to "en"))
    }

    @Test
    fun allRulesMustHold_andUnknownRulesNeverMatch() {
        assertFalse(matches("battery" to "limited", "language" to "en"))
        assertFalse(matches("governorate" to "Damascus"))
    }

    @Test
    fun releases_comparedByDateThenBuild() {
        assertEquals("2026.12.30-6", MessageRules.releaseOf("2026.12.30-6-Google-debug"))
        assertEquals(null, MessageRules.releaseOf("dev"))
        assertTrue(MessageRules.compareReleases("2026.12.30-10", "2026.12.30-9") > 0)
        assertTrue(MessageRules.compareReleases("2026.11.29-3", "2026.12.04-2") < 0)
        assertEquals(0, MessageRules.compareReleases("2026.12.30-6", "2026.12.30-6"))
    }
}
