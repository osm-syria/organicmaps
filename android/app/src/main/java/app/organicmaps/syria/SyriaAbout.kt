package app.organicmaps.syria

import android.content.Context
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
import app.organicmaps.syria.update.ApkUpdate
import app.organicmaps.syria.update.AppUpdates
import app.organicmaps.syria.update.UpdateProgress
import app.organicmaps.syria.update.UpdateStatus
import app.organicmaps.syria.update.WhatsNew
import app.organicmaps.util.Utils
import com.google.android.material.progressindicator.LinearProgressIndicator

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

    /**
     * The highlight under the installed version while a newer one is out: a tap updates (Play's in-app update, or
     * the APK from our website), and its second line and progress line follow the download and install. Opening
     * About hides the map's dot.
     */
    private fun bindUpdate(root: View, fragment: Fragment) {
        val highlight = root.findViewById<View>(R.id.syria_about_update)
        val title = root.findViewById<TextView>(R.id.syria_about_update_title)
        val action = root.findViewById<TextView>(R.id.syria_about_update_action)
        val progress = root.findViewById<LinearProgressIndicator>(R.id.syria_about_update_progress)
        val whatsNew = root.findViewById<View>(R.id.syria_about_update_whats_new)
        var seenCode = 0L
        val render = render@{
            val update = UpdateStatus.update().value
            highlight.visibility = if (update == null) View.GONE else View.VISIBLE
            whatsNew.visibility = highlight.visibility
            if (update == null) return@render
            if (update.code != seenCode) {
                seenCode = update.code
                UpdateStatus.markSeen(root.context, update)
            }
            val text = if (update.required) R.string.syria_update_required_version else R.string.syria_update_available
            title.text = root.context.getString(text, WhatsNew.ltr(update.name))
            val install = UpdateStatus.install().value
            action.text = updateAction(root.context, update, install)
            UpdateProgress.show(progress, install)
            highlight.setOnClickListener {
                when (install) {
                    is UpdateStatus.Install.Downloading, UpdateStatus.Install.Installing -> Unit
                    UpdateStatus.Install.Ready -> AppUpdates.completeUpdate(fragment.requireActivity())
                    else -> AppUpdates.install(fragment.requireActivity(), update)
                }
            }
            whatsNew.setOnClickListener { WhatsNew.show(fragment.requireActivity(), update) }
        }
        UpdateStatus.update().observe(fragment.viewLifecycleOwner) { render() }
        UpdateStatus.install().observe(fragment.viewLifecycleOwner) { render() }
        UpdateStatus.refresh(root.context)
    }

    /** The second line of the new version: what a tap does, or how far the download and install are. */
    private fun updateAction(context: Context, update: UpdateStatus.Update, install: UpdateStatus.Install?): String =
        when (install) {
            is UpdateStatus.Install.Downloading -> {
                val percent = install.percent?.let { context.getString(R.string.syria_update_downloading_percent, it) }
                    ?: context.getString(R.string.syria_update_downloading)
                UpdateProgress.size(context, install)?.let { "$percent · $it" } ?: percent
            }

            UpdateStatus.Install.Ready -> {
                val restart = AppUpdates.restartsToInstall(context)
                context.getString(if (restart) R.string.syria_update_ready_tap else R.string.syria_update_ready_tap_apk)
            }

            UpdateStatus.Install.Installing -> context.getString(R.string.syria_update_installing)

            is UpdateStatus.Install.Failed -> context.getString(R.string.syria_update_failed_tap)

            // Play, or our APK in a build that may install it, update here; otherwise the browser downloads it.
            else -> context.getString(
                if (update.apkUrl == null || ApkUpdate.supported(context)) {
                    R.string.syria_update_tap_play
                } else {
                    R.string.syria_update_tap_apk
                },
            )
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
