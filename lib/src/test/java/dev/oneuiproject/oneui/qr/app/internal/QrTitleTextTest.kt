package dev.oneuiproject.oneui.qr.app.internal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QrTitleTextTest {
    @Test fun titleUsesFirstNonBlankLineWithCollapsedWhitespace() {
        assertEquals("Grocery list", QrTitleText.toTitle("\n  \n  Grocery   list \nmilk\neggs"))
        assertEquals("Tab separated", QrTitleText.toTitle("Tab\tseparated"))
    }

    @Test fun blankTextHasNoTitle() {
        assertNull(QrTitleText.toTitle(null))
        assertNull(QrTitleText.toTitle(""))
        assertNull(QrTitleText.toTitle(" \n\t\n "))
    }

    @Test fun longTitleIsShortenedWithEllipsis() {
        val title = QrTitleText.toTitle("a".repeat(80))!!
        assertEquals(50, title.length)
        assertEquals("a".repeat(49) + "…", title)
        assertEquals("b".repeat(50), QrTitleText.toTitle("b".repeat(50)))
    }

    @Test fun shorteningDoesNotSplitSurrogatePairs() {
        // The emoji's high surrogate would be the last kept character.
        val title = QrTitleText.toTitle("a".repeat(48) + "😀" + "tail")!!
        assertEquals("a".repeat(48) + "…", title)
    }

    @Test fun hostIgnoresSchemeUserInfoPortPathAndWww() {
        assertEquals("github.com", QrTitleText.hostOf("https://www.github.com/tribalfs/oneui-design?tab=readme#top"))
        assertEquals("example.com", QrTitleText.hostOf("http://user:pass@example.com:8080/path"))
        assertEquals("example.com", QrTitleText.hostOf("example.com/path"))
        assertEquals("sub.example.com", QrTitleText.hostOf("  HTTPS://sub.example.com  "))
        assertEquals("[::1]", QrTitleText.hostOf("http://[::1]:8080/"))
    }

    @Test fun urlWithoutHostHasNoHost() {
        assertNull(QrTitleText.hostOf(null))
        assertNull(QrTitleText.hostOf(""))
        assertNull(QrTitleText.hostOf("https:///path"))
    }
}
