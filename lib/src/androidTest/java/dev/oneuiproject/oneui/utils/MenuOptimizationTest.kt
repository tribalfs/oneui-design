package dev.oneuiproject.oneui.utils

import android.view.MenuItem
import android.widget.FrameLayout
import androidx.appcompat.view.ContextThemeWrapper
import androidx.appcompat.view.menu.MenuBuilder
import androidx.appcompat.view.menu.MenuItemImpl
import androidx.appcompat.widget.Toolbar
import androidx.recyclerview.widget.RecyclerView
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.material.bottomnavigation.BottomNavigationView
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.navigation.menu.DrawerMenuPresenter
import org.junit.Assert.*
import org.junit.Test

@Suppress("RestrictedApi")
class MenuOptimizationTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)
    private fun context() = ContextThemeWrapper(instrumentation.targetContext, R.style.OneUITheme)

    @Test fun propertyUpdatesPreserveMenuItemsInBothOrientations() {
        lateinit var synchronizer: MenuSynchronizer
        lateinit var toolbar: Toolbar
        lateinit var bottom: BottomNavigationView
        lateinit var destination: MenuItem
        main {
            val context = context()
            toolbar = Toolbar(context)
            bottom = BottomNavigationView(context)
            synchronizer = MenuSynchronizer(bottom, toolbar, { true }, MenuSynchronizer.State.PORTRAIT)
            synchronizer.menu.add(0, 101, 0, "First")
            synchronizer.menu.add(0, 102, 1, "Second")
        }
        instrumentation.waitForIdleSync()
        try {
            main {
                destination = bottom.menu.findItem(101)!!
                synchronizer.setMenuItemEnabled(101, false)
                synchronizer.menu.findItem(101)!!.title = "Updated"
            }
            instrumentation.waitForIdleSync()
            main {
                assertSame(destination, bottom.menu.findItem(101))
                assertFalse(destination.isEnabled)
                assertEquals("Updated", destination.title)
                synchronizer.state = MenuSynchronizer.State.LANDSCAPE
                destination = toolbar.menu.findItem(101)!!
                synchronizer.setMenuItemEnabled(101, true)
            }
            instrumentation.waitForIdleSync()
            main {
                assertSame(destination, toolbar.menu.findItem(101))
                assertTrue(destination.isEnabled)
                // A structural change must survive coalescing with a property change.
                synchronizer.setMenuItemEnabled(101, false)
                synchronizer.setMenuItemHidden(102, true)
                synchronizer.menu.add(0, 103, 2, "Third")
            }
            instrumentation.waitForIdleSync()
            main {
                assertNull(toolbar.menu.findItem(102))
                assertNotNull(toolbar.menu.findItem(103))
                assertFalse(toolbar.menu.findItem(101)!!.isEnabled)
                synchronizer.state = MenuSynchronizer.State.PORTRAIT
                assertNull(bottom.menu.findItem(102))
                assertNotNull(bottom.menu.findItem(103))
            }
        } finally { main { synchronizer.clear() } }
    }

    @Test fun repopulatingAfterClearRestoresItemClicks() {
        val clicks = mutableListOf<Int>()
        lateinit var synchronizer: MenuSynchronizer
        lateinit var toolbar: Toolbar
        lateinit var bottom: BottomNavigationView
        main {
            val context = context()
            toolbar = Toolbar(context)
            bottom = BottomNavigationView(context)
            synchronizer = MenuSynchronizer(bottom, toolbar, { clicks += it.itemId; true },
                MenuSynchronizer.State.LANDSCAPE)
            synchronizer.menu.add(0, 101, 0, "First")
        }
        instrumentation.waitForIdleSync()
        try {
            main {
                synchronizer.clear()
                synchronizer.state = MenuSynchronizer.State.LANDSCAPE
                synchronizer.menu.add(0, 201, 0, "Again")
                synchronizer.menu.add(0, 202, 1, "Other")
            }
            instrumentation.waitForIdleSync()
            main {
                assertTrue(toolbar.menu.performIdentifierAction(201, 0))
                synchronizer.state = MenuSynchronizer.State.PORTRAIT
                bottom.selectedItemId = 202
                assertEquals(listOf(201, 202), clicks)
            }
        } finally { main { synchronizer.clear() } }
    }

    @Test fun submenuChangesUseRangesAndOffsetDoesNotNotifyAdapter() = main {
        val context = context()
        val menu = MenuBuilder(context)
        val submenu = menu.addSubMenu(0, 101, 0, "Parent")
        submenu.add(0, 102, 0, "Child one")
        submenu.add(0, 103, 1, "Child two")
        val presenter = DrawerMenuPresenter { 100 }
        presenter.initForMenu(context, menu)
        presenter.getMenuView(FrameLayout(context))
        val adapter = presenter.adapter!!
        val events = mutableListOf<String>()
        adapter.registerAdapterDataObserver(object : RecyclerView.AdapterDataObserver() {
            override fun onChanged() { events += "full" }
            override fun onItemRangeChanged(start: Int, count: Int, payload: Any?) { events += "change:$start:$count" }
            override fun onItemRangeInserted(start: Int, count: Int) { events += "insert:$start:$count" }
            override fun onItemRangeRemoved(start: Int, count: Int) { events += "remove:$start:$count" }
        })
        adapter.updateOffset(1f)
        assertTrue(events.isEmpty())
        assertTrue(adapter.toggleIfHasSubMenu(submenu.item as MenuItemImpl))
        assertEquals(listOf("insert:1:2", "change:0:1"), events)
        assertEquals(3, adapter.itemCount)
        events.clear()
        assertTrue(adapter.toggleIfHasSubMenu(submenu.item as MenuItemImpl))
        assertEquals(listOf("remove:1:2", "change:0:1"), events)
        assertEquals(1, adapter.itemCount)
    }
}
