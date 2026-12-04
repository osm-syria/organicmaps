package app.organicmaps.syria.update

import app.organicmaps.syria.SyriaVersionHistory
import java.util.Locale
import org.json.JSONObject

/** The rules of the "new version" checks, apart from Android so they are unit-tested. */
object UpdateRules {
    /** The latest release of one build flavor, from apps/version.json (see [ServerUpdateCheck]). */
    data class Release(val code: Long, val name: String, val minCode: Long, val url: String, val notes: String)

    private val VERSION = Regex("""^(\d{4})\.(\d{2})\.(\d{2})-(\d+)""")

    /**
     * The version code of the Google build of a version name (tools/unix/version.sh): "2026.11.29-3" (with any
     * flavour suffix) is 26112903. Only used to order versions: the Huawei build's codes differ.
     */
    fun versionCode(name: String): Long? {
        val (year, month, day, count) = VERSION.find(name)?.destructured ?: return null
        return ((year.toLong() % 100 * 100 + month.toLong()) * 100 + day.toLong()) * 100 + count.toLong()
    }

    /** The version name of a Google build's version code, e.g. of the version Play offers. */
    fun versionName(code: Long): String = String.format(
        Locale.ROOT,
        "%d.%02d.%02d-%d",
        2000 + code / 1_000_000,
        code / 10_000 % 100,
        code / 100 % 100,
        code % 100,
    )

    /** The release of [flavor] with its notes in [language], or null when none is published for it. */
    fun parseRelease(json: String, flavor: String, language: String): Release? {
        val root = JSONObject(json)
        val release = root.optJSONObject(flavor) ?: return null
        return Release(
            code = release.getLong("versionCode"),
            name = SyriaVersionHistory.coreVersion(release.getString("versionName")),
            minCode = release.optLong("minVersionCode", 0),
            url = release.getString("url"),
            notes = root.optJSONObject("notes")?.optString(language).orEmpty(),
        )
    }

    /** Whether the installed build ([installedCode], of the same flavor) is older than [release]. */
    fun isNewer(release: Release, installedCode: Long): Boolean = release.code > installedCode

    /** Whether the installed build is below the oldest version allowed to run. */
    fun isRequired(release: Release, installedCode: Long): Boolean = installedCode < release.minCode

    /**
     * The dot on the map shows for a newer version ([code], null for none) until its "what's new" was seen, and
     * always for a required update.
     */
    fun showDot(code: Long?, required: Boolean, seenCode: Long): Boolean =
        code != null && (required || code != seenCode)

    /** The versions of [history] after [installed] up to [latest], newest first as in the history. */
    fun newerVersions(
        history: List<SyriaVersionHistory.Version>,
        installed: String,
        latest: String,
    ): List<SyriaVersionHistory.Version> {
        val from = versionCode(installed) ?: return emptyList()
        val to = versionCode(latest) ?: return emptyList()
        return history.filter { version -> versionCode(version.name)?.let { it in (from + 1)..to } == true }
    }
}
