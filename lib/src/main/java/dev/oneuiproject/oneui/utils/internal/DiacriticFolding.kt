package dev.oneuiproject.oneui.utils.internal

import java.text.Normalizer

/**
 * [text] with diacritics removed from Latin letters, and where each of its chars lies in the original text.
 */
internal class FoldedText(@JvmField val text: String, private val origins: IntArray?) {
    /**
     * Where the folded char at [index] lies in the original text; at [text]'s length, the original's length.
     * As a range end it also covers the marks dropped after the previous letter.
     */
    fun originalIndex(index: Int): Int = origins?.get(index) ?: index
}

/**
 * [text] with diacritics removed from Latin letters ("Café" → "Cafe", "ñ" → "n"), as SQLite's unicode61
 * tokenizer with remove_diacritics does. Letters without a decomposition (ø, ß, ł) and other scripts (й, ά,
 * Hangul, Indic vowel signs) stay as they are. Each char maps to at most one, so case-insensitive matching
 * still works on the result.
 */
@PublishedApi
internal fun foldDiacritics(text: CharSequence): String = fold(text, text.indexOfFirst { it.folds() }, null)

/** Like [foldDiacritics], keeping where each folded char lies in [text]. */
internal fun foldDiacriticsWithOrigins(text: String): FoldedText {
    val first = text.indexOfFirst { it.folds() }
    if (first < 0) return FoldedText(text, null)
    val origins = IntArray(text.length + 1)
    return FoldedText(fold(text, first, origins), origins)
}

/** [text] folded from [first], its first char that folds (-1: none), filling [origins] when given. */
private fun fold(text: CharSequence, first: Int, origins: IntArray?): String {
    if (first < 0) return text.toString()
    val folded = StringBuilder(text.length).append(text, 0, first)
    if (origins != null) for (i in 0 until first) origins[i] = i
    for (i in first until text.length) {
        val c = text[i]
        if (c.isCombiningDiacritic()) continue
        origins?.set(folded.length, i)
        folded.append(c.withoutDiacritics())
    }
    origins?.set(folded.length, text.length)
    return folded.toString()
}

private fun Char.folds() = isCombiningDiacritic() || withoutDiacritics() != this

private fun Char.isCombiningDiacritic() = this in '\u0300'..'\u036F'

private fun Char.withoutDiacritics(): Char = when (this) {
    in LATIN -> latinBases[this - LATIN.first]
    in LATIN_ADDITIONAL -> latinAdditionalBases[this - LATIN_ADDITIONAL.first]
    else -> this
}

/** Latin-1 Supplement letters to Latin Extended-B. */
private val LATIN = '\u00C0'..'\u024F'
/** Latin Extended Additional, mostly Vietnamese. */
private val LATIN_ADDITIONAL = '\u1E00'..'\u1EFF'

private val latinBases by lazy(LazyThreadSafetyMode.PUBLICATION) { basesOf(LATIN) }
private val latinAdditionalBases by lazy(LazyThreadSafetyMode.PUBLICATION) { basesOf(LATIN_ADDITIONAL) }

/** Each char of [range] as its base letter when it decomposes into one plus diacritics, else itself. */
private fun basesOf(range: CharRange) = CharArray(range.last - range.first + 1) { i ->
    val c = range.first + i
    val decomposed = Normalizer.normalize(c.toString(), Normalizer.Form.NFD)
    if (decomposed.length > 1 && (1 until decomposed.length).all { decomposed[it].isCombiningDiacritic() }) {
        decomposed[0]
    } else c
}
