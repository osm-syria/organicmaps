package app.organicmaps.syria

import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.View
import android.widget.TextView
import androidx.annotation.ColorInt
import androidx.annotation.IdRes
import androidx.core.content.ContextCompat
import androidx.core.os.ConfigurationCompat
import androidx.fragment.app.Fragment
import app.organicmaps.BuildConfig
import app.organicmaps.R
import app.organicmaps.syria.places.PhoneAccount
import app.organicmaps.syria.update.UpdateStatus
import app.organicmaps.syria.update.WhatsNew
import app.organicmaps.util.Utils

/** The Syria Organic Maps part of the About page (layout/syria_about.xml). */
object SyriaAbout {
    /** Opened from a message: show the version history over About. */
    const val EXTRA_VERSION_HISTORY = "syria_version_history"

    private const val COMMUNITY_URL = "https://openstreetmap.sy/"
    private const val SOURCE_URL = "https://github.com/osm-syria/organicmaps"
    private const val NAME_AR = "خرائط سوريا"
    private const val NAME_EN = "Syria Organic Maps"

    @JvmStatic
    fun bind(root: View, fragment: Fragment) {
        // The road strip at the bottom of the hero follows its rounded corners.
        root.findViewById<View>(R.id.syria_about_hero).clipToOutline = true
        // The name in the UI language first; "سوريا" and "Organic Maps" in the brand teal, as on the website.
        val arabic = ConfigurationCompat.getLocales(root.resources.configuration)[0]?.language == "ar"
        val accent = ContextCompat.getColor(root.context, R.color.syria_brand_teal_light)
        root.findViewById<TextView>(R.id.syria_about_name).text = brandName(if (arabic) NAME_AR else NAME_EN, accent)
        root.findViewById<TextView>(R.id.syria_about_name_other).text =
            brandName(if (arabic) NAME_EN else NAME_AR, accent)
        link(root, R.id.syria_about_website, BuildConfig.SYRIA_WEBSITE_URL)
        link(root, R.id.syria_about_community, COMMUNITY_URL)
        link(root, R.id.syria_about_source, SOURCE_URL)
        link(root, R.id.syria_about_privacy, BuildConfig.SYRIA_PRIVACY_URL)
        root.findViewById<View>(R.id.syria_about_versions).setOnClickListener { SyriaVersionHistory.show(it.context) }
        bindUpdate(root, fragment)
        val intent = fragment.requireActivity().intent
        if (intent.getBooleanExtra(EXTRA_VERSION_HISTORY, false)) {
            intent.removeExtra(EXTRA_VERSION_HISTORY)
            SyriaVersionHistory.show(fragment.requireActivity())
        }
        if (!PhoneAccount.isSignedIn(root.context)) {
            root.findViewById<TextView>(R.id.syria_about_places).setText(PhoneAccount.reason(root.context))
        }
    }

    /** The highlight under the installed version while a newer one is out; it opens "What's new". */
    private fun bindUpdate(root: View, fragment: Fragment) {
        val highlight = root.findViewById<View>(R.id.syria_about_update)
        val title = root.findViewById<TextView>(R.id.syria_about_update_title)
        UpdateStatus.update().observe(fragment.viewLifecycleOwner) { update ->
            highlight.visibility = if (update == null) View.GONE else View.VISIBLE
            if (update == null) return@observe
            val text = if (update.required) R.string.syria_update_required_version else R.string.syria_update_available
            title.text = root.context.getString(text, WhatsNew.ltr(update.name))
            highlight.setOnClickListener { WhatsNew.show(fragment.requireActivity(), update) }
        }
        UpdateStatus.refresh(root.context)
    }

    /** Colours the part after the first word: "سوريا" of «خرائط سوريا», "Organic Maps" of Syria Organic Maps. */
    private fun brandName(name: String, @ColorInt accent: Int): SpannableString {
        val text = SpannableString(name)
        text.setSpan(ForegroundColorSpan(accent), name.indexOf(' ') + 1, name.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return text
    }

    private fun link(root: View, @IdRes id: Int, url: String) {
        root.findViewById<View>(id).setOnClickListener { Utils.openUrl(it.context, url) }
    }
}
