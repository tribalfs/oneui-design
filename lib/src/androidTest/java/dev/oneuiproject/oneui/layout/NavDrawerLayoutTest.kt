package dev.oneuiproject.oneui.layout

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
import android.view.MotionEvent
import android.view.ViewGroup
import android.view.View
import android.view.inspector.WindowInspector
import android.widget.TextView
import android.os.Parcelable
import com.google.android.material.oneui.responsivepane.ResponsivePaneLayout
import com.google.android.material.oneui.responsivepane.ResponsiveDrawerLayout
import com.google.android.material.oneui.responsivepane.model.PaneState
import com.google.android.material.oneui.responsivepane.helper.ResponsivePanePresetConfigs
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.MenuItemCompat
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentContainerView
import androidx.navigation.createGraph
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.fragment.fragment
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.filters.SdkSuppress
import androidx.test.runner.AndroidJUnit4
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.ktx.dpToPx
import dev.oneuiproject.oneui.ktx.setBadge
import dev.oneuiproject.oneui.ktx.isSoftKeyboardShowing
import dev.oneuiproject.oneui.navigation.setupNavigation
import dev.oneuiproject.oneui.navigation.widget.DrawerNavigationView
import dev.oneuiproject.oneui.navigation.widget.DrawerMenuItemView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.roundToInt

class NavDrawerLayoutTestActivity : AppCompatActivity() {
    lateinit var drawer: NavDrawerLayout
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase.createConfigurationContext(Configuration(newBase.resources.configuration).apply {
            smallestScreenWidthDp = 600
        }))
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (android.os.Build.VERSION.SDK_INT >= 27) setTurnScreenOn(true)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
            android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        drawer = layoutInflater.inflate(intent.getIntExtra("layoutRes",
            dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer), null) as NavDrawerLayout
        drawer.setDrawerWidthStrategy { resources, _, _ -> (180 * resources.displayMetrics.density).toInt() }
        setContentView(drawer)
    }
}

