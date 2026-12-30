package app.organicmaps.syria.update

import android.app.Application
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Robolectric provides the real org.json that the parser uses.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MapUpdateNoticeTest {
    @Test
    fun parseDataVersion_takesTheNewest() {
        assertEquals(261222L, MapUpdateNotice.parseDataVersion("""[{"0": 261222}]"""))
        assertEquals(261222L, MapUpdateNotice.parseDataVersion("""[{"0": 261110}, {"26010101": 261222}]"""))
    }

    @Test
    fun parseDataVersion_nullWhenUnreadable() {
        assertNull(MapUpdateNotice.parseDataVersion("<html>Not found</html>"))
        assertNull(MapUpdateNotice.parseDataVersion("[]"))
    }

    @Test
    fun versionDate_readsYearMonthDay() {
        val date = Calendar.getInstance().apply { time = MapUpdateNotice.versionDate(261222)!! }
        assertEquals(2026, date.get(Calendar.YEAR))
        assertEquals(Calendar.DECEMBER, date.get(Calendar.MONTH))
        assertEquals(22, date.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun versionDate_nullWhenNotADate() {
        assertNull(MapUpdateNotice.versionDate(1234))
        assertNull(MapUpdateNotice.versionDate(261322))
    }
}
