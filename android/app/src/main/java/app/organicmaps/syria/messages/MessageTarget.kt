package app.organicmaps.syria.messages

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import app.organicmaps.BuildConfig
import app.organicmaps.MwmActivity
import app.organicmaps.bookmarks.BookmarkCategoriesActivity
import app.organicmaps.downloader.DownloaderActivity
import app.organicmaps.help.HelpActivity
import app.organicmaps.settings.SettingsActivity
import app.organicmaps.syria.SyriaAbout
import app.organicmaps.syria.SyriaPrefs
import app.organicmaps.syria.account.LoginActivity
import app.organicmaps.syria.search.SyriaSearchCategories
import app.organicmaps.syria.tracking.TrackingActivity
import java.net.URLEncoder

/** What a message or one of its buttons opens. */
data class MessageAction(
    val target: String,
    val value: String? = null,
    val lat: Double? = null,
    val lon: Double? = null,
)

/**
 * The pages a message can open, the same list as the API's NOTIFICATION_TARGETS. A target this version does not
 * know (added later) opens the map.
 */
enum class MessageTarget(val key: String) {
    MAP("map"),
    PLACE("place"),
    SEARCH("search"),
    CATEGORY("category"),
    DOWNLOAD_MAPS("download_maps"),
    UPDATE_MAPS("update_maps"),
    RECORDING("recording"),
    MY_TRIPS("my_trips"),
    MY_PLACES("my_places"),
    INCOMING_PLACES("incoming_places"),
    SEND_TO_DEVICES("send_to_devices"),
    SETTINGS("settings"),
    BATTERY_SETTING("battery_setting"),
    NOTIFICATION_SETTINGS("notification_settings"),
    SIGN_IN("sign_in"),
    ACCOUNT("account"),
    ABOUT("about"),
    VERSION_HISTORY("version_history"),
    APP_UPDATE("app_update"),
    PRIVACY("privacy"),
    WEBSITE_PAGE("website_page"),
    WEB_LINK("web_link"),
    ;

    /** A message about the recording may show while one is running; others wait until it ends. */
    val aboutRecording: Boolean
        get() = this == RECORDING || this == MY_TRIPS || this == BATTERY_SETTING

    companion object {
        @JvmStatic
        fun of(key: String?): MessageTarget = entries.firstOrNull { it.key == key } ?: MAP

        private fun encode(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

        /** The map at a place, through the app's own om:// link (the same as a shared place). */
        @JvmStatic
        fun placeUri(lat: Double, lon: Double, name: String?): String =
            "om://map?ll=$lat,$lon" + if (name.isNullOrBlank()) "" else "&n=${encode(name)}"

        @JvmStatic
        fun searchUri(query: String): String = "om://search?query=${encode(query)}"

        /** A page of the website, from a path that starts with "/" (a full address is not a path). */
        @JvmStatic
        fun websiteUrl(website: String, path: String?): String? {
            if (path == null || !path.startsWith("/") || path.startsWith("//")) return null
            return website.trimEnd('/') + path
        }

        /** Only https links leave the app. */
        @JvmStatic
        fun webLink(url: String?): String? = url?.trim()?.takeIf { it.startsWith("https://", ignoreCase = true) }

        /** The screens to open for [action], the map first so that Back leads to it. */
        @JvmStatic
        @Suppress("CyclomaticComplexMethod") // One flat branch per target reads better than a split.
        fun intents(context: Context, action: MessageAction): List<Intent> {
            val map = Intent(context, MwmActivity::class.java)
            fun screen(cls: Class<*>) = listOf(map, Intent(context, cls))
            fun view(uri: String) = listOf(Intent(Intent.ACTION_VIEW, Uri.parse(uri)).setPackage(context.packageName))
            fun browser(url: String?) = url?.let { listOf(Intent(Intent.ACTION_VIEW, Uri.parse(it))) } ?: listOf(map)
            val tracking = Intent(context, TrackingActivity::class.java)
            return when (of(action.target)) {
                MAP -> listOf(map)

                PLACE -> {
                    val lat = action.lat
                    val lon = action.lon
                    if (lat == null || lon == null) listOf(map) else view(placeUri(lat, lon, action.value))
                }

                SEARCH -> action.value?.takeIf { it.isNotBlank() }?.let { view(searchUri(it)) } ?: listOf(map)

                CATEGORY -> SyriaSearchCategories.query(context, action.value)?.let { view(searchUri(it)) }
                    ?: listOf(map)

                DOWNLOAD_MAPS, UPDATE_MAPS -> screen(DownloaderActivity::class.java)

                RECORDING -> listOf(map, tracking)

                MY_TRIPS -> listOf(map, tracking.putExtra(TrackingActivity.EXTRA_TRIPS, true))

                BATTERY_SETTING -> listOf(map, tracking.putExtra(TrackingActivity.EXTRA_BATTERY, true))

                MY_PLACES, INCOMING_PLACES, SEND_TO_DEVICES -> screen(BookmarkCategoriesActivity::class.java)

                SETTINGS, ACCOUNT -> screen(SettingsActivity::class.java)

                SIGN_IN -> screen(
                    if (SyriaPrefs.isLoggedIn(context)) SettingsActivity::class.java else LoginActivity::class.java,
                )

                NOTIFICATION_SETTINGS -> listOf(map, notificationSettings(context))

                ABOUT, APP_UPDATE -> screen(HelpActivity::class.java)

                VERSION_HISTORY ->
                    listOf(
                        map,
                        Intent(context, HelpActivity::class.java).putExtra(SyriaAbout.EXTRA_VERSION_HISTORY, true),
                    )

                PRIVACY -> browser(BuildConfig.SYRIA_PRIVACY_URL)

                WEBSITE_PAGE -> browser(websiteUrl(BuildConfig.SYRIA_WEBSITE_URL, action.value))

                WEB_LINK -> browser(webLink(action.value))
            }
        }

        /** Android's page for the "App messages" notifications of this app. */
        private fun notificationSettings(context: Context): Intent =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    .putExtra(Settings.EXTRA_CHANNEL_ID, AppMessages.CHANNEL_ID)
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
            }
    }
}
