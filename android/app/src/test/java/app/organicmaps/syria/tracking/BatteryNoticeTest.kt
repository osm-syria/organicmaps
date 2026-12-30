package app.organicmaps.syria.tracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryNoticeTest {
    private val day = 24L * 60 * 60 * 1000
    private val now = 100 * day

    @Test
    fun neverOnceUnrestricted() {
        assertFalse(BatteryNotice.shouldAsk(BackgroundMode.UNRESTRICTED, 0, now))
        assertFalse(BatteryNotice.shouldAsk(BackgroundMode.UNRESTRICTED, now - 30 * day, now))
    }

    @Test
    fun firstTimeWhenNotUnrestricted() {
        assertTrue(BatteryNotice.shouldAsk(BackgroundMode.OPTIMIZED, 0, now))
        assertTrue(BatteryNotice.shouldAsk(BackgroundMode.RESTRICTED, 0, now))
    }

    @Test
    fun atMostOnceAWeek() {
        assertFalse(BatteryNotice.shouldAsk(BackgroundMode.OPTIMIZED, now - 1, now))
        assertFalse(BatteryNotice.shouldAsk(BackgroundMode.OPTIMIZED, now - 6 * day, now))
        assertTrue(BatteryNotice.shouldAsk(BackgroundMode.OPTIMIZED, now - 7 * day, now))
        assertTrue(BatteryNotice.shouldAsk(BackgroundMode.RESTRICTED, now - 8 * day, now))
    }

    @Test
    fun clockSetBackAsksAgain() {
        assertTrue(BatteryNotice.shouldAsk(BackgroundMode.OPTIMIZED, now + day, now))
    }

    @Test
    fun phoneMakers() {
        assertEquals(PhoneMaker.SAMSUNG, PhoneMaker.of("samsung", "samsung"))
        assertEquals(PhoneMaker.XIAOMI, PhoneMaker.of("Xiaomi", "Redmi"))
        assertEquals(PhoneMaker.XIAOMI, PhoneMaker.of("Xiaomi", "POCO"))
        assertEquals(PhoneMaker.HUAWEI, PhoneMaker.of("HUAWEI", "HUAWEI"))
        assertEquals(PhoneMaker.HUAWEI, PhoneMaker.of("HONOR", "HONOR"))
        assertEquals(PhoneMaker.OPPO, PhoneMaker.of("OnePlus", "OnePlus"))
        assertEquals(PhoneMaker.OPPO, PhoneMaker.of("realme", "realme"))
        assertEquals(PhoneMaker.VIVO, PhoneMaker.of("vivo", "iQOO"))
        assertEquals(PhoneMaker.OTHER, PhoneMaker.of("Google", "google"))
        assertEquals(PhoneMaker.OTHER, PhoneMaker.of(null, null))
    }
}
