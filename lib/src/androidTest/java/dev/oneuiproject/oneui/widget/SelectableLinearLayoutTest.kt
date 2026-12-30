package dev.oneuiproject.oneui.widget

import android.view.ContextThemeWrapper
import android.view.View
import android.widget.CheckBox
import android.widget.TextView
import androidx.core.view.children
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import dev.oneuiproject.oneui.design.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SelectableLinearLayoutTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)

    @Test fun checkBoxIsCreatedOnFirstSelectionModeAndReused() = main {
        val context = ContextThemeWrapper(instrumentation.targetContext, R.style.OneUITheme)
        // No attrs: defaults to checkMode="checkBox".
        val layout = SelectableLinearLayout(context)
        val content = TextView(context)
        layout.addView(content)

        assertEquals(1, layout.childCount)
        assertFalse(layout.children.any { it is CheckBox })

        // Adapters bind the selected state even outside selection mode.
        layout.setSelected(true)
        assertEquals(1, layout.childCount)
        assertFalse(layout.children.any { it is CheckBox })

        layout.isSelectionMode = true
        assertEquals(2, layout.childCount)
        val checkBox = layout.getChildAt(0) as CheckBox
        assertSame(content, layout.getChildAt(1))
        assertEquals(View.VISIBLE, checkBox.visibility)
        assertTrue(checkBox.isChecked)

        layout.isSelectionMode = false
        assertSame(checkBox, layout.getChildAt(0))
        assertEquals(View.GONE, checkBox.visibility)

        layout.setSelected(false)
        layout.isSelectionMode = true
        assertEquals(2, layout.childCount)
        assertSame(checkBox, layout.getChildAt(0))
        assertEquals(View.VISIBLE, checkBox.visibility)
        assertFalse(checkBox.isChecked)
    }
}
