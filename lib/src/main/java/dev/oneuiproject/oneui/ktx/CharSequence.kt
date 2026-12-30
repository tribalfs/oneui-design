@file:Suppress("NOTHING_TO_INLINE")

package dev.oneuiproject.oneui.ktx

import dev.oneuiproject.oneui.utils.internal.foldDiacritics
import java.util.StringTokenizer

/**
 * Checks if this [CharSequence] contains all tokens of the given [query].
 *
 * @param ignoreDiacritics Whether diacritics on Latin letters are ignored on both sides, so "cafe" matches "Café".
 */
@JvmName("containsAllTokens")
@JvmOverloads
inline fun <T: CharSequence>T.containsAllTokensOf(query: String, ignoreDiacritics: Boolean = false): Boolean{
    val text: CharSequence = if (ignoreDiacritics) foldDiacritics(this) else this
    val tokenizer = StringTokenizer(query)
    while (tokenizer.hasMoreTokens()) {
        val token = tokenizer.nextToken()
        if (!text.contains(if (ignoreDiacritics) foldDiacritics(token) else token, true)) {
            return false
        }
    }
    return true
}

/**
 * Checks if this [CharSequence] contains all tokens of the given [query].
 */
@Deprecated("This is a misnomer of containsAllTokensOf", ReplaceWith("containsAllTokensOf(query)"))
inline fun <T: CharSequence>T.containsTokenOf(query: String) = containsAllTokensOf(query)


/** Returns true if this text parses as an [Int]. */
inline fun <T: CharSequence>T.isNumericValue(): Boolean {
    try {
        toString().toInt()
        return true
    } catch (e: NumberFormatException) {
        return false
    }
}