package app.organicmaps.syria.search

import android.app.Application
import android.location.Location
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import app.organicmaps.MwmApplication
import app.organicmaps.R
import app.organicmaps.sdk.Framework
import app.organicmaps.sdk.bookmarks.data.BookmarkManager
import app.organicmaps.sdk.routing.RoutingController
import app.organicmaps.sdk.search.BookmarkSearchListener
import app.organicmaps.sdk.search.SearchEngine
import app.organicmaps.sdk.search.SearchListener
import app.organicmaps.sdk.search.SearchResult
import app.organicmaps.sdk.util.Language
import app.organicmaps.syria.SearchLogger
import app.organicmaps.syria.search.SyriaQuery.Kind
import java.util.concurrent.Executors

/** A place found by the Syria search: from the map ([index] in the engine's results) or the user's lists. */
data class SyriaHit(
    val fromMap: Boolean,
    val name: String,
    val type: String,
    val address: String,
    val lat: Double,
    val lon: Double,
    val openNow: Int = SearchResult.OPEN_NOW_UNKNOWN,
    val index: Int = -1,
    val bookmarkId: Long = -1,
)

data class SyriaFilters(val openNow: Boolean = false, val nearest: Boolean = false, val withinKm: Double? = null)

data class SyriaNote(@StringRes val text: Int, val args: List<String> = emptyList(), val error: Boolean = false)

data class SyriaSearchState(
    val mode: Mode = Mode.CLOSED,
    val query: String = "",
    /** The label shown for a category search; [query] is then the name the engine knows. */
    val label: String? = null,
    val isCategory: Boolean = false,
    val running: Boolean = false,
    val hits: List<SyriaHit> = emptyList(),
    val suggestions: List<SearchResult> = emptyList(),
    val note: SyriaNote? = null,
    val filters: SyriaFilters = SyriaFilters(),
    /** Distances for the filters are measured from here: the place of "near …", the user, or the map. */
    val reference: Pair<Double, Double>? = null,
    /** Bumped when an "outside Syria" check finishes, so the list is arranged again. */
    val outsideChecks: Int = 0,
    /** The list was opened from the results on the map: back returns to them. */
    val fromMap: Boolean = false,
) {
    enum class Mode { CLOSED, TYPING, MAP }
}

/**
 * The Syria search, kept in the activity's ViewModel so a rotation keeps the query and the results. It runs the
 * query read by [SyriaQuery] on Organic Maps' engine, and adds the user's saved places.
 */
