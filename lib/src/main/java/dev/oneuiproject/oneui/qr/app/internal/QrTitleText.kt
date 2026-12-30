package dev.oneuiproject.oneui.qr.app.internal

/**
 * Text helpers for QR title suggestions.
 *
 * Kept free of ML Kit types so they can run on the JVM, where ML Kit is not on the classpath.
 */
internal object QrTitleText {

    private const val MAX_LENGTH = 50
    private const val ELLIPSIS = "…"
    private val WHITESPACE = Regex("\\s+")

    /**
     * Returns the first non-blank line of [text] with whitespace collapsed, shortened to
     * [MAX_LENGTH] characters, or `null` if [text] has no visible content.
     */
    fun toTitle(text: String?): String? {
        val line = text?.lineSequence()?.map { it.trim() }?.firstOrNull { it.isNotEmpty() }
            ?: return null
        val title = line.replace(WHITESPACE, " ")
        if (title.length <= MAX_LENGTH) return title
        var end = MAX_LENGTH - ELLIPSIS.length
        // Don't split a surrogate pair.
        if (Character.isHighSurrogate(title[end - 1])) end--
        return title.substring(0, end).trimEnd() + ELLIPSIS
    }

    /**
     * Returns the host of [url] without a leading `www.`, or `null` if it has none.
     * Accepts URLs without a scheme (e.g. `example.com/path`).
     */
    fun hostOf(url: String?): String? {
        val value = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val authority = value.substringAfter("://", value)
            .substringBefore('/').substringBefore('?').substringBefore('#')
            .substringAfterLast('@')
        val host = if (authority.startsWith("[")) {
            // IPv6 literal, e.g. [::1]:8080
            authority.substringBefore(']') + "]"
        } else {
            authority.substringBefore(':')
        }
        return host.removePrefix("www.").takeIf { it.isNotBlank() }
    }

    /** Returns this string, or `null` if it is null or blank. */
    fun String?.nonBlank(): String? = this?.takeIf { it.isNotBlank() }
}
