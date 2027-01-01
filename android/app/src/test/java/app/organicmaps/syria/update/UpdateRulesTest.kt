package app.organicmaps.syria.update

import android.app.Application
import app.organicmaps.syria.SyriaVersionHistory
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Robolectric provides the real org.json that the parser uses.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class UpdateRulesTest {
    private val versionJson = """
        {"notes": {"ar": "• جديد", "en": "• New"},
         "google": {"versionCode": 26120501, "versionName": "2026.12.05-1-Google", "minVersionCode": 26112903,
                    "url": "https://example.org/g.apk"},
         "huawei": {"versionCode": 42897617, "versionName": "2026.12.05-1-Huawei", "url": "https://example.org/h.apk",
                    "size": 44040192, "sha256": "ABCDEF0123"}}
    """.trimIndent()

    private fun version(name: String) = SyriaVersionHistory.version(name, listOf("Note of $name"))

    @Test
    fun versionCode_ordersByDateThenBuild() {
        assertEquals(26112903L, UpdateRules.versionCode("2026.11.29-3-Google-debug"))
        assertNull(UpdateRules.versionCode("dev"))
        assertTrue(UpdateRules.versionCode("2026.12.01-1")!! > UpdateRules.versionCode("2026.11.30-9")!!)
        assertTrue(UpdateRules.versionCode("2026.11.29-12")!! > UpdateRules.versionCode("2026.11.29-3")!!)
    }

    @Test
    fun versionName_isTheInverseWithLatinDigits() {
        val default = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar"))
            assertEquals("2026.11.29-3", UpdateRules.versionName(26112903))
            assertEquals("2027.01.02-12", UpdateRules.versionName(27010212))
        } finally {
            Locale.setDefault(default)
        }
    }

    @Test
    fun parseRelease_takesTheFlavorAndLanguage() {
        val google = UpdateRules.parseRelease(versionJson, "google", "ar")!!
        assertEquals(26120501L, google.code)
        assertEquals("2026.12.05-1", google.name)
        assertEquals(26112903L, google.minCode)
        assertEquals("https://example.org/g.apk", google.url)
        assertEquals("• جديد", google.notes)
        val huawei = UpdateRules.parseRelease(versionJson, "huawei", "en")!!
        assertEquals("No minimum means none", 0L, huawei.minCode)
        assertEquals("• New", huawei.notes)
        assertNull(UpdateRules.parseRelease(versionJson, "fdroid", "en"))
    }

    @Test
    fun parseRelease_sizeAndSha256WhenPublished() {
        val google = UpdateRules.parseRelease(versionJson, "google", "en")!!
        assertEquals("Not published: not checked", 0L, google.size)
        assertEquals("", google.sha256)
        val huawei = UpdateRules.parseRelease(versionJson, "huawei", "en")!!
        assertEquals(44040192L, huawei.size)
        assertEquals("abcdef0123", huawei.sha256)
    }

    @Test
    fun percent_nullWithoutSize() {
        assertNull(UpdateRules.percent(0, 0))
        assertNull(UpdateRules.percent(5_000_000, 0))
        assertEquals(0, UpdateRules.percent(0, 200))
        assertEquals(25, UpdateRules.percent(50, 200))
        assertEquals(100, UpdateRules.percent(200, 200))
        assertEquals("Never over 100", 100, UpdateRules.percent(250, 200))
    }

    @Test
    fun newerAndRequired() {
        val release = UpdateRules.parseRelease(versionJson, "google", "en")!!
        assertTrue(UpdateRules.isNewer(release, 26112903))
        assertFalse(UpdateRules.isNewer(release, 26120501))
        assertFalse("A local build after the release", UpdateRules.isNewer(release, 26120602))
        assertFalse(UpdateRules.isRequired(release, 26112903))
        assertTrue(UpdateRules.isRequired(release, 26112807))
    }

    @Test
    fun showDot_untilSeenButAlwaysWhenRequired() {
        assertFalse(UpdateRules.showDot(null, false, 0))
        assertTrue(UpdateRules.showDot(26120501, false, 0))
        assertFalse(UpdateRules.showDot(26120501, false, 26120501))
        assertTrue("The next version shows it again", UpdateRules.showDot(26120602, false, 26120501))
        assertTrue(UpdateRules.showDot(26120501, true, 26120501))
    }

    @Test
    fun newerVersions_afterTheInstalledUpToTheLatest() {
        val history = listOf("2026.12.06-1", "2026.12.05-1", "2026.11.29-3", "2026.11.28-7", "2026.11.27-2")
            .map { version(it) }
        val names = { installed: String, latest: String ->
            UpdateRules.newerVersions(history, installed, latest).map { it.name }
        }
        assertEquals(listOf("2026.12.05-1", "2026.11.29-3"), names("2026.11.28-7-Huawei", "2026.12.05-1"))
        assertEquals(listOf("2026.12.05-1"), names("2026.11.29-3", "2026.12.05-1"))
        assertEquals(emptyList<String>(), names("2026.12.05-1", "2026.12.05-1"))
        assertEquals("A development build has no date", emptyList<String>(), names("dev", "2026.12.05-1"))
    }
}