class SyriaSearchViewModel(application: Application) :
    AndroidViewModel(application),
    SearchListener,
    BookmarkSearchListener {
    private enum class Phase { IDLE, FIND_PLACE, MAIN }

    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "SyriaSearch").apply { isDaemon = true } }
    private val mutableState = MutableLiveData(SyriaSearchState())
    val state: LiveData<SyriaSearchState> = mutableState
    private val current get() = mutableState.value ?: SyriaSearchState()

    private var timestamp = 0L

    /** Bumped by every search, so work finished on the worker for an older one is dropped. */
    private var generation = 0
    private var pending = false
    private var phase = Phase.IDLE
    private var parsed = SyriaQuery("", Kind.EMPTY)
    private var placeCandidate: SearchResult? = null
    private var mapHits = emptyList<SyriaHit>()
    private var savedHits = emptyList<SyriaHit>()
    private var triedAlternative = false
    private var selectFirst = false
    private var fitOnEnd = false
    private var locale: String? = null
    private val debounced = Runnable {
        pending = false
        run(fromArea = false)
    }

    /** Where the map was when the results were asked for, for "Search this area". */
    var searchedCenter: DoubleArray? = null
        private set
    var searchedScale = 0
        private set

    /** Until then (uptime ms) the map is still moving to the results, and its position becomes the new start. */
    var settlingUntil = 0L
        private set

    init {
        SearchEngine.INSTANCE.addListener(this)
        SearchEngine.INSTANCE.addBookmarkListener(this)
    }

    override fun onCleared() {
        SearchEngine.INSTANCE.removeListener(this)
        SearchEngine.INSTANCE.removeBookmarkListener(this)
        main.removeCallbacksAndMessages(null)
        worker.shutdownNow()
    }

    /** Opens the search screen, with [query] already typed (links from other apps) or empty. */
    fun open(query: String = "", queryLocale: String? = null) {
        // Saved places are searchable only once their lists are indexed.
        BookmarkManager.INSTANCE.categories.forEach { BookmarkManager.INSTANCE.prepareForSearch(it.id) }
        mutableState.value = current.copy(mode = SyriaSearchState.Mode.TYPING, fromMap = false)
        if (query.isNotBlank() && query != current.query) {
            mutableState.value = current.copy(query = query, label = null, isCategory = false, filters = SyriaFilters())
            locale = queryLocale
            run(fromArea = false)
        }
    }

    fun onTextChanged(text: String) {
        val state = current
        if (text == (state.label ?: state.query)) return
        mutableState.value = state.copy(query = text, label = null, isCategory = false, filters = SyriaFilters())
        main.removeCallbacks(debounced)
        if (text.isBlank()) {
            stop()
            mutableState.value =
                current.copy(hits = emptyList(), suggestions = emptyList(), note = null, running = false)
            return
        }
        pending = true
        main.postDelayed(debounced, DEBOUNCE_MS)
    }

    /** The search key or "Show on map": all the results on the map. */
    fun submit() {
        val state = current
        if (state.query.isBlank()) return
        if (pending) run(fromArea = false)
        SyriaSearchHistory.add(getApplication(), state.label ?: state.query)
        SearchLogger.onShowAll(getApplication())
        mutableState.value = current.copy(mode = SyriaSearchState.Mode.MAP)
        fitToResults()
    }

    /** A category chip or cell: searched around the map view at once, with the list in the bottom sheet. */
    fun category(category: SyriaCategory) {
        val context = getApplication<Application>()
        SyriaSearchHistory.add(context, category.label)
        mutableState.value = current.copy(
            mode = SyriaSearchState.Mode.MAP,
            query = category.query + " ",
            label = category.label,
            isCategory = true,
            filters = SyriaFilters(),
        )
        locale = SyriaSearchCategories.locale(context)
        run(fromArea = false)
    }

    fun searchArea() = run(fromArea = true)

    fun setFilters(filters: SyriaFilters) {
        mutableState.value = current.copy(filters = filters)
    }

    fun showList() {
        mutableState.value = current.copy(mode = SyriaSearchState.Mode.TYPING, fromMap = true)
    }

    /** Back from the list: to the results on the map when it was opened from them, otherwise out of the search. */
    fun back() {
        val state = current
        when {
            state.mode == SyriaSearchState.Mode.TYPING && state.fromMap && state.hits.isNotEmpty() ->
                mutableState.value = state.copy(mode = SyriaSearchState.Mode.MAP)

            else -> close()
        }
    }

    /** "Search this area" compares the map with where it was when the results came. */
    fun setSearchedView(center: DoubleArray, scale: Int) {
        searchedCenter = center
        searchedScale = scale
    }

    /** The map moved for a result (its place page): that view becomes where "Search this area" starts from. */
    fun settleView() = settle()

    private fun settle() {
        settlingUntil = SystemClock.uptimeMillis() + SETTLE_MS
    }

    fun close() {
        if (current.mode == SyriaSearchState.Mode.CLOSED) return
        stop()
        SearchEngine.INSTANCE.cancel()
        SearchLogger.onClosed(getApplication())
        mutableState.value = SyriaSearchState()
    }

    fun select(hit: SyriaHit) {
        val context = getApplication<Application>()
        val state = current
        SearchLogger.onResultSelected(context, hit.name, hit.type, hit.lat, hit.lon, hit.index)
        SyriaSearchHistory.add(context, state.label ?: state.query)
        mutableState.value = state.copy(mode = SyriaSearchState.Mode.MAP)
        settle()
        if (hit.fromMap) {
            SearchEngine.INSTANCE.setQuery(state.query)
            SearchEngine.INSTANCE.selectResult(hit.index)
        } else {
            BookmarkManager.INSTANCE.showBookmarkOnMap(hit.bookmarkId)
        }
    }

    private fun stop() {
        main.removeCallbacks(debounced)
        pending = false
        generation++
        phase = Phase.IDLE
        timestamp = System.nanoTime() // Late callbacks of the stopped search are ignored.
        SearchEngine.INSTANCE.cancelInteractiveSearch()
    }

    private fun run(fromArea: Boolean) {
        main.removeCallbacks(debounced)
        val state = current
        parsed = if (state.isCategory) SyriaQuery(state.query, Kind.PLAIN) else SyriaQuery.parse(state.query)
        stop()
        mapHits = emptyList()
        savedHits = emptyList()
        triedAlternative = false
        selectFirst = false
        fitOnEnd = false
        placeCandidate = null
        var filters = state.filters
        if (parsed.openNow) filters = filters.copy(openNow = true)
        parsed.withinKm?.let { filters = filters.copy(withinKm = it) }
        setSearchedView(Framework.nativeGetScreenRectCenter(), Framework.nativeGetDrawScale())
        settle()
        val keepPlace = fromArea && state.reference != null && parsed.place != null
        mutableState.value = state.copy(
            running = true,
            hits = emptyList(),
            suggestions = emptyList(),
            note = null,
            filters = filters,
            reference = if (keepPlace) state.reference else defaultReference(),
        )
        when (parsed.kind) {
            Kind.EMPTY -> mutableState.value = current.copy(running = false)

            Kind.COORDINATES, Kind.LINK -> {
                selectFirst = true
                start(parsed.text, withSaved = false)
            }

            Kind.PHONE -> {
                note(SyriaNote(R.string.syria_search_phone_note))
                start(parsed.text, withSaved = false)
            }

            Kind.REGEX -> runPattern()

            Kind.NEAR, Kind.IN_PLACE -> if (fromArea) start(parsed.text, withSaved = false) else findPlace()

            Kind.COMMAND, Kind.PLAIN -> start(parsed.text, withSaved = !state.isCategory && parsed.kind == Kind.PLAIN)
        }
    }

    private fun start(text: String, withSaved: Boolean) {
        val context = getApplication<Application>()
        val state = current
        val location = userLocation()
        val queryLocale = locale ?: Language.getKeyboardLocale(context)
        locale = null
        timestamp = System.nanoTime()
        phase = Phase.MAIN
        SearchEngine.INSTANCE.setQuery(text)
        val started = SearchEngine.INSTANCE.searchInteractive(
            text,
            state.isCategory,
            queryLocale,
            timestamp,
            true,
            location != null,
            location?.latitude ?: 0.0,
            location?.longitude ?: 0.0,
        )
        if (!started) {
            phase = Phase.IDLE
            mutableState.value = current.copy(running = false)
            return
        }
        SearchLogger.onQuery(
            text,
            queryLocale,
            state.isCategory,
            location != null,
            location?.latitude ?: 0.0,
            location?.longitude ?: 0.0,
        )
        // The same timestamp: the engine drops results older than the newest request (SearchEngine.cpp).
        if (withSaved) SearchEngine.INSTANCE.searchInBookmarks(text, ALL_LISTS, timestamp)
    }

    private fun findPlace() {
        val context = getApplication<Application>()
        val location = userLocation()
        timestamp = System.nanoTime()
        phase = Phase.FIND_PLACE
        val started = SearchEngine.INSTANCE.search(
            context,
            parsed.place.orEmpty(),
            false,
            timestamp,
            location != null,
            location?.latitude ?: 0.0,
            location?.longitude ?: 0.0,
        )
        if (!started) placeNotFound()
    }

    private fun onPlaceFound(place: SearchResult) {
        val zoom = if (parsed.kind == Kind.IN_PLACE) CITY_ZOOM else STREET_ZOOM
        // The search reads the viewport at once; the map follows with its animation.
        Framework.nativeSetSearchViewport(place.lat, place.lon, zoom)
        Framework.nativeSetViewportCenter(place.lat, place.lon, zoom)
        settle()
        mutableState.value = current.copy(
            reference = place.lat to place.lon,
            note = SyriaNote(
                if (parsed.kind == Kind.IN_PLACE) R.string.syria_search_in else R.string.syria_search_near,
                listOf(parsed.text, place.name),
            ),
        )
        start(parsed.text, withSaved = false)
    }

    private fun placeNotFound() {
        note(SyriaNote(R.string.syria_search_place_not_found, listOf(parsed.place.orEmpty())))
        start(parsed.alternative ?: current.query, withSaved = true)
    }

    private fun runPattern() {
        val regex = parsed.regex
        if (regex == null) {
            mutableState.value =
                current.copy(running = false, note = SyriaNote(R.string.syria_search_pattern_error, error = true))
            return
        }
        note(SyriaNote(R.string.syria_search_pattern_note))
        val saved = allSavedPlaces()
        val requested = generation
        worker.execute {
            val found = SyriaQuery.filter(regex, saved, PATTERN_BUDGET_MS) { it.name }
            main.post {
                if (requested != generation) return@post
                if (found == null) patternTooSlow() else savedHits = found.take(MAX_SAVED)
                publish()
            }
        }
        if (parsed.text.isEmpty()) {
            mutableState.value = current.copy(running = false)
        } else {
            start(parsed.text, withSaved = false)
        }
    }

    private fun patternTooSlow() {
        stop()
        mutableState.value = current.copy(
            running = false,
            hits = emptyList(),
            note = SyriaNote(R.string.syria_search_pattern_slow, error = true),
        )
    }

    private fun allSavedPlaces(): List<SyriaHit> = BookmarkManager.INSTANCE.categories.flatMap { category ->
        category.bookmarkIds.asList().mapNotNull(::savedHit)
    }

    private fun savedHit(id: Long): SyriaHit? {
        val info = BookmarkManager.INSTANCE.getBookmarkInfo(id) ?: return null
        return SyriaHit(false, info.name, info.featureType, info.address, info.lat, info.lon, bookmarkId = id)
    }

    override fun onResultsUpdate(results: Array<SearchResult>, timestamp: Long) {
        if (timestamp != this.timestamp) return
        if (phase == Phase.FIND_PLACE) {
            placeCandidate = results.firstOrNull { it.type == SearchResult.TYPE_RESULT } ?: placeCandidate
            return
        }
        SearchLogger.onResults(results.size)
        val hits = results.withIndex().filter { it.value.type == SearchResult.TYPE_RESULT }.map { (index, result) ->
            val description = result.description
            SyriaHit(
                fromMap = true,
                name = result.name.ifEmpty { description?.localizedFeatureType.orEmpty() },
                type = description?.localizedFeatureType.orEmpty(),
                address = description?.region.orEmpty(),
                lat = result.lat,
                lon = result.lon,
                openNow = description?.openNow ?: SearchResult.OPEN_NOW_UNKNOWN,
                index = index,
            )
        }
        val suggestions = results.filter { it.type != SearchResult.TYPE_RESULT }
        if (selectFirst && hits.isNotEmpty()) {
            selectFirst = false
            select(hits.first())
        }
        val regex = parsed.regex
        if (regex == null) {
            mapHits = hits
            mutableState.value = current.copy(suggestions = suggestions)
            publish()
            return
        }
        val requested = generation
        worker.execute {
            val found = SyriaQuery.filter(regex, hits, PATTERN_BUDGET_MS) { it.name }
            main.post {
                if (requested != generation) return@post
                if (found == null) patternTooSlow() else mapHits = found
                publish()
            }
        }
    }

    override fun onResultsEnd(timestamp: Long) {
        if (timestamp != this.timestamp) return
        if (phase == Phase.FIND_PLACE) {
            val place = placeCandidate
            if (place == null) placeNotFound() else onPlaceFound(place)
            return
        }
        val alternative = parsed.alternative
        if (mapHits.isEmpty() && savedHits.isEmpty() && !triedAlternative && parsed.kind == Kind.PLAIN &&
            !current.isCategory && alternative != null
        ) {
            triedAlternative = true
            note(SyriaNote(R.string.syria_search_also, listOf(parsed.text, alternative)))
            start(alternative, withSaved = true)
            return
        }
        phase = Phase.IDLE
        mutableState.value = current.copy(running = false)
        if (fitOnEnd) {
            fitOnEnd = false
            fitToResults()
        }
    }

    override fun onBookmarkSearchResultsUpdate(bookmarkIds: LongArray?, timestamp: Long) =
        onSaved(bookmarkIds, timestamp)

    override fun onBookmarkSearchResultsEnd(bookmarkIds: LongArray?, timestamp: Long) = onSaved(bookmarkIds, timestamp)

    private fun onSaved(ids: LongArray?, timestamp: Long) {
        if (timestamp != this.timestamp || ids == null) return
        savedHits = ids.take(MAX_SAVED).mapNotNull(::savedHit)
        publish()
    }

    private fun publish() {
        val hits = mapHits + savedHits
        mutableState.value = current.copy(hits = hits)
        // Arrange the list again once the points are known to be in Syria or not.
        hits.filter { OutsideSyria.cached(it.lat, it.lon) == null }.forEach { hit ->
            OutsideSyria.check(hit.lat, hit.lon) {
                mutableState.value =
                    current.copy(outsideChecks = current.outsideChecks + 1)
            }
        }
    }

    private fun fitToResults() {
        // During navigation the map follows the position; the results are only marked on it.
        if (RoutingController.get().isNavigating) return
        settle()
        if (phase == Phase.IDLE) SearchEngine.INSTANCE.updateViewportWithLastResults() else fitOnEnd = true
    }

    private fun note(note: SyriaNote) {
        mutableState.value = current.copy(note = note)
    }

    private fun userLocation(): Location? = MwmApplication.from(getApplication()).locationHelper.savedLocation

    private fun defaultReference(): Pair<Double, Double> {
        userLocation()?.let { return it.latitude to it.longitude }
        val center = Framework.nativeGetScreenRectCenter()
        return center[0] to center[1]
    }

    companion object {
        private const val DEBOUNCE_MS = 250L
        private const val PATTERN_BUDGET_MS = 300L
        private const val MAX_SAVED = 20
        private const val ALL_LISTS = -1L // kml::kInvalidMarkGroupId: every indexed list.
        private const val STREET_ZOOM = 15
        private const val CITY_ZOOM = 12
        private const val SETTLE_MS = 2000L
    }
}
