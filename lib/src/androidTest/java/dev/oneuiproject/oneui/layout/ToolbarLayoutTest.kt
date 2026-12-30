@file:Suppress("DEPRECATION")

package dev.oneuiproject.oneui.layout

import android.content.Intent
import android.content.Context
import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.view.ViewTreeObserver.OnPreDrawListener
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.EditText
import android.widget.Button
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SearchView
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsAnimationCompat
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import androidx.coordinatorlayout.widget.CoordinatorLayout
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.appbar.CollapsingToolbarLayout
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.oneui.floatingactioncontainer.FloatingBottomLayout
import com.google.android.material.oneui.floatingactioncontainer.FloatingAware
import com.google.android.material.oneui.floatingactioncontainer.FloatingToolbarLayout
import com.google.android.material.oneui.floatingactioncontainer.FloatingTopLayout
import dev.oneuiproject.oneui.delegates.FloatingScrollDelegate
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.layout.internal.util.ToolbarLayoutUtils.setEnableFloatingItemBackground
import dev.oneuiproject.oneui.utils.internal.areAnimatorsEnabledCompat
import org.junit.Assert.*
import java.util.concurrent.TimeUnit
import java.util.concurrent.CountDownLatch
import org.junit.Test
import org.junit.runner.RunWith

class ToolbarLayoutTestActivity : AppCompatActivity() {
    lateinit var toolbarLayout: ToolbarLayout
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        toolbarLayout = if (intent.getBooleanExtra("useDrawer", false)) NavDrawerLayout(this) else ToolbarLayout(this)
        setContentView(toolbarLayout)
    }
}

class ToolbarLayoutNoBgTestActivity : AppCompatActivity() {
    lateinit var toolbarLayout: ToolbarLayout
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(dev.oneuiproject.oneui.design.test.R.layout.test_toolbar_bottom_floating_bg_disabled)
        toolbarLayout = findViewById(dev.oneuiproject.oneui.design.test.R.id.test_toolbar_no_bg)
    }
}

/** Host fragment that records occlusion callbacks and applies them as bottom padding, like HomeFrag. */
class OcclusionHostFragment : Fragment(), FloatingScrollDelegate.FloatingScrollHost {
    var scroll: RecyclerView? = null
    val occlusions = mutableListOf<Int>()
    override fun getScrollingView() = scroll
    override fun onBottomOcclusionChanged(
        bottomOcclusion: Int,
        navBarInset: Int,
        ablCurrentHeight: Int
    ) {
        occlusions.add(bottomOcclusion)
        scroll?.setPadding(0, 0, 0, bottomOcclusion)
    }
}

