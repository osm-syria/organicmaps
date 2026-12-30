package app.organicmaps.syria.search

import app.organicmaps.sdk.search.SearchResult

/** A row of the Syria search lists. */
sealed interface SyriaRow {
    data class Header(val text: String) : SyriaRow

    data class Recent(val query: String, val removable: Boolean) : SyriaRow

    data class Suggestion(val text: String, val suggestion: String) : SyriaRow

    data class Category(val category: SyriaCategory) : SyriaRow

    data class Result(val hit: SyriaHit, val outside: Boolean) : SyriaRow

    data class Note(val text: String, val error: Boolean) : SyriaRow

    data class ShowOnMap(val text: String) : SyriaRow
}

object SyriaSearchList {
    /** The results that pass [filters], split into those in Syria and those outside. */
    data class Arranged(val inside: List<SyriaHit>, val outside: List<SyriaHit>) {
        val size get() = inside.size + outside.size
    }

    /**
     * Applies [filters] to [hits] and puts the results in Syria first. [meters] measures from the filters' reference
     * point (null when unknown), [isOutside] is null while a point has not been checked: it then counts as inside.
     */
    fun arrange(
        hits: List<SyriaHit>,
        filters: SyriaFilters,
        meters: (SyriaHit) -> Double?,
        isOutside: (SyriaHit) -> Boolean?,
    ): Arranged {
        var kept = hits
        if (filters.openNow) kept = kept.filter { it.openNow == SearchResult.OPEN_NOW_YES }
        filters.withinKm?.let { km -> kept = kept.filter { hit -> meters(hit)?.let { it <= km * 1000 } ?: false } }
        if (filters.nearest) kept = kept.sortedBy { meters(it) ?: Double.MAX_VALUE }
        val (outside, inside) = kept.partition { isOutside(it) == true }
        return Arranged(inside, outside)
    }

    /** One of eight compass points (0 = north, clockwise) for a bearing in degrees. */
    fun compassPoint(bearing: Double): Int = Math.floorMod(Math.round(bearing / 45.0).toInt(), 8)
}
