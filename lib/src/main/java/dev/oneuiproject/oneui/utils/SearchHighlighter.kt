package dev.oneuiproject.oneui.utils

import android.content.Context
import android.text.Spannable
import android.text.SpannableString
import android.text.SpannableStringBuilder
import android.text.Spanned.SPAN_MARK_MARK
import android.text.style.ForegroundColorSpan
import android.text.style.TextAppearanceSpan
import android.util.Log
import android.view.ContextThemeWrapper
import androidx.annotation.ColorInt
import androidx.core.text.clearSpans
import dev.oneuiproject.oneui.design.R
import java.util.StringTokenizer
import androidx.core.graphics.toColorInt
import dev.oneuiproject.oneui.ktx.getThemeAttributeValue
import dev.oneuiproject.oneui.utils.internal.foldDiacritics
import dev.oneuiproject.oneui.utils.internal.foldDiacriticsWithOrigins

/**
 * A Util class intended for highlighting text based on a search string.
 *
 * @param context Provides the ability to set highlight color to context theme's colorPrimaryDark.
 * @param highlightColor Set a custom color to override default highlight color
 * @param ignoreDiacritics Whether diacritics on Latin letters are ignored on both sides, so "cafe" highlights
 * "Café" (the whole letter, with its accent).
 *
 * if neither context nor custom highlightColor is provided, the color will be set to #2196F3.
 *
 */
class SearchHighlighter @JvmOverloads constructor(
    @JvmField val context: Context? = null,
    @JvmField @field:ColorInt var highlightColor: Int = -1,
    @JvmField val ignoreDiacritics: Boolean = false
) {

    private class PreparedQuery(val text: String, val tokens: Array<String>)
    @Volatile private var preparedQuery: PreparedQuery? = null

    private fun tokensFor(query: String): Array<String> {
        preparedQuery?.takeIf { it.text == query }?.let { return it.tokens }
        val prepared = PreparedQuery(query, tokensOf(StringTokenizer(query)))
        preparedQuery = prepared
        return prepared.tokens
    }

    private fun tokensOf(tokenizer: StringTokenizer): Array<String> {
        val tokens = Array(tokenizer.countTokens()) { tokenizer.nextToken() }
        if (!ignoreDiacritics) return tokens
        // A token of marks alone folds to nothing, which must not highlight an empty range.
        return tokens.map(::foldDiacritics).filter { it.isNotEmpty() }.toTypedArray()
    }

    // The highlight appearance resolves ?colorPrimaryDark from this context's theme.
    private val appearanceContext: Context? = context?.let {
        if (it.getThemeAttributeValue(androidx.appcompat.R.attr.colorPrimaryDark) != null) {
            it
        } else {
            Log.w("SearchHighlighter",
                "Context theme lacks ?colorPrimaryDark; highlighting with OneUITheme's color instead.")
            ContextThemeWrapper(it, R.style.OneUITheme)
        }
    }

    init {
        if (context == null && highlightColor == -1) highlightColor = "#2196F3".toColorInt()
    }

    /**
     * Highlights the first occurrence of each query token in the provided [SpannableString].
     *
     * @param spannable The [SpannableString] to apply highlighting to.
     * @param searchString The search string containing terms to highlight.
     * @return The [SpannableString] with highlights applied.
     */
    operator fun invoke(
        spannable: SpannableString,
        searchString: String
    ): SpannableString {
        if (searchString.isEmpty()) return spannable
        applyHighlighting(spannable, tokensFor(searchString))
        return spannable
    }

    /**
     * Highlights the first occurrence of each query token in the provided [SpannableString].
     *
     * @param spannable The [SpannableStringBuilder] to apply highlighting to.
     * @param searchString The search string containing terms to highlight.
     * @return The [SpannableString] with highlights applied.
     */
    operator fun invoke(
        spannable: SpannableStringBuilder,
        searchString: String
    ): SpannableStringBuilder {
        if (searchString.isEmpty()) return spannable
        applyHighlighting(spannable, tokensFor(searchString))
        return spannable
    }

    /**
     * Highlights the first occurrence of each query token in the provided text.
     *
     * @param text The [CharSequence] to search and highlight.
     * @param searchString The search string containing terms to highlight.
     * @return A [SpannableString] with highlights applied.
     */
    operator fun invoke(
        text: CharSequence,
        searchString: String
    ): SpannableString {
        val spannable = SpannableString(text)
        if (searchString.isEmpty()) return spannable
        applyHighlighting(spannable, tokensFor(searchString))
        return spannable
    }

    /**
     * Highlights the first occurrence of each query token in the provided text.
     *
     * @param text The [CharSequence] to search and highlight.
     * @param searchTokens The search StringTokenizer containing terms to highlight.
     * @return A [SpannableString] with highlights applied.
     */
    operator fun invoke(
        text: CharSequence,
        searchTokens: StringTokenizer
    ): SpannableString {
        val spannable = SpannableString(text)
        applyHighlighting(spannable, tokensOf(searchTokens))
        return spannable
    }

    /**
     * Applies highlighting to the provided [Spannable] based on the search query.
     *
     * @param spannableString The [Spannable] to apply highlighting to.
     * @param searchTokens The StringTokenizer containing terms to highlight.
     */
    private fun applyHighlighting(
        spannableString: Spannable,
        searchTokens: Array<String>
    ) {
        spannableString.clearSpans()
        val text = spannableString.toString()
        val folded = if (ignoreDiacritics) foldDiacriticsWithOrigins(text) else null
        val searched = folded?.text ?: text
        for (token in searchTokens) {
            // Preserve the existing behavior: only the first occurrence of each token is styled.
            val found = searched.indexOf(token, ignoreCase = true)
            if (found < 0) continue
            // Back in the original text, the range covers the marks folding dropped from its letters.
            val start = folded?.originalIndex(found) ?: found
            val end = folded?.originalIndex(found + token.length) ?: (found + token.length)
            appearanceContext?.let {
                spannableString.setSpan(
                    TextAppearanceSpan(it, R.style.OneUI_SearchHighlightedTextAppearance),
                    start, end, SPAN_MARK_MARK
                )
            }
            if (highlightColor != -1) {
                spannableString.setSpan(ForegroundColorSpan(highlightColor), start, end, SPAN_MARK_MARK)
            }
        }
    }

    companion object {
        /** No longer used by [SearchHighlighter]. */
        @Deprecated("No longer used by SearchHighlighter.")
        const val MAX_OFFSET = 200
    }

}