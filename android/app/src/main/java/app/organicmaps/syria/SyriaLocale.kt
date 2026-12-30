package app.organicmaps.syria

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.LocaleList
import androidx.annotation.VisibleForTesting
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.ConfigurationCompat
import androidx.core.os.LocaleListCompat
import app.organicmaps.R
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.Locale

/**
 * Arabic is the default UI language. The user can switch to English in the app settings or in the system
 * per-app language settings; both store the choice in the same place (the system on Android 13+).
 * The app keeps its own copy as well: Android can forget a per-app language (seen after a restart), and
 * the language must then stay as chosen, without a "language changed" question.
 */
object SyriaLocale {
    private const val DEFAULT_LANGUAGE = "ar"

    /** Language the map core started in for this process; null until the application starts. */
    private var coreLanguage: String? = null

    /** Language the restart was already offered for, so "Later" is not asked again on every screen. */
    private var offeredLanguage: String? = null

    /**
     * Runs from Application.onCreate, before any activity exists and before the map core starts. Puts the
     * chosen language back when Android has none (fresh install, or a language Android forgot). AppCompat
     * silently ignores setApplicationLocales there on Android 13+, so the framework service is used directly.
     * The new configuration reaches the process only later, while the map core reads Locale.getDefault()
     * as it starts: set that too, so the map, search and voice start in the chosen language as well.
     */
    @JvmStatic
    fun applyChosen(context: Context) {
        val chosen = chosenLanguage(context)
        val requested =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val manager = context.getSystemService(LocaleManager::class.java)
                val current = manager.applicationLocales
                if (current.isEmpty) manager.applicationLocales = LocaleList.forLanguageTags(chosen)
                current.toLanguageTags()
            } else {
                // AppCompat keeps the language itself below Android 13, and reads it back only later.
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(chosen))
                ""
            }
        val language = languageToUse(requested, chosen)
        Locale.setDefault(Locale(language))
        coreLanguage = language
    }

    /**
     * Puts the chosen language back if Android lost it while the app runs (on Android 13+ AppCompat's
     * one-time locale sync can clear it). Returns false while it is being applied: the screen is then
     * recreated in that language.
     */
    @JvmStatic
    fun ensureDefault(activity: Activity): Boolean {
        if (!AppCompatDelegate.getApplicationLocales().isEmpty) return true
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(chosenLanguage(activity)))
        return false
    }

    /** Language from Android when it has one, otherwise the one the app kept: "ar" or "en". */
    @JvmStatic
    @VisibleForTesting
    fun languageToUse(requestedTags: String, chosen: String): String {
        val requested = requestedTags.substringBefore(',').substringBefore('-')
        if (requested.isEmpty()) return chosen
        return if (requested == DEFAULT_LANGUAGE) DEFAULT_LANGUAGE else "en"
    }

    /**
     * The restart is offered only for a real change: the screens show a language the map core did not
     * start in, and it was not offered for that language yet.
     */
    @JvmStatic
    @VisibleForTesting
    fun restartNeeded(shown: String, core: String?, offered: String?): Boolean =
        core != null && shown != core && shown != offered

    private fun chosenLanguage(context: Context): String = SyriaPrefs.appLanguage(context) ?: DEFAULT_LANGUAGE

    /** UI language currently shown: "ar" or "en" (the two languages the app ships). */
    @JvmStatic
    fun currentLanguage(context: Context): String {
        val locale = ConfigurationCompat.getLocales(context.resources.configuration)[0]
        return if (locale?.language == DEFAULT_LANGUAGE) DEFAULT_LANGUAGE else "en"
    }

    /** Switches the UI language from the app settings; Android recreates the open screens. */
    @JvmStatic
    fun setAppLanguage(context: Context, languageTag: String) {
        SyriaPrefs.setAppLanguage(context, languageTag)
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(languageTag))
    }

    /**
     * Android applies a per-app language change to the UI right away, but the map, search and voice
     * guidance read the language when the core starts. Offers a restart when the screens show a language
     * changed by the user (here or in the system settings), never when only Android forgot it.
     */
    @JvmStatic
    fun checkChanged(activity: Activity) {
        if (!ensureDefault(activity)) return
        val requested =
            languageToUse(AppCompatDelegate.getApplicationLocales().toLanguageTags(), chosenLanguage(activity))
        // Still being applied: Android recreates this screen in that language.
        if (currentLanguage(activity) != requested) return
        // Remembers a choice made in the system per-app language settings as well.
        SyriaPrefs.setAppLanguage(activity, requested)
        if (!restartNeeded(requested, coreLanguage, offeredLanguage)) return
        offeredLanguage = requested
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.syria_language_changed_title)
            .setMessage(R.string.syria_language_changed_message)
            .setNegativeButton(R.string.syria_later, null)
            .setPositiveButton(R.string.syria_restart_now) { _, _ -> restart(activity) }
            .show()
    }

    /** Restarts the app from its launcher screen (a new process, so the core starts afresh). */
    @JvmStatic
    fun restart(activity: Activity) {
        val launch = activity.packageManager.getLaunchIntentForPackage(activity.packageName) ?: return
        activity.startActivity(Intent.makeRestartActivityTask(launch.component))
        Runtime.getRuntime().exit(0)
    }
}
