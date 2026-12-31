package app.organicmaps.syria.messages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageTargetTest {
    /** The API's NOTIFICATION_TARGETS: every one has a page in the app. */
    private val apiTargets = listOf(
        "map", "place", "search", "category", "download_maps", "update_maps", "recording", "my_trips", "my_places",
        "incoming_places", "send_to_devices", "settings", "battery_setting", "notification_settings", "sign_in",
        "account", "about", "version_history", "app_update", "privacy", "website_page", "web_link",
    )

    @Test
    fun everyTargetOfTheApi_isKnown() {
        assertEquals(apiTargets, MessageTarget.entries.map { it.key })
        apiTargets.forEach { assertEquals(it, MessageTarget.of(it).key) }
    }

    @Test
    fun unknownTarget_opensTheMap() {
        assertEquals(MessageTarget.MAP, MessageTarget.of("a_page_added_later"))
        assertEquals(MessageTarget.MAP, MessageTarget.of(null))
    }

    @Test
    fun onlyRecordingTargets_mayInterruptARecording() {
        assertTrue(MessageTarget.RECORDING.aboutRecording)
        assertTrue(MessageTarget.MY_TRIPS.aboutRecording)
        assertTrue(MessageTarget.BATTERY_SETTING.aboutRecording)
        assertFalse(MessageTarget.SEARCH.aboutRecording)
    }

    @Test
    fun placeAndSearch_useTheAppsOwnLinks() {
        assertEquals(
            "om://map?ll=33.5138,36.2765&n=%D8%B3%D8%A7%D8%AD%D8%A9%20%D8%A7%D9%84%D8%A3%D9%85%D9%88%D9%8A%D9%8A%D9%86",
            MessageTarget.placeUri(33.5138, 36.2765, "ساحة الأمويين"),
        )
        assertEquals("om://map?ll=33.5,36.2", MessageTarget.placeUri(33.5, 36.2, null))
        assertEquals("om://search?query=fuel%20%26%20bakery", MessageTarget.searchUri("fuel & bakery"))
    }

    @Test
    fun websitePagesAndLinks_stayOnHttps() {
        val site = "https://organicmaps.openstreetmap.sy/"
        assertEquals(
            "https://organicmaps.openstreetmap.sy/privacy.html",
            MessageTarget.websiteUrl(site, "/privacy.html"),
        )
        assertNull(MessageTarget.websiteUrl(site, "//evil.example/x"))
        assertNull(MessageTarget.websiteUrl(site, "https://evil.example"))
        assertEquals("https://example.com/a", MessageTarget.webLink(" https://example.com/a "))
        assertNull(MessageTarget.webLink("http://example.com"))
        assertNull(MessageTarget.webLink("javascript:alert(1)"))
    }
}
