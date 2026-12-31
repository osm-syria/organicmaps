package app.organicmaps.syria.abroad

import android.content.Context
import android.location.Location
import android.os.SystemClock
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import app.organicmaps.MwmApplication
import app.organicmaps.R
import app.organicmaps.downloader.MapManagerHelper
import app.organicmaps.sdk.downloader.CountryItem
import app.organicmaps.sdk.downloader.MapManager
import app.organicmaps.sdk.location.LocationListener
import app.organicmaps.sdk.routing.RoutingController
import app.organicmaps.sdk.util.StringUtils
import app.organicmaps.sdk.util.log.Logger

/**
 * The card at the bottom of the map suggesting the map of the place the user is in, when no downloaded map covers
 * it (a trip abroad). "Not now" hides it for that map for 30 days ([MapSuggestionRules]).
 */
object MapSuggestion : LocationListener, DefaultLifecycleObserver {
    private const val TAG = "SyriaMapSuggestion"
    private const val PREFS = "syria_map_suggestion"
    private const val CHECK_EVERY_MS = 10_000L

    /** Just above the bottom row of buttons, to hide as few map buttons as possible. */
    private const val BOTTOM_DP = 84
    private const val SIDE_DP = 12
    private const val MAX_WIDTH_DP = 480

    private var activity: AppCompatActivity? = null
    private var card: View? = null
    private var shownId: String? = null
    private var checkedAt = 0L

    fun attach(activity: AppCompatActivity) {
        if (this.activity === activity) return
        this.activity?.lifecycle?.removeObserver(this)
        this.activity = activity
        activity.lifecycle.addObserver(this)
    }

    /** The on-map downloader stays hidden for the map this card suggests. */
    @JvmStatic
    fun isSuggesting(countryId: String?): Boolean = countryId != null && countryId == shownId

    override fun onStart(owner: LifecycleOwner) {
        val context = activity ?: return
        checkedAt = 0L
        MwmApplication.from(context).locationHelper.addListener(this)
    }

    override fun onStop(owner: LifecycleOwner) {
        val context = activity ?: return
        MwmApplication.from(context).locationHelper.removeListener(this)
    }

    override fun onDestroy(owner: LifecycleOwner) {
        if (activity === owner) activity = null
        dismiss()
    }

    override fun onLocationUpdated(location: Location) {
        val activity = activity ?: return
        val now = SystemClock.elapsedRealtime()
        if (checkedAt != 0L && now - checkedAt < CHECK_EVERY_MS) return
        checkedAt = now
        val id = MapManager.nativeFindCountry(location.latitude, location.longitude).orEmpty()
        val item = if (id.isEmpty()) null else CountryItem.fill(id)
        val suggest = item != null &&
            MapSuggestionRules.shouldSuggest(
                id,
                item.status,
                dismissedAt(activity, id),
                System.currentTimeMillis(),
                RoutingController.get().let { it.isNavigating || it.isPlanning },
            )
        when {
            !suggest -> dismiss()
            id != shownId && item != null -> show(activity, item)
        }
    }

    private fun show(activity: AppCompatActivity, item: CountryItem) {
        dismiss()
        val root = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
        val view = LayoutInflater.from(activity).inflate(R.layout.syria_map_suggestion, root, false)
        val parent = item.topmostParentName
        val place = if (parent.isNullOrEmpty() || parent == item.name) {
            item.name
        } else {
            activity.getString(R.string.syria_map_suggest_place, item.name, parent)
        }
        val size = StringUtils.getFileSizeString(activity, item.downloadSize)
        view.findViewById<TextView>(R.id.syria_map_suggestion_text).text =
            activity.getString(R.string.syria_map_suggest_text, place, size)
        view.findViewById<View>(R.id.syria_map_suggestion_source).visibility =
            if (OwnMaps.isOwn(item.id)) View.GONE else View.VISIBLE
        view.findViewById<View>(R.id.syria_map_suggestion_later).setOnClickListener {
            prefs(activity).edit().putLong(item.id, System.currentTimeMillis()).apply()
            Logger.i(TAG, "Not now: ${item.id}")
            dismiss()
        }
        view.findViewById<View>(R.id.syria_map_suggestion_download).setOnClickListener {
            dismiss()
            MapManagerHelper.warnOn3g(activity, item.id) {
                Logger.i(TAG, "Downloading ${item.id}")
                MapManagerHelper.startDownload(activity, item.id)
            }
        }
        val density = activity.resources.displayMetrics.density
        val width = minOf(root.width - (2 * SIDE_DP * density).toInt(), (MAX_WIDTH_DP * density).toInt())
        root.addView(
            view,
            FrameLayout.LayoutParams(
                width,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,
            )
                .apply { bottomMargin = (BOTTOM_DP * density).toInt() },
        )
        card = view
        shownId = item.id
        // The on-map downloader shows the same map in the middle of the screen.
        activity.findViewById<View>(R.id.onmap_downloader)?.visibility = View.GONE
        Logger.i(TAG, "Suggesting ${item.id}, $size")
    }

    private fun dismiss() {
        shownId = null
        val view = card ?: return
        card = null
        (view.parent as? ViewGroup)?.removeView(view)
    }

    private fun dismissedAt(context: Context, countryId: String): Long? =
        prefs(context).getLong(countryId, -1L).takeIf { it >= 0 }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
