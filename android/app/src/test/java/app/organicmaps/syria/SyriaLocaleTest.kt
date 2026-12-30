package app.organicmaps.syria

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyriaLocaleTest {
    @Test
    fun forgottenLanguageFallsBackToTheChosenOne() {
        assertEquals("ar", SyriaLocale.languageToUse("", "ar"))
        assertEquals("en", SyriaLocale.languageToUse("", "en"))
    }

    @Test
    fun androidLanguageWinsWhenItHasOne() {
        assertEquals("en", SyriaLocale.languageToUse("en", "ar"))
        assertEquals("ar", SyriaLocale.languageToUse("ar", "en"))
        assertEquals("ar", SyriaLocale.languageToUse("ar-SY,en", "en"))
        assertEquals("en", SyriaLocale.languageToUse("en-GB", "ar"))
    }

    @Test
    fun restartOnlyForARealChange() {
        // Same language as the map core: nothing to ask, also when Android forgot and got it back.
        assertFalse(SyriaLocale.restartNeeded("ar", "ar", null))
        // Changed by the user: asked once.
        assertTrue(SyriaLocale.restartNeeded("en", "ar", null))
        assertFalse(SyriaLocale.restartNeeded("en", "ar", "en"))
        // Changed back before restarting: the core already speaks it.
        assertFalse(SyriaLocale.restartNeeded("ar", "ar", "en"))
        // Before the application started there is nothing to compare with.
        assertFalse(SyriaLocale.restartNeeded("en", null, null))
    }
}
