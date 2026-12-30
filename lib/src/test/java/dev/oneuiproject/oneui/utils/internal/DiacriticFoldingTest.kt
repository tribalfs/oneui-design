package dev.oneuiproject.oneui.utils.internal

import dev.oneuiproject.oneui.ktx.containsAllTokensOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class DiacriticFoldingTest {
    @Test fun latinLettersLoseTheirDiacritics() {
        assertEquals("Cafe EPARGNE nandu garcon Istanbul An Đo", foldDiacritics("Café ÉPARGNE ñandú garçon İstanbul Ấn Độ"))
    }

    @Test fun lettersWithoutLatinDiacriticsStay() {
        val text = "ø ß æ ł đ ı × й ё ά 한국어 हिन्दी ไทย عَرَبِيّ 😀"
        assertEquals(text, foldDiacritics(text))
    }

    @Test fun textWithNothingToFoldIsUsedAsIs() {
        val text = "Jollibee 250.00 кофе"
        assertSame(text, foldDiacritics(text))
        val folded = foldDiacriticsWithOrigins(text)
        assertSame(text, folded.text)
        assertEquals(3, folded.originalIndex(3))
    }

    @Test fun decomposedMarksAreDroppedAndCoveredByTheirLetter() {
        val folded = foldDiacriticsWithOrigins("Cafe\u0301 au")
        assertEquals("Cafe au", folded.text)
        assertEquals(0, folded.originalIndex(0))
        // "Cafe" ends after the acute that follows its "e".
        assertEquals(5, folded.originalIndex(4))
        assertEquals(6, folded.originalIndex(5))
        assertEquals(8, folded.originalIndex(folded.text.length))
    }

    @Test fun precomposedLettersKeepTheirPositions() {
        val folded = foldDiacriticsWithOrigins("Crème brûlée")
        assertEquals("Creme brulee", folded.text)
        for (i in 0..folded.text.length) assertEquals(i, folded.originalIndex(i))
    }

    @Test fun containsAllTokensOfIgnoresDiacriticsOnlyWhenAsked() {
        assertTrue("Café au lait".containsAllTokensOf("cafe LAIT", ignoreDiacritics = true))
        assertTrue("cafe au lait".containsAllTokensOf("CAFÉ", ignoreDiacritics = true))
        assertTrue("Cafe\u0301".containsAllTokensOf("café", ignoreDiacritics = true))
        assertFalse("Café au lait".containsAllTokensOf("cafe"))
        assertFalse("Café au lait".containsAllTokensOf("cafe tea", ignoreDiacritics = true))
        assertFalse("й".containsAllTokensOf("и", ignoreDiacritics = true))
    }
}
