package app.organicmaps.syria.abroad

import android.app.Application
import app.organicmaps.sdk.downloader.CountryItem
import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Robolectric provides the real org.json.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MapSuggestionTest {
    private val munich = "Germany_Free State of Bavaria_Upper Bavaria_Munchen"
    private val now = 1_800_000_000_000L
    private val day = 24 * 60 * 60 * 1000L

    @Test
    fun ourServer_servesSyriaTheNeighboursAndWorld() {
        for (id in listOf("World", "WorldCoasts", "Syria", "Lebanon", "Jordan", "Iraq_North", "Iraq_South")) {
            assertTrue(id, OwnMaps.isOwn(id))
        }
        assertTrue(OwnMaps.isOwn("Turkey_Mediterranean Region"))
        assertTrue(OwnMaps.isOwn("Turkey_Southeastern Anatolia Region"))
        assertEquals("Syria", OwnMaps.COUNTRY_IDS.first())
    }

    @Test
    fun organicMaps_servesEveryOtherMap() {
        assertFalse(OwnMaps.isOwn(munich))
        assertFalse(OwnMaps.isOwn("Turkey_Aegean Region"))
        assertFalse(OwnMaps.isOwn("Israel"))
        assertFalse(OwnMaps.isOwn(null))
        assertFalse(OwnMaps.isOwn(""))
    }

    @Test
    fun serversJson_givesTheCoreBothLists() {
        val json = JSONObject(OwnMaps.serversJson("https://maps.example/"))
        assertEquals("https://maps.example/", json.getJSONArray("servers").getString(0))
        assertEquals("https://maps.example/", json.getJSONArray("terrainServers").getString(0))
        val others = json.getJSONArray("otherServers")
        assertTrue((0 until others.length()).all { others.getString(it).endsWith(".organicmaps.app/") })
        val own = json.getJSONArray("ownMaps").let { list -> (0 until list.length()).map { list.getString(it) } }
        assertEquals(OwnMaps.MAP_IDS, own.toSet())
        assertEquals(7, json.getJSONArray("ownTerrain").length())
    }

    @Test
    fun bundledCountries_listTheWholeWorldAndOurMaps() {
        val countries = File("../../data/countries.json").readText()
        for (id in OwnMaps.MAP_IDS) assertTrue(id, countries.contains("\"id\": \"$id\""))
        assertTrue(countries.contains("\"id\": \"$munich\""))
        val grid = JSONObject(File("../../data/twm_grid.json").readText())
        assertTrue(grid.getJSONObject("mwms").has(munich))
        for (block in OwnMaps.TERRAIN_BLOCKS) {
            assertTrue(
                block,
                grid.getJSONObject("mwms").getJSONArray("Syria").toString().contains(block),
            )
        }
    }

    @Test
    fun card_showsForAMapNotDownloaded() {
        assertTrue(suggest(munich))
        // A neighbour's map not downloaded yet: from our server, suggested too.
        assertTrue(suggest("Lebanon"))
    }

    @Test
    fun card_neverInSyriaOrOutsideEveryMap() {
        assertFalse(suggest("Syria"))
        assertFalse(suggest(""))
        assertFalse(suggest(null))
    }

    @Test
    fun card_notForAMapDownloadedOrOnItsWay() {
        for (status in listOf(
            CountryItem.STATUS_DONE,
            CountryItem.STATUS_UPDATABLE,
            CountryItem.STATUS_PROGRESS,
            CountryItem.STATUS_ENQUEUED,
            CountryItem.STATUS_APPLYING,
            CountryItem.STATUS_FAILED,
        )) {
            assertFalse("status $status", suggest(munich, status = status))
        }
    }

    @Test
    fun notNow_hidesItFor30Days() {
        assertFalse(suggest(munich, dismissedAt = now - day))
        assertFalse(suggest(munich, dismissedAt = now - 29 * day))
        assertTrue(suggest(munich, dismissedAt = now - 30 * day))
        // A clock set back does not hide it for ever.
        assertTrue(suggest(munich, dismissedAt = now + day))
    }

    @Test
    fun card_notWhileNavigating() {
        assertFalse(suggest(munich, navigating = true))
    }

    @Test
    fun downloadScreen_listsOurMapsFirstThenTheOthers() {
        fun item(id: String, category: Int = CountryItem.CATEGORY_AVAILABLE) = CountryItem(id).also {
            it.name = id
            it.category = category
        }
        val items = mutableListOf(
            item("Germany"),
            item("Iraq"),
            item("Lebanon"),
            item("Syria"),
            item("Turkey"),
            item("Syria", CountryItem.CATEGORY_NEAR_ME),
        )
        val leaves = OwnMaps.COUNTRY_IDS.map { item(it) }
        DownloaderSections.arrange(items, leaves, setOf("Iraq"))
        items.sort()
        assertEquals(OwnMaps.COUNTRY_IDS.first(), items.first().id)
        assertEquals(DownloaderSections.CATEGORY_SYRIA, items.first().category)
        assertEquals(OwnMaps.COUNTRY_IDS.toSet(), items.take(7).map { it.id }.toSet())
        assertTrue(items.take(7).all { DownloaderSections.isOwnSection(it.category) })
        // Türkiye has other regions: it stays with the other countries; Iraq has only ours.
        assertEquals(listOf("Germany", "Turkey"), items.drop(7).map { it.id })
    }

    private fun suggest(
        id: String?,
        status: Int = CountryItem.STATUS_DOWNLOADABLE,
        dismissedAt: Long? = null,
        navigating: Boolean = false,
    ) = MapSuggestionRules.shouldSuggest(id, status, dismissedAt, now, navigating)
}
