package dev.oneuiproject.oneui.layout

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.drawable.LayerDrawable
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.MotionEvent
import android.view.ViewGroup
import android.widget.ImageButton
import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentContainerView
import androidx.lifecycle.Lifecycle
import androidx.navigation.createGraph
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.fragment.fragment
import androidx.navigation.ui.AppBarConfiguration
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.navigation.delegates.OnBackAppBarHandler
import dev.oneuiproject.oneui.navigation.setupNavigation
import dev.oneuiproject.oneui.navigation.widget.DrawerNavigationView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import androidx.appcompat.R as appcompatR

class NavButtonAsBackDrawerTestActivity : AppCompatActivity() {
    lateinit var drawer: DrawerLayout
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase.createConfigurationContext(
            Configuration(newBase.resources.configuration).apply { smallestScreenWidthDp = 360 }))
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        drawer = layoutInflater.inflate(
            intent.getIntExtra("layoutRes",
                dev.oneuiproject.oneui.design.test.R.layout.test_drawer_plain), null
        ) as DrawerLayout
        if (intent.getBooleanExtra("backBeforeAttach", false)) {
            drawer.showNavigationButtonAsBack = true
        }
        if (intent.getBooleanExtra("disableBackBeforeAttach", false)) {
            drawer.showNavigationButtonAsBack = false
        }
        drawer.showNavigationButton = true
        if (android.os.Build.VERSION.SDK_INT >= 27) setTurnScreenOn(true)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
            android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        setContentView(drawer)
    }
}

class NavButtonAsBackRailTestActivity : AppCompatActivity() {
    lateinit var drawer: NavDrawerLayout
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase.createConfigurationContext(
            Configuration(newBase.resources.configuration).apply {
                smallestScreenWidthDp = 600
            }))
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        drawer = layoutInflater.inflate(
            intent.getIntExtra("layoutRes",
                dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer), null
        ) as NavDrawerLayout
        if (intent.getBooleanExtra("backBeforeAttach", false)) {
            drawer.showNavigationButtonAsBack = true
        }
        if (intent.getBooleanExtra("disableBackBeforeAttach", false)) {
            drawer.showNavigationButtonAsBack = false
        }
        drawer.showNavigationButton = true
        if (android.os.Build.VERSION.SDK_INT >= 27) setTurnScreenOn(true)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
            android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        setContentView(drawer)
    }
}

