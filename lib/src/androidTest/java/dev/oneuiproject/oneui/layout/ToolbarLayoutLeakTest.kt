package dev.oneuiproject.oneui.layout

import android.content.Intent
import android.view.ViewGroup
import androidx.appcompat.widget.SearchView
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import java.lang.ref.WeakReference

@RunWith(AndroidJUnit4::class)
class ToolbarLayoutLeakTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()

    @Test
    fun removedToolbarLayout_isNotRetainedByHostWindow() = assertRemovedToolbarLayoutCollected { }

    @Test
    fun removedToolbarLayoutInSearchMode_isNotRetainedByBackCallbacks() =
        assertRemovedToolbarLayoutCollected { toolbar ->
            toolbar.startSearchMode(object : ToolbarLayout.SearchModeListener {
                override fun onSearchModeToggle(searchView: SearchView, isActive: Boolean) {}
                override fun onQueryTextChange(newText: String) = false
                override fun onQueryTextSubmit(query: String) = false
            }, ToolbarLayout.SearchModeOnBackBehavior.DISMISS, predictiveBackEnabled = false)
            // Leave the keyboard out of it; back callbacks are only registered without it.
            toolbar.searchView!!.clearFocus()
        }

    private fun assertRemovedToolbarLayoutCollected(configure: (ToolbarLayout) -> Unit) {
        val activity = instrumentation.startActivitySync(
            Intent(instrumentation.targetContext, ToolbarLayoutTestActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ) as ToolbarLayoutTestActivity
        try {
            instrumentation.waitForIdleSync()
            val ref = addAndRemoveToolbarLayout(activity, configure)
            instrumentation.waitForIdleSync()
            // Trigger a window layout pass after removal as well.
            instrumentation.runOnMainSync { activity.toolbarLayout.requestLayout() }
            instrumentation.waitForIdleSync()

            repeat(10) {
                if (ref.get() == null) return@repeat
                Runtime.getRuntime().gc()
                System.runFinalization()
                Thread.sleep(100)
            }
            assertNull("Removed ToolbarLayout is still reachable", ref.get())
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
    }

    private fun addAndRemoveToolbarLayout(
        activity: ToolbarLayoutTestActivity,
        configure: (ToolbarLayout) -> Unit
    ): WeakReference<ToolbarLayout> {
        lateinit var ref: WeakReference<ToolbarLayout>
        instrumentation.runOnMainSync {
            val toolbar = ToolbarLayout(activity)
            ref = WeakReference(toolbar)
            activity.toolbarLayout.addView(toolbar, ViewGroup.LayoutParams(-1, -1))
        }
        instrumentation.waitForIdleSync()
        instrumentation.runOnMainSync { configure(ref.get()!!) }
        instrumentation.waitForIdleSync()
        instrumentation.runOnMainSync {
            val toolbar = ref.get()!!
            (toolbar.parent as ViewGroup).removeView(toolbar)
            // Each ToolbarLayout installs its toolbar as the support action bar. Hand it back
            // to the remaining layout, as the next screen's ToolbarLayout would.
            activity.setSupportActionBar(activity.toolbarLayout.toolbar)
        }
        return ref
    }
}
