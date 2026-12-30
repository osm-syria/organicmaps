package app.organicmaps.syria.search

import app.organicmaps.sdk.search.SearchResult
import org.junit.Assert.assertEquals
import org.junit.Test

class SyriaSearchListTest {
    private fun hit(name: String, meters: Double, open: Int = SearchResult.OPEN_NOW_UNKNOWN, outside: Boolean = false) =
        SyriaHit(true, name, "", if (outside) "outside" else "", meters, 0.0, open)

    private val hits = listOf(
        hit("far", 4_000.0, SearchResult.OPEN_NOW_YES),
        hit("near", 300.0, SearchResult.OPEN_NOW_NO),
        hit("beirut", 50_000.0, SearchResult.OPEN_NOW_YES, outside = true),
        hit("middle", 900.0),
    )

    // The tests keep the distance in lat and whether the point is outside in the address.
    private fun arrange(filters: SyriaFilters, checked: Boolean = true) = SyriaSearchList.arrange(
        hits,
        filters,
        meters = { it.lat },
        isOutside = { if (checked) it.address == "outside" else null },
    )

    @Test
    fun syriaFirst() {
        val arranged = arrange(SyriaFilters())
        assertEquals(listOf("far", "near", "middle"), arranged.inside.map { it.name })
        assertEquals(listOf("beirut"), arranged.outside.map { it.name })
    }

    @Test
    fun uncheckedPointsCountAsInside() {
        assertEquals(4, arrange(SyriaFilters(), checked = false).inside.size)
    }

    @Test
    fun openNow() {
        val arranged = arrange(SyriaFilters(openNow = true))
        assertEquals(listOf("far"), arranged.inside.map { it.name })
        assertEquals(listOf("beirut"), arranged.outside.map { it.name })
    }

    @Test
    fun nearestFirst() {
        assertEquals(listOf("near", "middle", "far"), arrange(SyriaFilters(nearest = true)).inside.map { it.name })
    }

    @Test
    fun withinKm() {
        val arranged = arrange(SyriaFilters(withinKm = 1.0))
        assertEquals(listOf("near", "middle"), arranged.inside.map { it.name })
        assertEquals(0, arranged.outside.size)
        assertEquals(2, arrange(SyriaFilters(withinKm = 1.0, nearest = true)).size)
    }

    @Test
    fun unknownDistanceIsDroppedByDistanceFilter() {
        val arranged = SyriaSearchList.arrange(hits, SyriaFilters(withinKm = 20.0), { null }, { false })
        assertEquals(0, arranged.size)
    }

    @Test
    fun compassPoints() {
        assertEquals(0, SyriaSearchList.compassPoint(0.0))
        assertEquals(0, SyriaSearchList.compassPoint(350.0))
        assertEquals(1, SyriaSearchList.compassPoint(40.0))
        assertEquals(2, SyriaSearchList.compassPoint(90.0))
        assertEquals(4, SyriaSearchList.compassPoint(-180.0))
        assertEquals(6, SyriaSearchList.compassPoint(-90.0))
        assertEquals(7, SyriaSearchList.compassPoint(-30.0))
    }
}
