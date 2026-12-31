package app.organicmaps.syria.abroad

import org.json.JSONArray
import org.json.JSONObject

/**
 * Which maps come from the Syria Organic Maps server and which from the Organic Maps servers. Our server has World,
 * Syria and the neighbouring maps (maps-pipeline/update_from_om.py COUNTRY_IDS in syria-om-api); every other map of
 * data/countries.json is downloaded from Organic Maps' own mirrors, at the same data version.
 */
object OwnMaps {
    const val SYRIA = "Syria"

    /** The maps of our server besides World and WorldCoasts, Syria first. Must match the pipeline's COUNTRY_IDS. */
    val COUNTRY_IDS = listOf(
        SYRIA,
        "Lebanon",
        "Jordan",
        "Iraq_North",
        "Iraq_South",
        "Turkey_Mediterranean Region",
        "Turkey_Southeastern Anatolia Region",
    )

    val MAP_IDS = setOf("World", "WorldCoasts") + COUNTRY_IDS

    /** The terrain blocks (contour lines) our server mirrors: Syria's. */
    val TERRAIN_BLOCKS = setOf("N30E030", "N30E035", "N30E040", "N33E035", "N35E030", "N36E035", "N37E040")

    // The main mirrors keep older data versions for months; the smaller ones drop them sooner (checked 2026-12-31).
    val OTHER_SERVERS = listOf("https://cdn.organicmaps.app/", "https://cdn-us1.organicmaps.app/")
    val OTHER_TERRAIN_SERVERS =
        OTHER_SERVERS + listOf("https://cdn-nl1.organicmaps.app/", "https://cdn-uk1.organicmaps.app/")

    @JvmStatic
    fun isOwn(countryId: String?): Boolean = countryId in MAP_IDS

    /** The downloader configuration (platform/servers_list.hpp MetaConfig) for our server at [ourUrl]. */
    fun serversJson(ourUrl: String): String {
        val ours = JSONArray().put(ourUrl)
        return JSONObject()
            .put("servers", ours)
            .put("terrainServers", ours)
            .put("otherServers", JSONArray(OTHER_SERVERS))
            .put("otherTerrainServers", JSONArray(OTHER_TERRAIN_SERVERS))
            .put("ownMaps", JSONArray(MAP_IDS.toList()))
            .put("ownTerrain", JSONArray(TERRAIN_BLOCKS.toList()))
            .toString()
    }
}
