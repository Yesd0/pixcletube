package com.glasstube.app.util

/**
 * Converts HTML-formatted YouTube descriptions, comments, and live chat text
 * into clean plain text without tags, HTML entities, or raw internal emoji codes.
 */
object TextCleaner {

    private val ANCHOR_REGEX = Regex(
        pattern = """<a\b[^>]*href=["']([^"']+)["'][^>]*>(.*?)</a>""",
        options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val LINE_BREAK_REGEX = Regex(
        pattern = """<\s*br\s*/?\s*>|</\s*(p|div|li|h[1-6]|tr)\s*>""",
        options = setOf(RegexOption.IGNORE_CASE)
    )
    private val LIST_OPEN_REGEX = Regex(
        pattern = """<\s*li\b[^>]*>""",
        options = setOf(RegexOption.IGNORE_CASE)
    )
    private val ANY_TAG_REGEX = Regex(
        pattern = """<[^>]+>"""
    )
    private val NUMERIC_HEX_ENTITY = Regex("""&#x([0-9a-fA-F]{1,6});""")
    private val NUMERIC_DEC_ENTITY = Regex("""&#(\d{1,7});""")
    private val RAW_SHORTCODE_REGEX = Regex("""(^|\s):[a-zA-Z0-9][a-zA-Z0-9_-]{2,42}:(?=\s|$|[.,!?])""")
    private val MULTI_SPACE_REGEX = Regex("""[ \t]{2,}""")
    private val MULTI_NEWLINE_REGEX = Regex("""\n{3,}""")
    private val SCRIPT_STYLE_REGEX = Regex(
        pattern = """<(script|style)\b[^>]*>.*?</\1>""",
        options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    private val NAMED_ENTITIES = mapOf(
        "&amp;" to "&",
        "&lt;" to "<",
        "&gt;" to ">",
        "&quot;" to "\"",
        "&apos;" to "'",
        "&#39;" to "'",
        "&#039;" to "'",
        "&nbsp;" to " ",
        "&ndash;" to "–",
        "&mdash;" to "—",
        "&hellip;" to "…",
        "&rsquo;" to "’",
        "&lsquo;" to "‘",
        "&rdquo;" to "”",
        "&ldquo;" to "“",
        "&copy;" to "©",
        "&reg;" to "®",
        "&trade;" to "™",
        "&bull;" to "•",
        "&middot;" to "·"
    )

    fun cleanDescription(raw: String): String {
        if (raw.isBlank()) return ""
        var text = raw
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .replace(SCRIPT_STYLE_REGEX, "")

        // Preserve readable anchor text (or clean href URL) before stripping tags.
        text = ANCHOR_REGEX.replace(text) { m ->
            val href = decodeHtmlEntities(m.groupValues[1]).trim()
            val labelRaw = m.groupValues[2].replace(ANY_TAG_REGEX, "")
            val label = decodeHtmlEntities(labelRaw).trim()
            when {
                label.isBlank() -> href
                label.startsWith("#") || label.startsWith("@") -> label
                label.contains("http", ignoreCase = true) -> label
                href.contains("youtube.com/redirect", ignoreCase = true) -> label
                href.contains("watch?v=", ignoreCase = true) && href.contains("&t=") -> label
                else -> label
            }
        }

        text = LIST_OPEN_REGEX.replace(text, "• ")
        text = LINE_BREAK_REGEX.replace(text, "\n")
        text = ANY_TAG_REGEX.replace(text, "")

        // Decode up to 2 passes to handle double-escaped entities like &amp;quot;
        text = decodeHtmlEntities(text)
        if ('&' in text && text.contains(';')) {
            text = decodeHtmlEntities(text)
        }

        val cleanedLines = text.lineSequence().map { line ->
            line.replace('\u00A0', ' ').trimEnd()
        }.joinToString("\n")

        return cleanedLines
            .replace(MULTI_NEWLINE_REGEX, "\n\n")
            .trim()
    }

    fun cleanChatText(raw: String): String {
        if (raw.isBlank()) return ""
        var text = raw
            .replace(SCRIPT_STYLE_REGEX, "")
            .replace(LINE_BREAK_REGEX, " ")
            .replace(ANY_TAG_REGEX, "")

        text = decodeHtmlEntities(text)
        if ('&' in text && text.contains(';')) {
            text = decodeHtmlEntities(text)
        }

        // Remove leaked YouTube internal emoji shortcodes (e.g. :_custom_emote:, :face-blue-smiling:)
        // while keeping normal timestamps (10:30) and prose colons intact.
        text = RAW_SHORTCODE_REGEX.replace(text) { m -> m.groupValues[1] }

        return text
            .replace('\u00A0', ' ')
            .replace('\n', ' ')
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    fun decodeHtmlEntities(input: String): String {
        if ('&' !in input) return input
        var out = input
        NAMED_ENTITIES.forEach { (entity, value) ->
            if (entity in out) {
                out = out.replace(entity, value)
            }
        }
        out = NUMERIC_HEX_ENTITY.replace(out) { m ->
            val cp = m.groupValues[1].toIntOrNull(16)
            if (cp != null && Character.isValidCodePoint(cp)) String(Character.toChars(cp)) else m.value
        }
        out = NUMERIC_DEC_ENTITY.replace(out) { m ->
            val cp = m.groupValues[1].toIntOrNull()
            if (cp != null && Character.isValidCodePoint(cp)) String(Character.toChars(cp)) else m.value
        }
        return out
    }
}
