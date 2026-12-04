package app.organicmaps.syria.places

/**
 * What to do with each bookmark list (one KML file in the bookmarks folder, named by its file) to keep it the
 * same on this device and on the server. Pure logic, no Android, so it is unit-tested (ListSyncPlanTest).
 *
 * Three views of each list are compared: its file here, what this device last synced, and the server's version.
 */
object ListSyncPlan {
    /** A list file in the bookmarks folder. [empty] when it has no bookmarks or tracks. */
    data class Local(val hash: String, val empty: Boolean)

    /**
     * The list as this device last synced it: the hash of its file and the server version. [hash] is null right
     * after a download, until the next pass reads the file the app wrote from it.
     */
    data class Synced(val hash: String?, val version: Int)

    /** The list on the server. [sha256] is null once it was deleted. */
    data class Remote(val version: Int, val deleted: Boolean, val sha256: String?)

    sealed interface Action {
        /** Sends the file; [baseVersion] is the server version it replaces, null for a new list. */
        data class Upload(val baseVersion: Int?) : Action

        data class DeleteRemote(val baseVersion: Int) : Action

        /** Replaces the file here with the server's version (or adds it). */
        data class Download(val version: Int) : Action

        object DeleteLocal : Action

        /**
         * Both sides changed it: the server's version comes in as a copy, a new list, and this device's version
         * replaces it on the server. Nothing is lost.
         */
        data class KeepBoth(val remoteVersion: Int) : Action

        /** Same content on both sides: only remember it as synced. */
        data class Adopt(val hash: String, val version: Int) : Action

        /** Gone on both sides: forget it. */
        object Forget : Action
    }

    fun plan(local: Local?, synced: Synced?, remote: Remote?): Action? {
        val live = remote?.takeIf { !it.deleted }
        if (synced == null) return firstMeeting(local, live)

        // Right after a download the hash is unknown: the file here counts as unchanged.
        val localChanged = local == null || (synced.hash != null && local.hash != synced.hash)
        val remoteChanged = remote == null || remote.version != synced.version

        return when {
            !localChanged && !remoteChanged -> unchanged(local, synced)
            !remoteChanged -> changedHere(local, live, synced)
            !localChanged -> changedOnServer(local, remote, live)
            else -> changedOnBothSides(local, live)
        }
    }

    /** The file the app wrote from a download is taken as synced, not sent back. */
    private fun unchanged(local: Local?, synced: Synced): Action? =
        if (synced.hash == null && local != null) Action.Adopt(local.hash, synced.version) else null

    private fun changedHere(local: Local?, live: Remote?, synced: Synced): Action = when {
        local != null -> Action.Upload(synced.version)
        live != null -> Action.DeleteRemote(synced.version)
        else -> Action.Forget
    }

    private fun changedOnServer(local: Local?, remote: Remote?, live: Remote?): Action = when {
        live != null -> Action.Download(live.version)

        // Only a deletion recorded on the server deletes the list here; a server that lost it gets it back.
        local != null && remote == null -> Action.Upload(null)

        local != null -> Action.DeleteLocal

        else -> Action.Forget
    }

    /** An edit wins over a deletion, and two different edits keep both. */
    private fun changedOnBothSides(local: Local?, live: Remote?): Action = when {
        local == null -> if (live != null) Action.Download(live.version) else Action.Forget
        live == null -> Action.Upload(null)
        local.hash == live.sha256 -> Action.Adopt(local.hash, live.version)
        else -> Action.KeepBoth(live.version)
    }

    /** This device never synced the list (a new list, a new device, or another account before). */
    private fun firstMeeting(local: Local?, live: Remote?): Action? = when {
        local == null -> live?.let { Action.Download(it.version) }

        live == null -> Action.Upload(null)

        local.hash == live.sha256 -> Action.Adopt(local.hash, live.version)

        // An empty list here, e.g. the default one of a new install: the server's version replaces it.
        local.empty -> Action.Download(live.version)

        else -> Action.KeepBoth(live.version)
    }

    private val PLACEMARK = Regex("<Placemark[\\s>]")
    private val FIRST_NAME = Regex("<name>.*?</name>", RegexOption.DOT_MATCHES_ALL)
    private val MWM_NAME = Regex("<mwm:name>.*?</mwm:name>", RegexOption.DOT_MATCHES_ALL)
    private val MWM_LANG = Regex("(<mwm:lang code=\"[^\"]*\">).*?(</mwm:lang>)", RegexOption.DOT_MATCHES_ALL)

    private val CDATA = Regex("""^<!\[CDATA\[(.*)]]>$""", RegexOption.DOT_MATCHES_ALL)

    /** The name of the list in its KML text (of the document, before the first bookmark or track). */
    fun listName(kml: String): String? {
        val end = PLACEMARK.find(kml)?.range?.first ?: kml.length
        val raw = FIRST_NAME.find(kml.substring(0, end))?.value?.removePrefix("<name>")?.removeSuffix("</name>")?.trim()
        if (raw.isNullOrEmpty()) return null
        return CDATA.find(raw)?.groupValues?.get(1)
            ?: raw.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&amp;", "&")
    }

    /** Whether the KML has any bookmark or track. */
    fun hasPlacemarks(kml: String): Boolean = PLACEMARK.containsMatchIn(kml)

    /**
     * Renames the list in its KML text: the name of the document and its names in each language, all before the
     * first bookmark or track (their own names follow).
     */
    fun renameList(kml: String, name: String): String {
        val end = PLACEMARK.find(kml)?.range?.first ?: kml.length
        val head = kml.substring(0, end)
        val cdata = "<![CDATA[" + name.replace("]]>", "]] >") + "]]>"
        var renamed = FIRST_NAME.replaceFirst(head, Regex.escapeReplacement("<name>$cdata</name>"))
        renamed = MWM_NAME.find(renamed)?.let { block ->
            val names = MWM_LANG.replace(block.value) { m -> m.groupValues[1] + cdata + m.groupValues[2] }
            renamed.replaceRange(block.range, names)
        } ?: renamed
        return renamed + kml.substring(end)
    }

    /**
     * A file name for the copy of [fileName] that is not in [taken], like "Work (Pixel 5).kml" and then
     * "Work (Pixel 5) 2.kml". Characters that cannot be in file names are dropped from [label].
     */
    fun copyFileName(fileName: String, label: String, taken: Set<String>): String {
        val base = fileName.removeSuffix(".kml")
        val safeLabel = label.replace(Regex("[\\\\/:*?\"<>|]"), "").trim().ifEmpty { "copy" }
        var candidate = "$base ($safeLabel).kml"
        var n = 2
        while (candidate in taken) candidate = "$base ($safeLabel) ${n++}.kml"
        return candidate
    }
}