/** Verifies the navigation button renders and behaves as 'back' on drawer layouts. */
@RunWith(AndroidJUnit4::class)
class NavButtonAsBackTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)

    private lateinit var hostActivity: AppCompatActivity

    private fun upDescription() = hostActivity.getString(appcompatR.string.sesl_action_bar_up_description)
    private fun drawerDescription() = hostActivity.getString(R.string.oui_des_navigation_drawer)

    private fun toolbarOf(layout: View): Toolbar =
        layout.findViewById(R.id.toolbarlayout_main_toolbar)

    private fun navButtonOf(toolbar: Toolbar): ImageButton =
        (0 until toolbar.childCount).map { toolbar.getChildAt(it) }
            .filterIsInstance<ImageButton>()
            .first()

    private fun awaitResumed(activity: AppCompatActivity) {
        await("Activity did not resume") {
            activity.lifecycle.currentState == Lifecycle.State.RESUMED
        }
    }

    private fun await(message: String = "Condition not met", condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        var ready = false
        while (!ready && SystemClock.uptimeMillis() < deadline) {
            main { ready = condition() }
            if (!ready) SystemClock.sleep(16)
        }
        assertTrue(message, ready)
    }

    private fun withDrawer(layoutRes: Int, backBeforeAttach: Boolean = false,
        disableBackBeforeAttach: Boolean = false, block: (DrawerLayout) -> Unit) {
        val activity = instrumentation.startActivitySync(
            Intent(instrumentation.context, NavButtonAsBackDrawerTestActivity::class.java)
                .putExtra("layoutRes", layoutRes)
                .putExtra("backBeforeAttach", backBeforeAttach)
                .putExtra("disableBackBeforeAttach", disableBackBeforeAttach)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ) as NavButtonAsBackDrawerTestActivity
        hostActivity = activity
        val drawer = activity.drawer
        try {
            await("Drawer did not attach") { drawer.isAttachedToWindow }
            await("Drawer did not lay out") { drawer.isLaidOut }
            awaitResumed(activity)
            instrumentation.waitForIdleSync()
            block(drawer)
        } finally {
            main { hostActivity.finish() }
            instrumentation.waitForIdleSync()
        }
    }

    private fun withRail(backBeforeAttach: Boolean = false,
        layoutRes: Int = dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer,
        disableBackBeforeAttach: Boolean = false, block: (NavDrawerLayout) -> Unit) {
        val activity = instrumentation.startActivitySync(
            Intent(instrumentation.context, NavButtonAsBackRailTestActivity::class.java)
                .putExtra("layoutRes", layoutRes)
                .putExtra("backBeforeAttach", backBeforeAttach)
                .putExtra("disableBackBeforeAttach", disableBackBeforeAttach)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ) as NavButtonAsBackRailTestActivity
        hostActivity = activity
        val drawer = activity.drawer
        try {
            await("Rail drawer did not lay out") { drawer.isLaidOut }
            awaitResumed(activity)
            instrumentation.waitForIdleSync()
            assertTrue(drawer.isLargeScreenMode)
            block(drawer)
        } finally {
            main { hostActivity.finish() }
            instrumentation.waitForIdleSync()
        }
    }

    private fun withAllDrawers(xmlBack: Boolean = false, backBeforeAttach: Boolean = false,
        disableBackBeforeAttach: Boolean = false, block: (DrawerLayout) -> Unit) {
        withDrawer(if (xmlBack) dev.oneuiproject.oneui.design.test.R.layout.test_drawer_nav_button_as_back
            else dev.oneuiproject.oneui.design.test.R.layout.test_drawer_plain, backBeforeAttach, disableBackBeforeAttach, block)
        withDrawer(if (xmlBack) dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_nav_button_as_back
            else dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer, backBeforeAttach, disableBackBeforeAttach) {
            assertFalse((it as NavDrawerLayout).isLargeScreenMode)
            block(it)
        }
        withRail(backBeforeAttach,
            if (xmlBack) dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer_nav_button_as_back
            else dev.oneuiproject.oneui.design.test.R.layout.test_nav_drawer, disableBackBeforeAttach, block)
    }

    private fun assertBack(drawer: DrawerLayout) {
        val toolbar = toolbarOf(drawer)
        assertTrue(drawer.showNavigationButtonAsBack)
        assertNotNull("Back icon is missing", toolbar.navigationIcon)
        assertFalse("Drawer icon was retained", toolbar.navigationIcon is LayerDrawable)
        assertEquals("Back icon was faded by the drawer", 255, toolbar.navigationIcon!!.alpha)
        assertEquals(upDescription(), toolbar.navigationContentDescription)
        assertEquals(0f, toolbar.titleTextView?.translationX ?: 0f)
        assertEquals(0f, toolbar.subtitleTextView?.translationX ?: 0f)
        if (drawer is NavDrawerLayout && drawer.isLargeScreenMode) {
            val button = drawer.findViewById<View>(R.id.navDrawerButton)
            assertTrue("Rail drawer button should remain visible", button.isVisible)
            assertEquals("Rail drawer button follows its lock independently of back mode",
                !drawer.isDrawerLocked(), button.isEnabled)
            assertEquals(1f, button.alpha)
        }
    }

    @Test fun drawerXmlAttrShowsBackIconAfterAttach() = withAllDrawers(xmlBack = true) { drawer ->
        main { assertBack(drawer) }
    }

    @Test fun drawerProgrammaticBeforeAttachAppliesAfterAttach() =
        withAllDrawers(backBeforeAttach = true) { drawer -> main { assertBack(drawer) } }

    @Test fun drawerProgrammaticToggleFlipsIconAndRestoresDrawerBehavior() = withAllDrawers { drawer ->
        main {
            drawer.showNavigationButtonAsBack = true
            assertBack(drawer)
            drawer.showNavigationButtonAsBack = false
            assertFalse(drawer.showNavigationButtonAsBack)
            if (drawer is NavDrawerLayout && drawer.isLargeScreenMode) {
                assertNull(toolbarOf(drawer).navigationIcon)
                drawer.findViewById<ImageButton>(R.id.navDrawerButton).performClick()
            } else {
                assertEquals(drawerDescription(), toolbarOf(drawer).navigationContentDescription)
                assertTrue(toolbarOf(drawer).navigationIcon is LayerDrawable)
                navButtonOf(toolbarOf(drawer)).performClick()
            }
        }
        await("Drawer did not open on navigation button click") { drawer.isOpen }
        main { drawer.setDrawerOpen(false, false) }
    }

    @Test fun railBackShowsIconAndKeepsNavRailButtonUsable() = withRail { drawer ->
        val toolbar = toolbarOf(drawer)
        val railButton = drawer.findViewById<ImageButton>(R.id.navDrawerButton)
        assertTrue("Rail button should be visible by default", railButton.isVisible)

        main { drawer.showNavigationButtonAsBack = true }
        instrumentation.waitForIdleSync()
        assertNotNull("Back icon not applied in rail mode", toolbar.navigationIcon)
        assertEquals(upDescription(), toolbar.navigationContentDescription)
        main {
            assertTrue("Rail hamburger should remain visible in back mode", railButton.isVisible)
            assertTrue("Rail hamburger should remain enabled in back mode", railButton.isEnabled)
            tap(railButton)
        }
        instrumentation.waitForIdleSync()
        await("Drawer button should open the drawer in back mode") { drawer.isOpen }
        main { assertBack(drawer); drawer.setDrawerOpen(false, false) }
        await { !drawer.isOpen }

        main { drawer.showNavigationButtonAsBack = false }
        instrumentation.waitForIdleSync()
        main {
            assertTrue("Rail hamburger should remain visible", railButton.isVisible)
            assertTrue("Rail hamburger should be enabled after back mode", railButton.isEnabled)
            tap(railButton)
        }
        await("Drawer button should still open the drawer after back mode") { drawer.isOpen }
    }

    @Test fun railBackAppliesWhenSetBeforeAttach() = withRail(backBeforeAttach = true) { drawer ->
        val toolbar = toolbarOf(drawer)
        assertNotNull(toolbar.navigationIcon)
        assertEquals(upDescription(), toolbar.navigationContentDescription)
        main { assertBack(drawer) }
    }

    @Test fun backNavClickDispatchesOnBackPressed() = withAllDrawers { drawer ->
        var presses = 0
        val callback = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { presses++ }
        }
        main {
            hostActivity.onBackPressedDispatcher.addCallback(hostActivity, callback)
            drawer.showNavigationButtonAsBack = true
            navButtonOf(toolbarOf(drawer)).performClick()
            assertEquals(1, presses)
            assertFalse(drawer.isOpen)
            callback.remove()
        }
    }

    @Test fun railSlideDoesNotReinjectHamburgerWhileBack() = withRail { drawer ->
        main { drawer.setHideNavRailDrawerOnCollapse(true) }
        instrumentation.waitForIdleSync()
        main { drawer.showNavigationButtonAsBack = true }
        instrumentation.waitForIdleSync()

        val toolbar = toolbarOf(drawer)
        assertEquals(upDescription(), toolbar.navigationContentDescription)

        main { drawer.setDrawerOpen(true, false) }
        await("Rail did not open") { drawer.isOpen }
        main { drawer.setDrawerOpen(false, false) }
        await("Rail did not close") { !drawer.isOpen }

        main { assertBack(drawer) }
    }
    private fun tap(view: View) {
        val downTime = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action,
                view.width / 2f, view.height / 2f, 0)
            try { view.dispatchTouchEvent(event) } finally { event.recycle() }
        }
    }

    @Test fun railDrawerLockControlsButtonIndependentlyOfBackMode() = withRail { drawer ->
        main {
            val button = drawer.findViewById<View>(R.id.navDrawerButton)
            val controller = drawer.containerLayout
            controller.isLocked = true
            drawer.showNavigationButtonAsBack = true
            drawer.showNavigationButtonAsBack = false
            assertFalse("Leaving back mode must respect the drawer lock", button.isEnabled)
            drawer.showNavigationButtonAsBack = true
            controller.isLocked = false
            assertTrue("Unlocking the drawer enables its button in back mode", button.isEnabled)
            drawer.showNavigationButtonAsBack = false
            assertTrue(button.isEnabled)
        }
        main { drawer.setDrawerEnabled(false) }
        await("Drawer did not become disabled") { drawer.isDrawerLocked() }
        main {
            drawer.showNavigationButtonAsBack = true
            drawer.showNavigationButtonAsBack = false
            assertFalse("A disabled drawer must keep its button disabled",
                drawer.findViewById<View>(R.id.navDrawerButton).isEnabled)
            drawer.setDrawerEnabled(true)
        }
        await("Drawer button did not become enabled") {
            !drawer.isDrawerLocked() && drawer.findViewById<View>(R.id.navDrawerButton).isEnabled
        }
    }

    @Test fun railBadgeRemainsVisibleWhenChangedInBackMode() = withRail { drawer ->
        main {
            drawer.setNavigationButtonBadge(Badge.NUMERIC(3))
            val badge = drawer.findViewById<android.widget.TextView>(R.id.navDrawerButtonBadge)
            assertTrue(badge.isVisible)
            drawer.showNavigationButtonAsBack = true
            drawer.setNavigationButtonBadge(Badge.NUMERIC(7))
            assertBack(drawer)
            assertTrue("Badge should remain visible in back mode", badge.isVisible)
            assertEquals("7", badge.text.toString())
            drawer.showNavigationButtonAsBack = false
            assertTrue(badge.isVisible)
            assertEquals("7", badge.text.toString())
            drawer.setNavigationButtonBadge(Badge.NONE)
            assertFalse(badge.isVisible)
        }
    }

    @Test fun railAnimatedSlideAndCollapseChangesPreserveBackIcon() = withRail { drawer ->
        main {
            drawer.setTitle("Title")
            drawer.setSubtitle("Subtitle")
            drawer.setHideNavRailDrawerOnCollapse(true)
            drawer.showNavigationButtonAsBack = true
            drawer.setDrawerOpen(true, true)
        }
        await { drawer.drawerOffset > 0f }
        main { assertBack(drawer) }
        await { drawer.drawerOffset == 1f }
        main {
            assertBack(drawer)
            drawer.setDrawerOpen(false, true)
        }
        await { drawer.drawerOffset == 0f }
        main {
            assertBack(drawer)
            drawer.setHideNavRailDrawerOnCollapse(false)
            drawer.setDrawerEnabled(false)
            assertBack(drawer)
            drawer.setDrawerEnabled(true)
            assertBack(drawer)
        }
    }

    @Test fun railLeavingBackRestoresCollapsedToolbarDrawerButton() = withRail { drawer ->
        main {
            drawer.setHideNavRailDrawerOnCollapse(true)
            drawer.showNavigationButtonAsBack = true
            assertBack(drawer)
            drawer.showNavigationButtonAsBack = false
            assertTrue(toolbarOf(drawer).navigationIcon is LayerDrawable)
            assertEquals(drawerDescription(), toolbarOf(drawer).navigationContentDescription)
            navButtonOf(toolbarOf(drawer)).performClick()
        }
        await { drawer.isOpen }
    }

    @Test fun xmlBackCanBeDisabledBeforeAttachment() =
        withAllDrawers(xmlBack = true, disableBackBeforeAttach = true) { drawer ->
            main {
                assertFalse(drawer.showNavigationButtonAsBack)
                if (drawer is NavDrawerLayout && drawer.isLargeScreenMode) {
                    assertNull(toolbarOf(drawer).navigationIcon)
                    assertTrue(drawer.findViewById<View>(R.id.navDrawerButton).isVisible)
                } else {
                    assertTrue(toolbarOf(drawer).navigationIcon is LayerDrawable)
                    assertEquals(drawerDescription(), toolbarOf(drawer).navigationContentDescription)
                }
            }
        }

    @Test fun programmaticBackWhileDetachedAppliesOnReattachment() = withAllDrawers { drawer ->
        main {
            val parent = drawer.parent as ViewGroup
            val params = drawer.layoutParams
            parent.removeView(drawer)
            assertFalse(drawer.isAttachedToWindow)
            drawer.showNavigationButtonAsBack = true
            parent.addView(drawer, params)
        }
        await { drawer.isAttachedToWindow && drawer.isLaidOut }
        main { assertBack(drawer) }
    }

    @Test fun backOverridesHiddenNavigationAndCustomIconAndTooltip() = withAllDrawers { drawer ->
        main {
            drawer.showNavigationButton = false
            drawer.showNavigationButtonAsBack = true
            drawer.setNavigationButtonIcon(androidx.appcompat.content.res.AppCompatResources.getDrawable(
                drawer.context, R.drawable.oui_des_ic_ab_drawer))
            drawer.setNavigationButtonTooltip("Custom drawer tooltip")
            assertBack(drawer)
        }
    }

    private fun addNavHost(drawer: DrawerLayout): NavHostFragment {
        val container = FragmentContainerView(hostActivity).apply { id = View.generateViewId() }
        drawer.findViewById<ViewGroup>(R.id.tbl_main_content).addView(container)
        val host = NavHostFragment()
        hostActivity.supportFragmentManager.beginTransaction().add(container.id, host)
            .setPrimaryNavigationFragment(host).commitNow()
        host.navController.graph = host.navController.createGraph(startDestination = 101) {
            fragment<Fragment>(101) { label = "Home" }
            fragment<Fragment>(102) { label = "Detail" }
            fragment<Fragment>(103) { label = "More detail" }
        }
        drawer.setupNavigation(DrawerNavigationView(hostActivity), host,
            AppBarConfiguration(setOf(101), drawer))
        return host
    }

    @Test fun navigationDestinationsUpdateBackButtonAndClickPopsStack() = withAllDrawers { drawer ->
        lateinit var host: NavHostFragment
        main { host = addNavHost(drawer) }
        instrumentation.waitForIdleSync()
        main {
            assertFalse(drawer.showNavigationButtonAsBack)
            host.navController.navigate(102)
        }
        instrumentation.waitForIdleSync()
        main {
            assertBack(drawer)
            assertEquals("Detail", drawer.expandedTitle.toString())
            navButtonOf(toolbarOf(drawer)).performClick()
        }
        await { host.navController.currentDestination?.id == 101 }
        main {
            assertFalse(drawer.showNavigationButtonAsBack)
            assertEquals("Home", drawer.expandedTitle.toString())
        }
    }

    @Test fun predictiveBackThresholdReversalCancellationAndCommitRestoreState() = withAllDrawers { drawer ->
        lateinit var host: NavHostFragment
        main {
            host = addNavHost(drawer)
            host.navController.navigate(102)
        }
        instrumentation.waitForIdleSync()
        main {
            val handler = OnBackAppBarHandler(drawer, host.navController,
                AppBarConfiguration(setOf(101), drawer), 0.75f).apply {
                startDestination = host.navController.graph.findNode(101)
                onDestinationChanged(host.navController.currentDestination!!)
            }
            fun progress(value: Float) = handler.onBackStackChangeProgressed(
                BackEventCompat(0f, 0f, value, BackEventCompat.EDGE_LEFT))
            progress(0.1f)
            assertBack(drawer)
            progress(1f)
            assertFalse(drawer.showNavigationButtonAsBack)
            assertEquals("Home", toolbarOf(drawer).title.toString())
            progress(0.1f)
            assertBack(drawer)
            assertEquals("Detail", toolbarOf(drawer).title.toString())
            progress(1f)
            handler.onBackStackChangeCancelled()
            assertBack(drawer)
            assertEquals("Detail", toolbarOf(drawer).title.toString())
            host.navController.popBackStack()
        }
        instrumentation.waitForIdleSync()
        main {
            assertFalse(drawer.showNavigationButtonAsBack)
            assertEquals("Home", toolbarOf(drawer).title.toString())
            host.navController.navigate(102)
            host.navController.navigate(103)
        }
        instrumentation.waitForIdleSync()
        main {
            val handler = OnBackAppBarHandler(drawer, host.navController,
                AppBarConfiguration(setOf(101), drawer), 0.75f).apply {
                startDestination = host.navController.graph.findNode(101)
                onDestinationChanged(host.navController.currentDestination!!)
            }
            handler.onBackStackChangeProgressed(BackEventCompat(0f, 0f, 1f, BackEventCompat.EDGE_LEFT))
            assertBack(drawer)
            assertEquals("Detail", toolbarOf(drawer).title.toString())
            handler.onBackStackChangeCancelled()
            assertBack(drawer)
            assertEquals("More detail", toolbarOf(drawer).title.toString())
        }
    }

    private fun navBadgeOf(drawer: DrawerLayout): Badge {
        val icon = toolbarOf(drawer).navigationIcon as? LayerDrawable ?: return Badge.NONE
        return (0 until icon.numberOfLayers).map { icon.getDrawable(it) }
            .filterIsInstance<dev.oneuiproject.oneui.layout.internal.NavigationBadgeIcon>()
            .singleOrNull()?.badge ?: Badge.NONE
    }

    @Test fun drawerNavBadgeHidesWhileOpenAndReturnsWhenClosed() =
        withDrawer(dev.oneuiproject.oneui.design.test.R.layout.test_drawer_plain) { drawer ->
            main {
                drawer.setNavigationButtonBadge(Badge.DOT)
                assertEquals(Badge.DOT, navBadgeOf(drawer))
                drawer.setDrawerOpen(true, animate = false)
            }
            await("Drawer did not open") { drawer.isOpen }
            main { assertEquals("Badge must hide while the drawer is open", Badge.NONE, navBadgeOf(drawer)) }
            main { drawer.setDrawerOpen(false, animate = false) }
            await("Drawer did not close") { !drawer.isOpen }
            main { assertEquals("Badge must return once the drawer closes", Badge.DOT, navBadgeOf(drawer)) }
        }
}
