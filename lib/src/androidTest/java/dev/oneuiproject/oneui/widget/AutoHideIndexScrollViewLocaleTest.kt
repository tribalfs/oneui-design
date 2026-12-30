package dev.oneuiproject.oneui.widget

import androidx.core.os.LocaleListCompat
import androidx.test.runner.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class AutoHideIndexScrollViewLocaleTest {

    @Test
    fun indexLabels_arePlainBucketLabels() {
        val labels = buildIndexLabels(LocaleListCompat.forLanguageTags("en"))
        assertEquals(('A'..'Z').map { it.toString() }, labels.toList())
    }

    @Test
    fun emptyApplicationLocales_includesDefaultLocaleLabels() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.KOREAN)
            val labels = buildIndexLabels(LocaleListCompat.getEmptyLocaleList())
            assertTrue(labels.joinToString(), "ㄱ" in labels)
            assertTrue(labels.joinToString(), "A" in labels)
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun applicationLocales_includeAllLocaleLabels() {
        val labels = buildIndexLabels(LocaleListCompat.forLanguageTags("ko,ja"))
        assertTrue(labels.joinToString(), "ㄱ" in labels)
        assertTrue(labels.joinToString(), "あ" in labels)
        assertTrue(labels.joinToString(), "A" in labels)
    }
}
