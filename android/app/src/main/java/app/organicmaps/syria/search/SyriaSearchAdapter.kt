package app.organicmaps.syria.search

import android.content.res.ColorStateList
import android.location.Location
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import app.organicmaps.MwmApplication
import app.organicmaps.R
import app.organicmaps.sdk.Framework
import app.organicmaps.sdk.search.SearchResult

/** The rows of the Syria search: the list while typing, and the results in the bottom sheet. */
class SyriaSearchAdapter(private val listener: Listener) : ListAdapter<SyriaRow, RecyclerView.ViewHolder>(DIFF) {
    interface Listener {
        fun onHit(hit: SyriaHit)

        fun onQuery(query: String)

        fun onRemoveRecent(query: String)

        fun onCategory(category: SyriaCategory)

        fun onShowOnMap()
    }

    override fun getItemViewType(position: Int): Int = when (getItem(position)) {
        is SyriaRow.Header -> TYPE_HEADER
        is SyriaRow.Note -> TYPE_NOTE
        is SyriaRow.Category -> TYPE_CATEGORY
        is SyriaRow.Result -> TYPE_RESULT
        is SyriaRow.Recent, is SyriaRow.Suggestion, is SyriaRow.ShowOnMap -> TYPE_TEXT
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        val layout = when (viewType) {
            TYPE_HEADER -> R.layout.syria_search_item_header
            TYPE_NOTE -> R.layout.syria_search_item_note
            TYPE_CATEGORY -> R.layout.syria_search_item_category
            TYPE_RESULT -> R.layout.syria_search_item_result
            else -> R.layout.syria_search_item_text
        }
        val view = inflater.inflate(layout, parent, false)
        return if (viewType == TYPE_RESULT) ResultHolder(view) else Holder(view)
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val row = getItem(position)
        if (holder is ResultHolder) {
            holder.bind((row as SyriaRow.Result).hit, row.outside)
            return
        }
        val view = holder.itemView
        when (row) {
            is SyriaRow.Header -> (view as TextView).text = row.text

            is SyriaRow.Note -> bindNote(view as TextView, row)

            is SyriaRow.Category -> bindCategory(view as TextView, row.category)

            is SyriaRow.Recent -> bindText(view, R.drawable.ic_search_recent, row.query, row.removable) {
                listener.onQuery(row.query)
            }

            is SyriaRow.Suggestion -> bindText(view, R.drawable.ic_search, row.text, false) {
                listener.onQuery(row.suggestion)
            }

            is SyriaRow.ShowOnMap -> bindText(view, R.drawable.ic_syria_search_place, row.text, false) {
                listener.onShowOnMap()
            }

            is SyriaRow.Result -> Unit
        }
    }

    private fun bindNote(view: TextView, note: SyriaRow.Note) {
        view.text = note.text
        val color = if (note.error) R.color.syria_outside_red else R.color.syria_brand_teal
        view.setTextColor(ContextCompat.getColor(view.context, color))
    }

    private fun bindCategory(view: TextView, category: SyriaCategory) {
        view.text = category.label
        view.setCompoundDrawablesRelativeWithIntrinsicBounds(0, category.icon, 0, 0)
        view.setOnClickListener { listener.onCategory(category) }
    }

    private fun bindText(view: View, icon: Int, text: String, removable: Boolean, onClick: () -> Unit) {
        view.findViewById<ImageView>(R.id.syria_text_icon).setImageResource(icon)
        view.findViewById<TextView>(R.id.syria_text).text = text
        view.setOnClickListener { onClick() }
        val remove = view.findViewById<ImageButton>(R.id.syria_text_remove)
        remove.visibility = if (removable) View.VISIBLE else View.GONE
        remove.setOnClickListener { listener.onRemoveRecent(text) }
    }

