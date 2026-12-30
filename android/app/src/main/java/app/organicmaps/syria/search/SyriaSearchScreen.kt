package app.organicmaps.syria.search

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.location.Location
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognizerIntent
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import app.organicmaps.R
import app.organicmaps.maplayer.MapButtonsController
import app.organicmaps.maplayer.MapButtonsViewModel
import app.organicmaps.sdk.Framework
import app.organicmaps.sdk.util.Utils
import app.organicmaps.syria.SyriaPrefs
import app.organicmaps.syria.search.SyriaSearchState.Mode
import app.organicmaps.widget.placepage.PlacePageViewModel
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.chip.Chip
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow

/**
 * The Syria search screen over the map: a full-screen list while typing, then the results on the map with a bottom
 * sheet. It is a view of the activity, not a fragment, so it needs no state of its own: [SyriaSearchViewModel] keeps
 * the query and the results across rotations.
 */
class SyriaSearchScreen(
    private val activity: FragmentActivity,
    /** Opens Organic Maps' own search screen with a query, for the commands only it runs. */
    private val organicMaps: OrganicMapsSearch,
) : SyriaSearchAdapter.Listener {
    fun interface OrganicMapsSearch {
        fun open(query: String)
    }

    private val viewModel = ViewModelProvider(activity)[SyriaSearchViewModel::class.java]
    private val root: CoordinatorLayout
    private val typing: View
    private val list: RecyclerView
    private val sheet: View
    private val sheetBehavior: BottomSheetBehavior<View>
    private val sheetTitle: TextView
    private val results: RecyclerView
    private val top: View
    private val input: EditText
    private val progress: ProgressBar
    private val mic: ImageButton
    private val clear: ImageButton
    private val thisArea: View
    private val typingAdapter = SyriaSearchAdapter(this)
    private val resultsAdapter = SyriaSearchAdapter(this)
    private val voice: ActivityResultLauncher<Intent>
    private val voiceAvailable = isVoiceAvailable(activity)
    private val main = Handler(Looper.getMainLooper())
    private val poll = Runnable { checkMapMoved() }
    private var placePageOpen = false
    private var shownMode = Mode.CLOSED
    private var writing = false

    init {
        val coordinator = activity.findViewById<ViewGroup>(R.id.coordinator)
        root =
            LayoutInflater.from(activity).inflate(R.layout.syria_search_screen, coordinator, false) as CoordinatorLayout
        // Above the map and Organic Maps' search, below the routing panel and the place page.
        coordinator.addView(root, coordinator.indexOfChild(activity.findViewById(R.id.search_container_fragment)) + 1)
        typing = root.findViewById(R.id.syria_search_typing)
        list = root.findViewById(R.id.syria_search_list)
        sheet = root.findViewById(R.id.syria_search_sheet)
        sheetBehavior = BottomSheetBehavior.from(sheet)
        sheetTitle = root.findViewById(R.id.syria_search_sheet_title)
        results = root.findViewById(R.id.syria_search_results)
        top = root.findViewById(R.id.syria_search_top)
        input = root.findViewById(R.id.syria_search_input)
        progress = root.findViewById(R.id.syria_search_progress)
        mic = root.findViewById(R.id.syria_search_mic)
        clear = root.findViewById(R.id.syria_search_clear)
        thisArea = root.findViewById(R.id.syria_search_this_area)
        voice = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val text = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (result.resultCode == Activity.RESULT_OK && !text.isNullOrBlank()) {
                viewModel.open()
                input.setText(text)
                input.setSelection(text.length)
            }
        }
        setUpViews()
        val pages = ViewModelProvider(activity)[PlacePageViewModel::class.java]
        pages.mapObject.observe(activity) { mapObject ->
            if (placePageOpen && mapObject == null) viewModel.settleView()
            placePageOpen = mapObject != null
            render()
        }
        ViewModelProvider(activity)[MapButtonsViewModel::class.java].layoutMode.observe(activity) { mode ->
            // Route planning and navigation have their own panels at the top.
            if (mode != MapButtonsController.LayoutMode.regular) viewModel.close()
        }
        viewModel.state.observe(activity) { render() }
        // Turned off in the settings: back to Organic Maps' search.
        SyriaPrefs.advancedSearch(activity).observe(activity) { enabled -> if (!enabled) viewModel.close() }
    }

    /** Opens the search screen; [query] comes from a link of another app, or is empty. */
    fun open(query: String = "", locale: String? = null) {
        viewModel.open(query, locale)
    }

    fun openVoice() {
        if (!voiceAvailable) {
            Toast.makeText(activity, R.string.syria_search_voice_unavailable, Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH)
            // Arabic first, as most places in Syria are named in Arabic.
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, VOICE_LANGUAGE)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, VOICE_LANGUAGE)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, activity.getString(R.string.syria_search_hint))
        try {
            voice.launch(intent)
        } catch (ignored: android.content.ActivityNotFoundException) {
            Toast.makeText(activity, R.string.syria_search_voice_unavailable, Toast.LENGTH_SHORT).show()
        }
    }

    fun category(category: SyriaCategory) = viewModel.category(category)

    val isOpen get() = viewModel.state.value?.mode != Mode.CLOSED

    /** @return true when the back press closed something of the search. */
    fun onBackPressed(): Boolean {
        if (!isOpen) return false
        viewModel.back()
        return true
    }

    private fun setUpViews() {
        val columns = if (activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) 6 else 4
        list.layoutManager = GridLayoutManager(activity, columns).apply {
            spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                override fun getSpanSize(position: Int): Int {
                    val row = typingAdapter.currentList.getOrNull(position)
                    return if (row != null && SyriaSearchAdapter.isCategory(row)) 1 else columns
                }
            }
        }
        list.adapter = typingAdapter
        // The list hides the keyboard when scrolled, so the rows under it can be reached.
        list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(view: RecyclerView, newState: Int) {
                if (newState == RecyclerView.SCROLL_STATE_DRAGGING) hideKeyboard()
            }
        })
        results.layoutManager = LinearLayoutManager(activity)
        results.adapter = resultsAdapter

        sheetBehavior.isFitToContents = false
        sheetBehavior.state = BottomSheetBehavior.STATE_HALF_EXPANDED

        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit

            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit

            override fun afterTextChanged(s: Editable?) {
                if (writing) return
                val text = s?.toString().orEmpty()
                if (text.trim() in SyriaQuery.ORGANIC_MAPS_COMMANDS) {
                    viewModel.close()
                    organicMaps.open(text.trim())
                    return
                }
                viewModel.onTextChanged(text)
            }
        })
        input.setOnEditorActionListener { _, action, _ ->
            if (action != EditorInfo.IME_ACTION_SEARCH) return@setOnEditorActionListener false
            showOnMap()
            true
        }
        // On the map the box shows the query; tapping it goes back to the list to change it.
        input.setOnClickListener { if (viewModel.state.value?.mode == Mode.MAP) viewModel.showList() }
        input.setOnFocusChangeListener { _, focused ->
            if (focused && viewModel.state.value?.mode == Mode.MAP) viewModel.showList()
        }
        root.findViewById<View>(R.id.syria_search_back).setOnClickListener { viewModel.back() }
        clear.setOnClickListener {
            if (viewModel.state.value?.mode == Mode.MAP) {
                viewModel.close()
            } else {
                input.setText("")
            }
        }
        mic.setOnClickListener { openVoice() }
        thisArea.setOnClickListener {
            thisArea.visibility = View.GONE
            viewModel.searchArea()
        }
        setUpFilters()

        if (activity.resources.getDimensionPixelSize(R.dimen.syria_search_bar_width) > 0) {
            val width = activity.resources.getDimensionPixelSize(R.dimen.syria_search_bar_width)
            top.updateLayoutParams { this.width = width }
            sheet.updateLayoutParams<CoordinatorLayout.LayoutParams> {
                this.width = width
                gravity = android.view.Gravity.CENTER_HORIZONTAL
            }
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            top.updatePadding(top = bars.top)
            results.updatePadding(bottom = bars.bottom)
            list.updatePadding(bottom = bars.bottom)
            insets
        }
        top.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            val boxBottom = top.top + root.findViewById<View>(R.id.syria_search_screen_box).bottom
            if (list.paddingTop != boxBottom) list.updatePadding(top = boxBottom)
            if (sheetBehavior.expandedOffset != boxBottom) sheetBehavior.expandedOffset = boxBottom
        }
    }

    private fun setUpFilters() {
        val openNow = root.findViewById<Chip>(R.id.syria_filter_open_now)
        val nearest = root.findViewById<Chip>(R.id.syria_filter_nearest)
        openNow.setOnClickListener { update { it.copy(openNow = openNow.isChecked) } }
        nearest.setOnClickListener { update { it.copy(nearest = nearest.isChecked) } }
        for ((id, km) in KM_CHIPS) {
            val chip = root.findViewById<Chip>(id)
            chip.text = activity.getString(R.string.syria_search_within_km, km.toString())
            chip.setOnClickListener { update { it.copy(withinKm = if (chip.isChecked) km.toDouble() else null) } }
        }
        val typed = root.findViewById<Chip>(R.id.syria_filter_km_typed)
        typed.setOnClickListener { update { it.copy(withinKm = null) } }
    }

    private fun update(change: (SyriaFilters) -> SyriaFilters) {
        val filters = viewModel.state.value?.filters ?: SyriaFilters()
        viewModel.setFilters(change(filters))
    }

    private fun showOnMap() {
        hideKeyboard()
        viewModel.submit()
    }

    private fun render() {
        val state = viewModel.state.value ?: return
        val mode = state.mode
        val modeChanged = mode != shownMode
        shownMode = mode
        root.visibility = if (mode == Mode.CLOSED) View.GONE else View.VISIBLE
        if (mode == Mode.CLOSED) {
            hideKeyboard()
            input.clearFocus()
            writeInput("")
            thisArea.visibility = View.GONE
            main.removeCallbacks(poll)
            return
        }
        typing.visibility = if (mode == Mode.TYPING) View.VISIBLE else View.GONE
        sheet.visibility = if (mode == Mode.MAP && !placePageOpen) View.VISIBLE else View.GONE
        writeInput(state.label ?: state.query)
        val hasText = input.text.isNotEmpty()
        clear.visibility = if (hasText || mode == Mode.MAP) View.VISIBLE else View.GONE
        mic.visibility = if (!hasText && voiceAvailable && mode == Mode.TYPING) View.VISIBLE else View.GONE
        progress.visibility = if (state.running) View.VISIBLE else View.GONE
        input.isFocusableInTouchMode = mode == Mode.TYPING
        input.isCursorVisible = mode == Mode.TYPING

        val arranged = arrange(state)
        if (mode == Mode.TYPING) {
            typingAdapter.submitList(typingRows(state, arranged))
            if (modeChanged) {
                thisArea.visibility = View.GONE
                main.removeCallbacks(poll)
                showKeyboard()
            }
        } else {
            resultsAdapter.submitList(sheetRows(state, arranged))
            sheetTitle.text = if (state.running && arranged.size == 0) {
                activity.getString(R.string.syria_search_searching)
            } else {
                activity.getString(R.string.syria_search_results, arranged.size)
            }
            renderFilters(state.filters)
            if (modeChanged) {
                hideKeyboard()
                input.clearFocus()
                sheetBehavior.state = BottomSheetBehavior.STATE_HALF_EXPANDED
            }
            main.removeCallbacks(poll)
            if (placePageOpen) thisArea.visibility = View.GONE else main.postDelayed(poll, POLL_MS)
        }
    }

    private fun writeInput(text: String) {
        if (input.text.toString() == text) return
        writing = true
        input.setText(text)
        input.setSelection(text.length)
        writing = false
    }

    private fun renderFilters(filters: SyriaFilters) {
        root.findViewById<Chip>(R.id.syria_filter_open_now).isChecked = filters.openNow
        root.findViewById<Chip>(R.id.syria_filter_nearest).isChecked = filters.nearest
        for ((id, km) in KM_CHIPS) root.findViewById<Chip>(id).isChecked = filters.withinKm == km.toDouble()
        val typed = root.findViewById<Chip>(R.id.syria_filter_km_typed)
        val km = filters.withinKm
        if (km == null || KM_CHIPS.any { it.second.toDouble() == km }) {
            typed.visibility = View.GONE
        } else {
            typed.text = activity.getString(R.string.syria_search_within_km, formatKm(km))
            typed.isChecked = true
            typed.visibility = View.VISIBLE
        }
    }

    private fun arrange(state: SyriaSearchState): SyriaSearchList.Arranged {
        val reference = state.reference
        val meters = FloatArray(1)
        return SyriaSearchList.arrange(
            state.hits,
            state.filters,
            meters = { hit ->
                reference?.let {
                    Location.distanceBetween(it.first, it.second, hit.lat, hit.lon, meters)
                    meters[0].toDouble()
                }
            },
            isOutside = { OutsideSyria.cached(it.lat, it.lon) },
        )
    }

    private fun typingRows(state: SyriaSearchState, arranged: SyriaSearchList.Arranged): List<SyriaRow> {
        val rows = mutableListOf<SyriaRow>()
        if (state.query.isBlank()) {
            val recents = SyriaSearchHistory.all(activity)
            if (recents.isNotEmpty()) {
                rows += SyriaRow.Header(activity.getString(R.string.syria_search_recent))
                recents.take(MAX_RECENTS).mapTo(rows) { SyriaRow.Recent(it, removable = true) }
            }
            rows += SyriaRow.Header(activity.getString(R.string.syria_search_categories))
            allCategories().mapTo(rows) { SyriaRow.Category(it) }
            return rows
        }
        state.note?.let { rows += SyriaRow.Note(noteText(it), it.error) }
        SyriaSearchHistory.matching(activity, state.query, MAX_MATCHING_RECENTS)
            .mapTo(rows) { SyriaRow.Recent(it, removable = false) }
        state.suggestions.take(MAX_SUGGESTIONS).mapTo(rows) {
            SyriaRow.Suggestion(it.getTitle(activity), it.suggestion)
        }
        if (arranged.size > 0) rows += SyriaRow.ShowOnMap(activity.getString(R.string.syria_search_show_on_map))
        val (fromMap, saved) = arranged.inside.partition { it.fromMap }
        fromMap.mapTo(rows) { SyriaRow.Result(it, outside = false) }
        if (saved.isNotEmpty()) {
            rows += SyriaRow.Header(activity.getString(R.string.syria_search_saved))
            saved.mapTo(rows) { SyriaRow.Result(it, outside = false) }
        }
        addOutside(rows, arranged)
        if (arranged.size == 0 && !state.running && state.note?.error != true) {
            rows += SyriaRow.Note(activity.getString(R.string.syria_search_no_results), error = false)
        }
        return rows
    }

    private fun sheetRows(state: SyriaSearchState, arranged: SyriaSearchList.Arranged): List<SyriaRow> {
        val rows = mutableListOf<SyriaRow>()
        state.note?.let { rows += SyriaRow.Note(noteText(it), it.error) }
        arranged.inside.mapTo(rows) { SyriaRow.Result(it, outside = false) }
        addOutside(rows, arranged)
        if (arranged.size == 0 && !state.running) {
            rows += SyriaRow.Note(activity.getString(R.string.syria_search_no_results), error = false)
        }
        return rows
    }

    private fun addOutside(rows: MutableList<SyriaRow>, arranged: SyriaSearchList.Arranged) {
        if (arranged.outside.isEmpty()) return
        rows += SyriaRow.Header(activity.getString(R.string.syria_search_outside))
        arranged.outside.mapTo(rows) { SyriaRow.Result(it, outside = true) }
    }

    private fun noteText(note: SyriaNote): String = activity.getString(note.text, *note.args.toTypedArray())

    /** Our chips first, then the rest of Organic Maps' grid. */
    private fun allCategories(): List<SyriaCategory> {
        val chips = SyriaSearchCategories.chips(activity)
        val labels = chips.map { it.label }.toSet()
        return chips + SyriaSearchCategories.all(activity).filter { it.label !in labels }
    }

    /** Shows "Search this area" once the map has moved away from where the results were asked for. */
    private fun checkMapMoved() {
        val state = viewModel.state.value ?: return
        if (state.mode != Mode.MAP || placePageOpen) return
        val center = Framework.nativeGetScreenRectCenter()
        val scale = Framework.nativeGetDrawScale()
        val searched = viewModel.searchedCenter
        if (searched == null || SystemClock.uptimeMillis() < viewModel.settlingUntil) {
            viewModel.setSearchedView(center, scale)
        } else if (thisArea.visibility != View.VISIBLE && state.query.isNotBlank()) {
            val meters = FloatArray(1)
            Location.distanceBetween(searched[0], searched[1], center[0], center[1], meters)
            // About half the width of a 256 px tile at this zoom level.
            val tile = EARTH_CIRCUMFERENCE / 2.0.pow(scale)
            if (abs(scale - viewModel.searchedScale) >= 1 || meters[0] > tile / 2) thisArea.visibility = View.VISIBLE
        }
        main.postDelayed(poll, POLL_MS)
    }

    private fun showKeyboard() {
        input.requestFocus()
        input.post {
            val manager = activity.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            manager.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun hideKeyboard() {
        val manager = activity.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        manager.hideSoftInputFromWindow(input.windowToken, 0)
    }

    override fun onHit(hit: SyriaHit) {
        hideKeyboard()
        viewModel.select(hit)
    }

    override fun onQuery(query: String) {
        input.setText(query)
        input.setSelection(query.length)
    }

    override fun onRemoveRecent(query: String) {
        SyriaSearchHistory.remove(activity, query)
        render()
    }

    override fun onCategory(category: SyriaCategory) {
        hideKeyboard()
        viewModel.category(category)
    }

    override fun onShowOnMap() = showOnMap()

    companion object {
        private const val VOICE_LANGUAGE = "ar"
        private const val MAX_RECENTS = 10
        private const val MAX_MATCHING_RECENTS = 3
        private const val MAX_SUGGESTIONS = 3
        private const val POLL_MS = 700L
        private const val EARTH_CIRCUMFERENCE = 40_075_016.0
        private val KM_CHIPS = listOf(
            R.id.syria_filter_km_1 to 1,
            R.id.syria_filter_km_5 to 5,
            R.id.syria_filter_km_20 to 20,
        )

        fun formatKm(km: Double): String =
            if (km == Math.floor(km)) km.toLong().toString() else String.format(Locale.US, "%.1f", km)

        /** Android's speech recognition, which some phones (some Huawei ones) do not have. */
        fun isVoiceAvailable(context: Context): Boolean =
            Utils.isIntentSupported(context, Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH))
    }
}
