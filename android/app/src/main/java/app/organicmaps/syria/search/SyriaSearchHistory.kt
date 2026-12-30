package app.organicmaps.syria.search

import android.content.Context
import androidx.core.content.edit
import app.organicmaps.sdk.search.SearchRecents
import app.organicmaps.sdk.util.Config
import org.json.JSONArray

/**
 * Recent searches of the Syria search. Organic Maps' own list (`SearchRecents`) cannot remove one search, so this
 * keeps its own, and takes Organic Maps' searches once, the first time.
 */
object SyriaSearchHistory {
    private const val PREFS = "syria_search_history"
    private const val KEY = "queries"
    private const val KEY_IMPORTED = "imported"
    private const val MAX = 30

    fun all(context: Context): List<String> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_IMPORTED, false)) importOrganicMaps(context)
        val json = JSONArray(prefs.getString(KEY, "[]"))
        return List(json.length()) { json.getString(it) }
    }

    fun add(context: Context, query: String) {
        val text = query.trim()
        if (text.isEmpty() || !Config.isSearchHistoryEnabled()) return
        save(context, listOf(text) + all(context).filterNot { it.equals(text, ignoreCase = true) })
    }

    fun remove(context: Context, query: String) = save(context, all(context) - query)

    /** The recent searches that contain [text], for the rows above the results. */
    fun matching(context: Context, text: String, limit: Int): List<String> {
        val needle = text.trim()
        if (needle.isEmpty()) return emptyList()
        return all(context).filter { it.contains(needle, ignoreCase = true) && it != needle }.take(limit)
    }

    private fun importOrganicMaps(context: Context) {
        SearchRecents.refresh()
        val theirs = List(SearchRecents.getSize()) { SearchRecents.get(it) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString(
                KEY,
                JSONArray(theirs.map(String::trim).filter(String::isNotEmpty).distinct().take(MAX)).toString(),
            )
            putBoolean(KEY_IMPORTED, true)
        }
    }

    private fun save(context: Context, queries: List<String>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString(KEY, JSONArray(queries.take(MAX)).toString())
        }
    }
}
