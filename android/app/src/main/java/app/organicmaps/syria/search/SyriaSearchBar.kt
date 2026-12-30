package app.organicmaps.syria.search

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.RelativeLayout
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModelProvider
import app.organicmaps.R
import app.organicmaps.maplayer.MapButtonsController
import app.organicmaps.maplayer.MapButtonsViewModel
import app.organicmaps.syria.SyriaMapButtons
import app.organicmaps.syria.SyriaPrefs
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup

/**
 * The wide search box and the category chips across the top of the map, in the regular map buttons layout only
 * (navigation has its own). The top buttons move below them in portrait.
 */
object SyriaSearchBar {
    @JvmStatic
    fun attach(owner: LifecycleOwner, frame: View, activity: FragmentActivity, screen: SyriaSearchScreen) {
        val parent = frame as? RelativeLayout ?: return
        val topButtons = frame.findViewById<View>(R.id.map_buttons_top) ?: return
        val bar = LayoutInflater.from(activity).inflate(R.layout.syria_search_bar, parent, false)
        val width = activity.resources.getDimensionPixelSize(R.dimen.syria_search_bar_width)
        val params = RelativeLayout.LayoutParams(
            if (width > 0) width else ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        )
        params.addRule(RelativeLayout.ALIGN_PARENT_TOP)
        params.addRule(RelativeLayout.CENTER_HORIZONTAL)
        parent.addView(bar, params)

        bar.findViewById<View>(R.id.syria_search_box).setOnClickListener { screen.open() }
        val mic = bar.findViewById<View>(R.id.syria_search_box_mic)
        mic.visibility = if (SyriaSearchScreen.isVoiceAvailable(activity)) View.VISIBLE else View.GONE
        mic.setOnClickListener { screen.openVoice() }
        addChips(bar.findViewById(R.id.syria_search_chips), activity, screen)

        val portrait = width == 0
        bar.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            if (portrait) moveButtonsBelow(frame, bar, topButtons)
        }

        var searching = false
        var regular = true
        var enabled = true
        val show = {
            bar.visibility = when {
                !regular || !enabled -> View.GONE

                // The search screen draws its own box in the same place.
                searching -> View.INVISIBLE

                else -> View.VISIBLE
            }
            if (portrait) moveButtonsBelow(frame, bar, topButtons)
        }
        ViewModelProvider(activity)[SyriaSearchViewModel::class.java].state.observe(owner) {
            searching = it.mode != SyriaSearchState.Mode.CLOSED
            show()
        }
        SyriaPrefs.advancedSearch(activity).observe(owner) {
            enabled = it
            show()
        }
        ViewModelProvider(activity)[MapButtonsViewModel::class.java].layoutMode.observe(owner) {
            regular = it == MapButtonsController.LayoutMode.regular
            show()
        }
    }

    private fun addChips(group: ChipGroup, activity: FragmentActivity, screen: SyriaSearchScreen) {
        val background = ColorStateList.valueOf(ContextCompat.getColor(activity, R.color.bg_cards))
        val elevation = activity.resources.displayMetrics.density * 2
        fun chip(text: String, icon: Int?, onClick: () -> Unit) {
            val chip = Chip(activity)
            chip.text = text
            chip.chipBackgroundColor = background
            chip.chipStrokeWidth = 0f
            chip.elevation = elevation
            if (icon != null) {
                chip.setChipIconResource(icon)
                chip.isChipIconVisible = true
            }
            chip.setOnClickListener { onClick() }
            group.addView(chip)
        }
        for (category in SyriaSearchCategories.chips(activity)) {
            chip(category.label, category.icon) { screen.category(category) }
        }
        chip(activity.getString(R.string.syria_search_more), null) { screen.open() }
    }

    /** Moves the top buttons below the box and the chips; they keep their place while the bar is hidden. */
    private fun moveButtonsBelow(frame: View, bar: View, topButtons: View) {
        val offset = if (bar.visibility == View.GONE) 0 else bar.bottom
        setTopMargin(topButtons, offset)
        frame.findViewById<View>(R.id.track_recording_status)?.let {
            setTopMargin(it, offset + frame.resources.getDimensionPixelSize(R.dimen.nav_frame_padding))
        }
        SyriaMapButtons.placeBelowTopPanel(frame, -1, frame.findViewById(R.id.track_recording_status))
    }

    /** The space the bar takes at the top of [frame], for the buttons below it. */
    @JvmStatic
    fun offset(frame: View): Int {
        val bar = frame.findViewById<View>(R.id.syria_search_bar) ?: return 0
        if (bar.visibility == View.GONE) return 0
        if (frame.resources.getDimensionPixelSize(R.dimen.syria_search_bar_width) > 0) return 0
        return bar.bottom
    }

    private fun setTopMargin(view: View, margin: Int) {
        val params = view.layoutParams as? ViewGroup.MarginLayoutParams ?: return
        if (params.topMargin == margin) return
        params.topMargin = margin
        view.layoutParams = params
    }
}
