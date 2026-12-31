package app.organicmaps.syria.abroad

import app.organicmaps.sdk.downloader.CountryItem

/** When the map open on a place without a downloaded map suggests downloading the map of that place. */
object MapSuggestionRules {
    /** "Not now" hides the card for that map this long. */
    const val DISMISS_MS = 30L * 24 * 60 * 60 * 1000

    /**
     * [countryId] is the map covering the position (empty outside every map), [status] its CountryItem status:
     * only a map that is not downloaded, downloading or queued is suggested. Syria never is: the app downloads it
     * on the first start. [routing]: navigating or planning a route, the card would cover the route panel.
     */
    fun shouldSuggest(countryId: String?, status: Int, dismissedAtMs: Long?, nowMs: Long, routing: Boolean): Boolean {
        if (countryId.isNullOrEmpty() || countryId == OwnMaps.SYRIA || routing) return false
        if (status != CountryItem.STATUS_DOWNLOADABLE) return false
        return dismissedAtMs == null || nowMs - dismissedAtMs !in 0 until DISMISS_MS
    }
}