    private inner class ResultHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val icon = view.findViewById<ImageView>(R.id.syria_result_icon)
        private val name = view.findViewById<TextView>(R.id.syria_result_name)
        private val details = view.findViewById<TextView>(R.id.syria_result_details)
        private val open = view.findViewById<TextView>(R.id.syria_result_open)
        private val outside = view.findViewById<TextView>(R.id.syria_result_outside)
        private val distance = view.findViewById<TextView>(R.id.syria_result_distance)

        fun bind(hit: SyriaHit, isOutside: Boolean) {
            val context = itemView.context
            itemView.setOnClickListener { listener.onHit(hit) }
            val iconColor = if (isOutside) R.color.syria_outside_red else R.color.syria_brand_teal
            icon.setImageResource(
                if (hit.fromMap) R.drawable.ic_syria_search_place else R.drawable.ic_syria_search_star,
            )
            ImageViewCompat.setImageTintList(icon, ColorStateList.valueOf(ContextCompat.getColor(context, iconColor)))
            name.text = hit.name
            details.text = listOf(hit.type, hit.address).filter(String::isNotBlank).distinct().joinToString(" · ")
            details.visibility = if (details.text.isEmpty()) View.GONE else View.VISIBLE
            when (hit.openNow) {
                SearchResult.OPEN_NOW_YES -> showOpen(R.string.editor_time_open, R.color.base_green)
                SearchResult.OPEN_NOW_NO -> showOpen(R.string.closed, R.color.base_red)
                else -> open.visibility = View.GONE
            }
            outside.visibility = if (isOutside) View.VISIBLE else View.GONE
            val text = distanceAndDirection(hit)
            distance.text = text
            distance.visibility = if (text == null) View.GONE else View.VISIBLE
        }

        private fun showOpen(text: Int, color: Int) {
            open.setText(text)
            open.setTextColor(ContextCompat.getColor(open.context, color))
            open.visibility = View.VISIBLE
        }

        /** "1.2 km" and the compass point, from the user's last known position. */
        private fun distanceAndDirection(hit: SyriaHit): String? {
            val context = itemView.context
            val user = MwmApplication.from(context).locationHelper.savedLocation ?: return null
            val formatted = Framework.nativeGetDistanceAndAzimuthFromLatLon(
                hit.lat,
                hit.lon,
                user.latitude,
                user.longitude,
                0.0,
            ).distance.toString(context)
            val results = FloatArray(2)
            Location.distanceBetween(user.latitude, user.longitude, hit.lat, hit.lon, results)
            if (results[0] < 1) return formatted
            val direction = context.getString(DIRECTIONS[SyriaSearchList.compassPoint(results[1].toDouble())])
            return formatted + "\n" + direction
        }
    }

    private class Holder(view: View) : RecyclerView.ViewHolder(view)

    companion object {
        private const val TYPE_HEADER = 0
        private const val TYPE_NOTE = 1
        private const val TYPE_CATEGORY = 2
        private const val TYPE_RESULT = 3
        private const val TYPE_TEXT = 4

        /** Grid cells: the category grid spans less than the whole row. */
        fun isCategory(row: SyriaRow) = row is SyriaRow.Category

        private val DIRECTIONS = intArrayOf(
            R.string.syria_direction_n,
            R.string.syria_direction_ne,
            R.string.syria_direction_e,
            R.string.syria_direction_se,
            R.string.syria_direction_s,
            R.string.syria_direction_sw,
            R.string.syria_direction_w,
            R.string.syria_direction_nw,
        )

        private val DIFF = object : DiffUtil.ItemCallback<SyriaRow>() {
            override fun areItemsTheSame(old: SyriaRow, new: SyriaRow): Boolean = when {
                old is SyriaRow.Result && new is SyriaRow.Result ->
                    old.hit.fromMap == new.hit.fromMap && old.hit.lat == new.hit.lat && old.hit.lon == new.hit.lon &&
                        old.hit.name == new.hit.name

                else -> old == new
            }

            override fun areContentsTheSame(old: SyriaRow, new: SyriaRow): Boolean = old == new
        }
    }
}