/** Exercises the real ToolbarLayout and its delegates without replacing private state. */
@RunWith(AndroidJUnit4::class)
class ToolbarLayoutTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)

    private fun withToolbar(useDrawer: Boolean = false, block: (ToolbarLayout) -> Unit) {
        val activity = instrumentation.startActivitySync(
            Intent(instrumentation.context, ToolbarLayoutTestActivity::class.java)
                .putExtra("useDrawer", useDrawer)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ) as ToolbarLayoutTestActivity
        try {
            val deadline = SystemClock.uptimeMillis() + 5_000
            var ready = false
            while (!ready && SystemClock.uptimeMillis() < deadline) {
                main { ready = activity.toolbarLayout.isLaidOut && activity.toolbarLayout.isAttachedToWindow }
                if (!ready) SystemClock.sleep(10)
            }
            assertTrue("ToolbarLayout did not attach and lay out", ready)
            block(activity.toolbarLayout)
        } finally {
            main { activity.finish() }
            instrumentation.waitForIdleSync()
        }
    }

    private fun withToolbarNoBg(block: (ToolbarLayout) -> Unit) {
        val activity = instrumentation.startActivitySync(
            Intent(instrumentation.context, ToolbarLayoutNoBgTestActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ) as ToolbarLayoutNoBgTestActivity
        try {
            val deadline = SystemClock.uptimeMillis() + 5_000
            var ready = false
            while (!ready && SystemClock.uptimeMillis() < deadline) {
                main { ready = activity.toolbarLayout.isLaidOut && activity.toolbarLayout.isAttachedToWindow }
                if (!ready) SystemClock.sleep(10)
            }
            assertTrue("ToolbarLayout did not attach and lay out", ready)
            block(activity.toolbarLayout)
        } finally {
            main { activity.finish() }
            instrumentation.waitForIdleSync()
        }
    }

    private fun awaitBottomBackground(fbl: FloatingBottomLayout, shown: Boolean): Boolean {
        val deadline = SystemClock.uptimeMillis() + 3_000
        while (SystemClock.uptimeMillis() < deadline) {
            var matches = false
            main { matches = fbl.isShowingFloatingItemBackground() == shown }
            if (matches) return true
            SystemClock.sleep(20)
        }
        return false
    }

    private class Owner : LifecycleOwner {
        override val lifecycle = LifecycleRegistry(this).apply { currentState = Lifecycle.State.STARTED }
    }

    private fun navigationInsets(bottom: Int) = WindowInsetsCompat.Builder()
        .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, bottom))
        .build()

    @Test fun configurationChangeRedispatchesUnchangedOcclusion() = withToolbar { layout ->
        instrumentation.waitForIdleSync()
        var redispatched = java.util.concurrent.CountDownLatch(1)
        var previous: List<Int>? = null
        val listener = ToolbarLayout.OnBottomOcclusionChangedListener { occlusion, nav, abl ->
            val current = listOf(occlusion, nav, abl)
            if (current == previous) redispatched.countDown()
            previous = current
        }
        main {
            layout.addOnBottomOcclusionChangedListener(listener = listener)
        }
        repeat(5) { index ->
            main {
                redispatched = java.util.concurrent.CountDownLatch(1)
                // Identical geometry exercises the case that numeric deduplication
                // misses: consumers must still re-read configuration placement rules.
                layout.dispatchConfigurationChanged(android.content.res.Configuration(layout.resources.configuration))
            }
            assertTrue("Configuration change ${index + 1} did not replay unchanged geometry",
                redispatched.await(5, java.util.concurrent.TimeUnit.SECONDS))
        }
        main { layout.removeOnBottomOcclusionChangedListener(listener) }
    }

    @Test fun hiddenAppBarStaysHiddenWhenInsetsFollowAConfigurationChange() = withToolbar { layout ->
        hideOverScrolledList(layout)
        main {
            // A resized window: its insets can arrive after the configuration, before the next layout.
            layout.dispatchConfigurationChanged(resizedConfiguration(layout))
            layout.applyWindowInsets(WindowInsetsCompat.Builder().build())
        }
        assertAppBarStaysHidden(layout)
    }

    @Test fun partlyHiddenAppBarHidesAgainOnConfigurationChange() = withToolbar { layout ->
        hideOverScrolledList(layout)
        main {
            // A window that grew taller keeps the bar's old offset, which shows a strip of it.
            val bar = layout.appBarLayout
            val behavior = (bar.layoutParams as CoordinatorLayout.LayoutParams).behavior as AppBarLayout.Behavior
            behavior.topAndBottomOffset = -bar.height + bar.seslGetCollapsedHeight().toInt() / 2
            bar.requestLayout()
        }
        instrumentation.waitForIdleSync()
        main {
            val state = layout.appBarLayout.seslGetCurrentAppBarState()
            assertTrue("Bar is not partly hidden: $state",
                state != AppBarLayout.SESL_STATE_HIDE && layout.appBarLayout.seslHasAppBarState(AppBarLayout.SESL_STATE_HIDE))
            layout.dispatchConfigurationChanged(resizedConfiguration(layout))
        }
        assertAppBarStaysHidden(layout)
    }

    private fun rowsAdapter(count: Int) = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount() = count
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = object : RecyclerView.ViewHolder(
            View(parent.context).apply { layoutParams = ViewGroup.LayoutParams(-1, 150) }
        ) {}
        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) = Unit
    }

    private fun hideOverScrolledList(layout: ToolbarLayout): RecyclerView {
        lateinit var recycler: RecyclerView
        main {
            // As an app:expanded="false" layout.
            layout.setExpanded(false, false)
            recycler = RecyclerView(layout.context).apply {
                layoutManager = LinearLayoutManager(context)
                adapter = rowsAdapter(100)
            }
            layout.addView(recycler, FrameLayout.LayoutParams(-1, -1))
            layout.bindScrollable(recycler)
        }
        instrumentation.waitForIdleSync()
        main { recycler.scrollBy(0, 3_000) }
        instrumentation.waitForIdleSync()
        main { layout.appBarLayout.seslSetHide(false, true) }
        instrumentation.waitForIdleSync()
        main {
            assertEquals("App bar did not hide", AppBarLayout.SESL_STATE_HIDE, layout.appBarLayout.seslGetCurrentAppBarState())
        }
        return recycler
    }

    private fun resizedConfiguration(layout: ToolbarLayout) =
        android.content.res.Configuration(layout.resources.configuration).apply {
            screenWidthDp -= 20
            screenHeightDp -= 10
        }

    /** A collapse would animate the bar back onscreen within this window. */
    private fun assertAppBarStaysHidden(layout: ToolbarLayout) {
        val deadline = SystemClock.uptimeMillis() + 800
        while (SystemClock.uptimeMillis() < deadline) {
            main {
                assertEquals("App bar left the hidden state", AppBarLayout.SESL_STATE_HIDE,
                    layout.appBarLayout.seslGetCurrentAppBarState())
            }
            SystemClock.sleep(16)
        }
    }

    private class PaddingRecordingRecycler(context: android.content.Context) : RecyclerView(context) {
        val writes = mutableListOf<Int>()
        override fun seslSetGoToTopBottomPadding(padding: Int) {
            writes.add(padding)
            super.seslSetGoToTopBottomPadding(padding)
        }
    }

    @Test fun bottomGeometryPublishesOnlyFinalGoToTopPadding() = withToolbar { layout ->
        lateinit var recycler: PaddingRecordingRecycler
        main {
            // ToolbarLayout's bottom_floating layout-location value is 4.
            layout.addView(View(layout.context), ToolbarLayout.ToolbarLayoutParams(-1, 180).apply {
                layoutLocation = 4
            })
            recycler = PaddingRecordingRecycler(layout.context).apply { seslSetGoToTopEnabled(true) }
            layout.addView(recycler, FrameLayout.LayoutParams(-1, -1))
            layout.bindScrollable(recycler)
        }
        instrumentation.waitForIdleSync()
        main {
            layout.viewTreeObserver.dispatchOnPreDraw()
            val expectedPadding = recycler.seslGetGoToTopBottomPadding()
            val manager = layout.floatingBottomLayout.getFloatingScrollableManager()
            val expectedInset = manager.windowInsetBottom
            manager.windowInsetBottom = expectedInset + 300
            manager.setBottomBarAnimOffset(700)
            recycler.writes.clear()
            layout.viewTreeObserver.dispatchOnPreDraw()
            assertEquals(listOf(expectedPadding), recycler.writes)
            assertTrue(manager.manageGoToTopOffset)

            // A consumer that disabled automatic GTT positioning stays in control.
            manager.manageGoToTopOffset = false
            manager.windowInsetBottom = expectedInset + 300
            recycler.writes.clear()
            layout.viewTreeObserver.dispatchOnPreDraw()
            assertTrue(recycler.writes.isEmpty())
            assertFalse(manager.manageGoToTopOffset)
        }
    }

    @Test fun preDrawRepairsBottomBoundsAndGoToTopWithoutAnotherLayout() = withToolbar { layout ->
        lateinit var recycler: RecyclerView
        main {
            recycler = RecyclerView(layout.context).apply { seslSetGoToTopEnabled(true) }
            layout.addView(recycler, FrameLayout.LayoutParams(-1, -1))
            layout.bindScrollable(recycler)
        }
        instrumentation.waitForIdleSync()
        main {
            val manager = layout.floatingBottomLayout.getFloatingScrollableManager()
            manager.setAppBarOffset(0)
            layout.viewTreeObserver.dispatchOnPreDraw()
            val expectedBounds = android.graphics.Rect(recycler.seslGetAvailableBounds())
            val expectedInset = manager.windowInsetBottom
            val expectedGoToTopPadding = recycler.seslGetGoToTopDefaultBottomPadding() + expectedInset
            assertEquals(expectedGoToTopPadding, recycler.seslGetGoToTopBottomPadding())

            // A different bound bottom container writes after the inset was cached.
            // Repeat without a layout pass or an inset change: drawing must repair
            // every shared bottom offset, not only the available-bounds entry.
            repeat(5) {
                manager.windowInsetBottom = expectedInset + 300
                manager.setBottomBarAnimOffset(700)
                manager.setFloatingBottomLayoutHeight(700)
                manager.applyAvailBound(-1, 700, FloatingBottomLayout::class.java.simpleName, false)
                layout.viewTreeObserver.dispatchOnPreDraw()
                assertEquals(expectedInset, manager.windowInsetBottom)
                assertEquals(expectedBounds, recycler.seslGetAvailableBounds())
                assertEquals(expectedGoToTopPadding, recycler.seslGetGoToTopBottomPadding())
            }
        }
    }

    @Test fun titlesCanBeIndependentAndTemporaryTitlesRestoreFromCache() = withToolbar { layout ->
        main {
            layout.setTitle("Expanded", "Collapsed")
            layout.expandedSubtitle = "Expanded subtitle"
            layout.collapsedSubtitle = "Collapsed subtitle"
            layout.setTitlesNoCache("Temporary", "Temporary", "Temporary", "Temporary")
            assertEquals("Temporary", layout.toolbar.title.toString())
            assertEquals("Expanded", layout.expandedTitle.toString())
            layout.applyCachedTitles()
            assertEquals("Collapsed", layout.toolbar.title.toString())
            assertEquals("Expanded", layout.findViewById<CollapsingToolbarLayout>(
                R.id.toolbarlayout_collapsing_toolbar).title.toString())
            assertEquals("Collapsed subtitle", layout.toolbar.subtitle.toString())
            layout.setTitle("Shared")
            layout.setSubtitle("Shared subtitle")
            assertEquals(layout.expandedTitle, layout.collapsedTitle)
            assertEquals(layout.expandedSubtitle, layout.collapsedSubtitle)
            layout.setTitle(null)
            layout.setSubtitle(null)
            assertNull(layout.expandedTitle)
            assertNull(layout.collapsedTitle)
            assertNull(layout.expandedSubtitle)
            assertNull(layout.collapsedSubtitle)
        }
    }

    @Test fun contentAndFloatingChildrenAreRoutedToTheirContainers() = withToolbar { layout ->
        main {
            val content = View(layout.context)
            layout.addView(content, FrameLayout.LayoutParams(100, 80))
            assertSame(layout.mainContainer, content.parent)
            assertEquals(100, content.layoutParams.width)
            val floating = View(layout.context)
            layout.addView(floating, ToolbarLayout.ToolbarLayoutParams(120, 40).apply {
                layoutLocation = ToolbarLayout.TOP_FLOATING
            })
            val topContainer = layout.floatingTopLayout.findViewById<ViewGroup>(R.id.top_floating_bar_container)
            assertSame(topContainer, floating.parent)
            assertSame(layout.floatingTopLayout, topContainer.parent)
            assertEquals(View.VISIBLE, layout.floatingTopLayout.visibility)
            val direct = View(layout.context)
            layout.addView(direct, ToolbarLayout.ToolbarLayoutParams(10, 10).apply {
                layoutLocation = ToolbarLayout.DIRECT_CHILD
            })
            assertSame(layout, direct.parent)
        }
    }

    @Test fun floatingBackgroundVisibilityAppliesImmediatelyInLayoutPreview() = withToolbar { host ->
        main {
            val layouts = listOf(
                object : FloatingTopLayout(host.context) {
                    override fun isInEditMode() = true
                },
                object : FloatingBottomLayout(host.context) {
                    override fun isInEditMode() = true
                }
            )
            for (floating in layouts) {
                floating.addView(View(host.context), FrameLayout.LayoutParams(200, 60))
                floating.showFloatingItemBackground(true, false)
                floating.setPaddingForElevation()
                val padding = Rect(floating.paddingLeft, floating.paddingTop,
                    floating.paddingRight, floating.paddingBottom)

                // Preview must resolve each flag synchronously, without animation frames.
                // Include an already matching state to exercise the helper's early return.
                for (show in listOf(true, false, true, false)) {
                    floating.setEnableFloatingItemBackground(show)
                    assertEquals(show, floating.showBackgroundAtFirst)
                    assertEquals(if (show) 1f else 0f, floating.projectionView.alpha, 0f)
                    if (floating is FloatingTopLayout) {
                        assertFalse(floating.isEnabledToolbarItemBackgroundTransition())
                        // FloatingTopBehavior synchronizes this state again on first layout.
                        floating.startProjectionViewAlphaAnimationInternal(!show, animate = false)
                        assertEquals("App-bar layout must not override preview visibility",
                            if (show) 1f else 0f, floating.projectionView.alpha, 0f)
                        val behavior = FloatingTopLayout.FloatingTopBehavior<FloatingTopLayout>(host.context)
                        behavior.onAppBarStateChanged(
                            com.google.android.material.appbar.AppBarLayout.SESL_STATE_EXPANDED,
                            com.google.android.material.appbar.AppBarLayout.SESL_STATE_HIDE, floating)
                        behavior.onAppBarStateChanged(
                            com.google.android.material.appbar.AppBarLayout.SESL_STATE_HIDE,
                            com.google.android.material.appbar.AppBarLayout.SESL_STATE_EXPANDED, floating)
                        assertEquals(if (show) 1f else 0f, floating.projectionView.alpha, 0f)
                    }
                    assertEquals(padding, Rect(floating.paddingLeft, floating.paddingTop,
                        floating.paddingRight, floating.paddingBottom))
                    assertFalse(floating.skipAnimation)
                }
            }
            assertTrue(host.floatingTopLayout.isEnabledToolbarItemBackgroundTransition())
        }
    }

    @Test fun topFloatingOnlyUsesAdaptiveInsetsWhenEnabledInXml() = withToolbar { host ->
        main {
            val root = android.view.LayoutInflater.from(host.context).inflate(
                dev.oneuiproject.oneui.design.test.R.layout.test_toolbar_top_floating_resize, null)
            val cases = listOf(
                dev.oneuiproject.oneui.design.test.R.id.test_top_resize_default to false,
                dev.oneuiproject.oneui.design.test.R.id.test_top_resize_disabled to false,
                dev.oneuiproject.oneui.design.test.R.id.test_top_resize_enabled to true
            )
            for ((id, resizeEnabled) in cases) {
                val layout = root.findViewById<ToolbarLayout>(id)
                layout.addView(View(host.context), ToolbarLayout.ToolbarLayoutParams(-1, 40).apply {
                    layoutLocation = ToolbarLayout.TOP_FLOATING
                })
                val parent = layout.adpCoordinatorLayout
                val floating = layout.floatingTopLayout
                val defaultStrategy = dev.oneuiproject.oneui.widget.AdaptiveCoordinatorLayout.DEFAULT_SIDE_INSET_STRATEGY
                // Check XML initialization first, then replacing the strategy at runtime.
                for (customInset in listOf<Int?>(null, 40, 80)) {
                    if (customInset != null) layout.setSideInsetStrategy { _, _ -> customInset }
                    for (widthDp in listOf(600, 1000, 600)) {
                        val width = (widthDp * layout.resources.displayMetrics.density).toInt()
                        parent.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY))
                        parent.layout(0, 0, width, 800)
                        val inset = customInset ?: defaultStrategy.getSideInset(layout.context, width)
                        val params = floating.layoutParams as ViewGroup.MarginLayoutParams
                        val expectedWidth = width - params.leftMargin - params.rightMargin -
                            if (resizeEnabled) inset * 2 else 0
                        assertEquals("resizeEnabled=$resizeEnabled, widthDp=$widthDp, inset=$inset",
                            expectedWidth, floating.width)
                        assertEquals(width - inset * 2, layout.mainContainer.width)
                        if (!resizeEnabled) assertEquals(-1, params.width)
                    }
                }
            }
        }
    }

    @Test fun topFloatingFitsMarginsAndStaysCenteredAcrossWidths() = withToolbar { layout ->
        main {
            val content = View(layout.context)
            layout.addView(content, ToolbarLayout.ToolbarLayoutParams(-1, 40).apply {
                layoutLocation = ToolbarLayout.TOP_FLOATING
            })
            val parent = layout.adpCoordinatorLayout
            val floating = layout.floatingTopLayout
            parent.setPadding(10, 0, 10, 0)
            parent.setSideInsetStrategy({ _, width -> if (width >= 800) 100 else 0 }, floating)
            for (direction in listOf(View.LAYOUT_DIRECTION_LTR, View.LAYOUT_DIRECTION_RTL)) {
                parent.layoutDirection = direction
                for (width in listOf(400, 1000, 1200, 400)) {
                    parent.measure(
                        View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY)
                    )
                    parent.layout(0, 0, width, 800)
                    val params = floating.layoutParams as ViewGroup.MarginLayoutParams
                    val inset = if (width >= 800) 100 else 0
                    assertEquals(width - parent.paddingLeft - parent.paddingRight -
                        params.leftMargin - params.rightMargin - inset * 2, floating.measuredWidth)
                    assertEquals(parent.paddingLeft + params.leftMargin + inset, floating.left)
                    assertEquals(width - parent.paddingRight - params.rightMargin - inset, floating.right)
                    assertEquals(floating.width - floating.paddingLeft - floating.paddingRight, content.width)
                }
            }
        }
    }

    @Test fun floatingBackgroundsFollowContainerResizeWithoutStartingAnotherSpring() = withToolbar { layout ->
        main {
            // The XML bottom_floating layout-location value is 4.
            for (location in listOf(ToolbarLayout.TOP_FLOATING, 4)) {
                layout.addView(View(layout.context), ToolbarLayout.ToolbarLayoutParams(-1, 60).apply {
                    layoutLocation = location
                })
            }
            val parent = layout.adpCoordinatorLayout
            val floatingLayouts = listOf(layout.floatingToolbarLayout, layout.floatingTopLayout,
                layout.floatingBottomLayout)
            parent.setSideInsetStrategy({ _, _ -> 0 }, floatingLayouts.toSet())
            for (floating in floatingLayouts) {
                val content = floating.getChildAt(1)
                floating.floatingAware = object : FloatingAware {
                    override fun getReferenceView(type: FloatingAware.PositionType): View? =
                        content.takeIf { type == FloatingAware.PositionType.START_FIRST }
                }
            }

            fun resize(width: Int) {
                parent.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY))
                parent.layout(0, 0, width, 800)
            }

            resize(1200)
            floatingLayouts.forEach { it.showFloatingItemBackground(true, false) }
            parent.viewTreeObserver.dispatchOnPreDraw()
            for (width in listOf(1100, 900, 700, 900, 1100, 1200)) {
                resize(width)
                parent.viewTreeObserver.dispatchOnPreDraw()
                for (floating in floatingLayouts) {
                    val background = floating.projectionView.prjBgStartFirstView
                    assertFalse("${floating.javaClass.simpleName} started a second resize spring",
                        background.anim.isRunning())
                    assertEquals(floating.getChildAt(1).width, background.width)
                    assertFalse(floating.skipAnimation)
                }
            }

            // Resizing content inside a stable container can still animate normally.
            val content = layout.floatingTopLayout.getChildAt(1)
            content.layout(content.left, content.top, content.right - 100, content.bottom)
            layout.floatingTopLayout.startFloatingItemBackgroundRectAnimation(true)
            parent.viewTreeObserver.dispatchOnPreDraw()
            assertTrue(layout.floatingTopLayout.projectionView.prjBgStartFirstView.anim.isRunning())
        }
    }

    @Test fun customTitleAttachesAndCustomSubtitleCanBeCleared() = withToolbar { layout ->
        main {
            assertNull(layout.getCustomTitleView())
            val first = View(layout.context)
            layout.setCustomTitleView(first)
            assertTrue(first.isAttachedToWindow)
            assertSame(first, layout.getCustomTitleView())
            val subtitle = View(layout.context)
            layout.customSubtitleView = subtitle
            assertSame(subtitle, layout.customSubtitleView)
            assertTrue(subtitle.isAttachedToWindow)
            layout.customSubtitleView = null
            assertNull(layout.customSubtitleView)
            assertNull(subtitle.parent)
            (first.parent as ViewGroup).removeView(first)
            assertNull(layout.getCustomTitleView())
        }
    }

    @Test fun imeInsetsApplyBottomPaddingAndClearWhenKeyboardHides() = withToolbar { layout ->
        main {
            layout.applyWindowInsets(WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, 350)).build())
            assertEquals(350, layout.paddingBottom)
            layout.applyWindowInsets(WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.NONE).build())
            assertEquals(0, layout.paddingBottom)
        }
    }

    @Test fun imeInsetAppliedAsPaddingIsNotDispatchedToDescendants() = withToolbar { layout ->
        main {
            var received: WindowInsetsCompat? = null
            val probe = View(layout.context)
            ViewCompat.setOnApplyWindowInsetsListener(probe) { _, insets -> received = insets; insets }
            layout.findViewById<ViewGroup>(R.id.toolbarlayout_coordinator_layout).addView(probe)
            fun insets(ime: Int) = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, 48))
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, ime))
                .setVisible(WindowInsetsCompat.Type.ime(), ime > 0)
                .build()

            layout.applyWindowInsets(insets(350))
            ViewCompat.dispatchApplyWindowInsets(layout, insets(350))
            assertEquals(350, layout.paddingBottom)
            assertEquals(0, received!!.getInsets(WindowInsetsCompat.Type.ime()).bottom)
            assertEquals(0, received!!.systemWindowInsetBottom)

            layout.applyWindowInsets(insets(0))
            ViewCompat.dispatchApplyWindowInsets(layout, insets(0))
            assertEquals(0, layout.paddingBottom)
            assertEquals(48, received!!.systemWindowInsetBottom)
        }
    }

    @Test fun keyboardAnimationKeepsFooterWithIme() = checkKeyboardAnimation(false)

    @Test fun drawerKeyboardAnimationKeepsEditorAndFooterVisible() = checkKeyboardAnimation(true)

    @Test fun keyboardAnimationKeepsHiddenAppBarHidden() = checkKeyboardAnimation(false, true)

    @Test fun drawerKeyboardAnimationKeepsHiddenAppBarHidden() = checkKeyboardAnimation(true, true)

    private fun checkKeyboardAnimation(useDrawer: Boolean, hideAppBar: Boolean = false) = withToolbar(useDrawer) { layout ->
        lateinit var editor: EditText
        lateinit var delegate: FloatingScrollDelegate
        lateinit var scroll: NestedScrollView
        var animatedInset = 0
        var recording = false
        var animationEnded = CountDownLatch(1)
        val gaps = mutableListOf<Int>()
        val editorOverlaps = mutableListOf<Int>()
        val appBarOffsets = mutableListOf<Int>()
        var hiddenAppBarOffset = 0
        val location = IntArray(2)
        val density = layout.resources.displayMetrics.density
        val tolerance = (4 * density).toInt()
        var windowBottom = 0
        var hiddenGap = 0
        val listener = OnPreDrawListener {
            if (recording) {
                appBarOffsets += layout.appBarLayout.top
                val footer = layout.floatingBottomLayout
                footer.getLocationOnScreen(location)
                val visualBottom = location[1] + footer.height - footer.paddingBottom
                gaps += windowBottom - animatedInset - visualBottom
                val footerTop = location[1] + footer.paddingTop
                editor.getLocationOnScreen(location)
                editorOverlaps += location[1] + editor.height - footerTop
            }
            true
        }
        main {
            layout.setTitle("Keyboard regression")
            scroll = NestedScrollView(layout.context)
            val content = LinearLayout(layout.context).apply {
                orientation = LinearLayout.VERTICAL
                // The editor must require scrolling when the keyboard appears.
                // Otherwise automatic adjustPan can be selected without moving the window.
                addView(View(context), LinearLayout.LayoutParams(1, layout.height / 2))
                editor = EditText(context).apply { hint = "Type here" }
                addView(editor, LinearLayout.LayoutParams(-1, (48 * density).toInt()))
            }
            scroll.addView(content)
            layout.addView(scroll, ToolbarLayout.ToolbarLayoutParams(-1, -1))
            delegate = FloatingScrollDelegate(
                object : FloatingScrollDelegate.FloatingScrollHost {
                    override val lifecycle get() = (layout.context as ToolbarLayoutTestActivity).lifecycle
                    override fun getScrollingView() = scroll
                    override fun autoApplyBottomPadding() = true
                },
                object : FloatingScrollDelegate.ToolbarLayoutHost {
                    override fun getLayout() = layout
                }
            )
            delegate.bind()
            layout.addView(Button(layout.context).apply { text = "Footer" },
                ToolbarLayout.ToolbarLayoutParams((160 * density).toInt(), (48 * density).toInt())
                    .apply { layoutLocation = 4 })
            ViewCompat.setWindowInsetsAnimationCallback(editor,
                object : WindowInsetsAnimationCompat.Callback(DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
                    override fun onProgress(insets: WindowInsetsCompat,
                        runningAnimations: MutableList<WindowInsetsAnimationCompat>): WindowInsetsCompat {
                        animatedInset = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
                        recording = runningAnimations.any { it.typeMask and WindowInsetsCompat.Type.ime() != 0 }
                        return insets
                    }

                    override fun onEnd(animation: WindowInsetsAnimationCompat) {
                        if (animation.typeMask and WindowInsetsCompat.Type.ime() != 0) {
                            recording = false
                            animationEnded.countDown()
                        }
                    }
                })
            editor.requestFocus()
        }
        instrumentation.waitForIdleSync()
        // The activity can be laid out before its editor is served by the IME.
        // Wait for input focus and a hidden keyboard before measuring animations.
        val inputReadyDeadline = SystemClock.uptimeMillis() + 5_000
        var inputReady = false
        while (!inputReady && SystemClock.uptimeMillis() < inputReadyDeadline) {
            main {
                inputReady = editor.hasWindowFocus() &&
                    (layout.context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                        .isActive(editor)
            }
            if (!inputReady) SystemClock.sleep(16)
        }
        assertTrue("Editor did not acquire input focus", inputReady)
        main { ViewCompat.getWindowInsetsController(layout)?.hide(WindowInsetsCompat.Type.ime()) }
        val imeHiddenDeadline = SystemClock.uptimeMillis() + 5_000
        var imeHidden = false
        while (!imeHidden && SystemClock.uptimeMillis() < imeHiddenDeadline) {
            main {
                imeHidden = ViewCompat.getRootWindowInsets(layout)
                    ?.isVisible(WindowInsetsCompat.Type.ime()) == false && !layout.isImeAnimationRunning
            }
            if (!imeHidden) SystemClock.sleep(16)
        }
        assertTrue("Keyboard did not hide before the animation check", imeHidden)
        if (hideAppBar) {
            main { layout.appBarLayout.seslSetHide(false, true) }
            instrumentation.waitForIdleSync()
            main {
                assertTrue("App bar did not enter hidden state", layout.appBarLayout.seslIsHided())
                hiddenAppBarOffset = layout.appBarLayout.top
                assertTrue("Hidden and collapsed offsets must differ: hidden=$hiddenAppBarOffset range=${layout.appBarLayout.totalScrollRange}",
                    hiddenAppBarOffset < -layout.appBarLayout.totalScrollRange)
                assertTrue("App bar must be expandable", layout.isExpandable)
            }
        }
        main {
            layout.getLocationOnScreen(location)
            windowBottom = location[1] + layout.height
            val footer = layout.floatingBottomLayout
            footer.getLocationOnScreen(location)
            hiddenGap = windowBottom - (location[1] + footer.height - footer.paddingBottom)
            layout.viewTreeObserver.addOnPreDrawListener(listener)
        }
        try {
            repeat(2) { iteration ->
                val smoothScrolling = iteration == 0
                main { scroll.isSmoothScrollingEnabled = smoothScrolling }
                for (show in listOf(true, false)) {
                    main {
                        gaps.clear()
                        appBarOffsets.clear()
                        editorOverlaps.clear()
                        animationEnded = CountDownLatch(1)
                        if (show) {
                            (layout.context.getSystemService(Context.INPUT_METHOD_SERVICE)
                                as InputMethodManager).showSoftInput(editor, 0)
                        } else {
                            ViewCompat.getWindowInsetsController(layout)
                                ?.hide(WindowInsetsCompat.Type.ime())
                        }
                    }
                    assertTrue("IME animation did not finish (show=$show)",
                        animationEnded.await(5, TimeUnit.SECONDS))
                    instrumentation.waitForIdleSync()
                    main {
                        assertEquals("Smooth-scrolling preference was not restored", smoothScrolling,
                            scroll.isSmoothScrollingEnabled)
                        if (!show) {
                            // Focusing the editor may collapse an expanded header.
                            // Padding must match the final viewport, including its
                            // clipped extent, with no remaining keyboard inset.
                            scroll.getLocationOnScreen(location)
                            val scrollBottom = location[1] + scroll.height
                            layout.getLocationOnScreen(location)
                            val clippedBottom = (scrollBottom - location[1] - layout.height).coerceAtLeast(0)
                            assertEquals("IME padding leaked after dismissal",
                                layout.getBottomOcclusion() + clippedBottom, scroll.paddingBottom)
                        }
                        assertTrue("Expected intermediate IME frames (show=$show)", gaps.size > 1)
                        assertTrue("Footer moved independently of IME (show=$show): $gaps",
                            gaps.all { it in -tolerance..(hiddenGap + tolerance) })
                        if (hideAppBar) {
                            assertEquals("Hidden app bar moved after IME animation", hiddenAppBarOffset,
                                layout.appBarLayout.top)
                            assertTrue("Hidden app bar moved during IME animation: $appBarOffsets",
                                appBarOffsets.all { it == hiddenAppBarOffset })
                        }
                        if (show) {
                            assertTrue("Focused editor was covered by the footer: $editorOverlaps",
                                editorOverlaps.all { it <= tolerance })
                        }
                    }
                }
            }
        } finally {
            main {
                layout.viewTreeObserver.removeOnPreDrawListener(listener)
                delegate.unbind()
                ViewCompat.setWindowInsetsAnimationCallback(editor, null)
                ViewCompat.getWindowInsetsController(layout)?.hide(WindowInsetsCompat.Type.ime())
            }
        }
    }

    @Test fun dialogKeyboardDoesNotMoveActivityFooter() = checkDialogKeyboard(false)

    @Test fun dialogKeyboardDoesNotMoveDrawerFooter() = checkDialogKeyboard(true)

    private fun checkDialogKeyboard(useDrawer: Boolean) = withToolbar(useDrawer) { layout ->
        lateinit var dialog: androidx.appcompat.app.AlertDialog
        lateinit var editor: EditText
        val paddingSamples = mutableListOf<Int>()
        val listener = OnPreDrawListener {
            paddingSamples += layout.paddingBottom
            true
        }
        fun awaitCondition(message: String, condition: () -> Boolean) {
            val deadline = SystemClock.uptimeMillis() + 5_000
            var ready = false
            while (!ready && SystemClock.uptimeMillis() < deadline) {
                main { ready = condition() }
                if (!ready) SystemClock.sleep(16)
            }
            assertTrue(message, ready)
        }
        main {
            layout.addView(Button(layout.context).apply { text = "Footer" },
                ToolbarLayout.ToolbarLayoutParams(500, 140).apply { layoutLocation = 4 })
            layout.viewTreeObserver.addOnPreDrawListener(listener)
            editor = EditText(layout.context).apply { setText("Memo") }
            dialog = androidx.appcompat.app.AlertDialog.Builder(layout.context)
                .setTitle("Memo").setView(editor).setNegativeButton("Cancel", null).create()
            dialog.show()
            editor.requestFocus()
        }
        try {
            repeat(2) { iteration ->
                if (iteration > 0) main { dialog.show(); editor.requestFocus() }
                awaitCondition("Dialog did not gain window focus") { editor.hasWindowFocus() }
                val shown = CountDownLatch(1)
                val hidden = CountDownLatch(1)
                main {
                    ViewCompat.setWindowInsetsAnimationCallback(editor,
                        object : WindowInsetsAnimationCompat.Callback(DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
                            override fun onProgress(insets: WindowInsetsCompat,
                                runningAnimations: MutableList<WindowInsetsAnimationCompat>) = insets
                            override fun onEnd(animation: WindowInsetsAnimationCompat) {
                                if (animation.typeMask and WindowInsetsCompat.Type.ime() != 0) shown.countDown()
                            }
                        })
                    ViewCompat.setWindowInsetsAnimationCallback(layout.floatingBottomLayout,
                        object : WindowInsetsAnimationCompat.Callback(DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
                            override fun onProgress(insets: WindowInsetsCompat,
                                runningAnimations: MutableList<WindowInsetsAnimationCompat>) = insets
                            override fun onEnd(animation: WindowInsetsAnimationCompat) {
                                if (animation.typeMask and WindowInsetsCompat.Type.ime() != 0) hidden.countDown()
                            }
                        })
                    (editor.context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                        .showSoftInput(editor, 0)
                }
                assertTrue("Dialog keyboard did not animate", shown.await(5, TimeUnit.SECONDS))
                main {
                    assertTrue(ViewCompat.getRootWindowInsets(editor)!!.isVisible(WindowInsetsCompat.Type.ime()))
                    dialog.getButton(android.content.DialogInterface.BUTTON_NEGATIVE).performClick()
                }
                assertTrue("Dialog keyboard dismissal did not animate", hidden.await(5, TimeUnit.SECONDS))
                awaitCondition("Activity did not regain window focus") { layout.hasWindowFocus() }
                main {
                    assertTrue("Activity followed another window's IME: $paddingSamples",
                        paddingSamples.isNotEmpty() && paddingSamples.all { it == 0 })
                }
            }
        } finally {
            main {
                dialog.dismiss()
                layout.viewTreeObserver.removeOnPreDrawListener(listener)
                ViewCompat.setWindowInsetsAnimationCallback(layout.floatingBottomLayout, null)
                ViewCompat.setWindowInsetsAnimationCallback(editor, null)
            }
        }
    }

    @Test fun scrollableBindingSupportsReplacementAndRepeatedBinding() = withToolbar { layout ->
        main {
            val recycler = RecyclerView(layout.context)
            val nested = NestedScrollView(layout.context)
            layout.bindScrollable(recycler)
            assertSame(recycler, layout.activeScrollable)
            layout.bindScrollable(nested)
            assertSame(nested, layout.activeScrollable)
            layout.bindScrollable(nested)
            assertSame(nested, layout.activeScrollable)
            layout.bindScrollable(recycler)
            assertSame(recycler, layout.activeScrollable)
        }
    }

    @Test fun nonExpandableToolbarIgnoresExpansionRequests() = withToolbar { layout ->
        main {
            layout.isExpandable = false
            layout.setExpanded(true, false)
            assertFalse(layout.isExpanded)
            layout.setExpanded(false, false)
            assertFalse(layout.isExpanded)
        }
        val appBar = layout.appBarLayout
        // As tall as its collapsed height, status bar inset included, so it rests collapsed rather than hidden.
        awaitMain("A non-expandable bar rests collapsed, as tall as its collapsed height") {
            !layout.isLayoutRequested && appBar.height == appBar.seslGetCollapsedHeight().toInt() &&
                appBar.top == 0 && !appBar.seslIsHided()
        }
        main {
            layout.isExpandable = true
            layout.setExpanded(true, false)
        }
        awaitMain("Expandable again, the bar expands beyond its collapsed height") {
            !layout.isLayoutRequested && layout.isExpanded && appBar.height > appBar.seslGetCollapsedHeight()
        }
    }

    @Test fun searchModeReportsTransitionsAndRestoresToolbarTitles() = withToolbar { layout ->
        main {
            val toggles = mutableListOf<Boolean>()
            val queries = mutableListOf<String>()
            layout.setTitle("Original")
            layout.startSearchMode(object : ToolbarLayout.SearchModeListener {
                override fun onSearchModeToggle(searchView: SearchView, isActive: Boolean) { toggles.add(isActive) }
                override fun onQueryTextChange(newText: String): Boolean { queries.add(newText); return false }
                override fun onQueryTextSubmit(query: String) = false
            }, predictiveBackEnabled = false)
            assertTrue(layout.isSearchMode)
            assertEquals(View.GONE, layout.toolbar.visibility)
            layout.searchView!!.setQuery("sample", false)
            assertTrue(queries.contains("sample"))
            val queryCalls = queries.size
            layout.endSearchMode()
            assertFalse(layout.isSearchMode)
            assertEquals(View.VISIBLE, layout.toolbar.visibility)
            assertEquals("Original", layout.toolbar.title.toString())
            assertEquals(listOf(true, false), toggles)
            assertEquals("Clearing on exit must not notify the old query listener", queryCalls, queries.size)
            layout.endSearchMode()
            assertEquals(listOf(true, false), toggles)
        }
    }

    private fun addTopFloatingBar(layout: ToolbarLayout) = main {
        layout.addView(View(layout.context), ToolbarLayout.ToolbarLayoutParams(-1, 126).apply {
            layoutLocation = ToolbarLayout.TOP_FLOATING
        })
    }

    /** SESL shows the bar's background only while the app bar is hidden: without it the scrolled list shows through. */
    private fun assertTopFloatingBackgroundShown(layout: ToolbarLayout) = main {
        assertEquals("The top floating bar lost its background over the scrolled list",
            1f, layout.floatingTopLayout.projectionView.alpha)
    }

    private fun awaitToolbarPillShown(layout: ToolbarLayout, type: FloatingAware.PositionType, message: String) =
        awaitMain(message) {
            val projection = layout.floatingToolbarLayout.projectionView
            val pill = projection.getBackgroundView(type)
            projection.alpha == 1f && pill.alpha == 1f && pill.width > 0
        }

    @Test fun searchModeKeepsAHiddenAppBarHidden() = withToolbar { layout ->
        addTopFloatingBar(layout)
        main {
            layout.toolbar.menu.add("Search").setIcon(android.R.drawable.ic_menu_search)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
        }
        hideOverScrolledList(layout)
        awaitMain("The top floating bar's background did not show") { layout.floatingTopLayout.projectionView.alpha == 1f }

        main { layout.startSearchMode(noOpSearchListener, predictiveBackEnabled = false) }
        assertAppBarStaysHidden(layout)
        assertTopFloatingBackgroundShown(layout)
        awaitToolbarPillShown(layout, FloatingAware.PositionType.START_FIRST, "The search back button has no background over the scrolled list")

        main { layout.endSearchMode() }
        assertAppBarStaysHidden(layout)
        assertTopFloatingBackgroundShown(layout)
        awaitToolbarPillShown(layout, FloatingAware.PositionType.END_FIRST, "The menu lost its background after search")
    }

    @Test fun searchModeCollapsesAnExpandedAppBar() = withToolbar { layout ->
        org.junit.Assume.assumeTrue(layout.resources.configuration.orientation ==
            android.content.res.Configuration.ORIENTATION_PORTRAIT)
        main { layout.setExpanded(true, false) }
        awaitMain("App bar did not expand") { layout.isExpanded }

        main { layout.startSearchMode(noOpSearchListener, predictiveBackEnabled = false) }
        awaitMain("Search mode did not collapse the app bar") {
            layout.appBarLayout.seslGetCurrentAppBarState() == AppBarLayout.SESL_STATE_COLLAPSED
        }
        main { layout.endSearchMode() }
    }

    @Test fun searchResultsThatFitBringAHiddenAppBarBack() = withToolbar { layout ->
        val recycler = hideOverScrolledList(layout)
        main { layout.startSearchMode(noOpSearchListener, predictiveBackEnabled = false) }
        assertAppBarStaysHidden(layout)

        main { recycler.adapter = rowsAdapter(1) }
        awaitMain("The app bar stayed hidden over results that fit") {
            layout.appBarLayout.seslGetCurrentAppBarState() == AppBarLayout.SESL_STATE_COLLAPSED
        }
        main { layout.endSearchMode() }
    }

    @Test fun homeSearchViewTransitionsThroughSearchMode() = withToolbar { layout ->
        main {
            val listener = object : ToolbarLayout.SearchModeListener {
                override fun onSearchModeToggle(searchView: SearchView, isActive: Boolean) = Unit
                override fun onQueryTextChange(newText: String) = false
                override fun onQueryTextSubmit(query: String) = false
            }

            layout.showHomeSearchView(listener, predictiveBackEnabled = false)
            assertEquals(View.VISIBLE, layout.homeSearchView?.visibility)

            layout.startSearchMode(listener, predictiveBackEnabled = false)
            assertEquals(View.GONE, layout.homeSearchView?.visibility)
            assertEquals(View.VISIBLE, layout.searchView?.visibility)

            layout.endSearchMode()
            assertEquals(View.GONE, layout.searchView?.visibility)
            assertEquals(View.VISIBLE, layout.homeSearchView?.visibility)
        }
    }

    private val noOpSearchListener = object : ToolbarLayout.SearchModeListener {
        override fun onSearchModeToggle(searchView: SearchView, isActive: Boolean) = Unit
        override fun onQueryTextChange(newText: String) = false
        override fun onQueryTextSubmit(query: String) = false
    }

    @Test fun homeSearchViewMorphsIntoSearchViewAndBack() = withToolbar { layout ->
        org.junit.Assume.assumeTrue(layout.context.areAnimatorsEnabledCompat())
        main { layout.showHomeSearchView(noOpSearchListener, predictiveBackEnabled = false) }
        instrumentation.waitForIdleSync()

        var pillWidth = 0
        var fullWidth = 0
        main {
            val homeSearch = requireNotNull(layout.homeSearchView)
            pillWidth = homeSearch.layoutParams.width
            fullWidth = layout.searchContentFullWidth
            assertEquals(pillWidth, homeSearch.width)
            assertTrue(fullWidth > pillWidth)
            val searchContentWidth = with(layout.floatingBottomLayoutSearch) { width - paddingLeft - paddingRight }
            assertEquals(
                minOf(layout.resources.getDimensionPixelSize(R.dimen.oui_des_home_search_view_width), searchContentWidth),
                pillWidth
            )

            layout.startSearchMode(noOpSearchListener, predictiveBackEnabled = false)
            assertTrue(layout.isSearchMode)
            // Both views fill the springing content while they cross-fade.
            assertEquals(View.VISIBLE, homeSearch.visibility)
            assertEquals(View.VISIBLE, layout.searchView?.visibility)
            assertTrue("The SearchView must take focus as the morph starts", layout.searchView!!.hasFocus())
        }
        var widestMorph = 0
        awaitMain("The pill did not morph into the SearchView") {
            val content = layout.searchView!!.parent as View
            if (layout.homeSearchView!!.isVisible) widestMorph = maxOf(widestMorph, content.width)
            layout.homeSearchView?.visibility == View.GONE
        }
        instrumentation.waitForIdleSync()
        main {
            val homeSearch = requireNotNull(layout.homeSearchView)
            val searchView = requireNotNull(layout.searchView)
            assertTrue("The content did not grow ($widestMorph <= $pillWidth)", widestMorph > pillWidth)
            assertEquals(pillWidth, homeSearch.layoutParams.width)
            assertEquals(1f, homeSearch.alpha, 0f)
            assertEquals(1f, searchView.alpha, 0f)
            // SESL insets the bottom search plate; the SearchView overhangs the content by that inset.
            val margins = searchView.layoutParams as ViewGroup.MarginLayoutParams
            assertEquals(fullWidth, searchView.getBlurTargetView()!!.width)
            assertEquals(fullWidth - margins.leftMargin - margins.rightMargin, searchView.width)
            assertEquals(searchView.width, searchView.maxWidth)
            assertEquals(ViewGroup.LayoutParams.WRAP_CONTENT, (searchView.parent as View).layoutParams.width)

            layout.endSearchMode()
            assertFalse(layout.isSearchMode)
            // The SearchView starts the shrink alone; the pill takes over before it settles.
            assertEquals(View.VISIBLE, searchView.visibility)
            assertEquals(View.GONE, homeSearch.visibility)
            assertFalse("Ending search must clear focus as the morph starts", searchView.hasFocus())
            assertEquals("The search icon must stay hidden once focus clears", View.GONE,
                searchView.findViewById<View>(androidx.appcompat.R.id.search_mag_icon).visibility)
        }
        var narrowestMorph = Int.MAX_VALUE
        var swappedBeforeSettling = false
        awaitMain("The SearchView did not morph back into the pill") {
            val content = layout.searchView!!.parent as View
            val settled = content.layoutParams.width == ViewGroup.LayoutParams.WRAP_CONTENT
            if (!settled) narrowestMorph = minOf(narrowestMorph, content.width)
            if (!settled && !layout.searchView!!.isVisible && layout.homeSearchView!!.isVisible) {
                swappedBeforeSettling = true
            }
            layout.searchView?.visibility == View.GONE && settled
        }
        instrumentation.waitForIdleSync()
        main {
            val searchView = requireNotNull(layout.searchView)
            val homeSearch = requireNotNull(layout.homeSearchView)
            assertTrue("The content did not shrink ($narrowestMorph >= $fullWidth)", narrowestMorph < fullWidth)
            assertTrue("The pill must take over before the spring settles", swappedBeforeSettling)
            assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, searchView.layoutParams.width)
            assertEquals(1f, searchView.alpha, 0f)
            assertEquals(View.VISIBLE, homeSearch.visibility)
            assertEquals(1f, homeSearch.alpha, 0f)
            assertEquals(pillWidth, homeSearch.width)
            assertEquals(ViewGroup.LayoutParams.WRAP_CONTENT, (searchView.parent as View).layoutParams.width)
        }
        main {
            val content = layout.searchView!!.parent as View
            assertFalse("The pill and the SearchView draw their own backgrounds",
                layout.floatingBottomLayoutSearch.showBackgroundAtFirst)
            assertNotNull(layout.homeSearchView!!.background)
            assertEquals(layout.homeSearchView!!.width, content.width)
        }
    }

    @Test fun homeSearchWidthTransitionsSettleWhenInterrupted() = withToolbar { layout ->
        org.junit.Assume.assumeTrue(layout.context.areAnimatorsEnabledCompat())
        main { layout.showHomeSearchView(noOpSearchListener, predictiveBackEnabled = false) }
        instrumentation.waitForIdleSync()
        var pillWidth = 0
        main {
            pillWidth = layout.homeSearchView!!.layoutParams.width
            layout.startSearchMode(noOpSearchListener, predictiveBackEnabled = false)
        }

        // Ending search mid-morph turns the content back into the pill.
        SystemClock.sleep(80)
        main { layout.endSearchMode() }
        SystemClock.sleep(400)
        instrumentation.waitForIdleSync()
        main {
            assertEquals(View.VISIBLE, layout.homeSearchView?.visibility)
            assertEquals(View.GONE, layout.searchView?.visibility)
            assertEquals(pillWidth, layout.homeSearchView!!.layoutParams.width)
            assertEquals(pillWidth, layout.homeSearchView!!.width)
            assertEquals(1f, layout.homeSearchView!!.alpha, 0f)
        }

        // Action mode started mid-morph settles it, then hides the pill as before.
        main { layout.startSearchMode(noOpSearchListener, predictiveBackEnabled = false) }
        awaitMain("The SearchView was not shown") { layout.searchView?.visibility == View.VISIBLE }
        instrumentation.waitForIdleSync()
        main {
            layout.endSearchMode()
            layout.startActionMode(countingActionModeListener)
            assertEquals(View.GONE, layout.searchView?.visibility)
            assertEquals(View.GONE, layout.homeSearchView?.visibility)
            assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, layout.searchView!!.layoutParams.width)
            assertEquals(ViewGroup.LayoutParams.WRAP_CONTENT,
                (layout.searchView!!.parent as View).layoutParams.width)
            layout.endActionMode()
            assertEquals(View.VISIBLE, layout.homeSearchView?.visibility)
        }
        instrumentation.waitForIdleSync()

        // Hiding the pill mid-morph leaves both hidden.
        main { layout.startSearchMode(noOpSearchListener, predictiveBackEnabled = false) }
        awaitMain("The SearchView was not shown") { layout.searchView?.visibility == View.VISIBLE }
        instrumentation.waitForIdleSync()
        main {
            layout.endSearchMode()
            layout.hideHomeSearchView()
            assertEquals(View.GONE, layout.searchView?.visibility)
            assertEquals(View.GONE, layout.homeSearchView?.visibility)
            assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, layout.searchView!!.layoutParams.width)
            assertEquals(1f, layout.homeSearchView!!.alpha, 0f)
        }
    }

    @Test fun searchViewStyleAiAppliesAndRestores() = withToolbar { layout ->
        fun SearchView.plateIsTransparent() =
            (getBlurTargetView()!!.background as? android.graphics.drawable.ColorDrawable)
                ?.color == android.graphics.Color.TRANSPARENT

        main {
            layout.startSearchMode(noOpSearchListener, predictiveBackEnabled = false,
                searchViewStyle = ToolbarLayout.SearchViewStyle.AI)
            layout.searchView!!.queryHint = "Search"
        }
        instrumentation.waitForIdleSync()
        main {
            val searchView = layout.searchView!!
            val hintPaint = searchView.seslGetAutoCompleteView().paint
            assertTrue("The AI style shows its glow through the plate", searchView.plateIsTransparent())
            assertNotNull("The AI style colors the hint with a gradient", hintPaint.shader)
            searchView.setQuery("abc", false)
            assertNull("Typed text is not colored by the hint gradient", hintPaint.shader)
            searchView.setQuery("", false)
            assertNotNull(hintPaint.shader)

            layout.endSearchMode()
            layout.startSearchMode(noOpSearchListener, predictiveBackEnabled = false)
            assertFalse("The default style restores the SESL plate", searchView.plateIsTransparent())
            assertNull(hintPaint.shader)
            layout.endSearchMode()

            // The pill replays its search view style.
            layout.showHomeSearchView(noOpSearchListener, predictiveBackEnabled = false,
                searchViewStyle = ToolbarLayout.SearchViewStyle.AI)
            layout.homeSearchView!!.performClick()
            assertTrue(searchView.plateIsTransparent())
            layout.endSearchMode()
        }
    }

    @Test fun homeSearchViewRepairsStaleBottomPositionAndInterruptedFade() = withToolbar { layout ->
        val listener = object : ToolbarLayout.SearchModeListener {
            override fun onSearchModeToggle(searchView: SearchView, isActive: Boolean) = Unit
            override fun onQueryTextChange(newText: String) = false
            override fun onQueryTextSubmit(query: String) = false
        }
        var staleBottomMargin = 0

        main {
            layout.showHomeSearchView(listener, predictiveBackEnabled = false)
        }
        instrumentation.waitForIdleSync()

        main {
            layout.hideHomeSearchView()
            val floatingSearch = layout.floatingBottomLayoutSearch
            val params = floatingSearch.layoutParams as ViewGroup.MarginLayoutParams
            staleBottomMargin = -layout.height
            params.bottomMargin = staleBottomMargin
            floatingSearch.layoutParams = params

            // Reproduce an interrupted delayed fade before the page resumes.
            layout.showHomeSearchView(listener, predictiveBackEnabled = false)
            layout.startSearchMode(listener, predictiveBackEnabled = false)
            layout.endSearchMode()
            layout.hideHomeSearchView()
            layout.showHomeSearchView(listener, predictiveBackEnabled = false)

            assertEquals(1f, layout.homeSearchView?.alpha ?: 0f, 0f)
            assertNotEquals(
                staleBottomMargin,
                (floatingSearch.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin
            )
        }
        instrumentation.waitForIdleSync()

        main {
            val homeSearch = requireNotNull(layout.homeSearchView)
            val rootBounds = Rect()
            val homeBounds = Rect()
            assertTrue(layout.getGlobalVisibleRect(rootBounds))
            assertTrue(homeSearch.getGlobalVisibleRect(homeBounds))
            assertEquals(View.VISIBLE, homeSearch.visibility)
            assertEquals(homeSearch.height, homeBounds.height())
            assertTrue(homeBounds.top >= rootBounds.top)
            assertTrue(homeBounds.bottom <= rootBounds.bottom)
        }
    }

    @Test fun predictiveBackDoesNotScaleFloatingSearchContainer() = withToolbar { layout ->
        val listener = object : ToolbarLayout.SearchModeListener {
            override fun onSearchModeToggle(searchView: SearchView, isActive: Boolean) = Unit
            override fun onQueryTextChange(newText: String) = false
            override fun onQueryTextSubmit(query: String) = false
        }

        main {
            layout.showHomeSearchView(listener, predictiveBackEnabled = true)
            layout.startSearchMode(listener, predictiveBackEnabled = true)
            layout.backHandler.startBackProgress(
                androidx.activity.BackEventCompat(0f, 100f, 0f, 0)
            )
            layout.backHandler.updateBackProgress(
                androidx.activity.BackEventCompat(0f, 100f, 0.5f, 0)
            )

            val floatingSearch = layout.floatingBottomLayoutSearch
            assertEquals(1f, floatingSearch.scaleX, 0f)
            assertTrue(floatingSearch.getChildAt(1).scaleX < 1f)

            layout.backHandler.handleBackInvoked()
            assertEquals(View.GONE, layout.searchView?.visibility)
            assertEquals(View.VISIBLE, layout.homeSearchView?.visibility)
        }

        SystemClock.sleep(1_000)
        main {
            val floatingSearch = layout.floatingBottomLayoutSearch
            assertEquals(1f, floatingSearch.scaleX, 0f)
            assertEquals(1f, floatingSearch.getChildAt(1).scaleX, 0.001f)
            assertEquals(layout.homeSearchView?.width, floatingSearch.getChildAt(1).width)
        }
    }

    @Test fun bottomOcclusionTracksNavigationInsetsAndDeduplicatesNotifications() = withToolbar { layout ->
        main {
            val values = mutableListOf<Int>()
            val listener = ToolbarLayout.OnBottomOcclusionChangedListener { occlusion, nav, _ ->
                assertTrue(occlusion >= nav)
                values.add(occlusion)
            }
            layout.addOnBottomOcclusionChangedListener(listener = listener)
            assertEquals(1, values.size)
            layout.addOnBottomOcclusionChangedListener(listener = listener)
            assertEquals(1, values.size)
            // Larger than the physical navigation bar on the test device.
            layout.onApplyWindowInsets(layout, navigationInsets(300))
            assertEquals(300, layout.getBottomOcclusion())
            assertEquals(300, values.last())
            val count = values.size
            layout.onApplyWindowInsets(layout, navigationInsets(300))
            assertEquals(count, values.size)
            layout.removeOnBottomOcclusionChangedListener(listener)
            layout.onApplyWindowInsets(layout, navigationInsets(400))
            assertEquals(count, values.size)
        }
    }

    @Test fun bottomListenerStopsAtLifecycleDestruction() = withToolbar { layout ->
        main {
            val owner = Owner()
            var calls = 0
            val listener = ToolbarLayout.OnBottomOcclusionChangedListener { _, _, _ -> calls++ }
            layout.addOnBottomOcclusionChangedListener(owner, listener)
            assertEquals(1, calls)
            owner.lifecycle.currentState = Lifecycle.State.DESTROYED
            layout.onApplyWindowInsets(layout, navigationInsets(400))
            assertEquals(1, calls)
            layout.addOnBottomOcclusionChangedListener(owner, listener)
            assertEquals(1, calls)
        }
    }

    /**
     * Regression: pause→resume without view recreation. unbind() restores native
     * padding and removes the occlusion observer, but leaves activeScrollable bound.
     * The onStart bind skips setupBinding (not resumed yet) and the onResume bind
     * must still re-register the observer so the last occlusion is replayed and
     * host-applied bottom padding is restored.
     */
    @Test fun pauseResumeRebindsOcclusionObserverAndRestoresPadding() = withToolbar { layout ->
        val activity = layout.context as ToolbarLayoutTestActivity
        lateinit var recycler: RecyclerView
        lateinit var delegate: FloatingScrollDelegate
        var sizeAfterUnbind = 0

        val host = OcclusionHostFragment()
        val occlusions = host.occlusions

        main {
            recycler = RecyclerView(layout.context)
            host.scroll = recycler
            layout.addView(recycler, ToolbarLayout.ToolbarLayoutParams(-1, -1))
            activity.supportFragmentManager.beginTransaction().add(host, "occlusion-host").commitNow()
            delegate = FloatingScrollDelegate(
                host,
                object : FloatingScrollDelegate.ToolbarLayoutHost {
                    override fun getLayout() = layout
                }
            )
            layout.onApplyWindowInsets(layout, navigationInsets(300))
            delegate.bind()
        }
        instrumentation.waitForIdleSync()

        main {
            assertTrue("Initial bind did not deliver occlusion",
                occlusions.isNotEmpty() && occlusions.last() == 300)
            assertEquals(300, recycler.paddingBottom)

            // onPause: fragment leaves resumed state, delegate unbinds.
            activity.supportFragmentManager.beginTransaction()
                .setMaxLifecycle(host, Lifecycle.State.STARTED).commitNow()
            delegate.unbind()
            assertEquals("unbind must restore native padding", 0, recycler.paddingBottom)

            // onStart: bind runs while not resumed; setupBinding is skipped, so the
            // unregistered observer must not receive anything.
            sizeAfterUnbind = occlusions.size
            delegate.bind()
            assertEquals("No occlusion callback expected while started-only",
                sizeAfterUnbind, occlusions.size)

            // onResume: bind must re-register the observer and replay the occlusion.
            activity.supportFragmentManager.beginTransaction()
                .setMaxLifecycle(host, Lifecycle.State.RESUMED).commitNow()
            delegate.bind()
        }
        instrumentation.waitForIdleSync()

        main {
            assertTrue("Observer was not re-registered on resume; occlusion never replayed",
                occlusions.size > sizeAfterUnbind && occlusions.last() == 300)
            assertEquals("Bottom padding not restored after resume", 300, recycler.paddingBottom)
            delegate.unbind()
        }
    }

    @Test fun removingOffsetListenerReleasesObserverAndAllowsRegistrationAgain() = withToolbar { layout ->
        main {
            val owner = Owner()
            val baseline = owner.lifecycle.observerCount
            var calls = 0
            val listener = ToolbarLayout.OnAppBarOffsetChangedListener { _, _, ratio ->
                assertTrue(ratio.isFinite())
                calls++
            }
            layout.addOnAppBarOffsetChangedListener(owner, listener)
            layout.addOnAppBarOffsetChangedListener(owner, listener)
            assertEquals(1, calls)
            assertEquals(baseline + 1, owner.lifecycle.observerCount)
            layout.removeOnAppBarOffsetChangedListener(listener)
            assertEquals(baseline, owner.lifecycle.observerCount)
            layout.addOnAppBarOffsetChangedListener(owner, listener)
            assertEquals(2, calls)
            owner.lifecycle.currentState = Lifecycle.State.DESTROYED
            layout.addOnAppBarOffsetChangedListener(owner, listener)
            assertEquals(2, calls)
        }
    }

    private class FloatingFooter(context: android.content.Context) : View(context), FloatingAware {
        override fun getReferenceView(type: FloatingAware.PositionType): View? =
            takeIf { type == FloatingAware.PositionType.START_FIRST }
    }

    @Test fun footerRestsVisualGapAboveHomeSearchView() = withToolbar { layout ->
        main {
            layout.addView(FloatingFooter(layout.context), ToolbarLayout.ToolbarLayoutParams(240, 60).apply {
                layoutLocation = 4 // bottom_floating
            })
            layout.showHomeSearchView(noOpSearchListener, predictiveBackEnabled = false)
        }
        val visualGap = (8 * layout.resources.displayMetrics.density).toInt()
        var gap = 0
        awaitMain("The footer must rest ${visualGap}px above the pill") {
            val footer = layout.floatingBottomLayout
            val search = layout.floatingBottomLayoutSearch
            gap = (search.top + search.paddingTop) - (footer.bottom - footer.paddingBottom)
            footer.isLaidOut && search.isLaidOut && gap == visualGap
        }
        // Stays there; the elevation padding of either bar is not part of the gap.
        instrumentation.waitForIdleSync()
        main {
            val footer = layout.floatingBottomLayout
            val search = layout.floatingBottomLayoutSearch
            assertEquals(visualGap, (search.top + search.paddingTop) - (footer.bottom - footer.paddingBottom))
        }
    }

    /**
     * A fill-width footer child counts only while it isn't GONE. A hidden one used to stretch the
     * footer, so a screen's button pill sat in a full-width floating background.
     */
    @Test fun goneFillWidthFooterChildDoesNotStretchFooter() = withToolbar { layout ->
        lateinit var bar: View
        main {
            layout.addView(Button(layout.context).apply { text = "New" },
                ToolbarLayout.ToolbarLayoutParams(240, 60).apply { layoutLocation = 4 }) // bottom_floating
            bar = View(layout.context).apply { visibility = View.GONE }
            layout.addView(bar, ToolbarLayout.ToolbarLayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 60).apply {
                layoutLocation = 4
                fillFloatingWidth = true
            })
        }
        val footer = layout.floatingBottomLayout.findViewById<FrameLayout>(R.id.tbl_footer_parent)
        val full = { layout.floatingBottomLayout.run { width - paddingLeft - paddingRight } }
        awaitMain("A gone fill-width child must leave the footer wrapping its button") {
            footer.isLaidOut && !footer.isLayoutRequested && footer.width in 1 until full()
        }
        main { assertEquals(ViewGroup.LayoutParams.WRAP_CONTENT, footer.layoutParams.width) }

        // Shown, it fills the footer in the frame that first draws it, not a frame later.
        var firstDrawWidth = -1
        main {
            layout.viewTreeObserver.addOnPreDrawListener(object : OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    firstDrawWidth = footer.width
                    layout.viewTreeObserver.removeOnPreDrawListener(this)
                    return true
                }
            })
            bar.visibility = View.VISIBLE
        }
        awaitMain("The footer must be drawn after showing the fill-width child") { firstDrawWidth >= 0 }
        main { assertEquals(full(), firstDrawWidth) }

        main { bar.visibility = View.GONE }
        awaitMain("Gone again, the footer must wrap its button again") {
            !footer.isLayoutRequested && footer.width in 1 until full()
        }
    }

    /** A fill-width footer child that goes GONE after it was added lets the footer wrap, from the next frame on. */
    @Test fun fillWidthFooterChildGoingGoneLetsFooterWrap() = withToolbar { layout ->
        lateinit var bar: View
        main {
            layout.addView(Button(layout.context).apply { text = "New" },
                ToolbarLayout.ToolbarLayoutParams(240, 60).apply { layoutLocation = 4 }) // bottom_floating
            bar = View(layout.context)
            layout.addView(bar, ToolbarLayout.ToolbarLayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 60).apply {
                layoutLocation = 4
                fillFloatingWidth = true
            })
        }
        val footer = layout.floatingBottomLayout.findViewById<FrameLayout>(R.id.tbl_footer_parent)
        val full = { layout.floatingBottomLayout.run { width - paddingLeft - paddingRight } }
        awaitMain("A shown fill-width child must fill the footer") {
            footer.isLaidOut && !footer.isLayoutRequested && footer.width == full()
        }

        var firstDrawWidth = -1
        main {
            layout.viewTreeObserver.addOnPreDrawListener(object : OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    firstDrawWidth = footer.width
                    layout.viewTreeObserver.removeOnPreDrawListener(this)
                    return true
                }
            })
            bar.visibility = View.GONE
        }
        awaitMain("The footer must be drawn after hiding the fill-width child") { firstDrawWidth >= 0 }
        main {
            assertTrue("Footer still ${footer.width}px of ${full()}px with only its button", firstDrawWidth in 1 until full())
            assertEquals(ViewGroup.LayoutParams.WRAP_CONTENT, footer.layoutParams.width)
        }
    }

    private fun assertActionModeBackgroundWithCustomFooter(layout: ToolbarLayout) {
        val floating = layout.floatingBottomLayout
        lateinit var footer: FloatingFooter
        main {
            footer = FloatingFooter(layout.context)
            layout.addView(footer, ToolbarLayout.ToolbarLayoutParams(240, 60).apply {
                layoutLocation = 4 // bottom_floating
            })
        }
        instrumentation.waitForIdleSync()
        val listener = object : ToolbarLayout.ActionModeListener {
            override fun onInflateActionMenu(menu: Menu, menuInflater: MenuInflater) {
                menu.add("Delete")
                menu.add("Share")
            }
            override fun onEndActionMode() = Unit
            override fun onMenuItemClicked(item: MenuItem) = false
            override fun onSelectAll(isChecked: Boolean) = Unit
            override fun getActionModeMenuBehavior() = ToolbarLayout.ActionModeMenuBehavior.BOTTOM_BAR
        }
        repeat(2) {
            main {
                assertSame(footer, floating.floatingAware)
                layout.startActionMode(listener)
                layout.updateAllSelector(2, true)
            }
            instrumentation.waitForIdleSync()
            assertTrue("Action-mode background must be shown", awaitBottomBackground(floating, true))
            main {
                val reference = floating.floatingAware?.getReferenceView(FloatingAware.PositionType.START_FIRST)
                assertSame("Action mode must use the bottom container's content", floating.getChildAt(1), reference)
                assertTrue(layout.findViewById<View>(R.id.oui_des_view_action_mode_bar).isShown)
                floating.startFloatingItemBackgroundRectAnimation(false)
                val bounds = floating.projectionView.prjBgStartFirstView.lastFinalRect
                assertFalse("Action-mode background must have drawable bounds", bounds.isEmpty)
                assertEquals(reference!!.width, bounds.width())
                assertEquals(reference.height, bounds.height())
                layout.endActionMode()
            }
            instrumentation.waitForIdleSync()
            main {
                assertSame("Custom footer must regain its provider", footer, floating.floatingAware)
                assertTrue(footer.isShown)
                floating.startFloatingItemBackgroundRectAnimation(false)
                val bounds = floating.projectionView.prjBgStartFirstView.lastFinalRect
                assertEquals(footer.width, bounds.width())
                assertEquals(footer.height, bounds.height())
            }
        }
    }

    /** An action mode whose bar holds [labels] as actions (shown as slots) and one item under More. */
    private fun barActionMode(vararg labels: String) = object : ToolbarLayout.ActionModeListener {
        override fun onInflateActionMenu(menu: Menu, menuInflater: MenuInflater) {
            labels.forEachIndexed { i, label ->
                menu.add(0, i + 1, i, label).setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
            }
            menu.add(0, labels.size + 1, labels.size, "Rename")
        }
        override fun onEndActionMode() = Unit
        override fun onMenuItemClicked(item: MenuItem) = false
        override fun onSelectAll(isChecked: Boolean) = Unit
        override fun getActionModeMenuBehavior() = ToolbarLayout.ActionModeMenuBehavior.BOTTOM_BAR
    }

    private fun ToolbarLayout.setWidthDp(dp: Int) {
        layoutParams = layoutParams.apply { width = (dp * resources.displayMetrics.density).toInt() }
    }

    private fun ToolbarLayout.actionBar() = findViewById<BottomNavigationView>(R.id.oui_des_view_action_mode_bar)

    /** The bar's slots: its actions and More. */
    private fun BottomNavigationView.slots() = menuViewGroup.children.count { it.isVisible }

    private fun BottomNavigationView.underMore(title: String) =
        seslGetOverflowMenu()?.let { more -> (0 until more.size()).any { more.getItem(it).title == title } } == true

    /**
     * A Galaxy Z Fold5's cover screen (344dp) cut "Change date" in four slots (2026-12-02). A cut label costs the bar
     * a slot, down to three; SESL moves the last action under More.
     */
    @Test fun actionModeBarDropsASlotWhileALabelIsCut() = withToolbar { layout ->
        main {
            layout.setWidthDp(260)
            layout.startActionMode(barActionMode("Copy", "Change date", "Delete"))
            layout.updateAllSelector(1, true)
        }
        awaitMain("The bar kept a cut label in four slots") { layout.actionBar().run { isShown && slots() == 3 } }
        instrumentation.waitForIdleSync()
        main {
            val bar = layout.actionBar()
            assertEquals(3, bar.slots())
            assertTrue("Delete must be under More", bar.underMore("Delete"))
            assertTrue(bar.underMore("Rename"))
            layout.endActionMode()
        }
    }

    @Test fun actionModeBarNeverDropsBelowThreeSlots() = withToolbar { layout ->
        main {
            layout.setWidthDp(260)
            layout.startActionMode(barActionMode(
                "Change the date of every selected item", "Copy every selected item", "Delete every selected item"
            ))
            layout.updateAllSelector(1, true)
        }
        awaitMain("The bar didn't drop to three slots") { layout.actionBar().run { isShown && slots() == 3 } }
        instrumentation.waitForIdleSync()
        main {
            assertEquals(3, layout.actionBar().slots())
            layout.endActionMode()
        }
    }

    @Test fun actionModeBarKeepsItsSlotsWhenLabelsFit() = withToolbar { layout ->
        main {
            layout.setWidthDp(260)
            layout.startActionMode(barActionMode("A", "B", "C"))
            layout.updateAllSelector(1, true)
        }
        awaitMain("The bar didn't show") { layout.actionBar().run { isShown && slots() > 0 } }
        instrumentation.waitForIdleSync()
        main {
            assertEquals(4, layout.actionBar().slots())
            layout.endActionMode()
        }
    }

    /** An unfold, or a wider pop-up or split, gives the slots back. */
    @Test fun actionModeBarGetsItsSlotsBackWhenWider() = withToolbar { layout ->
        main {
            layout.setWidthDp(260)
            layout.startActionMode(barActionMode("Copy", "Change date", "Delete"))
            layout.updateAllSelector(1, true)
        }
        awaitMain("The bar kept a cut label in four slots") { layout.actionBar().run { isShown && slots() == 3 } }
        main { layout.setWidthDp(700) }
        awaitMain("The wider bar didn't get its slots back") { layout.actionBar().run { isShown && slots() == 4 } }
        main {
            assertFalse(layout.actionBar().underMore("Delete"))
            layout.endActionMode()
        }
    }

    /** Each action mode starts from the bar's own count: another screen's labels may fit. */
    @Test fun actionModeBarStartsFromItsOwnCountInANewActionMode() = withToolbar { layout ->
        main {
            layout.setWidthDp(260)
            layout.startActionMode(barActionMode("Copy", "Change date", "Delete"))
            layout.updateAllSelector(1, true)
        }
        awaitMain("The bar kept a cut label in four slots") { layout.actionBar().run { isShown && slots() == 3 } }
        main { layout.endActionMode() }
        instrumentation.waitForIdleSync()
        main {
            layout.startActionMode(barActionMode("A", "B", "C"))
            layout.updateAllSelector(1, true)
        }
        awaitMain("A new action mode kept the last one's count") {
            layout.actionBar().run { isShown && slots() == 4 }
        }
        main { layout.endActionMode() }
    }

    @Test fun actionModeBackgroundUsesContainerAndRestoresCustomFooter() = withToolbar {
        assertActionModeBackgroundWithCustomFooter(it)
    }

    @Test fun actionModeBackgroundUsesContainerWhenFooterBackgroundDisabled() = withToolbarNoBg {
        assertActionModeBackgroundWithCustomFooter(it)
    }

    /** SESL sends the floating background callbacks mid-layout, e.g. when a resized window is recreated. */
    @Test fun actionModeCheckboxStaysCenteredWhenPillLabelsSwapDuringLayout() = withToolbar { layout ->
        val listener = object : ToolbarLayout.ActionModeListener {
            override fun onInflateActionMenu(menu: Menu, menuInflater: MenuInflater) = Unit
            override fun onEndActionMode() = Unit
            override fun onMenuItemClicked(item: MenuItem) = false
            override fun onSelectAll(isChecked: Boolean) = Unit
        }
        lateinit var toolbar: View
        lateinit var aware: FloatingAware
        main {
            layout.startActionMode(listener)
            layout.updateAllSelector(300, true)
            toolbar = layout.findViewById(R.id.tbl_action_mode_toolbar)
            aware = (toolbar.parent as FloatingToolbarLayout).floatingAware!!
            aware.onStartHideFloatingBackground()
        }
        instrumentation.waitForIdleSync()

        val selectAll = toolbar.findViewById<View>(R.id.tbl_action_mode_selectall)
        val checkBox = toolbar.findViewById<View>(R.id.tbl_selectall_checkbox)
        val sideText = toolbar.findViewById<View>(R.id.tbl_action_mode_side_text)
        main {
            // Laid out before the select-all column, after the row has measured it with "All".
            val hook = object : View(layout.context) {
                var fired = false
                override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
                    if (fired) return
                    fired = true
                    aware.onStartShowFloatingBackground()
                }
            }
            (selectAll.parent as ViewGroup).addView(hook, 0, LinearLayout.LayoutParams(0, 0))
            selectAll.requestLayout()
        }

        fun centerY(view: View) = IntArray(2).also { view.getLocationInWindow(it) }[1] + view.height / 2
        val deadline = SystemClock.uptimeMillis() + 2_000
        var offset = Int.MAX_VALUE
        while (SystemClock.uptimeMillis() < deadline) {
            main {
                if (sideText.isShown && !sideText.isLayoutRequested && !selectAll.isLayoutRequested) {
                    offset = centerY(checkBox) - centerY(sideText)
                }
            }
            if (offset != Int.MAX_VALUE && kotlin.math.abs(offset) <= 1) break
            SystemClock.sleep(20)
        }
        assertTrue("Checkbox must be centered with the count, offset=$offset px", kotlin.math.abs(offset) <= 1)
        main { layout.endActionMode() }
    }

    @Test fun endActionModeHidesBottomFloatingBackgroundWhenDisabled() = withToolbarNoBg { layout ->
        instrumentation.waitForIdleSync()
        val fbl = layout.floatingBottomLayout

        // BOTTOM_BAR forces PORTRAIT state regardless of emulator orientation.
        val listener = object : ToolbarLayout.ActionModeListener {
            override fun onInflateActionMenu(menu: Menu, menuInflater: MenuInflater) {
                menu.add("Delete")
                menu.add("Share")
            }
            override fun onEndActionMode() = Unit
            override fun onMenuItemClicked(item: MenuItem) = false
            override fun onSelectAll(isChecked: Boolean) = Unit
            override fun getActionModeMenuBehavior() = ToolbarLayout.ActionModeMenuBehavior.BOTTOM_BAR
        }

        main {
            assertFalse(fbl.showBackgroundAtFirst)
            layout.startActionMode(listener)
            // count > 0 triggers syncActionModeMenu -> PORTRAIT -> onStateChanged.
            layout.updateAllSelector(2, true)
        }

        assertTrue("showBackgroundAtFirst should rise in PORTRAIT action mode",
            fbl.showBackgroundAtFirst)
        assertTrue("background must show in PORTRAIT action mode",
            awaitBottomBackground(fbl, shown = true))

        main { layout.endActionMode() }
        instrumentation.waitForIdleSync()

        // The flag alone never hides an already-shown background; the explicit
        // showFloatingItemBackground(false) in endActionMode must do it.
        assertFalse(fbl.showBackgroundAtFirst)
        assertTrue("background must hide after endActionMode",
            awaitBottomBackground(fbl, shown = false))

        // Re-entering action mode must bring the background back (fix doesn't over-hide).
        main {
            layout.startActionMode(listener)
            layout.updateAllSelector(2, true)
        }
        assertTrue("background must show again on action mode re-entry",
            awaitBottomBackground(fbl, shown = true))
        main { layout.endActionMode() }
        assertTrue("background must hide again", awaitBottomBackground(fbl, shown = false))
    }

    @Test fun showBottomFloatingBackgroundSetterOptsBackIn() = withToolbarNoBg { layout ->
        instrumentation.waitForIdleSync()
        val fbl = layout.floatingBottomLayout
        val listener = object : ToolbarLayout.ActionModeListener {
            override fun onInflateActionMenu(menu: Menu, menuInflater: MenuInflater) {
                menu.add("Delete")
                menu.add("Share")
            }
            override fun onEndActionMode() = Unit
            override fun onMenuItemClicked(item: MenuItem) = false
            override fun onSelectAll(isChecked: Boolean) = Unit
            override fun getActionModeMenuBehavior() = ToolbarLayout.ActionModeMenuBehavior.BOTTOM_BAR
        }

        // A screen of a shared layout with the XML attribute off opts back in.
        main {
            assertFalse(layout.showBottomFloatingBackground)
            assertFalse(fbl.showBackgroundAtFirst)
            layout.showBottomFloatingBackground = true
            assertTrue(fbl.showBackgroundAtFirst)
        }
        assertTrue("background must show once opted in", awaitBottomBackground(fbl, shown = true))

        // Action mode keeps its own choice; ending it applies the value set meanwhile.
        main {
            layout.startActionMode(listener)
            layout.updateAllSelector(2, true)
            layout.showBottomFloatingBackground = false
            assertTrue("action mode keeps its background", fbl.showBackgroundAtFirst)
            layout.endActionMode()
        }
        instrumentation.waitForIdleSync()
        assertFalse(fbl.showBackgroundAtFirst)
        assertTrue("background must hide after endActionMode", awaitBottomBackground(fbl, shown = false))
    }

    private val countingActionModeListener = object : ToolbarLayout.ActionModeListener {
        override fun onInflateActionMenu(menu: Menu, menuInflater: MenuInflater) { menu.add("Delete") }
        override fun onEndActionMode() = Unit
        override fun onMenuItemClicked(item: MenuItem) = false
        override fun onSelectAll(isChecked: Boolean) = Unit
    }

    @Test fun restartingActionModeWithoutFlowAcceptsManualAllSelectorUpdates() = withToolbar { layout ->
        main {
            val flow = kotlinx.coroutines.flow.MutableStateFlow(
                ToolbarLayout.AllSelectorState(totalSelected = 1, isChecked = false, isEnabled = true))
            layout.startActionMode(countingActionModeListener, allSelectorStateFlow = flow)
            layout.startActionMode(countingActionModeListener)
            layout.updateAllSelector(3, true)
            val title = layout.findViewById<com.google.android.material.appbar.CollapsingToolbarLayout>(
                dev.oneuiproject.oneui.design.R.id.toolbarlayout_collapsing_toolbar).title
            assertEquals(layout.resources.getString(
                dev.oneuiproject.oneui.design.R.string.oui_des_action_mode_n_selected, 3), title?.toString())
            layout.endActionMode()
        }
    }

    @Test fun clearCloseSearchBackCallbackFollowsQueryAfterReattach() = withToolbar { layout ->
        val activity = layout.context as androidx.activity.ComponentActivity
        main {
            layout.startSearchMode(object : ToolbarLayout.SearchModeListener {
                override fun onSearchModeToggle(searchView: SearchView, isActive: Boolean) {}
                override fun onQueryTextChange(newText: String) = false
                override fun onQueryTextSubmit(query: String) = false
            }, ToolbarLayout.SearchModeOnBackBehavior.CLEAR_CLOSE, predictiveBackEnabled = false)
            layout.searchView!!.clearFocus()
            val parent = layout.parent as ViewGroup
            parent.removeView(layout)
            parent.addView(layout)
        }
        instrumentation.waitForIdleSync()
        main { assertFalse(activity.onBackPressedDispatcher.hasEnabledCallbacks()) }
        main { layout.searchView!!.setQuery("abc", false) }

        val deadline = SystemClock.uptimeMillis() + 3_000
        var registered = false
        while (!registered && SystemClock.uptimeMillis() < deadline) {
            main { registered = activity.onBackPressedDispatcher.hasEnabledCallbacks() }
            if (!registered) SystemClock.sleep(50)
        }
        assertTrue("Back callback did not follow the query after reattach", registered)
        main { layout.endSearchMode() }
    }

    private fun awaitMain(message: String, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 3_000
        var met = false
        while (!met && SystemClock.uptimeMillis() < deadline) {
            main { met = condition() }
            if (!met) SystemClock.sleep(16)
        }
        assertTrue(message, met)
    }

    @Test fun imeCollapseKeepsExpandedPreferenceForReattach() = withToolbar { layout ->
        org.junit.Assume.assumeTrue(layout.resources.configuration.orientation ==
            android.content.res.Configuration.ORIENTATION_PORTRAIT)
        main {
            assertTrue(layout.isExpandable)
            layout.setExpanded(true, false)
        }
        awaitMain("App bar did not expand") { layout.isExpanded }
        main {
            val ime = WindowInsetsCompat.Type.ime()
            layout.applyWindowInsets(WindowInsetsCompat.Builder()
                .setInsets(ime, Insets.of(0, 0, 0, 350)).build())
            val animation = WindowInsetsAnimationCompat(ime, null, 0)
            layout.imeAnimationCallback.onPrepare(animation)
            layout.imeAnimationCallback.onEnd(animation)
        }
        awaitMain("Keyboard did not collapse the app bar") { !layout.isExpanded }
        main {
            val parent = layout.parent as ViewGroup
            parent.removeView(layout)
            parent.addView(layout)
        }
        awaitMain("Re-attach must restore the app's expanded state") { layout.isExpanded }
    }

    @Test fun concurrentActionModeRestoresHomeSearchListener() = withToolbar { layout ->
        val started = mutableListOf<String>()
        fun listener(name: String) = object : ToolbarLayout.SearchModeListener {
            override fun onSearchModeToggle(searchView: SearchView, isActive: Boolean) {
                if (isActive) started += name
            }
            override fun onQueryTextChange(newText: String) = false
            override fun onQueryTextSubmit(query: String) = false
        }
        main {
            layout.showHomeSearchView(listener("home"), predictiveBackEnabled = false)
            layout.startActionMode(countingActionModeListener,
                searchOnActionMode = ToolbarLayout.SearchOnActionMode.Concurrent(listener("actionMode")))
            layout.homeSearchView!!.performClick()
            layout.endActionMode()
        }
        instrumentation.waitForIdleSync()
        main {
            assertEquals(View.VISIBLE, layout.homeSearchView?.visibility)
            layout.homeSearchView!!.performClick()
            assertEquals(listOf("actionMode", "home"), started)
            layout.endSearchMode()
        }
    }

    @Test fun appbarHeaderChildReplacesExpandedTitle() = withToolbar { layout ->
        main {
            val header = View(layout.context)
            // layout_location="appbar_header" is enum value 1.
            layout.addView(header, ToolbarLayout.ToolbarLayoutParams(-1, -2).apply { layoutLocation = 1 })
            assertSame(header, layout.getCustomTitleView())
            assertNotSame("The header must be nested in the title layout",
                layout.findViewById<CollapsingToolbarLayout>(R.id.toolbarlayout_collapsing_toolbar),
                header.parent)
        }
    }

    @Test fun codeBuiltLayoutDispatchesAppBarOffsetChanges() = withToolbar { layout ->
        org.junit.Assume.assumeTrue(layout.isExpandable)
        val offsets = mutableListOf<Int>()
        main {
            layout.setExpanded(true, false)
            layout.addOnAppBarOffsetChangedListener(Owner()) { _, offset, _ -> offsets += offset }
        }
        awaitMain("App bar did not expand") { layout.isExpanded }
        main { layout.setExpanded(false, false) }
        awaitMain("Offset changes were not dispatched: $offsets") {
            layout.ablVerticalOffset < 0 && offsets.lastOrNull() == layout.ablVerticalOffset
        }
    }

    @Test fun appBarOffsetRatioIsOneExpandedAndZeroCollapsed() = withToolbar { layout ->
        org.junit.Assume.assumeTrue(layout.isExpandable)
        val ratios = mutableListOf<Float>()
        main {
            layout.setExpanded(true, false)
            layout.addOnAppBarOffsetChangedListener(Owner()) { _, _, ratio -> ratios += ratio }
        }
        awaitMain("Expanded ratio is not 1: $ratios") { layout.isExpanded && ratios.lastOrNull() == 1f }
        main { layout.setExpanded(false, false) }
        awaitMain("Collapsed ratio is not 0: $ratios") {
            layout.ablVerticalOffset < 0 && ratios.lastOrNull() == 0f
        }
        assertTrue("Ratio left 0..1: $ratios", ratios.all { it in 0f..1f })
    }

    @Test fun removedCustomBottomLayoutIsNotBoundToLaterRecyclerViews() = withToolbar { layout ->
        main {
            fun customBottom() = FloatingBottomLayout(layout.context).also {
                // layout_location="root" is enum value 6.
                layout.addView(it, ToolbarLayout.ToolbarLayoutParams(-1, -2).apply {
                    layoutLocation = 6
                    bindToScrollable = true
                })
            }
            val kept = customBottom()
            val removed = customBottom()
            (removed.parent as ViewGroup).removeView(removed)
            val recycler = RecyclerView(layout.context)
            layout.bindScrollable(recycler)
            assertSame(recycler, kept.getRecyclerView())
            assertNull("A removed layout must not follow the new list", removed.getRecyclerView())
        }
    }
}
