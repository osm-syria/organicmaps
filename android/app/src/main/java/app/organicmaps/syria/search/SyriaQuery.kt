package app.organicmaps.syria.search

import app.organicmaps.syria.SyriaLinks

/**
 * What the user typed in the Syria search, read before Organic Maps' engine gets it.
 *
 * The engine already folds Arabic spellings in names (hamza forms, ة/ه, ى/ي, harakat, tatweel, Arabic digits:
 * `libs/base/normalize_unicode.cpp`), reads plus codes, `geo:`, Google Maps and OpenStreetMap links, and runs the
 * debug commands (`?dark`). This adds what it does not do: Arabic digits and letters in coordinates, our own shared
 * links, "near" and "in", the filters, regular expressions and a second try with or without «ال».
 */
data class SyriaQuery(
    /** The text for the engine; empty when only saved places are searched (a pattern without letters). */
    val text: String,
    val kind: Kind,
    /** [Kind.NEAR] and [Kind.IN_PLACE]: the place to find first; [text] is then searched around it. */
    val place: String? = null,
    val openNow: Boolean = false,
    val withinKm: Double? = null,
    val regex: Regex? = null,
    /** A pattern between slashes that does not compile. */
    val regexError: Boolean = false,
    /** Searched once more when [text] finds nothing: its longest word with «ال» added or removed. */
    val alternative: String? = null,
) {
    enum class Kind { EMPTY, COMMAND, COORDINATES, LINK, PHONE, REGEX, NEAR, IN_PLACE, PLAIN }

    companion object {
        const val MAX_PATTERN_LENGTH = 100

        /** Commands run by Organic Maps' own search screen (`SearchFragment.getHiddenCommands`), not by the engine. */
        val ORGANIC_MAPS_COMMANDS =
            setOf("?emulateBadStorage", "?emulateJavaCrash", "?emulateNativeCrash", "?pushToken")

        private val NEAR = Regex(
            """^(.+?)\s+(?:بالقرب من|قريب من|قرب|جنب|جانب|حول|near|around)\s+(.+)$""",
            RegexOption.IGNORE_CASE,
        )
        private val IN_PLACE = Regex("""^(.+?)\s+(?:في|in)\s+(.+)$""", RegexOption.IGNORE_CASE)
        private val OPEN_NOW = Regex(
            """(?:^|\s)(?:مفتوح(?:ة)?\s+(?:الآن|الان|حاليا|حالياً)|open\s+now)(?=\s|$)""",
            RegexOption.IGNORE_CASE,
        )
        private val WITHIN = Regex(
            """(?:^|\s)(?:ضمن|خلال|على بعد|within)\s+(\d+(?:\.\d+)?)\s*(?:كم|كيلو(?:متر)?|km)(?=\s|$)""",
            RegexOption.IGNORE_CASE,
        )
        private val PATTERN = Regex("""^/(.+)/(i?)$""")
        private val PATTERN_META = Regex("""\\[a-zA-Z]|[\\^$.|?*+()\[\]{}]""")
        private val LINK = Regex("""^(?:https?://|geo:|om://|ge0://)\S+$""", RegexOption.IGNORE_CASE)
        private val PHONE = Regex("""^\+?[\d\s()-]{6,}$""")
        private val COORDINATE_CHARS = Regex("""^[\d\s.,;:°'"′″’”*NSEWnsew+-]+$""")
        private val NUMBER = Regex("""\d+(?:\.\d+)?""")
        private val ABBREVIATIONS = listOf(
            Regex("""(^|\s)ش\.\s*""") to "$1شارع ",
            Regex("""(^|\s)د\.\s*""") to "$1دكتور ",
        )
        private val SPACES = Regex("""\s+""")

        // Words first: «شمال» starts with the letter «ش».
        private val DIRECTIONS = listOf(
            "شمال" to "N",
            "شرق" to "E",
            "جنوب" to "S",
            "غرب" to "W",
            "ش" to "N",
            "ق" to "E",
            "ج" to "S",
            "غ" to "W",
        )
        private const val ARTICLE = "ال"

        /** Arabic and Persian digits, and the Arabic decimal mark and comma, as in coordinates. */
        fun foldDigits(s: String): String {
            val out = StringBuilder(s.length)
            for (c in s) {
                out.append(
                    when (c) {
                        in '٠'..'٩' -> '0' + (c - '٠')
                        in '۰'..'۹' -> '0' + (c - '۰')
                        '٫' -> '.'
                        '،', '٬' -> ','
                        else -> c
                    },
                )
            }
            return out.toString()
        }

        fun parse(input: String): SyriaQuery {
            val raw = input.trim()
            if (raw.isEmpty()) return SyriaQuery("", Kind.EMPTY)
            // The engine compares debug commands with the exact text.
            if (raw.startsWith("?") || raw.startsWith("mapstyle:") || raw.startsWith("effect:")) {
                return SyriaQuery(raw, Kind.COMMAND)
            }
            PATTERN.matchEntire(raw)?.let { return pattern(it.groupValues[1], it.groupValues[2] == "i") }
            if (LINK.matches(raw)) return SyriaQuery(SyriaLinks.toCore(raw) ?: raw, Kind.LINK)

            val digits = SPACES.replace(foldDigits(raw), " ")
            if (PHONE.matches(digits) && digits.count(Char::isDigit) >= 6) return SyriaQuery(digits, Kind.PHONE)
            coordinates(digits)?.let { return SyriaQuery(it, Kind.COORDINATES) }

            var text = digits
            val openNow = OPEN_NOW.containsMatchIn(text)
            text = OPEN_NOW.replace(text, " ")
            val within = WITHIN.find(text)?.groupValues?.get(1)?.toDoubleOrNull()?.takeIf { it > 0 }
            text = WITHIN.replace(text, " ")
            for ((abbreviation, word) in ABBREVIATIONS) text = abbreviation.replace(text, word)
            text = SPACES.replace(text, " ").trim()

            val near = NEAR.matchEntire(text)
            val inPlace = if (near == null) IN_PLACE.matchEntire(text) else null
            val split = near ?: inPlace
            if (split != null) {
                return SyriaQuery(
                    text = split.groupValues[1].trim(),
                    kind = if (near != null) Kind.NEAR else Kind.IN_PLACE,
                    place = split.groupValues[2].trim(),
                    openNow = openNow,
                    withinKm = within,
                    alternative = text,
                )
            }
            // Only filters were typed ("open now"): the nearby places, filtered.
            return SyriaQuery(text, Kind.PLAIN, openNow = openNow, withinKm = within, alternative = toggleArticle(text))
        }

        /**
         * Decimal degrees ("33.51, 36.29", "٣٣٫٥١، ٣٦٫٢٩") or degrees, minutes and seconds with N/E or ش/ق, as the
         * engine's own matcher reads them (`libs/search/latlon_match.cpp`, ASCII only), or null.
         */
        fun coordinates(text: String): String? {
            var latin = text
            for ((arabic, letter) in DIRECTIONS) latin = latin.replace(arabic, letter)
            if (!COORDINATE_CHARS.matches(latin)) return null
            val numbers = NUMBER.findAll(latin).map { it.value }.toList()
            if (numbers.size < 2) return null
            val hasMarks = latin.any { it in "°'\"′″’”*" } || latin.any { it in "NSEWnsew" }
            if (!hasMarks) {
                // Two plain numbers are coordinates only with decimals: "1234 5678" is not a place.
                if (numbers.size != 2 || numbers.none { '.' in it }) return null
                if (numbers[0].toDouble() > 90 || numbers[1].toDouble() > 180) return null
            }
            return latin.trim()
        }

        private fun pattern(body: String, ignoreCase: Boolean): SyriaQuery {
            if (body.length > MAX_PATTERN_LENGTH) return SyriaQuery("", Kind.REGEX, regexError = true)
            val regex = try {
                if (ignoreCase) Regex(body, RegexOption.IGNORE_CASE) else Regex(body)
            } catch (ignored: IllegalArgumentException) {
                return SyriaQuery("", Kind.REGEX, regexError = true)
            }
            // The engine cannot match a pattern: it gets the pattern's longest word, and its results are filtered.
            val word = PATTERN_META.split(body).map(String::trim).filter { it.length >= 2 }.maxByOrNull { it.length }
            return SyriaQuery(word.orEmpty(), Kind.REGEX, regex = regex)
        }

        /** The query with «ال» added to or removed from its longest word, or null when there is no such word. */
        fun toggleArticle(text: String): String? {
            val words = text.split(' ')
            val longest = words.indices.filter { words[it].length >= 3 && words[it].first().isLetter() }
                .maxByOrNull { words[it].length } ?: return null
            val word = words[longest]
            if (!word.first().isArabic()) return null
            val toggled = when {
                word.startsWith(ARTICLE) && word.length > 4 -> word.removePrefix(ARTICLE)
                word.startsWith(ARTICLE) -> return null
                else -> ARTICLE + word
            }
            return words.toMutableList().also { it[longest] = toggled }.joinToString(" ")
        }

        private fun Char.isArabic() = this in '\u0600'..'\u06FF'

        /**
         * The [names] that [regex] finds, or null when matching takes longer than [budgetMs] in all: Java's regular
         * expressions have no time limit, so a pattern such as `(a+)+$` could otherwise run for minutes.
         */
        fun <T> filter(regex: Regex, items: List<T>, budgetMs: Long, name: (T) -> String?): List<T>? {
            val deadline = System.nanoTime() + budgetMs * 1_000_000
            return try {
                items.filter { item -> name(item)?.let { regex.containsMatchIn(Deadline(it, deadline)) } == true }
            } catch (ignored: TimeoutException) {
                null
            }
        }
    }

    private class TimeoutException : RuntimeException()

    /** Text that stops a regular expression once [deadline] (System.nanoTime) has passed. */
    private class Deadline(private val text: CharSequence, private val deadline: Long) : CharSequence {
        override val length get() = text.length

        override fun get(index: Int): Char {
            if (System.nanoTime() > deadline) throw TimeoutException()
            return text[index]
        }

        override fun subSequence(startIndex: Int, endIndex: Int): CharSequence =
            Deadline(text.subSequence(startIndex, endIndex), deadline)

        override fun toString() = text.toString()
    }
}
