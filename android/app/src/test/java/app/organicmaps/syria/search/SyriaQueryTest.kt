package app.organicmaps.syria.search

import app.organicmaps.syria.search.SyriaQuery.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyriaQueryTest {
    @Test
    fun emptyAndPlain() {
        assertEquals(Kind.EMPTY, SyriaQuery.parse("   ").kind)
        val q = SyriaQuery.parse("  صيدلية  ")
        assertEquals(Kind.PLAIN, q.kind)
        assertEquals("صيدلية", q.text)
        assertFalse(q.openNow)
        assertNull(q.withinKm)
    }

    @Test
    fun debugCommandsAreLeftAlone() {
        for (command in listOf("?dark", "?debug-info", "mapstyle:vehicle_dark", "?emulateJavaCrash")) {
            val q = SyriaQuery.parse(command)
            assertEquals(Kind.COMMAND, q.kind)
            assertEquals(command, q.text)
        }
    }

    @Test
    fun arabicDigitsAndCommas() {
        assertEquals("0123456789", SyriaQuery.foldDigits("٠١٢٣٤٥٦٧٨٩"))
        assertEquals("0123456789", SyriaQuery.foldDigits("۰۱۲۳۴۵۶۷۸۹"))
        assertEquals("33.51, 36.29", SyriaQuery.foldDigits("٣٣٫٥١، ٣٦٫٢٩"))
    }

    @Test
    fun decimalCoordinates() {
        for (text in listOf("33.51, 36.29", "٣٣٫٥١، ٣٦٫٢٩", "33.51 36.29", "33.51;36.29", "-33.5, 151.2")) {
            val q = SyriaQuery.parse(text)
            assertEquals(text, Kind.COORDINATES, q.kind)
        }
        assertEquals("33.51, 36.29", SyriaQuery.parse("٣٣٫٥١، ٣٦٫٢٩").text)
        // Out of range, or no decimals: not coordinates.
        assertEquals(Kind.PLAIN, SyriaQuery.parse("95.1, 36.2").kind)
        assertNull(SyriaQuery.coordinates("1234 5678"))
    }

    @Test
    fun degreesMinutesSeconds() {
        val english = SyriaQuery.parse("33°30'45\"N 36°17'30\"E")
        assertEquals(Kind.COORDINATES, english.kind)
        val arabic = SyriaQuery.parse("٣٣°٣٠'٤٥\" ش ٣٦°١٧'٣٠\" ق")
        assertEquals(Kind.COORDINATES, arabic.kind)
        assertEquals("33°30'45\" N 36°17'30\" E", arabic.text)
        assertEquals("33.5 N 36.3 E", SyriaQuery.parse("33.5 شمال 36.3 شرق").text)
    }

    @Test
    fun links() {
        val ours = SyriaQuery.parse("https://organicmaps.openstreetmap.sy/l/o4B4pYZsRs/Name")
        assertEquals(Kind.LINK, ours.kind)
        assertEquals("https://omaps.app/o4B4pYZsRs/Name", ours.text)
        for (link in listOf("geo:33.51,36.29", "https://www.google.com/maps/@33.51,36.29,15z", "om://o4B4pYZsRs")) {
            val q = SyriaQuery.parse(link)
            assertEquals(link, Kind.LINK, q.kind)
            assertEquals(link, q.text)
        }
    }

    @Test
    fun phoneNumbers() {
        for (phone in listOf("0944 123 456", "+963 11 2234567", "٠٩٤٤١٢٣٤٥٦")) {
            assertEquals(phone, Kind.PHONE, SyriaQuery.parse(phone).kind)
        }
        assertEquals("0944123456", SyriaQuery.parse("٠٩٤٤١٢٣٤٥٦").text)
    }

    @Test
    fun nearAPlace() {
        val q = SyriaQuery.parse("صيدلية قرب ساحة الأمويين")
        assertEquals(Kind.NEAR, q.kind)
        assertEquals("صيدلية", q.text)
        assertEquals("ساحة الأمويين", q.place)
        // The whole text is tried when the place is not found.
        assertEquals("صيدلية قرب ساحة الأمويين", q.alternative)
        assertEquals("ساحة الأمويين", SyriaQuery.parse("مطعم بالقرب من ساحة الأمويين").place)
        assertEquals(Kind.NEAR, SyriaQuery.parse("فرن جنب الجامع الأموي").kind)
        val english = SyriaQuery.parse("pharmacy near Umayyad Square")
        assertEquals("pharmacy", english.text)
        assertEquals("Umayyad Square", english.place)
    }

    @Test
    fun inAPlace() {
        val q = SyriaQuery.parse("مطاعم في حلب")
        assertEquals(Kind.IN_PLACE, q.kind)
        assertEquals("مطاعم", q.text)
        assertEquals("حلب", q.place)
        assertEquals("Homs", SyriaQuery.parse("hotels in Homs").place)
    }

    @Test
    fun openNowAndDistance() {
        val q = SyriaQuery.parse("صيدلية مفتوحة الآن ضمن ٢ كم")
        assertEquals(Kind.PLAIN, q.kind)
        assertEquals("صيدلية", q.text)
        assertTrue(q.openNow)
        assertEquals(2.0, q.withinKm!!, 0.0)
        val english = SyriaQuery.parse("pharmacy open now within 1.5 km")
        assertEquals("pharmacy", english.text)
        assertTrue(english.openNow)
        assertEquals(1.5, english.withinKm!!, 0.0)
        val near = SyriaQuery.parse("صيدلية مفتوح الان قرب ساحة الأمويين")
        assertEquals(Kind.NEAR, near.kind)
        assertTrue(near.openNow)
        assertEquals("ساحة الأمويين", near.place)
    }

    @Test
    fun abbreviations() {
        assertEquals("شارع بغداد", SyriaQuery.parse("ش. بغداد").text)
        assertEquals("عيادة دكتور سامي", SyriaQuery.parse("عيادة د.سامي").text)
    }

    @Test
    fun article() {
        assertEquals("المواساة", SyriaQuery.toggleArticle("مواساة"))
        assertEquals("مشفى المواساة", SyriaQuery.toggleArticle("مشفى مواساة"))
        assertEquals("مواساة", SyriaQuery.toggleArticle("المواساة"))
        assertEquals("المواساة", SyriaQuery.parse("مواساة").alternative)
        // Short words and Latin text are left alone.
        assertNull(SyriaQuery.toggleArticle("الب"))
        assertNull(SyriaQuery.toggleArticle("pharmacy"))
    }

    @Test
    fun regularExpressions() {
        val q = SyriaQuery.parse("/^مطعم.*(الشام|دمشق)$/")
        assertEquals(Kind.REGEX, q.kind)
        assertNotNull(q.regex)
        assertFalse(q.regexError)
        // The engine gets the pattern's longest word.
        assertEquals("الشام", q.text)
        assertTrue(q.regex!!.containsMatchIn("مطعم باب الشام"))
        assertFalse(q.regex!!.containsMatchIn("مقهى الشام"))
        assertTrue(SyriaQuery.parse("/pharmacy/i").regex!!.containsMatchIn("Al-Kindi Pharmacy"))
        assertEquals("", SyriaQuery.parse("/^.{3}$/").text)
    }

    @Test
    fun brokenAndLongPatterns() {
        val broken = SyriaQuery.parse("/مطعم(/")
        assertEquals(Kind.REGEX, broken.kind)
        assertTrue(broken.regexError)
        assertNull(broken.regex)
        val long = SyriaQuery.parse("/" + "a".repeat(SyriaQuery.MAX_PATTERN_LENGTH + 1) + "/")
        assertTrue(long.regexError)
    }

    @Test
    fun slowPatternStopsInTime() {
        // The backreference keeps the JVM from caching its way out of the backtracking: seconds without the limit.
        val slow = SyriaQuery.parse("/((a+)+)\\2b/").regex!!
        val names = listOf("a".repeat(30))
        val start = System.nanoTime()
        assertNull(SyriaQuery.filter(slow, names, 100) { it })
        assertTrue("stopped after about 100 ms", System.nanoTime() - start < 2_000_000_000L)
        val fast = SyriaQuery.parse("/الشام/").regex!!
        assertEquals(listOf("باب الشام"), SyriaQuery.filter(fast, listOf("باب الشام", "حلب", null), 100) { it })
    }

    @Test
    fun parsingIsFast() {
        val queries = listOf("صيدلية قرب ساحة الأمويين", "٣٣٫٥١، ٣٦٫٢٩", "مطاعم في حلب", "/^مطعم.*$/", "مواساة")
        SyriaQuery.parse("warm up")
        val start = System.nanoTime()
        repeat(100) { queries.forEach(SyriaQuery::parse) }
        val perQueryMs = (System.nanoTime() - start) / 1e6 / (100 * queries.size)
        assertTrue("parse takes $perQueryMs ms", perQueryMs < 5)
    }
}