@RunWith(AndroidJUnit4::class)
class NavDrawerLayoutTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)
    private fun withDrawer(layoutRes: Int = dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer,
        block: (NavDrawerLayout) -> Unit) {
        val activity = instrumentation.startActivitySync(Intent(instrumentation.context,
            NavDrawerLayoutTestActivity::class.java).putExtra("layoutRes", layoutRes)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as NavDrawerLayoutTestActivity
        try {
            await { activity.drawer.isLaidOut && activity.drawer.width > 0 }
            instrumentation.waitForIdleSync()
            assertTrue(activity.drawer.isLargeScreenMode)
            block(activity.drawer)
        } finally {
            main { activity.finish() }
            instrumentation.waitForIdleSync()
        }
    }
    private fun await(message: String = "Drawer did not reach expected state", condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        var ready = false
        while (!ready && SystemClock.uptimeMillis() < deadline) {
            main { ready = condition() }
            if (!ready) SystemClock.sleep(16)
        }
        assertTrue(message, ready)
    }

    @Test fun immediateTransitionsKeepOffsetAndNotifyOnce() = withDrawer { drawer ->
        val states = mutableListOf<DrawerLayout.DrawerState>()
        main { drawer.setDrawerOpen(false, false) }
        await { drawer.drawerOffset == 0f }
        main {
            drawer.setDrawerStateListener { states.add(it) }
            drawer.setDrawerOpen(true, false)
        }
        await { drawer.isOpen && drawer.drawerOffset == 1f }
        main { drawer.setDrawerOpen(true, false) }
        instrumentation.waitForIdleSync()
        main { drawer.setDrawerOpen(false, false) }
        await { !drawer.isOpen && drawer.drawerOffset == 0f }
        main {
            drawer.setDrawerOpen(false, false)
            assertEquals(listOf(DrawerLayout.DrawerState.OPEN, DrawerLayout.DrawerState.CLOSE), states)
            assertTrue(drawer.getNavRailSlideRange() > 0)
        }
    }


    @Test fun rtlTransitionsAndAnimatedReversalReachEndpoints() = withDrawer { drawer ->
        main {
            drawer.layoutDirection = View.LAYOUT_DIRECTION_RTL
            drawer.setDrawerOpen(false, false)
        }
        instrumentation.waitForIdleSync()
        main { drawer.setDrawerOpen(true, true) }
        await { drawer.drawerOffset > 0f }
        main { drawer.setDrawerOpen(false, true) }
        await { drawer.drawerOffset == 0f }
        main { drawer.setDrawerOpen(true, false) }
        await { drawer.drawerOffset == 1f && drawer.isOpen }
        main { drawer.setDrawerOpen(false, false) }
        await { drawer.drawerOffset == 0f && !drawer.isOpen }
    }

    @Test fun disabledDrawerCanBeReenabledAfterHiddenCollapse() = withDrawer { drawer ->
        main {
            drawer.setHideNavRailDrawerOnCollapse(true)
            drawer.setDrawerOpen(false, false)
            drawer.setDrawerEnabled(false)
        }
        await { drawer.isDrawerLocked() }
        main { drawer.setDrawerEnabled(true) }
        await { !drawer.isDrawerLocked() }
        main { drawer.setDrawerOpen(true, false) }
        await { drawer.isOpen && drawer.drawerOffset == 1f }
    }

    private fun pane(drawer: NavDrawerLayout): ResponsivePaneLayout =
        drawer.findViewById<View>(com.google.android.material.R.id.responsive_pane_content).parent as ResponsivePaneLayout

    private fun nativeBlurSupported(drawer: NavDrawerLayout): Boolean {
        val probe = ResponsiveDrawerLayout(drawer.context)
        return probe.applyBlurInfo(drawer.context).also { probe.clearBlurInfo(drawer.context) }
    }

    private fun assertNativeBackgroundAlpha(host: ResponsiveDrawerLayout, native: ResponsivePaneLayout, open: Boolean) {
        val expected = if (host.isBlurApplied()) 255 else
            (native.getPaneConfig(if (open) PaneState.OPENED else PaneState.CLOSED).nonBlurBGAlpha * 255).roundToInt()
        assertEquals(expected, host.background.alpha)
    }

    @Test fun nativePaneApisUseExistingGeometryAndAllowOutsideInteraction() = withDrawer { drawer ->
        lateinit var native: ResponsivePaneLayout
        lateinit var content: View
        var closedStart = 0
        main {
            native = pane(drawer)
            assertSame(drawer, native.parent)
            content = native.findViewById(com.google.android.material.R.id.responsive_pane_content)
            assertTrue(native.isOutsideTouchEnabled())
            assertEquals((180 * drawer.resources.displayMetrics.density).toInt(), native.getPaneConfig(PaneState.OPENED).width)
            native.close(false)
        }
        instrumentation.waitForIdleSync()
        main { closedStart = content.left; native.open(false) }
        await { drawer.isOpen && content.left == closedStart + drawer.getNavRailSlideRange() }
        main {
            assertTrue(native.isOpen)
            val now = SystemClock.uptimeMillis()
            val event = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, native.width - 1f, native.height / 2f, 0)
            try { native.dispatchTouchEvent(event) } finally { event.recycle() }
            assertTrue(drawer.isOpen)
            native.close(false)
        }
        await { !drawer.isOpen && content.left == closedStart }
    }

    @Test fun configurationChangesPreserveOpenStateWithoutDuplicateNotifications() = withDrawer { drawer ->
        main { drawer.setDrawerOpen(true, false) }
        await { drawer.isOpen }
        val states = mutableListOf<DrawerLayout.DrawerState>()
        main {
            drawer.setDrawerStateListener { states.add(it) }
            drawer.dispatchConfigurationChanged(Configuration(drawer.resources.configuration).apply {
                screenWidthDp = 1_000
            })
            assertTrue(drawer.isOpen)
            assertEquals(1f, drawer.drawerOffset, 0f)
            assertTrue(states.isEmpty())
        }
    }

    @Test fun savedStateRestoresRailOptionsAndOpenState() = withDrawer { drawer ->
        main {
            drawer.setHideNavRailDrawerOnCollapse(true)
        }
        instrumentation.waitForIdleSync()
        main { drawer.setDrawerOpen(true, false) }
        await { drawer.isOpen }
        main {
            val saved = android.util.SparseArray<Parcelable>()
            drawer.saveHierarchyState(saved)
            val activity = drawer.context as NavDrawerLayoutTestActivity
            val restored = activity.layoutInflater.inflate(dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer, null) as NavDrawerLayout
            restored.restoreHierarchyState(saved)
            activity.drawer = restored
            activity.setContentView(restored)
            assertTrue(restored.isOpen)
            assertEquals(1f, restored.drawerOffset, 0f)
        }
        await { (drawer.context as NavDrawerLayoutTestActivity).drawer.isLaidOut }
        main {
            val restored = (drawer.context as NavDrawerLayoutTestActivity).drawer
            restored.setDrawerOpen(false, false)
        }
        await { !(drawer.context as NavDrawerLayoutTestActivity).drawer.isOpen }
    }

    @Test fun backPolicyAndPredictiveCancellationRemainOwnedByNavDrawer() = withDrawer { drawer ->
        main { drawer.setDrawerOpen(true, false) }
        await { drawer.isOpen && pane(drawer).isOpen &&
            pane(drawer).findViewById<View>(com.google.android.material.R.id.responsive_pane_drawer).width ==
            pane(drawer).getPaneConfig(PaneState.OPENED).width }
        main {
            assertFalse(drawer.shouldCloseDrawer)
            drawer.closeNavRailOnBack = true
            assertTrue(drawer.shouldCloseDrawer)
            drawer.backHandler.startBackProgress(androidx.activity.BackEventCompat(0f, 100f, 0f, 0))
            drawer.backHandler.updateBackProgress(androidx.activity.BackEventCompat(0f, 100f, 0.5f, 0))
            drawer.backHandler.cancelBackProgress()
        }
        await { drawer.containerLayout.getDrawerPane().scaleY == 1f }
        main {
            assertTrue(drawer.isOpen)
            drawer.backHandler.handleBackInvoked()
        }
        await { !drawer.isOpen }
    }

    @Test fun insetsApplyToTheCorrectPanes() = withDrawer { drawer ->
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, 30, 0, 0))
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, 40)).build()
        main {
            drawer.containerLayout.applyWindowInsets(insets)
        }
        await {
            val host = drawer.containerLayout.getDrawerPane().parent as View
            if (host.top != 30 || pane(drawer).height - host.bottom != 40) return@await false
            val content = drawer.containerLayout.getContentPane()
            assertEquals(0, content.paddingLeft)
            assertEquals(0, content.paddingRight)
            assertEquals(30, host.top)
            assertEquals(40, pane(drawer).height - host.bottom)
            true
        }
    }


    @Test fun draggingAndLockingWorkInBothLayoutDirections() = withDrawer { drawer ->
        for (direction in listOf(View.LAYOUT_DIRECTION_LTR, View.LAYOUT_DIRECTION_RTL)) {
            main { drawer.layoutDirection = direction; drawer.setDrawerOpen(false, false) }
            instrumentation.waitForIdleSync()
            await {
                val native = pane(drawer)
                drawer.drawerOffset == 0f && native.findViewById<View>(com.google.android.material.R.id.responsive_pane_drawer).width == native.getPaneConfig(PaneState.CLOSED).width
            }
            lateinit var wrapper: ViewGroup
            main { wrapper = pane(drawer).parent as ViewGroup }
            fun drag() {
                val railWidth = (72 * drawer.resources.displayMetrics.density).toInt()
                val fromStart = railWidth / 2f
                val sign = if (direction == View.LAYOUT_DIRECTION_RTL) -1 else 1
                val native = pane(drawer)
                val x = if (sign == 1) native.left + fromStart else native.right - fromStart
                val delta = drawer.getNavRailSlideRange() * 0.8f * sign
                val now = SystemClock.uptimeMillis()
                val events = listOf(MotionEvent.ACTION_DOWN to x) +
                    (1..12).map { MotionEvent.ACTION_MOVE to x + delta * it / 12 } +
                    listOf(MotionEvent.ACTION_UP to x + delta)
                for ((action, position) in events) {
                    main {
                        val event = MotionEvent.obtain(now, SystemClock.uptimeMillis(), action,
                            position, wrapper.height / 2f, 0)
                        try { wrapper.dispatchTouchEvent(event) } finally { event.recycle() }
                    }
                    // Wait for the native resize to be measured before the next input frame.
                    await {
                        val nativeDrawer = pane(drawer).findViewById<View>(com.google.android.material.R.id.responsive_pane_drawer)
                        nativeDrawer.width == nativeDrawer.layoutParams.width
                    }
                    SystemClock.sleep(16)
                }
            }
            main { drawer.containerLayout.isLocked = true }
            drag()
            main { assertEquals(0f, drawer.drawerOffset, 0f); drawer.containerLayout.isLocked = false }
            drag()
            await { drawer.isOpen && drawer.drawerOffset == 1f }
        }
    }

    @Test fun searchAndActionModeLocksKeepProgrammaticControl() = withDrawer { drawer ->
        main {
            drawer.lockNavRailOnSearchMode = true
            drawer.startSearchMode(object : ToolbarLayout.SearchModeListener {
                override fun onSearchModeToggle(searchView: androidx.appcompat.widget.SearchView, isActive: Boolean) = Unit
                override fun onQueryTextSubmit(query: String?) = false
                override fun onQueryTextChange(newText: String?) = false
            })
        }
        await { drawer.isDrawerLocked() }
        main { drawer.setDrawerOpen(true, false) }
        await { drawer.isOpen }
        main { drawer.endSearchMode() }
        await { !drawer.isDrawerLocked() }
        main {
            drawer.lockNavRailOnActionMode = true
            drawer.startActionMode(object : ToolbarLayout.ActionModeListener {
                override fun onInflateActionMenu(menu: android.view.Menu, menuInflater: android.view.MenuInflater) = Unit
                override fun onEndActionMode() = Unit
                override fun onMenuItemClicked(item: android.view.MenuItem) = false
                override fun onSelectAll(isChecked: Boolean) = Unit
            })
        }
        await { drawer.isDrawerLocked() }
        main { drawer.endActionMode() }
        await { !drawer.isDrawerLocked() }
    }


    @Test fun phoneModeKeepsDrawerLayoutBehaviorAndNoResponsivePane() = withDrawer { tablet ->
        lateinit var phone: NavDrawerLayout
        main {
            val activity = tablet.context as NavDrawerLayoutTestActivity
            val context = android.view.ContextThemeWrapper(activity, R.style.OneUITheme).apply {
                applyOverrideConfiguration(Configuration().apply { smallestScreenWidthDp = 320 })
            }
            phone = android.view.LayoutInflater.from(context).inflate(
                dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer, null) as NavDrawerLayout
            activity.drawer = phone
            activity.setContentView(phone)
        }
        await { phone.isLaidOut }
        main {
            assertFalse(phone.isLargeScreenMode)
            assertNull(phone.findViewById<View>(com.google.android.material.R.id.responsive_pane_content))
            assertEquals(0, phone.getNavRailSlideRange())
            phone.setDrawerOpen(true, false)
        }
        await { phone.isOpen }
        main { phone.setDrawerOpen(false, false) }
        await { !phone.isOpen }
    }

    @Test fun clearCloseSearchWithEmptyQueryLeavesBackToTheSystem() = withDrawer { drawer ->
        val activity = drawer.context as AppCompatActivity
        main {
            drawer.startSearchMode(object : ToolbarLayout.SearchModeListener {
                override fun onSearchModeToggle(searchView: androidx.appcompat.widget.SearchView, isActive: Boolean) = Unit
                override fun onQueryTextSubmit(query: String?) = false
                override fun onQueryTextChange(newText: String?) = false
            }, ToolbarLayout.SearchModeOnBackBehavior.CLEAR_CLOSE, predictiveBackEnabled = false)
            drawer.searchView!!.clearFocus()
        }
        instrumentation.waitForIdleSync()
        try {
            await("Keyboard did not hide") { !drawer.isSoftKeyboardShowing(true) }
            main { assertFalse(activity.onBackPressedDispatcher.hasEnabledCallbacks()) }
            main { drawer.searchView!!.setQuery("abc", false) }
            await("Back callback did not follow the query") {
                activity.onBackPressedDispatcher.hasEnabledCallbacks()
            }
        } finally {
            main { drawer.endSearchMode() }
        }
    }

    @Test fun headerBadgeOnRailButtonFollowsDrawerSlide() = withDrawer { drawer ->
        main { drawer.setDrawerOpen(false, false) }
        await { !drawer.isOpen }
        lateinit var railBadge: View
        main {
            drawer.setHeaderButtonBadge(Badge.DOT)
            railBadge = drawer.findViewById(R.id.navDrawerButtonBadge)
            assertTrue(railBadge.isShown)
            assertEquals(1f, railBadge.scaleX, 0.01f)
            drawer.setDrawerOpen(true, false)
        }
        await { drawer.isOpen }
        main { assertEquals(0f, railBadge.scaleX, 0.01f) }
        main { drawer.setDrawerOpen(false, false) }
        await { !drawer.isOpen }
        main { assertEquals(1f, railBadge.scaleX, 0.01f) }
    }

    @Test fun drawerItemBadgesFollowDrawerSlide() =
        assertDrawerItemBadgesFollowDrawerSlide(dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_alignment_elevation)

    // A wrap_content menu lays its rows out while it is measured, outside the window's layout
    // pass, so nothing repairs a layout request made from a row's layout listener.
    @Test fun drawerItemBadgesFollowDrawerSlideInWrapContentMenu() =
        assertDrawerItemBadgesFollowDrawerSlide(dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_wrap_content)

    private fun assertDrawerItemBadgesFollowDrawerSlide(layoutRes: Int) =
        withDrawer(layoutRes) { drawer ->
            val itemId = dev.oneuiproject.oneui.design.test.R.id.test_nav_alignment_item
            val menuItem = drawer.findViewById<DrawerNavigationView>(
                dev.oneuiproject.oneui.design.test.R.id.test_nav_alignment_view).findMenuItem(itemId)!!
            fun badgeView(id: Int) = drawer.findViewById<View>(itemId).findViewById<View>(id)
            fun iconDot() = badgeView(R.id.drawer_menu_item_icon_badge)
            fun titleDot() = badgeView(R.id.drawer_menu_item_title_badge)
            fun numeric() = badgeView(R.id.drawer_menu_item_badge) as TextView
            // A visible dot that was never laid out has no size and draws nothing.
            fun View.isShownWithSize() = isVisible && isLaidOut && width > 0 && height > 0

            main {
                drawer.setDrawerOpen(false, false)
                menuItem.setBadge(Badge.NUMERIC(5))
            }
            await("Collapsed rail did not show the numeric badge as a dot on the icon") {
                !drawer.isOpen && iconDot().isShownWithSize() && iconDot().scaleX == 1f &&
                    numeric().isVisible && numeric().alpha == 0f && !titleDot().isVisible
            }

            main { drawer.setDrawerOpen(true, false) }
            awaitExpanded(drawer)
            await("Expanded drawer did not show the numeric badge") {
                iconDot().scaleX == 0f && numeric().isShownWithSize() && numeric().alpha == 1f &&
                    numeric().text.toString() == Badge.NUMERIC(5).toBadgeText()
            }

            main { menuItem.setBadge(Badge.DOT) }
            await("Expanded drawer did not show the dot after the title") {
                titleDot().isShownWithSize() && titleDot().alpha == 1f && !numeric().isVisible &&
                    iconDot().scaleX == 0f
            }

            main { drawer.setDrawerOpen(false, false) }
            await("Collapsed rail did not move the dot back to the icon") {
                !drawer.isOpen && iconDot().isShownWithSize() && iconDot().scaleX == 1f && titleDot().alpha == 0f
            }

            main { menuItem.setBadge(Badge.NONE) }
            await("Cleared badge left a badge view showing") {
                !iconDot().isVisible && !titleDot().isVisible && !numeric().isVisible
            }
        }

    // The collapsed rail hides the titles, so the rows name themselves through their tooltips.
    // SESL shows the platform tooltip on One UI and its own popup elsewhere; both are app windows.
    @SdkSuppress(minSdkVersion = 29)
    @Test fun drawerItemTooltipShowsTitleBesideRailItem() =
        withDrawer(dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_alignment_elevation) { drawer ->
            val itemId = dev.oneuiproject.oneui.design.test.R.id.test_nav_alignment_item
            val menuItem = drawer.findViewById<DrawerNavigationView>(
                dev.oneuiproject.oneui.design.test.R.id.test_nav_alignment_view).findMenuItem(itemId)!!
            fun View.showsText(text: String): Boolean = (this as? TextView)?.text?.toString() == text ||
                (this is ViewGroup && (0 until childCount).any { getChildAt(it).showsText(text) })
            fun tooltip(text: String) = WindowInspector.getGlobalWindowViews()
                .firstOrNull { it !== drawer.rootView && it.showsText(text) }
            // Long-presses until the rebound row shows the expected tooltip.
            fun awaitTooltip(text: String, message: String) = await(message) {
                val shown = tooltip(text) != null
                if (!shown) drawer.findViewById<View>(itemId).performLongClick()
                shown
            }

            main { drawer.setDrawerOpen(false, false) }
            await("Rail did not collapse") { !drawer.isOpen }
            awaitTooltip("Info", "Collapsed rail row did not use its title as tooltip")
            main {
                // The row keeps the open drawer's width; only its rail part is visible.
                val rail = Rect().also { drawer.findViewById<View>(itemId).getGlobalVisibleRect(it) }
                val window = IntArray(2).also { drawer.rootView.getLocationOnScreen(it) }
                rail.offset(window[0], window[1])
                val tooltipX = IntArray(2).also { tooltip("Info")!!.getLocationOnScreen(it) }[0]
                assertTrue("Tooltip at x=$tooltipX is not beside the rail item $rail", tooltipX < rail.right)
            }

            main { menuItem.title = "Renamed" }
            awaitTooltip("Renamed", "Row tooltip did not follow the new title")

            main { MenuItemCompat.setTooltipText(menuItem, "Custom") }
            awaitTooltip("Custom", "Explicit menu item tooltip did not take precedence")
        }

    @Test fun animatedDrawerTransitionsReportMonotonicStates() = withDrawer { tablet ->
        lateinit var phone: DrawerLayout
        val states = mutableListOf<DrawerLayout.DrawerState>()
        main {
            val activity = tablet.context as NavDrawerLayoutTestActivity
            val context = android.view.ContextThemeWrapper(activity, R.style.OneUITheme).apply {
                applyOverrideConfiguration(Configuration().apply { smallestScreenWidthDp = 320 })
            }
            phone = android.view.LayoutInflater.from(context).inflate(
                dev.oneuiproject.oneui.design.test.R.layout.test_drawer_plain, null) as DrawerLayout
            activity.setContentView(phone)
        }
        await { phone.isLaidOut && phone.width > 0 }
        main {
            phone.setDrawerStateListener { states.add(it) }
            phone.setDrawerOpen(true, true)
        }
        await { states.lastOrNull() == DrawerLayout.DrawerState.OPEN }
        instrumentation.waitForIdleSync()
        main {
            assertEquals(1, states.count { it == DrawerLayout.DrawerState.OPEN })
            assertTrue("Unexpected states while opening: $states",
                states.dropLast(1).all { it is DrawerLayout.DrawerState.OPENING })
            states.clear()
            phone.setDrawerOpen(false, true)
        }
        await { states.lastOrNull() == DrawerLayout.DrawerState.CLOSE }
        instrumentation.waitForIdleSync()
        main {
            assertEquals(1, states.count { it == DrawerLayout.DrawerState.CLOSE })
            assertTrue("Unexpected states while closing: $states",
                states.dropLast(1).all { it is DrawerLayout.DrawerState.CLOSING })
        }
    }

    @Test fun phoneDrawerKeepsVerticalInsetsAndNotesHorizontalGutters() = withDrawer { initial ->
        val activity = initial.context as NavDrawerLayoutTestActivity
        lateinit var phone: NavDrawerLayout
        main {
            val context = android.view.ContextThemeWrapper(activity, R.style.OneUITheme).apply {
                applyOverrideConfiguration(Configuration().apply { smallestScreenWidthDp = 320 })
            }
            phone = android.view.LayoutInflater.from(context).inflate(
                dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer, null) as NavDrawerLayout
            phone.setDrawerWidthStrategy { _, _, _ -> 200 }
            activity.drawer = phone
            activity.setContentView(phone)
        }
        await { phone.isLaidOut }
        main { phone.setDrawerOpen(true, false) }
        await { phone.isOpen && phone.containerLayout.getDrawerPane().width > 0 }
        main {
            val decor = activity.window.decorView
            val originalFits = decor.fitsSystemWindows
            try {
                decor.fitsSystemWindows = false
                val panel = phone.containerLayout.getDrawerPane()
                val inset = phone.resources.getDimensionPixelSize(R.dimen.oui_des_drawer_drawer_inset)
                val actionBarTopPadding = phone.resources.getDimensionPixelSize(
                    androidx.appcompat.R.dimen.sesl_action_bar_top_padding)
                val expectedTop = maxOf(30 + actionBarTopPadding, inset)
                assertEquals(200 + 2 * inset, panel.layoutParams.width)
                for (direction in listOf(View.LAYOUT_DIRECTION_LTR, View.LAYOUT_DIRECTION_RTL)) {
                    phone.layoutDirection = direction
                    assertEquals(inset, panel.paddingStart)
                    assertEquals(inset, panel.paddingEnd)
                    fun applyInsets(bottom: Int) = phone.containerLayout.applyWindowInsets(
                        WindowInsetsCompat.Builder()
                            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, 30, 0, 0))
                            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, bottom)).build())
                    applyInsets(40)
                    val params = panel.layoutParams as ViewGroup.MarginLayoutParams
                    assertEquals(expectedTop, params.topMargin)
                    assertEquals(maxOf(40, inset), params.bottomMargin)
                    applyInsets(80)
                    assertEquals(expectedTop, params.topMargin)
                    assertEquals(maxOf(80, inset), params.bottomMargin)
                    val outline = android.graphics.Outline()
                    panel.outlineProvider.getOutline(panel, outline)
                    val bounds = android.graphics.Rect()
                    assertTrue(outline.getRect(bounds))
                    assertEquals(android.graphics.Rect(inset, 0, panel.width - inset, panel.height), bounds)
                    assertEquals(22f * phone.resources.displayMetrics.density, outline.radius, 1f)
                }
                decor.fitsSystemWindows = true
                phone.containerLayout.applyWindowInsets(WindowInsetsCompat.Builder()
                    .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, 120)).build())
                val params = panel.layoutParams as ViewGroup.MarginLayoutParams
                assertEquals(actionBarTopPadding, params.topMargin)
                assertEquals(120, params.bottomMargin)
                phone.setDrawerCornerRadius(12)
                val outline = android.graphics.Outline()
                panel.outlineProvider.getOutline(panel, outline)
                assertEquals(12f, outline.radius, 0f)
            } finally {
                decor.fitsSystemWindows = originalFits
            }
        }
    }

    @Test fun reattachmentKeepsRequestedStateAndCanStillAnimate() = withDrawer { drawer ->
        main { drawer.setDrawerOpen(false, false) }
        await { pane(drawer).findViewById<View>(com.google.android.material.R.id.responsive_pane_drawer).width ==
            pane(drawer).getPaneConfig(PaneState.CLOSED).width }
        main { drawer.setDrawerOpen(true, true) }
        await { drawer.drawerOffset > 0f && drawer.drawerOffset < 1f }
        main {
            val parent = drawer.parent as ViewGroup
            val params = drawer.layoutParams
            parent.removeView(drawer)
            parent.addView(drawer, params)
        }
        await { drawer.isAttachedToWindow && drawer.isLaidOut && drawer.isOpen }
        main { drawer.setDrawerOpen(false, true) }
        await { !drawer.isOpen && drawer.drawerOffset == 0f }
        main { drawer.setDrawerOpen(true, true) }
        await { drawer.isOpen && drawer.drawerOffset == 1f }
    }

    @Test fun drawerWidthProviderUpdatesNativeConfigurationAndMeasuredWidth() = withDrawer { drawer ->
        main {
            drawer.setDrawerWidthStrategy { resources, _, _ -> (200 * resources.displayMetrics.density).toInt() }
            drawer.setDrawerOpen(true, false)
        }
        await {
            val native = pane(drawer)
            val target = (200 * drawer.resources.displayMetrics.density).toInt()
            native.getPaneConfig(PaneState.OPENED).width == target &&
                native.findViewById<View>(com.google.android.material.R.id.responsive_pane_drawer).width == target
        }
    }

    @Test fun defaultDrawerWidthMatchesNativeOpenedWidthInBothPresentations() =
        withDrawer(dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_adaptive) { drawer ->
            // Samsung apps keep the native default: a fixed width for floating and inline drawers alike.
            val expected = drawer.resources.getDimensionPixelSize(
                com.google.android.material.R.dimen.sesl_responsive_pane_navigation_drawer_width)
            val threshold = (480 * drawer.resources.displayMetrics.density + 0.5f).toInt()
            main {
                drawer.setDrawerWidthStrategy(DrawerLayout.DEFAULT_DRAWER_WIDTH_STRATEGY)
                drawer.setDrawerOpen(true, false)
            }
            for (width in listOf(threshold - 1, threshold)) {
                setPaneWidth(drawer, width)
                awaitExpanded(drawer)
                main {
                    val params = drawer.containerLayout.getContentPane().layoutParams as androidx.constraintlayout.widget.ConstraintLayout.LayoutParams
                    assertEquals(if (width < threshold) androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID
                        else androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.UNSET, params.startToStart)
                    assertEquals(expected, pane(drawer).getPaneConfig(PaneState.OPENED).width)
                    assertEquals(expected, pane(drawer).findViewById<View>(
                        com.google.android.material.R.id.responsive_pane_drawer).width)
                }
            }
        }


    private fun setPaneWidth(drawer: NavDrawerLayout, width: Int) {
        // The native pane excludes root padding for side system bars and display cutouts.
        try {
            await {
                val rootWidth = width + drawer.paddingLeft + drawer.paddingRight
                if (drawer.layoutParams.width != rootWidth) {
                    drawer.layoutParams = drawer.layoutParams.apply { this.width = rootWidth }
                }
                pane(drawer).width == width
            }
        } catch (failure: AssertionError) {
            main {
                assertEquals("Pane width; root=${drawer.width}, root padding=${drawer.paddingLeft}/${drawer.paddingRight}",
                    width, pane(drawer).width)
            }
            throw failure
        }
    }

    private fun awaitExpanded(drawer: NavDrawerLayout, message: String = "Drawer did not expand") = await(message) {
        val native = pane(drawer)
        drawer.isOpen && native.isOpen && native.findViewById<View>(
            com.google.android.material.R.id.responsive_pane_drawer).width == native.getPaneConfig(PaneState.OPENED).width
    }

    @Test fun elevationAttributeUsesNativeTiersWithoutEnablingOverlay() =
        withDrawer(dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_elevation) { drawer ->
            main { drawer.setDrawerOpen(true, false) }
            awaitExpanded(drawer)
            main {
                val native = pane(drawer)
                val content = drawer.containerLayout.getContentPane()
                val params = content.layoutParams as androidx.constraintlayout.widget.ConstraintLayout.LayoutParams
                assertEquals(com.google.android.material.R.id.responsive_pane_drawer, params.startToEnd)
                assertEquals(0f, native.getPaneConfig(PaneState.CLOSED).elevation, 0f)
                assertEquals(com.google.android.material.oneui.common.helper.concept.elevation.SeslElevationTier.ELEVATION_LG
                    .getElevation(drawer.context), native.getPaneConfig(PaneState.OPENED).elevation, 0f)
                assertTrue(native.findViewById<View>(com.google.android.material.R.id.responsive_pane_drawer).elevation > 0f)
            }
        }

    @Test fun largeTieredDrawerHasEdgeInsetShadowAndCenteredIconsInBothDirections() =
        withDrawer(dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_large_elevation) { drawer ->
            val threshold = (480 * drawer.resources.displayMetrics.density + 0.5f).toInt()
            setPaneWidth(drawer, threshold)
            for (direction in listOf(View.LAYOUT_DIRECTION_LTR, View.LAYOUT_DIRECTION_RTL)) {
                main { drawer.layoutDirection = direction; drawer.setDrawerOpen(true, false) }
                awaitExpanded(drawer)
                instrumentation.waitForIdleSync()
                main {
                    val native = pane(drawer)
                    val host = native.findViewById<ResponsiveDrawerLayout>(com.google.android.material.R.id.responsive_pane_drawer)
                    val margin = drawer.resources.getDimensionPixelSize(R.dimen.oui_des_drawer_drawer_inset)
                    val params = host.layoutParams as androidx.constraintlayout.widget.ConstraintLayout.LayoutParams
                    assertEquals(margin, params.marginStart)
                    assertEquals(margin, params.marginEnd)
                    assertEquals(margin, if (direction == View.LAYOUT_DIRECTION_LTR) host.left else native.width - host.right)
                    assertEquals(com.google.android.material.oneui.common.helper.concept.elevation.SeslElevationTier.ELEVATION_LG
                        .getElevation(drawer.context), host.elevation, 0f)
                    assertEquals(nativeBlurSupported(drawer), host.isBlurApplied())
                    assertFalse(drawer.isFloatingDrawerActive())
                    val content = drawer.containerLayout.getContentPane()
                    assertEquals(native.width - host.width - margin, content.width)
                    assertEquals(content.width, drawer.findViewById<View>(R.id.tbl_main_content).width)
                    drawer.setDrawerOpen(false, false)
                }
                await {
                    val host = pane(drawer).findViewById<ResponsiveDrawerLayout>(com.google.android.material.R.id.responsive_pane_drawer)
                    host.width == pane(drawer).getPaneConfig(PaneState.CLOSED).width &&
                        (host.isBlurApplied() || host.background.alpha == 0)
                }
                main {
                    val host = pane(drawer).findViewById<View>(com.google.android.material.R.id.responsive_pane_drawer)
                    val center = IntArray(2).also { host.getLocationInWindow(it) }[0] + host.width / 2f
                    assertEquals(0f, host.elevation, 0f)
                    assertEquals(0, drawer.containerLayout.getDrawerPane().paddingStart)
                    for (id in listOf(R.id.navDrawerButton, R.id.drawer_menu_item_icon)) {
                        val icon = drawer.findViewById<View>(id)
                        val position = IntArray(2).also { icon.getLocationInWindow(it) }
                        assertEquals(center, position[0] + icon.width / 2f, 1f)
                    }
                }
            }
            main { drawer.setDrawerEnabled(false) }
            await {
                val native = pane(drawer)
                native.findViewById<View>(com.google.android.material.R.id.responsive_pane_drawer).visibility == View.GONE &&
                    drawer.containerLayout.getContentPane().width == native.width
            }
            main {
                assertEquals(pane(drawer).width, drawer.findViewById<View>(R.id.tbl_main_content).width)
            }
        }

    @Test fun backAtHomeClosesLargeInlineDrawerWithoutLeavingHome() =
        withDrawer(dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_large_elevation) { drawer ->
            val threshold = (480 * drawer.resources.displayMetrics.density + 0.5f).toInt()
            setPaneWidth(drawer, threshold)
            val activity = drawer.context as NavDrawerLayoutTestActivity
            val homeId = dev.oneuiproject.oneui.design.test.R.id.test_nav_alignment_item
            lateinit var host: NavHostFragment
            main {
                val container = FragmentContainerView(activity).apply { id = View.generateViewId() }
                drawer.findViewById<ViewGroup>(R.id.tbl_main_content).addView(container)
                host = NavHostFragment()
                activity.supportFragmentManager.beginTransaction().add(container.id, host).commitNow()
                host.navController.graph = host.navController.createGraph(startDestination = homeId) {
                    fragment<Fragment>(homeId) { label = "Home" }
                }
                drawer.setupNavigation(drawer.findViewById<DrawerNavigationView>(
                    dev.oneuiproject.oneui.design.test.R.id.test_nav_alignment_view), host)
                drawer.dispatchConfigurationChanged(Configuration(drawer.resources.configuration).apply {
                    orientation = Configuration.ORIENTATION_LANDSCAPE
                    screenWidthDp = 1000
                })
                drawer.setDrawerOpen(true, false)
            }
            awaitExpanded(drawer)
            main {
                assertTrue(drawer.closeNavRailOnBack)
                assertTrue(drawer.shouldCloseDrawer)
                activity.onBackPressedDispatcher.onBackPressed()
            }
            await { !drawer.isOpen && drawer.drawerOffset == 0f }
            main {
                assertEquals(homeId, host.navController.currentDestination!!.id)
                assertFalse(activity.isFinishing)
                assertFalse(drawer.shouldCloseDrawer)
                drawer.setDrawerOpen(true, false)
            }
            awaitExpanded(drawer)
            main {
                drawer.backHandler.startBackProgress(androidx.activity.BackEventCompat(0f, 100f, 0f, 0))
                drawer.backHandler.updateBackProgress(androidx.activity.BackEventCompat(0f, 100f, 0.5f, 0))
                drawer.backHandler.handleBackInvoked()
            }
            await { !drawer.isOpen && drawer.drawerOffset == 0f }
            main { assertEquals(homeId, host.navController.currentDestination!!.id) }
        }

    @Test fun floatingAttributeKeepsContentWidthAndDismissesOutsideTaps() =
        withDrawer(dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_floating) { drawer ->
            var closedContentWidth = 0
            main {
                drawer.setDrawerOpen(false, false)
                closedContentWidth = drawer.containerLayout.getContentPane().width
                drawer.setDrawerOpen(true, false)
            }
            awaitExpanded(drawer)
            main {
                val native = pane(drawer)
                val content = drawer.containerLayout.getContentPane()
                assertEquals(closedContentWidth, content.width)
                assertEquals(com.google.android.material.oneui.common.helper.concept.elevation.SeslElevationTier.ELEVATION_LG
                    .getElevation(drawer.context), native.getPaneConfig(PaneState.OPENED).elevation, 0f)
                assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS,
                    drawer.findViewById<View>(R.id.toolbarlayout_coordinator_layout).importantForAccessibility)
                assertFalse(drawer.shouldCloseDrawer)
                val host = native.findViewById<View>(com.google.android.material.R.id.responsive_pane_drawer)
                val now = SystemClock.uptimeMillis()
                for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                    val event = MotionEvent.obtain(now, now + 16, action, host.right + 20f, drawer.height / 2f, 0)
                    try { drawer.dispatchTouchEvent(event) } finally { event.recycle() }
                }
            }
            await { !drawer.isOpen && drawer.drawerOffset == 0f }
            main {
                assertTrue("Background content must be accessible after dismissal",
                    drawer.findViewById<View>(R.id.toolbarlayout_coordinator_layout).importantForAccessibility !=
                        View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS)
                assertTrue((drawer.containerLayout.getContentPane() as ViewGroup).descendantFocusability !=
                    ViewGroup.FOCUS_BLOCK_DESCENDANTS)
            }
        }

    @Test fun floatingAndElevationSwitchAtTheExactWidthThresholdAndRetainState() =
        withDrawer(dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_adaptive) { drawer ->
            val threshold = (480 * drawer.resources.displayMetrics.density + 0.5f).toInt()
            setPaneWidth(drawer, threshold - 1)
            main { drawer.setDrawerOpen(true, false) }
            awaitExpanded(drawer)
            main {
                val params = drawer.containerLayout.getContentPane().layoutParams as androidx.constraintlayout.widget.ConstraintLayout.LayoutParams
                assertEquals(androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID, params.startToStart)
                assertTrue(pane(drawer).getPaneConfig(PaneState.OPENED).elevation > 0f)
            }
            setPaneWidth(drawer, threshold)
            awaitExpanded(drawer)
            main {
                val params = drawer.containerLayout.getContentPane().layoutParams as androidx.constraintlayout.widget.ConstraintLayout.LayoutParams
                assertEquals(com.google.android.material.R.id.responsive_pane_drawer, params.startToEnd)
                assertEquals(com.google.android.material.oneui.common.helper.concept.elevation.SeslElevationTier.ELEVATION_LG
                    .getElevation(drawer.context), pane(drawer).getPaneConfig(PaneState.OPENED).elevation, 0f)
            }
            setPaneWidth(drawer, threshold - 1)
            awaitExpanded(drawer)
            main { assertTrue(pane(drawer).getPaneConfig(PaneState.OPENED).elevation > 0f) }
        }

    @Test fun floatingDrawerRetainsLocksBackPolicyAndRtlPadding() =
        withDrawer(dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_floating) { drawer ->
            main {
                drawer.layoutDirection = View.LAYOUT_DIRECTION_RTL
                drawer.setDrawerOpen(true, false)
            }
            awaitExpanded(drawer)
            main {
                val content = drawer.containerLayout.getContentPane()
                assertTrue(content.paddingStart > 0)
                assertEquals(0, content.paddingEnd)
                drawer.containerLayout.isLocked = true
                val now = SystemClock.uptimeMillis()
                for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                    val event = MotionEvent.obtain(now, now + 16, action, 0f, drawer.height / 2f, 0)
                    try { drawer.dispatchTouchEvent(event) } finally { event.recycle() }
                }
                assertTrue(drawer.isOpen)
                drawer.containerLayout.isLocked = false
                drawer.closeNavRailOnBack = true
                assertTrue(drawer.shouldCloseDrawer)
                drawer.backHandler.startBackProgress(androidx.activity.BackEventCompat(0f, 100f, 0f, 0))
                drawer.backHandler.updateBackProgress(androidx.activity.BackEventCompat(0f, 100f, 0.5f, 0))
                drawer.backHandler.cancelBackProgress()
            }
            await { drawer.containerLayout.getDrawerPane().scaleY == 1f }
            main { assertTrue(drawer.isOpen) }
        }


    @Test fun styledRailCentersDrawerButtonAndMenuIconsInBothDirections() {
        for (layout in listOf(dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_alignment_elevation,
            dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_alignment_floating)) {
            withDrawer(layout) { drawer ->
                for (direction in listOf(View.LAYOUT_DIRECTION_LTR, View.LAYOUT_DIRECTION_RTL)) {
                    main { drawer.layoutDirection = direction; drawer.setDrawerOpen(false, false) }
                    await {
                        val host = pane(drawer).findViewById<View>(com.google.android.material.R.id.responsive_pane_drawer)
                        host.width == pane(drawer).getPaneConfig(PaneState.CLOSED).width &&
                            drawer.findViewById<View>(R.id.drawer_menu_item_icon)?.isLaidOut == true
                    }
                    instrumentation.waitForIdleSync()
                    main {
                        val host = pane(drawer).findViewById<View>(com.google.android.material.R.id.responsive_pane_drawer)
                        val hostPosition = IntArray(2).also { host.getLocationInWindow(it) }
                        val center = hostPosition[0] + host.width / 2f
                        for (id in listOf(R.id.navDrawerButton, R.id.drawer_menu_item_icon)) {
                            val icon = drawer.findViewById<View>(id)
                            val position = IntArray(2).also { icon.getLocationInWindow(it) }
                            assertEquals("Icon $id must be centered inside the visible rail",
                                center, position[0] + icon.width / 2f, 1f)
                        }
                        assertEquals(0, drawer.containerLayout.getDrawerPane().paddingStart)
                    }
                }
            }
        }
    }

    @Test fun plainRailUsesOuterInsetAndUniformInnerPadding() =
        withDrawer(dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_alignment_legacy) { drawer ->
            main {
                val inset = drawer.resources.getDimensionPixelSize(R.dimen.oui_des_drawer_drawer_inset)
                assertEquals(0, drawer.containerLayout.getDrawerPane().paddingStart)
                assertEquals(drawer.resources.getDimensionPixelSize(
                    com.google.android.material.R.dimen.sesl_responsive_pane_navigation_drawer_width_closed),
                    pane(drawer).getPaneConfig(PaneState.CLOSED).width)
                val host = pane(drawer).findViewById<View>(com.google.android.material.R.id.responsive_pane_drawer)
                assertEquals(inset, (host.layoutParams as androidx.constraintlayout.widget.ConstraintLayout.LayoutParams).marginStart)
            }
        }

    private fun awaitCollapsedRailAtInset(drawer: NavDrawerLayout) {
        val inset = drawer.resources.getDimensionPixelSize(R.dimen.oui_des_drawer_drawer_inset)
        // The enable animation rewrites the CLOSED config every frame, so wait for the final rail width.
        val railWidth = ResponsivePanePresetConfigs.DEFAULT_CLOSED_WIDTH_DP.dpToPx(drawer.resources)
        await("Collapsed rail did not settle") {
            val host = pane(drawer).findViewById<View>(com.google.android.material.R.id.responsive_pane_drawer)
            drawer.isLaidOut && !drawer.isDrawerLocked() && host.isVisible && !host.isLayoutRequested &&
                host.width == railWidth
        }
        main {
            val native = pane(drawer)
            val host = native.findViewById<View>(com.google.android.material.R.id.responsive_pane_drawer)
            assertEquals(inset, (host.layoutParams as androidx.constraintlayout.widget.ConstraintLayout.LayoutParams).marginStart)
            val outerGap = if (drawer.layoutDirection == View.LAYOUT_DIRECTION_RTL) native.width - host.right else host.left
            assertEquals("Rail must sit one inset in from the start edge", inset, outerGap)
            val content = drawer.containerLayout.getContentPane()
            if (drawer.isFloatingDrawerActive()) {
                assertEquals(inset + host.width, content.paddingStart)
            } else {
                val contentStart = if (drawer.layoutDirection == View.LAYOUT_DIRECTION_RTL) native.width - content.right else content.left
                assertEquals("Inline content must start at the rail's end", inset + host.width, contentStart)
            }
        }
    }

    // A fold recreates the activity; geometry refreshed while the drawer is disabled must not stick once it is enabled.
    @Test fun reenabledRailKeepsOuterInset() {
        for (layout in listOf(dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_alignment_elevation,
            dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_alignment_floating)) {
            withDrawer(layout) { drawer ->
                for (direction in listOf(View.LAYOUT_DIRECTION_LTR, View.LAYOUT_DIRECTION_RTL)) {
                    main {
                        drawer.layoutDirection = direction
                        drawer.setDrawerOpen(false, false)
                        drawer.setDrawerEnabled(false)
                    }
                    await { drawer.isDrawerLocked() }
                    main {
                        val parent = drawer.parent as ViewGroup
                        val params = drawer.layoutParams
                        parent.removeView(drawer)
                        parent.addView(drawer, params)
                    }
                    await { drawer.isAttachedToWindow && drawer.isLaidOut }
                    main { drawer.setDrawerEnabled(true) }
                    awaitCollapsedRailAtInset(drawer)
                }
            }
        }
    }

    // Unfolding from a phone layout that disabled the drawer restores DISABLED before the app's deferred enable lands.
    @Test fun restoredDisabledStateDoesNotOverridePendingEnable() =
        withDrawer(dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_alignment_floating) { drawer ->
            main { drawer.setDrawerEnabled(false) }
            await { drawer.isDrawerLocked() }
            val saved = android.util.SparseArray<Parcelable>()
            main {
                drawer.saveHierarchyState(saved)
                val activity = drawer.context as NavDrawerLayoutTestActivity
                val restored = activity.layoutInflater.inflate(
                    dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_alignment_floating, null) as NavDrawerLayout
                restored.setDrawerEnabled(true)
                restored.restoreHierarchyState(saved)
                assertFalse("A pending enable must win over the restored state", restored.isDrawerLocked())
                activity.drawer = restored
                activity.setContentView(restored)
            }
            val restored = (drawer.context as NavDrawerLayoutTestActivity).drawer
            awaitCollapsedRailAtInset(restored)

            // Without a request, the saved state still applies.
            main {
                val activity = drawer.context as NavDrawerLayoutTestActivity
                val fresh = activity.layoutInflater.inflate(
                    dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_alignment_floating, null) as NavDrawerLayout
                fresh.restoreHierarchyState(saved)
                activity.drawer = fresh
                activity.setContentView(fresh)
            }
            await { (drawer.context as NavDrawerLayoutTestActivity).drawer.let { it.isLaidOut && it.isDrawerLocked() } }
        }

    // An enable requested while detached is recorded at once but reaches the rail only after attach.
    @Test fun lockListenerReportsTheActualLock() = withDrawer { drawer ->
        val mismatches = mutableListOf<Boolean>()
        main {
            drawer.setDrawerLockListener { if (it != drawer.isDrawerLocked()) mismatches.add(it) }
            drawer.setDrawerEnabled(false)
        }
        await { drawer.isDrawerLocked() }
        main {
            val parent = drawer.parent as ViewGroup
            val params = drawer.layoutParams
            parent.removeView(drawer)
            drawer.setDrawerEnabled(true)
            parent.addView(drawer, params)
        }
        await { drawer.isAttachedToWindow && drawer.isLaidOut && !drawer.isDrawerLocked() }
        main { assertEquals(emptyList<Boolean>(), mismatches) }
    }

    @Test fun outerDrawerAloneClipsAllPresentationsWithCustomRadius() {
        for (layout in listOf(dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_alignment_legacy,
            dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_alignment_elevation,
            dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_alignment_floating)) {
            withDrawer(layout) { drawer ->
                main { drawer.setDrawerCornerRadius(12) }
                for (open in listOf(false, true)) {
                    main { drawer.setDrawerOpen(open, false) }
                    await {
                        val native = pane(drawer)
                        val host = native.findViewById<View>(com.google.android.material.R.id.responsive_pane_drawer)
                        host.width == native.getPaneConfig(if (open) PaneState.OPENED else PaneState.CLOSED).width
                    }
                    main {
                        val inner = drawer.containerLayout.getDrawerPane()
                        val host = pane(drawer).findViewById<View>(com.google.android.material.R.id.responsive_pane_drawer)
                        assertEquals(0, inner.paddingStart)
                        assertFalse(inner.clipToOutline)
                        assertFalse(inner.outlineProvider is dev.oneuiproject.oneui.layout.internal.util.DrawerOutlineProvider)
                        assertTrue(host.clipToOutline)
                        val outline = android.graphics.Outline()
                        host.outlineProvider.getOutline(host, outline)
                        val bounds = android.graphics.Rect()
                        assertTrue(outline.getRect(bounds))
                        assertEquals(android.graphics.Rect(0, 0, host.width, host.height), bounds)
                        assertEquals(12f, outline.radius, 0f)
                        assertEquals(1f, inner.alpha, 0f)
                    }
                }
            }
        }
    }

    @Test fun styledDrawerUsesNotesSurfaceInLightAndDarkAndHonorsCustomRadius() = withDrawer { initial ->
        val activity = initial.context as NavDrawerLayoutTestActivity
        for ((night, color) in listOf(Configuration.UI_MODE_NIGHT_NO to 0xFFFCFCFF.toInt(),
            Configuration.UI_MODE_NIGHT_YES to 0xFF3A3A3D.toInt())) {
            lateinit var drawer: NavDrawerLayout
            main {
                val context = android.view.ContextThemeWrapper(activity, R.style.OneUITheme).apply {
                    applyOverrideConfiguration(Configuration().apply {
                        uiMode = night
                        smallestScreenWidthDp = 600
                    })
                }
                drawer = android.view.LayoutInflater.from(context).inflate(
                    dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_alignment_elevation, null) as NavDrawerLayout
                activity.drawer = drawer
                activity.setContentView(drawer)
            }
            await { drawer.isLaidOut }
            for ((open, animate) in listOf(false to false, true to false, false to true)) {
                main { drawer.setDrawerOpen(open, animate) }
                await {
                    val host = pane(drawer).findViewById<View>(com.google.android.material.R.id.responsive_pane_drawer)
                    host.width == pane(drawer).getPaneConfig(if (open) PaneState.OPENED else PaneState.CLOSED).width &&
                        drawer.drawerOffset == if (open) 1f else 0f
                }
                main {
                    val host = pane(drawer).findViewById<View>(com.google.android.material.R.id.responsive_pane_drawer)
                    val background = host.background as android.graphics.drawable.GradientDrawable
                    assertEquals(color, background.color!!.defaultColor)
                    if ((host as ResponsiveDrawerLayout).isBlurApplied()) {
                        // Canvas blur uses a transparent tint and the native curve, not drawable fading.
                        assertEquals(0, host.backgroundTintList!!.defaultColor)
                        assertEquals(255, background.alpha)
                    } else {
                        assertNativeBackgroundAlpha(host, pane(drawer), open)
                    }
                    assertEquals(1f, host.alpha, 0f)
                    assertNull(drawer.containerLayout.getDrawerPane().background)
                    assertEquals(drawer.resources.getDimensionPixelSize(com.google.android.material.R.dimen.sesl_floating_pane_menu_container_background_corner_radius).toFloat(),
                        background.cornerRadius, 0f)
                }
            }
            main {
                drawer.setDrawerCornerRadius(12)
                val host = pane(drawer).findViewById<View>(com.google.android.material.R.id.responsive_pane_drawer)
                val outline = android.graphics.Outline()
                host.outlineProvider.getOutline(host, outline)
                assertTrue(host.clipToOutline)
                assertEquals(12f, outline.radius, 0f)
                drawer.setDrawerCornerRadius(-1)
            }
        }
    }

    @Test fun styledDrawerPreservesAnExplicitThemeBackground() = withDrawer { initial ->
        lateinit var drawer: NavDrawerLayout
        main {
            val activity = initial.context as NavDrawerLayoutTestActivity
            val context = android.view.ContextThemeWrapper(activity,
                dev.oneuiproject.oneui.design.test.R.style.TestDrawerBackgroundOverride)
            drawer = android.view.LayoutInflater.from(context).inflate(
                dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_alignment_elevation, null) as NavDrawerLayout
            activity.drawer = drawer
            activity.setContentView(drawer)
        }
        await { drawer.isLaidOut }
        main { drawer.setDrawerOpen(true, false) }
        awaitExpanded(drawer)
        main {
            val background = pane(drawer).findViewById<View>(com.google.android.material.R.id.responsive_pane_drawer)
                .background as android.graphics.drawable.GradientDrawable
            assertEquals(0xFF1B6C8C.toInt(), background.color!!.defaultColor)
        }
    }

    private fun clickNavigationItem(drawer: NavDrawerLayout) {
        val icon = drawer.findViewById<View>(R.id.drawer_menu_item_icon)
        generateSequence(icon) { it.parent as? View }.filterIsInstance<DrawerMenuItemView>()
            .first().performClick()
    }

    @Test fun navigationBindingKeepsFloatingDrawerOpenOnReselection() {
        for ((layout, phone) in listOf(
            dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_alignment_floating to false,
            dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_alignment_elevation to false,
            dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_alignment_floating to true)) {
            withDrawer(layout) { initial ->
                val activity = initial.context as NavDrawerLayoutTestActivity
                var drawer = initial
                if (phone) {
                    main {
                        val context = android.view.ContextThemeWrapper(activity, R.style.OneUITheme).apply {
                            applyOverrideConfiguration(Configuration().apply { smallestScreenWidthDp = 320 })
                        }
                        drawer = android.view.LayoutInflater.from(context).inflate(layout, null) as NavDrawerLayout
                        activity.drawer = drawer
                        activity.setContentView(drawer)
                    }
                    await { drawer.isLaidOut }
                }
                val floating = !phone && layout == dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_alignment_floating
                val dismissSelection = floating || phone
                val dismissReselection = phone
                val itemId = dev.oneuiproject.oneui.design.test.R.id.test_nav_alignment_item
                lateinit var host: NavHostFragment
                var nativeClosed = 0
                var modalSettled = true
                main {
                    val container = FragmentContainerView(activity).apply { id = View.generateViewId() }
                    drawer.findViewById<ViewGroup>(R.id.tbl_main_content).addView(container)
                    host = NavHostFragment()
                    activity.supportFragmentManager.beginTransaction().add(container.id, host).commitNow()
                    host.navController.graph = host.navController.createGraph(startDestination = 101) {
                        fragment<Fragment>(101) { label = "Start" }
                        fragment<Fragment>(itemId) { label = "Info" }
                    }
                    drawer.setupNavigation(drawer.findViewById<DrawerNavigationView>(
                        dev.oneuiproject.oneui.design.test.R.id.test_nav_alignment_view), host)
                    if (!phone) {
                        pane(drawer).addResponsivePaneListener(object : ResponsivePaneLayout.ResponsivePaneListener {
                            override fun onDrawerOpened(drawer: View) = Unit
                            override fun onDrawerClosed(drawer: View) { nativeClosed++ }
                            override fun onDrawerSlide(drawer: View, slideRatio: Float) = Unit
                        })
                    } else {
                        (drawer.containerLayout as androidx.drawerlayout.widget.DrawerLayout)
                            .addDrawerListener(object : androidx.drawerlayout.widget.DrawerLayout.SimpleDrawerListener() {
                                override fun onDrawerStateChanged(newState: Int) {
                                    modalSettled = newState == androidx.drawerlayout.widget.DrawerLayout.STATE_IDLE
                                }
                            })
                    }
                    drawer.setDrawerOpen(true, false)
                }
                if (phone) await("Phone drawer failed to open") { drawer.isOpen } else awaitExpanded(drawer)
                main { clickNavigationItem(drawer) }
                if (dismissSelection) await { !drawer.isOpen && drawer.drawerOffset == 0f && modalSettled }
                instrumentation.waitForIdleSync()
                main {
                    assertEquals(itemId, host.navController.currentDestination!!.id)
                    assertEquals(!dismissSelection, drawer.isOpen)
                    assertFalse(drawer.closeNavRailOnBack)
                    assertEquals(if (floating) 1 else 0, nativeClosed)
                    drawer.setDrawerOpen(true, false)
                }
                if (phone) await("Phone drawer failed to reopen") { drawer.isOpen }
                else awaitExpanded(drawer, "Rail failed to reopen; floating=$floating")
                main { clickNavigationItem(drawer) }
                if (dismissReselection) await { !drawer.isOpen && drawer.drawerOffset == 0f && modalSettled }
                instrumentation.waitForIdleSync()
                main {
                    assertEquals(itemId, host.navController.currentDestination!!.id)
                    assertEquals(!dismissReselection, drawer.isOpen)
                    assertEquals(if (floating) 1 else 0, nativeClosed)
                    drawer.setDrawerOpen(true, false)
                }
                if (phone) await("Phone drawer failed to reopen for a direct menu action") { drawer.isOpen }
                else awaitExpanded(drawer)
                main {
                    val navigation = drawer.findViewById<DrawerNavigationView>(
                        dev.oneuiproject.oneui.design.test.R.id.test_nav_alignment_view)
                    assertFalse(navigation.getDrawerMenu().performIdentifierAction(itemId, 0))
                }
                if (dismissReselection) await { !drawer.isOpen && drawer.drawerOffset == 0f && modalSettled }
                main {
                    assertEquals(!dismissReselection, drawer.isOpen)
                    assertEquals(if (floating) 1 else 0, nativeClosed)
                }
                if (phone) {
                    main {
                        // Replacing the binding listener restores the public listener's modal policy.
                        drawer.findViewById<DrawerNavigationView>(dev.oneuiproject.oneui.design.test.R.id.test_nav_alignment_view)
                            .setNavigationItemSelectedListener { true }
                        drawer.setDrawerOpen(true, false)
                    }
                    await { drawer.isOpen }
                    main { clickNavigationItem(drawer) }
                    instrumentation.waitForIdleSync()
                    main { assertTrue(drawer.isOpen) }
                }
            }
        }
    }

    @Test fun navigationGuardHoldsSelectionUntilProceed() =
        withDrawer(dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_alignment_floating) { initial ->
            val activity = initial.context as NavDrawerLayoutTestActivity
            val itemId = dev.oneuiproject.oneui.design.test.R.id.test_nav_alignment_item
            lateinit var drawer: NavDrawerLayout
            lateinit var navigation: DrawerNavigationView
            lateinit var host: NavHostFragment
            main {
                // A phone-width drawer is modal, so completing a held selection must dismiss it.
                val context = android.view.ContextThemeWrapper(activity, R.style.OneUITheme).apply {
                    applyOverrideConfiguration(Configuration().apply { smallestScreenWidthDp = 320 })
                }
                drawer = android.view.LayoutInflater.from(context).inflate(
                    dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_alignment_floating, null) as NavDrawerLayout
                activity.drawer = drawer
                activity.setContentView(drawer)
            }
            await { drawer.isLaidOut }
            var allow = false
            var consulted = 0
            var pending: (() -> Unit)? = null
            main {
                navigation = drawer.findViewById(dev.oneuiproject.oneui.design.test.R.id.test_nav_alignment_view)
                val container = FragmentContainerView(activity).apply { id = View.generateViewId() }
                drawer.findViewById<ViewGroup>(R.id.tbl_main_content).addView(container)
                host = NavHostFragment()
                activity.supportFragmentManager.beginTransaction().add(container.id, host).commitNow()
                host.navController.graph = host.navController.createGraph(startDestination = 101) {
                    fragment<Fragment>(101) { label = "Start" }
                    fragment<Fragment>(itemId) { label = "Info" }
                }
                drawer.setupNavigation(navigation, host, navigationGuard = { item, proceed ->
                    assertEquals(itemId, item.itemId)
                    consulted++
                    pending = proceed
                    allow
                })
                drawer.setDrawerOpen(true, false)
            }
            await("Phone drawer failed to open") { drawer.isOpen }
            main { clickNavigationItem(drawer) }
            instrumentation.waitForIdleSync()
            main {
                assertEquals(1, consulted)
                assertEquals(101, host.navController.currentDestination!!.id)
                assertTrue("A held selection keeps the drawer open", drawer.isOpen)
                assertFalse(navigation.getDrawerMenu().findItem(itemId).isChecked)
                pending!!()
            }
            await("Proceed should dismiss the modal drawer") { !drawer.isOpen && drawer.drawerOffset == 0f }
            main {
                assertEquals(itemId, host.navController.currentDestination!!.id)
                assertTrue(navigation.getDrawerMenu().findItem(itemId).isChecked)
                host.navController.popBackStack()
                pending!!()
                assertEquals("A settled proceed must not navigate again", 101, host.navController.currentDestination!!.id)
                allow = true
                drawer.setDrawerOpen(true, false)
            }
            await("Phone drawer failed to reopen") { drawer.isOpen }
            main { clickNavigationItem(drawer) }
            await("An allowing guard should behave like no guard") { !drawer.isOpen && drawer.drawerOffset == 0f }
            main {
                assertEquals(2, consulted)
                assertEquals(itemId, host.navController.currentDestination!!.id)
                pending!!()
                assertEquals(itemId, host.navController.currentDestination!!.id)
            }
        }

    @Test fun floatingMenuSelectionClosesWhenHandledAndPreservesCheckedItem() =
        withDrawer(dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_alignment_floating) { drawer ->
            lateinit var navigation: DrawerNavigationView
            var selections = 0
            main {
                navigation = drawer.findViewById(dev.oneuiproject.oneui.design.test.R.id.test_nav_alignment_view)
                navigation.setNavigationItemSelectedListener { selections++; false }
                drawer.setDrawerOpen(true, false)
            }
            awaitExpanded(drawer)
            main {
                clickNavigationItem(drawer)
                assertEquals(1, selections)
                assertTrue(drawer.isOpen)
                navigation.setNavigationItemSelectedListener { selections++; true }
                clickNavigationItem(drawer)
                assertEquals(2, selections)
                assertTrue(navigation.findMenuItem(dev.oneuiproject.oneui.design.test.R.id.test_nav_alignment_item)!!.isChecked)
            }
            await { !drawer.isOpen && drawer.drawerOffset == 0f }
            main {
                navigation.setNavigationItemSelectedListener(null)
                navigation.findMenuItem(dev.oneuiproject.oneui.design.test.R.id.test_nav_alignment_item)!!
                    .setOnMenuItemClickListener { true }
                drawer.setDrawerOpen(true, false)
            }
            awaitExpanded(drawer)
            main { clickNavigationItem(drawer); assertEquals(2, selections) }
            await { !drawer.isOpen && drawer.drawerOffset == 0f }
        }

    @Test fun menuSelectionKeepsInlineAndLockedDrawersOpen() {
        for (layout in listOf(dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_alignment_elevation,
            dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_alignment_floating)) {
            withDrawer(layout) { drawer ->
                main {
                    drawer.findViewById<DrawerNavigationView>(dev.oneuiproject.oneui.design.test.R.id.test_nav_alignment_view)
                        .setNavigationItemSelectedListener { true }
                    drawer.setDrawerOpen(true, false)
                }
                awaitExpanded(drawer)
                if (layout == dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_alignment_floating) {
                    main { drawer.containerLayout.isLocked = true }
                }
                main { clickNavigationItem(drawer) }
                instrumentation.waitForIdleSync()
                main { assertTrue(drawer.isOpen); assertEquals(1f, drawer.drawerOffset, 0f) }
                if (layout == dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_alignment_floating) {
                    main { drawer.containerLayout.isLocked = false }
                    setPaneWidth(drawer, (4000 * drawer.resources.displayMetrics.density + 0.5f).toInt())
                    awaitExpanded(drawer)
                    main { clickNavigationItem(drawer) }
                    instrumentation.waitForIdleSync()
                    main { assertTrue(drawer.isOpen); assertEquals(1f, drawer.drawerOffset, 0f) }
                }
            }
        }
    }

    @Test fun tieredBackgroundDisappearsOnCollapseBelowAndAboveThreshold() =
        withDrawer(dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_adaptive) { drawer ->
            val threshold = (480 * drawer.resources.displayMetrics.density + 0.5f).toInt()
            for (width in listOf(threshold - 1, threshold)) {
                setPaneWidth(drawer, width)
                main { drawer.setDrawerOpen(true, false) }
                awaitExpanded(drawer)
                main {
                    val native = pane(drawer)
                    assertEquals(0f, native.getPaneConfig(PaneState.CLOSED).nonBlurBGAlpha, 0f)
                    assertEquals(com.google.android.material.oneui.common.helper.concept.elevation.SeslElevationDefaultAttributeMap
                        .getNonBlurBackgroundAlpha(drawer.context,
                            com.google.android.material.oneui.common.helper.concept.elevation.SeslElevationTier.ELEVATION_LG),
                        native.getPaneConfig(PaneState.OPENED).nonBlurBGAlpha, 0f)
                    assertNativeBackgroundAlpha(native.findViewById(com.google.android.material.R.id.responsive_pane_drawer), native, true)
                    drawer.setDrawerOpen(false, true)
                }
                await {
                    val native = pane(drawer)
                    val host = native.findViewById<View>(com.google.android.material.R.id.responsive_pane_drawer)
                    host.width == native.getPaneConfig(PaneState.CLOSED).width &&
                        ((host as ResponsiveDrawerLayout).isBlurApplied() || host.background.alpha == 0)
                }
                main {
                    val host = pane(drawer).findViewById<ResponsiveDrawerLayout>(com.google.android.material.R.id.responsive_pane_drawer)
                    if (host.isBlurApplied()) assertEquals(0, host.backgroundTintList!!.defaultColor)
                    assertEquals(0f, host.elevation, 0f)
                    assertEquals(1f, drawer.containerLayout.getDrawerPane().alpha, 0f)
                }
            }
        }

    @Test fun largeClosingShadowFadesWithSurfaceInLightAndDark() = withDrawer { initial ->
        val activity = initial.context as NavDrawerLayoutTestActivity
        for (night in listOf(Configuration.UI_MODE_NIGHT_NO, Configuration.UI_MODE_NIGHT_YES)) {
            lateinit var drawer: NavDrawerLayout
            main {
                val context = android.view.ContextThemeWrapper(activity, R.style.OneUITheme).apply {
                    applyOverrideConfiguration(Configuration().apply {
                        uiMode = night
                        smallestScreenWidthDp = 600
                    })
                }
                drawer = android.view.LayoutInflater.from(context).inflate(
                    dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_large_elevation, null) as NavDrawerLayout
                activity.drawer = drawer
                activity.setContentView(drawer)
            }
            await { drawer.isLaidOut }
            setPaneWidth(drawer, (480 * drawer.resources.displayMetrics.density + 0.5f).toInt())
            main { drawer.setDrawerOpen(true, false) }
            awaitExpanded(drawer)
            var cachedShadowAlpha = -1f
            var fadingFrames = 0
            main {
                val native = pane(drawer)
                val host = native.findViewById<ResponsiveDrawerLayout>(com.google.android.material.R.id.responsive_pane_drawer)
                // Exercise fallback shadow opacity even on devices with native canvas blur.
                host.clearBlurInfo(drawer.context)
                val provider = host.outlineProvider
                // Observe real outline rebuilds, including invalidation on opacity-only changes.
                host.outlineProvider = object : android.view.ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: android.graphics.Outline) {
                        provider.getOutline(view, outline)
                        cachedShadowAlpha = outline.alpha
                    }
                }
                assertEquals(host.background.alpha / 255f, cachedShadowAlpha, 0f)
                native.addResponsivePaneListener(object : ResponsivePaneLayout.ResponsivePaneListener {
                    override fun onDrawerOpened(drawer: View) = Unit
                    override fun onDrawerClosed(drawer: View) = Unit
                    override fun onDrawerSlide(drawer: View, slideRatio: Float) {
                        if (slideRatio > 0f && slideRatio < 1f) {
                            fadingFrames++
                            assertEquals("Shadow must fade with the surface during closing",
                                drawer.background.alpha / 255f, cachedShadowAlpha, 0.005f)
                            assertEquals(1f, drawer.alpha, 0f)
                        }
                    }
                })
                drawer.setDrawerOpen(false, true)
            }
            await { !drawer.isOpen && drawer.drawerOffset == 0f }
            main {
                assertTrue("Expected intermediate closing frames", fadingFrames > 0)
                assertEquals(0f, cachedShadowAlpha, 0f)
                assertEquals(1f, drawer.containerLayout.getDrawerPane().alpha, 0f)
            }
        }
    }

    @Test fun tieredDrawerActivatesNativeNotesBlurAndRetainsItThroughoutClosing() =
        withDrawer(dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_adaptive) { drawer ->
            val threshold = (480 * drawer.resources.displayMetrics.density + 0.5f).toInt()
            setPaneWidth(drawer, threshold - 1)
            var supported = false
            var closingFrames = 0
            main {
                // Probe platform support independently of the delegate's activation policy.
                val probe = ResponsiveDrawerLayout(drawer.context)
                supported = probe.applyBlurInfo(drawer.context)
                probe.clearBlurInfo(drawer.context)
                val native = pane(drawer)
                val host = native.findViewById<ResponsiveDrawerLayout>(com.google.android.material.R.id.responsive_pane_drawer)
                assertEquals(supported, host.isBlurApplied())
                val openedCurve = native.getPaneConfig(PaneState.OPENED).blur.getResource(drawer.context)
                assertEquals(270, openedCurve.blurRadius)
                assertEquals(0.35f, openedCurve.saturation, 0f)
                assertEquals(0, native.getPaneConfig(PaneState.CLOSED).blur.getResource(drawer.context).blurRadius)
                drawer.setDrawerOpen(true, false)
            }
            awaitExpanded(drawer)
            main {
                pane(drawer).addResponsivePaneListener(object : ResponsivePaneLayout.ResponsivePaneListener {
                    override fun onDrawerOpened(drawer: View) = Unit
                    override fun onDrawerClosed(drawer: View) = Unit
                    override fun onDrawerSlide(drawer: View, slideRatio: Float) {
                        if (slideRatio > 0f && slideRatio < 1f) {
                            closingFrames++
                            assertEquals(supported, (drawer as ResponsiveDrawerLayout).isBlurApplied())
                            if (supported) assertEquals(0, drawer.backgroundTintList!!.defaultColor)
                        }
                    }
                })
                drawer.setDrawerOpen(false, true)
            }
            await { !drawer.isOpen && drawer.drawerOffset == 0f }
            main { assertTrue("Expected intermediate native closing frames", closingFrames > 0) }
            setPaneWidth(drawer, threshold)
            main {
                assertEquals(supported, pane(drawer).findViewById<ResponsiveDrawerLayout>(com.google.android.material.R.id.responsive_pane_drawer).isBlurApplied())
            }
            setPaneWidth(drawer, threshold - 1)
            main {
                assertEquals(supported, pane(drawer).findViewById<ResponsiveDrawerLayout>(com.google.android.material.R.id.responsive_pane_drawer).isBlurApplied())
            }
        }

}
