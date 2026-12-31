package app.organicmaps.syria.abroad

import app.organicmaps.sdk.downloader.CountryItem

/**
 * The top of the download screen: "Syria and neighbouring countries" (the maps of our server, Syria first), then
 * "Maps of other countries (from Organic Maps)" with the map of the user's place on top ("Near me") and the
 * countries A to Z. The sections are categories below CountryItem.CATEGORY_NEAR_ME, so the list sorts them first.
 */
object DownloaderSections {
    const val CATEGORY_SYRIA = -2
    const val CATEGORY_NEIGHBOURS = -1

    @JvmStatic
    fun isOwnSection(category: Int): Boolean = category < CountryItem.CATEGORY_NEAR_ME

    /** Arranges the root list given by MapManager.nativeListItems. */
    @JvmStatic
    fun arrangeRoot(items: MutableList<CountryItem>) {
        val leaves = OwnMaps.COUNTRY_IDS.map { CountryItem.fill(it) }
        // Iraq: both its maps are ours, so the group is not listed again with the other countries.
        // Maps at the top level (Syria, Lebanon, Jordan) have the root as their parent.
        val groups = leaves.mapNotNull { it.topmostParentId }.filter { it.isNotEmpty() && !CountryItem.isRoot(it) }
        val ownGroups = groups.groupingBy { it }.eachCount()
            .filter { (group, own) -> own == CountryItem.fill(group).totalChildCount }
            .keys
        arrange(items, leaves, ownGroups)
    }

    /** [ownLeaves] are filled items of [OwnMaps.COUNTRY_IDS]; root items of [ownGroups] have only those maps. */
    fun arrange(items: MutableList<CountryItem>, ownLeaves: List<CountryItem>, ownGroups: Set<String>) {
        items.removeAll { OwnMaps.isOwn(it.id) || it.id in ownGroups }
        for (leaf in ownLeaves) {
            leaf.category = if (leaf.id == OwnMaps.SYRIA) CATEGORY_SYRIA else CATEGORY_NEIGHBOURS
            items.add(leaf)
        }
    }
}
