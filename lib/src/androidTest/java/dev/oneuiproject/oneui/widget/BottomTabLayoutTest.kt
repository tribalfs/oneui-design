package dev.oneuiproject.oneui.widget

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Parcelable
import android.util.SparseArray
import android.view.ContextThemeWrapper
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView
import androidx.appcompat.view.menu.SeslMenuItem
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import com.google.android.material.R as MaterialR
import com.google.android.material.tabs.TabLayout
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.design.test.R as TestR
import dev.oneuiproject.oneui.dialog.DialogAnchorTestActivity
import dev.oneuiproject.oneui.dialog.GridMenuDialog
import dev.oneuiproject.oneui.ktx.getTabView
import dev.oneuiproject.oneui.layout.Badge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BottomTabLayoutTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)

    @Test
    fun testDefaultMaxVisibleTabs() = main {
        val context = instrumentation.targetContext
        val bottomTabLayout = BottomTabLayout(context, null)
        assertEquals(4, bottomTabLayout.maxVisibleTabs)
    }

    @Test
    fun testMaxVisibleTabsClamping() = main {
        val context = instrumentation.targetContext
        val bottomTabLayout = BottomTabLayout(context, null)

        bottomTabLayout.maxVisibleTabs = 2
        assertEquals(3, bottomTabLayout.maxVisibleTabs)

        bottomTabLayout.maxVisibleTabs = 6
        assertEquals(5, bottomTabLayout.maxVisibleTabs)

        bottomTabLayout.maxVisibleTabs = 3
        assertEquals(3, bottomTabLayout.maxVisibleTabs)

        bottomTabLayout.maxVisibleTabs = 5
        assertEquals(5, bottomTabLayout.maxVisibleTabs)
    }

    @Test
    fun testPopulateItemsWith3MaxVisibleTabs() = main {
        val context = instrumentation.targetContext
        val bottomTabLayout = BottomTabLayout(context, null)
        bottomTabLayout.maxVisibleTabs = 3

        for (i in 1..5) {
            bottomTabLayout.bottomTabLayoutMenu.add(0, i, 0, "Item $i")
        }

        // 5 menu items with maxVisibleTabs = 3 -> 2 direct tabs + 1 overflow "More" tab = 3 tabs
        assertEquals(3, bottomTabLayout.tabCount)
        assertNotNull(bottomTabLayout.findTab(R.id.bottom_tab_menu_show_grid_dialog))
        assertNotNull(bottomTabLayout.findTab(1))
        assertNotNull(bottomTabLayout.findTab(2))
        assertNull(bottomTabLayout.findTab(3))
    }

    @Test
    fun testPopulateItemsWith4MaxVisibleTabs() = main {
        val context = instrumentation.targetContext
        val bottomTabLayout = BottomTabLayout(context, null)
        bottomTabLayout.maxVisibleTabs = 4

        for (i in 1..5) {
            bottomTabLayout.bottomTabLayoutMenu.add(0, i, 0, "Item $i")
        }

        // 5 menu items with maxVisibleTabs = 4 -> 3 direct tabs + 1 overflow "More" tab = 4 tabs
        assertEquals(4, bottomTabLayout.tabCount)
        assertNotNull(bottomTabLayout.findTab(R.id.bottom_tab_menu_show_grid_dialog))
        assertNotNull(bottomTabLayout.findTab(1))
        assertNotNull(bottomTabLayout.findTab(2))
        assertNotNull(bottomTabLayout.findTab(3))
        assertNull(bottomTabLayout.findTab(4))
    }

    @Test
    fun testPopulateItemsWith5MaxVisibleTabs() = main {
        val context = instrumentation.targetContext
        val bottomTabLayout = BottomTabLayout(context, null)
        bottomTabLayout.maxVisibleTabs = 5

        for (i in 1..5) {
            bottomTabLayout.bottomTabLayoutMenu.add(0, i, 0, "Item $i")
        }

        // 5 menu items with maxVisibleTabs = 5 -> all 5 direct tabs, no overflow tab
        assertEquals(5, bottomTabLayout.tabCount)
        assertNull(bottomTabLayout.findTab(R.id.bottom_tab_menu_show_grid_dialog))
        assertNotNull(bottomTabLayout.findTab(1))
        assertNotNull(bottomTabLayout.findTab(2))
        assertNotNull(bottomTabLayout.findTab(3))
        assertNotNull(bottomTabLayout.findTab(4))
        assertNotNull(bottomTabLayout.findTab(5))
    }

    @Test
    fun testPopulateItemsWith5MaxVisibleTabsAnd6Items() = main {
        val context = instrumentation.targetContext
        val bottomTabLayout = BottomTabLayout(context, null)
        bottomTabLayout.maxVisibleTabs = 5

        for (i in 1..6) {
            bottomTabLayout.bottomTabLayoutMenu.add(0, i, 0, "Item $i")
        }

        // 6 menu items with maxVisibleTabs = 5 -> 4 direct tabs + 1 overflow "More" tab = 5 tabs
        assertEquals(5, bottomTabLayout.tabCount)
        assertNotNull(bottomTabLayout.findTab(R.id.bottom_tab_menu_show_grid_dialog))
        assertNotNull(bottomTabLayout.findTab(1))
        assertNotNull(bottomTabLayout.findTab(2))
        assertNotNull(bottomTabLayout.findTab(3))
        assertNotNull(bottomTabLayout.findTab(4))
        assertNull(bottomTabLayout.findTab(5))
    }

    @Test
    fun testNoOverflowWhenItemCountBelowMaxVisibleTabs() = main {
        val context = instrumentation.targetContext
        val bottomTabLayout = BottomTabLayout(context, null)

        for (i in 1..3) {
            bottomTabLayout.bottomTabLayoutMenu.add(0, i, 0, "Item $i")
        }

        // 3 menu items with default maxVisibleTabs = 4 -> all 3 direct tabs, no overflow tab
        assertEquals(3, bottomTabLayout.tabCount)
        assertNull(bottomTabLayout.findTab(R.id.bottom_tab_menu_show_grid_dialog))
    }

    @Test
    fun testNoOverflowWhenItemCountEqualDefaultMaxVisibleTabs() = main {
        val context = instrumentation.targetContext
        val bottomTabLayout = BottomTabLayout(context, null)

        for (i in 1..4) {
            bottomTabLayout.bottomTabLayoutMenu.add(0, i, 0, "Item $i")
        }

        // 4 menu items with default maxVisibleTabs = 4 -> all 4 direct tabs, no overflow tab
        assertEquals(4, bottomTabLayout.tabCount)
        assertNull(bottomTabLayout.findTab(R.id.bottom_tab_menu_show_grid_dialog))
    }

    @Test
    fun testHiddenItemsDoNotCountTowardsOverflow() = main {
        val context = instrumentation.targetContext
        val bottomTabLayout = BottomTabLayout(context, null)

        for (i in 1..6) {
            bottomTabLayout.bottomTabLayoutMenu.add(0, i, 0, "Item $i")
        }
        bottomTabLayout.bottomTabLayoutMenu.findItem(5).isVisible = false
        bottomTabLayout.bottomTabLayoutMenu.findItem(6).isVisible = false

        // 6 items but only 4 visible with default max = 4 -> all 4 direct tabs, no overflow tab
        assertEquals(4, bottomTabLayout.tabCount)
        assertNull(bottomTabLayout.findTab(R.id.bottom_tab_menu_show_grid_dialog))
        assertNotNull(bottomTabLayout.findTab(4))
    }

    @Test
    fun testOverflowRemovedWhenItemCountDropsToMaxVisibleTabs() = main {
        val context = instrumentation.targetContext
        val bottomTabLayout = BottomTabLayout(context, null)

        for (i in 1..5) {
            bottomTabLayout.bottomTabLayoutMenu.add(0, i, 0, "Item $i")
        }

        // 5 items with default max = 4 -> overflow present
        assertEquals(4, bottomTabLayout.tabCount)
        assertNotNull(bottomTabLayout.findTab(R.id.bottom_tab_menu_show_grid_dialog))

        bottomTabLayout.bottomTabLayoutMenu.removeItem(5)

        // 4 items == maxVisibleTabs -> overflow tab disappears, all items direct
        assertEquals(4, bottomTabLayout.tabCount)
        assertNull(bottomTabLayout.findTab(R.id.bottom_tab_menu_show_grid_dialog))
    }

    @Test
    fun testDynamicChangeOfMaxVisibleTabsRepopulates() = main {
        val context = instrumentation.targetContext
        val bottomTabLayout = BottomTabLayout(context, null)

        for (i in 1..5) {
            bottomTabLayout.bottomTabLayoutMenu.add(0, i, 0, "Item $i")
        }

        assertEquals(4, bottomTabLayout.tabCount) // default max 4

        bottomTabLayout.maxVisibleTabs = 5
        assertEquals(5, bottomTabLayout.tabCount) // 5 direct tabs

        bottomTabLayout.maxVisibleTabs = 3
        assertEquals(3, bottomTabLayout.tabCount) // 2 direct + 1 overflow
    }

    @Test
    fun testChangeMaxVisibleTabsFrom3To4ClearsRecycledTouchListener() = main {
        val context = instrumentation.targetContext
        val bottomTabLayout = BottomTabLayout(context, null)
        bottomTabLayout.maxVisibleTabs = 3

        for (i in 1..5) {
            bottomTabLayout.bottomTabLayoutMenu.add(0, i, 0, "Item $i")
        }

        // At maxVisibleTabs = 3: index 2 is the overflow "More" tab
        assertEquals(3, bottomTabLayout.tabCount)
        assertEquals(R.id.bottom_tab_menu_show_grid_dialog, bottomTabLayout.getTabAt(2)?.id)

        // Change maxVisibleTabs from 3 to 4
        bottomTabLayout.maxVisibleTabs = 4

        // At maxVisibleTabs = 4: index 2 is Item 3 (not More tab)
        assertEquals(4, bottomTabLayout.tabCount)
        assertEquals(3, bottomTabLayout.getTabAt(2)?.id)

        var clickedItemId = -1
        bottomTabLayout.setOnMenuItemClickListener { menuItem ->
            clickedItemId = menuItem.itemId
            true
        }

        val tabView2 = bottomTabLayout.getTabView(2)
        assertNotNull(tabView2)
        tabView2?.performClick()

        // Tab at index 2 should now correctly select Item 3 (id = 3) instead of opening the "More" dialog
        assertEquals(3, clickedItemId)
    }

    @Test
    fun testResourceMaxVisibleTabsFollowsConfigurationChange() = main {
        val context = widthContext(NARROW_WIDTH_DP)
        val bottomTabLayout = inflateResourceBacked(context)

        // values/ -> 3: 2 direct tabs + 1 overflow "More" tab
        assertEquals(3, bottomTabLayout.maxVisibleTabs)
        assertEquals(3, bottomTabLayout.tabCount)

        bottomTabLayout.changeWidth(context, WIDE_WIDTH_DP)

        // values-w900dp/ -> 5: all 5 direct tabs, no overflow tab
        assertEquals(5, bottomTabLayout.maxVisibleTabs)
        assertEquals(5, bottomTabLayout.tabCount)
        assertNull(bottomTabLayout.findTab(R.id.bottom_tab_menu_show_grid_dialog))
    }

    @Test
    fun testMaxVisibleTabsSetInCodeIgnoresConfigurationChange() = main {
        val context = widthContext(NARROW_WIDTH_DP)
        val bottomTabLayout = inflateResourceBacked(context)
        bottomTabLayout.maxVisibleTabs = 4

        bottomTabLayout.changeWidth(context, WIDE_WIDTH_DP)

        assertEquals(4, bottomTabLayout.maxVisibleTabs)
        assertEquals(4, bottomTabLayout.tabCount)
    }

    @Test
    fun testResourceMaxVisibleTabsNotOverriddenByRestoredState() = main {
        val narrow = inflateResourceBacked(widthContext(NARROW_WIDTH_DP))
        assertEquals(3, narrow.maxVisibleTabs)
        val savedState = SparseArray<Parcelable>().also { narrow.saveHierarchyState(it) }

        // Recreated in a wider configuration
        val wide = inflateResourceBacked(widthContext(WIDE_WIDTH_DP))
        wide.restoreHierarchyState(savedState)

        assertEquals(5, wide.maxVisibleTabs)
        assertEquals(5, wide.tabCount)
    }

    @Test
    fun testMaxVisibleTabsSetInCodeSurvivesRestoreAndConfigurationChange() = main {
        val narrow = inflateResourceBacked(widthContext(NARROW_WIDTH_DP))
        narrow.maxVisibleTabs = 4
        val savedState = SparseArray<Parcelable>().also { narrow.saveHierarchyState(it) }

        val wideContext = widthContext(WIDE_WIDTH_DP)
        val wide = inflateResourceBacked(wideContext)
        wide.restoreHierarchyState(savedState)
        assertEquals(4, wide.maxVisibleTabs)
        assertEquals(4, wide.tabCount)

        wide.changeWidth(wideContext, NARROW_WIDTH_DP)
        assertEquals(4, wide.maxVisibleTabs)
        assertEquals(4, wide.tabCount)
    }

    @Test
    fun testAccessibilityClickOnOverflowTabOpensGridAndKeepsSelection() = withAttachedLayout { layout ->
        layout.getTabAt(1)!!.select()
        val events = layout.recordTabEvents()

        assertTrue(layout.overflowTabView.performAccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, null))

        assertTrue(layout.isGridShowing)
        assertEquals(1, layout.selectedTabPosition)
        assertEquals(emptyList<String>(), events)
    }

    @Test
    fun testEnterKeyOnOverflowTabOpensGridAndKeepsSelection() {
        instrumentation.setInTouchMode(false)
        try {
            withAttachedLayout { layout ->
                layout.getTabAt(1)!!.select()
                val events = layout.recordTabEvents()
                val moreTab = layout.overflowTabView
                assertTrue(moreTab.requestFocus())

                moreTab.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
                moreTab.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))

                assertTrue(layout.isGridShowing)
                assertEquals(1, layout.selectedTabPosition)
                assertEquals(emptyList<String>(), events)
            }
        } finally {
            instrumentation.setInTouchMode(true)
        }
    }

    @Test
    fun testBadgeChangeDoesNotReselectFirstTab() = withAttachedLayout { layout ->
        layout.getTabView(0)!!.performClick()
        val events = layout.recordTabEvents()

        layout.setItemBadge(2, Badge.NUMERIC(3))

        assertEquals(emptyList<String>(), events)
        assertEquals(0, layout.selectedTabPosition)
    }

    @Test
    fun testBadgeChangeDoesNotClickSelectedMenuItem() = withAttachedLayout { layout ->
        layout.getTabView(1)!!.performClick()
        val events = layout.recordTabEvents()
        val clickedItemIds = mutableListOf<Int>()
        layout.setOnMenuItemClickListener { clickedItemIds += it.itemId; true }

        layout.setItemBadge(1, Badge.DOT)

        assertEquals(emptyList<Int>(), clickedItemIds)
        assertEquals(emptyList<String>(), events)
        assertEquals(1, layout.selectedTabPosition)
    }

    @Test
    fun testItemChangesUpdateExistingTabs() = withAttachedLayout { layout ->
        layout.setItemBadge(1, Badge.NUMERIC(3))
        assertTrue(layout.isBadgeVisible(0, "mNBadgeView"))

        layout.setItemBadge(1, Badge.DOT)
        assertFalse(layout.isBadgeVisible(0, "mNBadgeView"))
        assertTrue(layout.isBadgeVisible(0, "mDotBadgeView"))

        layout.setItemBadge(1, Badge.NUMERIC(4))
        assertFalse(layout.isBadgeVisible(0, "mDotBadgeView"))
        assertTrue(layout.isBadgeVisible(0, "mNBadgeView"))

        layout.setItemBadge(1, Badge.NONE)
        assertFalse(layout.isBadgeVisible(0, "mDotBadgeView"))
        assertFalse(layout.isBadgeVisible(0, "mNBadgeView"))

        layout.setItemBadge(5, Badge.DOT)
        assertTrue(layout.isBadgeVisible(3, "mDotBadgeView"))
        layout.setItemBadge(5, Badge.NONE)
        assertFalse(layout.isBadgeVisible(3, "mDotBadgeView"))

        layout.findMenuItem(2)!!.title = "Renamed"
        assertEquals("Renamed", layout.getTabAt(1)!!.text)
    }

    @Test
    fun testIconChangeMovesBadgeAnchor() = withAttachedLayout { layout ->
        layout.setItemBadge(1, Badge.DOT)
        layout.setItemBadge(2, Badge.NUMERIC(3))
        layout.getTabView(0)!!.performClick()
        val events = layout.recordTabEvents()
        assertEquals(MaterialR.id.title, layout.badgeAnchor(0, MaterialR.id.sesl_badge_dot))
        assertEquals(MaterialR.id.title, layout.badgeAnchor(1, MaterialR.id.sesl_badge_n))

        layout.findMenuItem(1)!!.setIcon(R.drawable.oui_des_ic_ab_drawer)
        layout.findMenuItem(2)!!.setIcon(R.drawable.oui_des_ic_ab_drawer)
        assertEquals(MaterialR.id.icon, layout.badgeAnchor(0, MaterialR.id.sesl_badge_dot))
        assertEquals(MaterialR.id.icon, layout.badgeAnchor(1, MaterialR.id.sesl_badge_n))

        layout.findMenuItem(1)!!.icon = null
        layout.findMenuItem(2)!!.icon = null
        assertEquals(MaterialR.id.title, layout.badgeAnchor(0, MaterialR.id.sesl_badge_dot))
        assertEquals(MaterialR.id.title, layout.badgeAnchor(1, MaterialR.id.sesl_badge_n))
        assertEquals(emptyList<String>(), events)
    }

    @Test
    fun testOverflowTabStaysEnabledWhenItReusesDisabledTab() = withAttachedLayout { layout ->
        layout.setItemEnabled(3, false)
        layout.assertTabEnabled(2, false)

        layout.maxVisibleTabs = 3

        assertEquals(R.id.bottom_tab_menu_show_grid_dialog, layout.getTabAt(2)!!.id)
        layout.assertTabEnabled(2, true)
        assertTrue(layout.overflowTabView.performAccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, null))
        assertTrue(layout.isGridShowing)
    }

    @Test
    fun testEnabledStateFollowsItemWhenTabsAreRebuilt() = withAttachedLayout { layout ->
        layout.setItemEnabled(2, false)
        layout.setItemVisible(1, false)

        assertEquals(2, layout.getTabAt(0)!!.id)
        layout.assertTabEnabled(0, false)
        layout.assertTabEnabled(1, true)
        assertTrue(layout.isEnabled)

        layout.setItemEnabled(2, true)
        layout.assertTabEnabled(0, true)
    }

    @Test
    fun testHighlightFollowsSelectionOfDisabledTabs() = withAttachedLayout { layout ->
        layout.getTabView(0)!!.performClick()
        layout.setItemEnabled(1, false)

        layout.getTabView(1)!!.performClick()
        assertEquals(listOf(1), layout.highlightedTabs)

        layout.setItemEnabled(3, false)
        layout.setSelectedItem(3)
        assertEquals(listOf(2), layout.highlightedTabs)
        layout.assertTabEnabled(2, false)

        layout.setItemEnabled(1, true)
        layout.setItemEnabled(3, true)
        assertEquals(listOf(2), layout.highlightedTabs)
    }

    @Test
    fun testHighlightFollowsSelectionWhenListenerEnablesTab() = withAttachedLayout { layout ->
        layout.getTabView(0)!!.performClick()
        layout.setItemEnabled(1, false)
        layout.setItemEnabled(3, false)
        layout.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) = layout.setItemEnabled(tab.id, true)
            override fun onTabUnselected(tab: TabLayout.Tab) = layout.setItemEnabled(tab.id, true)
            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })

        layout.setSelectedItem(2)
        assertEquals(listOf(1), layout.highlightedTabs)

        layout.setSelectedItem(3)
        assertEquals(listOf(2), layout.highlightedTabs)
    }

    @Test
    fun testBadgeClearedUnderCustomViewStaysHidden() = withAttachedLayout { layout ->
        layout.setItemBadge(1, Badge.NUMERIC(5))
        layout.getTabAt(0)!!.customView = View(layout.context)

        layout.setItemBadge(1, Badge.NONE)
        layout.getTabAt(0)!!.customView = null

        assertFalse(layout.isBadgeVisible(0, "mNBadgeView"))
    }

    @Test
    fun testBadgeTextLooksTheSameAfterTabsAreRebuilt() = withAttachedLayout { layout ->
        fun badges() = listOf("mNBadgeView", "mDotBadgeView").filter { layout.isBadgeVisible(0, it) } to
            layout.getTabAt(0)!!.view.findViewById<TextView>(MaterialR.id.sesl_badge_n)?.text?.toString().orEmpty()

        for (badgeText in listOf("150", "0")) {
            (layout.findMenuItem(1) as SeslMenuItem).badgeText = badgeText
            val updated = badges()

            layout.setItemVisible(5, false)
            assertEquals(badgeText, updated, badges())
            layout.setItemVisible(5, true)
        }
    }

    private fun BottomTabLayout.assertTabEnabled(position: Int, enabled: Boolean) {
        val tabView = getTabAt(position)!!.view
        assertEquals(enabled, tabView.isEnabled)
        assertEquals(if (enabled) 1f else 0.4f, tabView.alpha, 0f)
    }

    private val BottomTabLayout.highlightedTabs
        get() = (0 until tabCount).filter { getTabAt(it)!!.view.isSelected }

    private fun BottomTabLayout.badgeAnchor(position: Int, badgeId: Int): Int {
        val params = getTabAt(position)!!.view.findViewById<View>(badgeId).layoutParams as ConstraintLayout.LayoutParams
        assertEquals(params.topToTop, params.startToEnd)
        return params.startToEnd
    }

    private fun BottomTabLayout.isBadgeVisible(position: Int, fieldName: String): Boolean {
        val tabView = getTabAt(position)!!.view
        val badge = tabView.javaClass.getDeclaredField(fieldName).apply { isAccessible = true }.get(tabView)
        return (badge as View?)?.visibility == View.VISIBLE
    }

    /** Runs [block] with five items: three tabs and the overflow tab. */
    private fun withAttachedLayout(block: (BottomTabLayout) -> Unit) {
        val activity = instrumentation.startActivitySync(Intent(instrumentation.context,
            DialogAnchorTestActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as DialogAnchorTestActivity
        try {
            lateinit var layout: BottomTabLayout
            main {
                layout = BottomTabLayout(activity)
                for (i in 1..5) {
                    layout.bottomTabLayoutMenu.add(0, i, 0, "Item $i")
                }
                activity.content.addView(layout)
            }
            instrumentation.waitForIdleSync()
            main { block(layout) }
        } finally {
            main { activity.finish() }
        }
    }

    private val BottomTabLayout.overflowTabView
        get() = findTab(R.id.bottom_tab_menu_show_grid_dialog)!!.view

    private val BottomTabLayout.isGridShowing: Boolean
        get() = (BottomTabLayout::class.java.getDeclaredField("gridMenuDialog")
            .apply { isAccessible = true }.get(this) as GridMenuDialog?)?.isShowing == true

    private fun TabLayout.recordTabEvents() = mutableListOf<String>().also { events ->
        addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) { events += "selected ${tab.position}" }
            override fun onTabUnselected(tab: TabLayout.Tab) { events += "unselected ${tab.position}" }
            override fun onTabReselected(tab: TabLayout.Tab) { events += "reselected ${tab.position}" }
        })
    }

    /** Context whose resources can be swapped to simulate a handled configuration change. */
    private class ConfigurableResourcesContext(base: Context) : ContextWrapper(base) {
        var res: Resources = base.resources
        override fun getResources(): Resources = res
    }

    private fun widthConfig(widthDp: Int) =
        Configuration(instrumentation.targetContext.resources.configuration).apply {
            screenWidthDp = widthDp
        }

    private fun widthContext(widthDp: Int) = ConfigurableResourcesContext(
        ContextThemeWrapper(
            instrumentation.targetContext.createConfigurationContext(widthConfig(widthDp)),
            R.style.OneUITheme
        )
    )

    private fun inflateResourceBacked(context: ConfigurableResourcesContext): BottomTabLayout =
        (LayoutInflater.from(instrumentation.targetContext).cloneInContext(context)
            .inflate(TestR.layout.test_bottom_tab_resource_max_visible_tabs, null) as BottomTabLayout)
            .apply {
                for (i in 1..5) {
                    bottomTabLayoutMenu.add(0, i, 0, "Item $i")
                }
            }

    private fun BottomTabLayout.changeWidth(context: ConfigurableResourcesContext, widthDp: Int) {
        val config = widthConfig(widthDp)
        context.res = instrumentation.targetContext.createConfigurationContext(config).resources
        dispatchConfigurationChanged(config)
    }

    private companion object {
        const val NARROW_WIDTH_DP = 360
        const val WIDE_WIDTH_DP = 1000
    }
}
