package dev.oneuiproject.oneui.delegates

import android.content.Intent
import android.graphics.Rect
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.widget.NestedScrollView
import androidx.core.widget.SeslScrollable
import androidx.core.view.NestedScrollingChild2
import androidx.core.view.ViewCompat
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.Lifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.platform.app.InstrumentationRegistry
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.layout.ToolbarLayout
import dev.oneuiproject.oneui.layout.ToolbarLayoutTestActivity
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Uses nested match-parent containers like a NavHostFragment's destination hierarchy. */
@RunWith(Parameterized::class)
class FloatingScrollBottomPaddingTest(private val recycler: Boolean) {
    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "RecyclerView={0}")
        fun kinds() = listOf(arrayOf(false), arrayOf(true))
    }

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)

    private fun await(description: String, details: () -> String = { "" }, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (SystemClock.uptimeMillis() < deadline) {
            var ready = false
            main { ready = condition() }
            if (ready) return
            SystemClock.sleep(16)
        }
        var diagnostic = ""
        main { diagnostic = details() }
        fail("$description $diagnostic")
    }

    private inner class Fixture(val activity: ToolbarLayoutTestActivity, tall: Boolean) :
        FloatingScrollDelegate.FloatingScrollHost, FloatingScrollDelegate.ToolbarLayoutHost {
        val toolbar = activity.toolbarLayout
        val footer = View(activity)
        val content = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        val button = Button(activity).apply { text = "Last action" }
        val scroll: ViewGroup
        val delegate: FloatingScrollDelegate
        var automatic = true
        val basePadding = 34
        val rowHeight = (80 * activity.resources.displayMetrics.density).toInt()
        override val lifecycle: Lifecycle get() = activity.lifecycle
        override fun getLayout() = toolbar
        override fun getScrollingView() = scroll as SeslScrollable
        override fun autoApplyBottomPadding() = automatic

        init {
            toolbar.setExpanded(false, false)
            toolbar.floatingBottomLayout.findViewById<FrameLayout>(R.id.tbl_footer_parent)
                .addView(footer, FrameLayout.LayoutParams(-1, 320))
            val contentHeight = toolbar.height + if (tall) 800 else -800
            scroll = if (recycler) RecyclerView(activity).apply {
                layoutManager = LinearLayoutManager(activity)
                adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
                    override fun getItemCount() = 2
                    override fun getItemViewType(position: Int) = position
                    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
                        val view = if (viewType == 0) View(activity) else button
                        view.layoutParams = RecyclerView.LayoutParams(-1, if (viewType == 0) contentHeight - rowHeight else rowHeight)
                        return object : RecyclerView.ViewHolder(view) {}
                    }
                    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) = Unit
                }
            } else NestedScrollView(activity).apply {
                isFillViewport = true
                content.minimumHeight = contentHeight
                content.addView(View(activity), LinearLayout.LayoutParams(-1, contentHeight - rowHeight))
                content.addView(button, LinearLayout.LayoutParams(-1, rowHeight))
                addView(content, FrameLayout.LayoutParams(-1, -2).apply { topMargin = 65 })
            }
            scroll.setPadding(11, 13, 17, basePadding)
            val inner = FrameLayout(activity).apply { addView(scroll, FrameLayout.LayoutParams(-1, -1)) }
            toolbar.addView(FrameLayout(activity).apply {
                addView(inner, FrameLayout.LayoutParams(-1, -1))
            }, ToolbarLayout.ToolbarLayoutParams(-1, -1))
            delegate = FloatingScrollDelegate(this, this).also { it.bind() }
        }

        fun scrollToEnd() {
            main {
                when (val view = scroll) {
                    is NestedScrollView -> view.scrollTo(0, Int.MAX_VALUE)
                    is RecyclerView -> view.scrollBy(0, Int.MAX_VALUE)
                }
            }
            instrumentation.waitForIdleSync()
        }

        fun expectedPadding(): Int {
            val location = IntArray(2).also(scroll::getLocationInWindow)
            val toolbarLocation = IntArray(2).also(toolbar::getLocationInWindow)
            val clipped = (location[1] + scroll.height - toolbarLocation[1] - toolbar.height +
                toolbar.paddingBottom).coerceAtLeast(0)
            return basePadding + toolbar.getBottomOcclusion() + clipped
        }

        fun assertLastActionVisible() {
            scrollToEnd()
            main {
                assertFalse("Reached the actual scroll limit", scroll.canScrollVertically(1))
                assertTrue("Last row is attached after scrolling", button.isAttachedToWindow && button.height > 0)
                val bounds = Rect()
                button.getDrawingRect(bounds)
                toolbar.offsetDescendantRectToMyCoords(button, bounds)
                val visibleBottom = toolbar.height - toolbar.paddingBottom - toolbar.getBottomOcclusion()
                assertTrue("Last row bottom ${bounds.bottom} overlaps footer top $visibleBottom; " +
                    "padding=${scroll.paddingBottom}, needed=${expectedPadding()}", bounds.bottom <= visibleBottom)
            }
        }

        fun awaitPadding() = await("Padding must include the clipped scrolling viewport", details = {
            "attached=${scroll.isAttachedToWindow}, laidOut=${scroll.isLaidOut}, " +
                "buttonLaidOut=${button.isLaidOut}, pending=${toolbar.isLayoutRequested}/${scroll.isLayoutRequested}, " +
                "padding=${scroll.paddingBottom}, expected=${expectedPadding()}"
        }) {
            scroll.isAttachedToWindow && scroll.isLaidOut &&
                !toolbar.isLayoutRequested && !scroll.isLayoutRequested && scroll.paddingBottom == expectedPadding()
        }
    }

    private fun withFixture(tall: Boolean = false, block: (Fixture) -> Unit) {
        val activity = instrumentation.startActivitySync(Intent(instrumentation.context,
            ToolbarLayoutTestActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as ToolbarLayoutTestActivity
        var fixture: Fixture? = null
        try {
            await("Toolbar lays out") { activity.toolbarLayout.isLaidOut && !activity.toolbarLayout.isLayoutRequested }
            main { fixture = Fixture(activity, tall) }
            val host = requireNotNull(fixture)
            await("Scrollable and footer lay out") {
                host.scroll.isLaidOut && host.scroll.childCount > 0 && host.toolbar.getBottomOcclusion() >= 320 &&
                    !host.toolbar.isLayoutRequested && !host.scroll.isLayoutRequested
            }
            block(host)
        } finally {
            main { fixture?.delegate?.unbind(); activity.finish() }
            instrumentation.waitForIdleSync()
        }
    }

    @Test fun shortContentLastActionClearsFooter() = withFixture { it.assertLastActionVisible() }

    @Test fun tallContentLastActionClearsFooter() = withFixture(tall = true) { it.assertLastActionVisible() }

    @Test fun headerMovementRecalculatesClippingThroughAncestors() = withFixture(tall = true) { host ->
        host.awaitPadding()
        main { host.toolbar.appBarLayout.seslSetHide(false, true) }
        await("Header hides") { host.toolbar.appBarLayout.seslIsHided() }
        host.awaitPadding()
        host.assertLastActionVisible()
        main {
            when (val scroll = host.scroll) {
                is NestedScrollView -> scroll.scrollTo(0, 0)
                is RecyclerView -> scroll.scrollToPosition(0)
            }
            host.toolbar.setExpanded(false, false)
        }
        await("Header collapses") { host.toolbar.appBarLayout.seslIsCollapsed() }
        host.awaitPadding()
        host.assertLastActionVisible()
    }

    @Test fun footerHeightAndVisibilityRecalculateWithoutAccumulatingPadding() = withFixture(tall = true) { host ->
        host.awaitPadding()
        main { host.footer.layoutParams = FrameLayout.LayoutParams(-1, 520) }
        await("Larger footer lays out") { host.footer.height == 520 && host.toolbar.getBottomOcclusion() >= 520 }
        host.awaitPadding()
        host.assertLastActionVisible()
        main { host.footer.visibility = View.GONE }
        await("Footer occlusion is removed") { host.toolbar.getBottomOcclusion() < 320 }
        host.awaitPadding()
        host.assertLastActionVisible()
    }

    @Test fun nativeNestedScrollRecalculatesAncestorClipping() = withFixture(tall = true) { host ->
        host.awaitPadding()
        val child = host.scroll as NestedScrollingChild2
        main {
            assertTrue(child.startNestedScroll(ViewCompat.SCROLL_AXIS_VERTICAL, ViewCompat.TYPE_TOUCH))
            val consumed = IntArray(2)
            child.dispatchNestedPreScroll(0, host.toolbar.appBarLayout.seslGetCollapsedHeight().toInt() / 2,
                consumed, null, ViewCompat.TYPE_TOUCH)
            assertTrue("Native app bar consumes the drag", consumed[1] > 0)
        }
        try {
            host.awaitPadding()
            host.assertLastActionVisible()
        } finally {
            main { child.stopNestedScroll(ViewCompat.TYPE_TOUCH) }
        }
    }

    @Test fun shortContentDoesNotBounceHeaderBackAfterUpwardDrag() = withFixture { host ->
        host.awaitPadding()
        // Content scrolls by half the header while it shows, so it stops scrolling once the header
        // hides (the fillViewport threshold for the NestedScrollView). Without that first pixel of
        // scrolling, the list never scrolls and the native behavior rightly refuses to hide.
        var targetHeight = 0
        main {
            val margin = (host.content.layoutParams as? FrameLayout.LayoutParams)?.topMargin ?: 0
            targetHeight = host.scroll.height - host.scroll.paddingTop - host.scroll.paddingBottom - margin +
                host.toolbar.appBarLayout.bottom / 2
            when (val scroll = host.scroll) {
                is NestedScrollView -> {
                    host.content.minimumHeight = 0
                    host.content.getChildAt(0).layoutParams = LinearLayout.LayoutParams(-1, targetHeight - host.rowHeight)
                }
                is RecyclerView -> scroll.findViewHolderForAdapterPosition(0)!!.itemView
                    .updateLayoutParams { height = targetHeight - host.rowHeight }
            }
        }
        await("Content crosses the scroll threshold when the header hides") {
            val contentBottom = if (host.scroll is NestedScrollView) host.content.height
                else host.button.bottom - host.scroll.paddingTop
            contentBottom == targetHeight && (host.scroll !is NestedScrollView || host.button.bottom == targetHeight) &&
                !host.toolbar.isLayoutRequested && !host.scroll.isLayoutRequested
        }
        val child = host.scroll as NestedScrollingChild2
        main {
            // The initial pixel of content scrolling makes native hide eligibility
            // true, just as the beginning of a real upward swipe does.
            host.scroll.scrollBy(0, 1)
            assertTrue(child.startNestedScroll(ViewCompat.SCROLL_AXIS_VERTICAL, ViewCompat.TYPE_TOUCH))
            val consumed = IntArray(2)
            child.dispatchNestedPreScroll(0, host.toolbar.appBarLayout.seslGetCollapsedHeight().toInt() * 2,
                consumed, null, ViewCompat.TYPE_TOUCH)
            child.stopNestedScroll(ViewCompat.TYPE_TOUCH)
        }
        await("Upward drag must leave the header hidden, without bouncing to COLLAPSED") {
            host.toolbar.appBarLayout.bottom == 0 && !host.toolbar.isLayoutRequested &&
                !host.scroll.isLayoutRequested && host.scroll.paddingBottom == host.expectedPadding()
        }
        val frames = CountDownLatch(8)
        val offsets = mutableListOf<Int>()
        val listener = ViewTreeObserver.OnPreDrawListener {
            offsets += host.toolbar.appBarLayout.bottom
            frames.countDown()
            if (frames.count > 0) host.toolbar.postInvalidateOnAnimation()
            true
        }
        main {
            host.toolbar.viewTreeObserver.addOnPreDrawListener(listener)
            host.toolbar.postInvalidateOnAnimation()
        }
        try {
            assertTrue("Header settling frames arrive", frames.await(5, TimeUnit.SECONDS))
            main { assertTrue("Header bounced back during settling: $offsets", offsets.all { it == 0 }) }
        } finally {
            main { host.toolbar.viewTreeObserver.removeOnPreDrawListener(listener) }
        }
        host.assertLastActionVisible()
        if (host.scroll is NestedScrollView) {
            // A real content shrink must still correct HIDE even though the
            // surrounding fillViewport container remains the same size.
            main { host.content.getChildAt(0).layoutParams = LinearLayout.LayoutParams(-1, 0) }
            await("Actual content shrink restores the collapsed header") {
                host.toolbar.appBarLayout.seslIsCollapsed() && !host.toolbar.isLayoutRequested
            }
        }
    }

    @Test fun reattachedHierarchyContinuesObservingAncestorLayout() = withFixture(tall = true) { host ->
        host.awaitPadding()
        main {
            val root = host.scroll.parent.parent as View
            val parent = root.parent as ViewGroup
            val params = root.layoutParams
            parent.removeView(root)
            parent.addView(root, params)
            host.toolbar.layoutParams = host.toolbar.layoutParams.apply { height = host.toolbar.height - 300 }
        }
        host.awaitPadding()
        host.assertLastActionVisible()
    }

    @Test fun unbindAndRebindPreserveBasePaddingAndOptOut() = withFixture { host ->
        host.awaitPadding()
        repeat(3) {
            main {
                host.delegate.unbind()
                assertEquals(host.basePadding, host.scroll.paddingBottom)
                host.delegate.bind()
            }
            host.awaitPadding()
        }
        main {
            host.delegate.unbind()
            host.automatic = false
            host.delegate.bind()
        }
        instrumentation.waitForIdleSync()
        main {
            assertEquals(host.basePadding, host.scroll.paddingBottom)
            assertEquals(11, host.scroll.paddingLeft)
            assertEquals(13, host.scroll.paddingTop)
            assertEquals(17, host.scroll.paddingRight)
        }
    }

    @Test fun unbindKeepingPaddingThenRebindDoesNotAccumulateOrIgnoreOptOut() = withFixture { host ->
        host.awaitPadding()
        repeat(3) {
            main {
                val padding = host.scroll.paddingBottom
                host.delegate.unbind(restorePadding = false)
                assertEquals(padding, host.scroll.paddingBottom)
                host.delegate.bind()
            }
            host.awaitPadding()
        }
        main {
            host.delegate.unbind(restorePadding = false)
            host.automatic = false
            host.delegate.bind()
        }
        instrumentation.waitForIdleSync()
        main { assertEquals(host.basePadding, host.scroll.paddingBottom) }
    }
}
