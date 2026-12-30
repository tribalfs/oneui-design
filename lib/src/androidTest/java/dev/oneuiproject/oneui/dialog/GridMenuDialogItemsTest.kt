package dev.oneuiproject.oneui.dialog

import androidx.appcompat.view.ContextThemeWrapper
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import dev.oneuiproject.oneui.design.R
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GridMenuDialogItemsTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()

    @Test
    fun hiddenItems_areNotAdded() = instrumentation.runOnMainSync {
        val context = ContextThemeWrapper(instrumentation.targetContext, R.style.OneUITheme)
        val dialog = GridMenuDialog(context)

        dialog.updateItems(listOf(
            GridMenuDialog.GridItem(1, "Visible", null),
            GridMenuDialog.GridItem(2, "Hidden", null, isVisible = false)
        ))
        dialog.addItem(GridMenuDialog.GridItem(3, "Hidden", null, isVisible = false))
        dialog.addItem(0, GridMenuDialog.GridItem(4, "Hidden", null, isVisible = false))

        assertNotNull(dialog.findItem(1))
        assertNull(dialog.findItem(2))
        assertNull(dialog.findItem(3))
        assertNull(dialog.findItem(4))
    }
}
