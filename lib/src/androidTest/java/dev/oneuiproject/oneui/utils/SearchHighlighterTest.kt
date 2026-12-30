package dev.oneuiproject.oneui.utils

import android.text.SpannableString
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import android.text.style.TextAppearanceSpan
import androidx.appcompat.view.ContextThemeWrapper
import androidx.test.platform.app.InstrumentationRegistry
import dev.oneuiproject.oneui.design.R
import org.junit.Assert.*
import org.junit.Test
import java.util.StringTokenizer

class SearchHighlighterTest {
    private fun ranges(text: Spanned) = text.getSpans(0, text.length, ForegroundColorSpan::class.java)
        .map { text.getSpanStart(it) to text.getSpanEnd(it) }.sortedBy { it.first }

    @Test fun repeatedCaseInsensitiveTokensKeepOnlyFirstOccurrence() {
        val highlighter = SearchHighlighter(highlightColor = android.graphics.Color.BLUE)
        val result = highlighter("Cat cat dog CAT", "cat dog")
        assertEquals(listOf(0 to 3, 8 to 11), ranges(result))
        assertEquals("Cat cat dog CAT", result.toString())
    }

    @Test fun cachedQueryWorksAcrossRowsAndColorChanges() {
        val highlighter = SearchHighlighter(highlightColor = android.graphics.Color.BLUE)
        assertEquals(listOf(0 to 3), ranges(highlighter("cat", "cat")))
        highlighter.highlightColor = android.graphics.Color.RED
        val result = highlighter("a cat cat", "cat")
        assertEquals(listOf(2 to 5), ranges(result))
        assertTrue(result.getSpans(0, result.length, ForegroundColorSpan::class.java)
            .all { it.foregroundColor == android.graphics.Color.RED })
        assertEquals(listOf(0 to 3), ranges(highlighter("dog", "dog")))
    }

    @Test fun mutableOverloadsAndTokenizerKeepTheirContracts() {
        val highlighter = SearchHighlighter()
        val text = SpannableString("cat cat")
        val builder = SpannableStringBuilder("cat cat")
        assertSame(text, highlighter(text, "cat"))
        assertSame(builder, highlighter(builder, "cat"))
        assertEquals(listOf(0 to 3), ranges(builder))
        val tokenizer = StringTokenizer("cat")
        assertEquals(listOf(0 to 3), ranges(highlighter("cat cat", tokenizer)))
        assertFalse(tokenizer.hasMoreTokens())
        highlighter(text, "")
        assertEquals(1, ranges(text).size)
        highlighter(text, "   ")
        assertTrue(ranges(text).isEmpty())
    }

    @Test fun ignoringDiacriticsHighlightsWholeAccentedLetters() {
        val highlighter = SearchHighlighter(highlightColor = android.graphics.Color.BLUE, ignoreDiacritics = true)
        assertEquals(listOf(0 to 4), ranges(highlighter("Café au lait", "cafe")))
        assertEquals(listOf(2 to 6), ranges(highlighter("a cafe", "CAFÉ")))
        // Decomposed text: the range ends after the acute on the "e".
        assertEquals(listOf(0 to 5), ranges(highlighter("Cafe\u0301 au lait", "cafe")))
        assertEquals(listOf(0 to 5, 6 to 12), ranges(highlighter("Crème brûlée", StringTokenizer("brulee creme"))))
        assertTrue(ranges(highlighter("й", "и")).isEmpty())
        assertTrue(ranges(highlighter("Café", "\u0301")).isEmpty())
    }

    @Test fun diacriticsCountByDefault() {
        assertTrue(ranges(SearchHighlighter(highlightColor = android.graphics.Color.BLUE)("Café", "cafe")).isEmpty())
    }

    @Test fun firstMatchBeyondLegacyOffsetLimitStillHighlights() {
        val text = "x".repeat(205) + "cat cat"
        assertEquals(listOf(205 to 208), ranges(SearchHighlighter()(text, "cat")))
    }

    @Test fun themedHighlightRetainsAppearanceAndSeparateSpansForEachRange() {
        val context = ContextThemeWrapper(InstrumentationRegistry.getInstrumentation().targetContext, R.style.OneUITheme)
        val result = SearchHighlighter(context)("cat dog cat dog", "cat dog")
        val spans = result.getSpans(0, result.length, TextAppearanceSpan::class.java)
        assertEquals(2, spans.size)
        assertNotSame(spans[0], spans[1])
        val expected = TextPaint().also {
            TextAppearanceSpan(context, R.style.OneUI_SearchHighlightedTextAppearance).updateMeasureState(it)
        }
        for (span in spans) {
            val actual = TextPaint().also { span.updateMeasureState(it) }
            assertEquals(expected.typeface, actual.typeface)
            assertEquals(expected.textSize, actual.textSize, 0f)
        }
    }

    @Test fun themeWithoutPrimaryDarkFallsBackToOneUIHighlightColor() {
        val targetContext = InstrumentationRegistry.getInstrumentation().targetContext
        val plain = ContextThemeWrapper(targetContext, android.R.style.Theme_Material_Light_NoActionBar)
        val oneUI = ContextThemeWrapper(targetContext, R.style.OneUITheme)
        val expected = TextAppearanceSpan(oneUI, R.style.OneUI_SearchHighlightedTextAppearance).textColor
        assertNotNull(expected)
        val result = SearchHighlighter(plain)("a cat", "cat")
        val span = result.getSpans(0, result.length, TextAppearanceSpan::class.java).single()
        assertEquals(expected!!.defaultColor, span.textColor?.defaultColor)
    }
}
