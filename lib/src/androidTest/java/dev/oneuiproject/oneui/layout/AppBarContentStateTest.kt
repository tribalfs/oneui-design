package dev.oneuiproject.oneui.layout

import android.app.Activity
import android.content.Intent
import android.graphics.Rect
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.view.ViewCompat
import androidx.core.widget.NestedScrollView
import androidx.core.widget.SeslScrollable
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.google.android.material.oneui.floatingactioncontainer.FloatingBottomLayout
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.delegates.FloatingScrollDelegate
import dev.oneuiproject.oneui.layout.internal.controller.AppBarStateRestorer
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppBarContentStateTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)

    private fun await(description: String, details: () -> String = { "" }, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (SystemClock.uptimeMillis() < deadline) {
            var ready = false
            main { ready = condition() }
            if (ready) return
            SystemClock.sleep(10)
        }
        var diagnostic = ""
        main { diagnostic = details() }
        fail("$description $diagnostic")
    }

    private class ShortAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        var leadingHeight = 1
        override fun getItemCount() = 2
        override fun getItemViewType(position: Int) = position
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val view = if (viewType == 0) FrameLayout(parent.context) else Button(parent.context).apply { text = "Action" }
            view.layoutParams = RecyclerView.LayoutParams(-1, if (viewType == 0) leadingHeight else -2)
            return object : RecyclerView.ViewHolder(view) {}
        }
        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            if (position == 0) holder.itemView.layoutParams = RecyclerView.LayoutParams(-1, leadingHeight)
        }
    }

    private inner class Fixture(val activity: ToolbarLayoutTestActivity, nested: Boolean) {
        val toolbar = activity.toolbarLayout
        val footer = View(activity)
        val nestedContent = FrameLayout(activity)
        val button = Button(activity).apply { text = "Action" }
        val adapter = ShortAdapter()
        val scroll: ViewGroup
        val token = Any()
        val restorer = AppBarStateRestorer.get(toolbar)
        var restored = false

        init {
            toolbar.setExpanded(false, false)
            toolbar.floatingBottomLayout.findViewById<FrameLayout>(R.id.tbl_footer_parent)
                .addView(footer, FrameLayout.LayoutParams(-1, 320))
            scroll = if (nested) {
                nestedContent.addView(View(activity), FrameLayout.LayoutParams(-1, 1))
                nestedContent.addView(button, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
                NestedScrollView(activity).apply { addView(nestedContent, FrameLayout.LayoutParams(-1, -2)) }
            } else RecyclerView(activity).apply {
                layoutManager = LinearLayoutManager(activity)
                adapter = this@Fixture.adapter
            }
            toolbar.addView(scroll, ToolbarLayout.ToolbarLayoutParams(-1, -1))
            toolbar.bindScrollable(scroll as SeslScrollable)
        }

        fun buttonView(): View = if (scroll is NestedScrollView) button else
            (scroll as RecyclerView).findViewHolderForAdapterPosition(1)!!.itemView

        fun contentBottom(): Int = if (scroll is NestedScrollView) nestedContent.height else buttonView().bottom

        fun coverButton(overlap: Int) {
            var targetHeight = 0
            main {
                val rect = Rect()
                scroll.getDrawingRect(rect)
                toolbar.offsetDescendantRectToMyCoords(scroll, rect)
                val collapsedTop = rect.top + toolbar.appBarLayout.seslGetCollapsedHeight().toInt() -
                    toolbar.appBarLayout.bottom
                targetHeight = toolbar.height - toolbar.paddingBottom - toolbar.getBottomOcclusion() -
                    collapsedTop + overlap
                if (scroll is NestedScrollView) nestedContent.minimumHeight = targetHeight else {
                    adapter.leadingHeight = targetHeight - buttonView().height
                    adapter.notifyItemChanged(0)
                }
            }
            await("Content reaches the intended footer overlap") {
                !scroll.isLayoutRequested && contentBottom() == targetHeight &&
                    (scroll !is RecyclerView || !scroll.hasPendingAdapterUpdates())
            }
            main {
                assertFalse("Content must have no upward scroll range", scroll.canScrollVertically(-1))
                assertFalse("Content must have no downward scroll range", scroll.canScrollVertically(1))
            }
        }

        fun hide() {
            main { toolbar.appBarLayout.seslSetHide(false, true) }
            await("App bar reaches HIDE") { toolbar.appBarLayout.seslIsHided() && !toolbar.isLayoutRequested }
        }

        fun restore(content: View = scroll, savedHidden: Boolean? = null) {
            restored = false
            restorer.restore(token, { content }, savedHidden) { restored = true }
        }

        /** seslIsCollapsed() is also true while hidden (lifted), so HIDE must be excluded. */
        fun isCollapsedNotHidden() = toolbar.appBarLayout.let { it.seslIsCollapsed() && !it.seslIsHided() }

        fun awaitState(hidden: Boolean) {
            await("Layout settles with hidden=$hidden", details = {
                "bottom=${toolbar.appBarLayout.bottom}, collapsed=${toolbar.appBarLayout.seslGetCollapsedHeight()}"
            }) {
                !toolbar.isLayoutRequested &&
                    (if (hidden) toolbar.appBarLayout.seslIsHided() else isCollapsedNotHidden())
            }
        }

        fun awaitRestored(hidden: Boolean) {
            await("Restoration finishes with hidden=$hidden") {
                restored && !toolbar.isLayoutRequested &&
                    (if (hidden) toolbar.appBarLayout.seslIsHided() else isCollapsedNotHidden())
            }
        }
    }

    private fun withFixture(nested: Boolean = true, drawer: Boolean = false, block: (Fixture) -> Unit) {
        val activity = instrumentation.startActivitySync(Intent(instrumentation.context,
            ToolbarLayoutTestActivity::class.java).putExtra("useDrawer", drawer)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as ToolbarLayoutTestActivity
        lateinit var fixture: Fixture
        var initialized = false
        try {
            // Configure content and the collapsed state after the native host's first layout.
            await("Toolbar host completes its initial layout") {
                val toolbar = activity.toolbarLayout
                toolbar.isLaidOut && toolbar.appBarLayout.isLaidOut &&
                    !toolbar.isLayoutRequested && !toolbar.appBarLayout.isLayoutRequested
            }
            main { fixture = Fixture(activity, nested); initialized = true }
            await("Bound scrollable and floating footer settle", details = {
                val scroll = fixture.scroll
                "laidOut=${scroll.isLaidOut}, shown=${scroll.isShown}, " +
                    "holder=${(scroll as? RecyclerView)?.findViewHolderForAdapterPosition(1)}, " +
                    "occlusion=${fixture.toolbar.getBottomOcclusion()}, " +
                    "appBarState=${fixture.toolbar.appBarLayout.seslGetCurrentAppBarState()}, " +
                    "pending=${fixture.restorer.isPending()}"
            }) {
                val scroll = fixture.scroll
                scroll.isLaidOut &&
                    (scroll !is RecyclerView || scroll.findViewHolderForAdapterPosition(1) != null) &&
                    fixture.buttonView().height > 0 &&
                    fixture.toolbar.getBottomOcclusion() >= 320 &&
                    fixture.toolbar.appBarLayout.seslIsCollapsed() && !fixture.restorer.isPending()
            }
            block(fixture)
        } finally {
            main {
                if (initialized) fixture.restorer.cancel(fixture.token)
                activity.finish()
            }
            instrumentation.waitForIdleSync()
        }
    }

    @Test fun partiallyCoveredNestedButtonKeepsHide() = checkCoveredButton(nested = true, fully = false)
    @Test fun fullyCoveredNestedButtonKeepsHide() = checkCoveredButton(nested = true, fully = true)
    @Test fun partiallyCoveredRecyclerButtonKeepsHide() = checkCoveredButton(nested = false, fully = false)
    @Test fun fullyCoveredRecyclerButtonKeepsHide() = checkCoveredButton(nested = false, fully = true)

    private fun checkCoveredButton(nested: Boolean, fully: Boolean) = withFixture(nested) { fixture ->
        var overlap = 20
        main { if (fully) overlap = fixture.buttonView().height + 8 }
        fixture.coverButton(overlap)
        fixture.hide()
        fixture.awaitState(hidden = true)
    }

    @Test fun nativeNestedScrollCanHideHeaderBeforeShortContentMoves() = withFixture { fixture ->
        fixture.coverButton(20)
        main {
            val scroll = fixture.scroll as NestedScrollView
            assertTrue(scroll.startNestedScroll(ViewCompat.SCROLL_AXIS_VERTICAL, ViewCompat.TYPE_TOUCH))
            val consumed = IntArray(2)
            scroll.dispatchNestedPreScroll(0, fixture.toolbar.appBarLayout.seslGetCollapsedHeight().toInt() * 2,
                consumed, null, ViewCompat.TYPE_TOUCH)
            scroll.stopNestedScroll(ViewCompat.TYPE_TOUCH)
        }
        await("Native nested scrolling hides the header") { fixture.toolbar.appBarLayout.seslIsHided() }
        main {
            assertEquals("Header hides before the short content moves", 0, fixture.scroll.scrollY)
            assertFalse(fixture.scroll.canScrollVertically(-1))
            assertFalse(fixture.scroll.canScrollVertically(1))
        }
        fixture.awaitState(hidden = true)
    }

    @Test fun hidingFooterAllowsCollapsedState() = withFixture { fixture ->
        fixture.coverButton(20)
        fixture.hide()
        val oldOcclusion = fixture.toolbar.getBottomOcclusion()
        main { fixture.footer.visibility = View.GONE }
        await("Footer occlusion is removed") { fixture.toolbar.getBottomOcclusion() < oldOcclusion }
        fixture.awaitState(hidden = false)
    }

    @Test fun drawerLayoutCorrectsFooterChangesWithoutNavigation() = withFixture(drawer = true) { fixture ->
        fixture.coverButton(20)
        fixture.hide()
        main { fixture.footer.visibility = View.GONE }
        fixture.awaitState(hidden = false)
    }

    @Test fun growingFooterKeepsHideForNewlyCoveredContent() = withFixture { fixture ->
        fixture.coverButton(-20)
        fixture.hide()
        val oldOcclusion = fixture.toolbar.getBottomOcclusion()
        main { fixture.footer.layoutParams = FrameLayout.LayoutParams(-1, 520) }
        await("Larger footer publishes its bounds") { fixture.toolbar.getBottomOcclusion() > oldOcclusion }
        fixture.awaitState(hidden = true)
    }

    @Test fun tallerViewportAllowsCollapsedState() = withFixture { fixture ->
        var fullHeight = 0
        main {
            fullHeight = fixture.toolbar.height
            fixture.toolbar.layoutParams = FrameLayout.LayoutParams(-1, fullHeight - 400)
        }
        await("Smaller viewport settles") {
            fixture.toolbar.height == fullHeight - 400 && !fixture.toolbar.isLayoutRequested
        }
        fixture.coverButton(20)
        fixture.hide()
        main { fixture.toolbar.layoutParams = FrameLayout.LayoutParams(-1, fullHeight) }
        await("Larger viewport settles") {
            fixture.toolbar.height == fullHeight && !fixture.toolbar.isLayoutRequested
        }
        fixture.awaitState(hidden = false)
    }

    @Test fun anotherBoundBottomLayoutDoesNotReplaceBuiltInFooterBounds() = withFixture { fixture ->
        fixture.coverButton(20)
        fixture.hide()
        main {
            val custom = FloatingBottomLayout(fixture.activity).apply {
                addView(View(context), FrameLayout.LayoutParams(-1, 32))
            }
            fixture.toolbar.adpCoordinatorLayout.addView(custom, CoordinatorLayout.LayoutParams(-1, -2).apply {
                gravity = Gravity.BOTTOM
            })
            custom.setNestedScrollView(fixture.scroll as NestedScrollView)
        }
        fixture.awaitState(hidden = true)
    }

    @Test fun pendingRecyclerUpdatesWaitForShortenedContent() = withFixture(nested = false) { fixture ->
        fixture.coverButton(20)
        fixture.hide()
        main {
            fixture.adapter.leadingHeight = 1
            fixture.adapter.notifyDataSetChanged()
        }
        fixture.awaitState(hidden = false)
    }

    private fun withFilledNestedContent(block: (Fixture, NestedScrollView, View) -> Unit) = withFixture { fixture ->
        val scroll = fixture.scroll as NestedScrollView
        lateinit var detail: View
        lateinit var delegate: FloatingScrollDelegate
        main {
            val root = LinearLayout(fixture.activity).apply { orientation = LinearLayout.VERTICAL }
            val inner = LinearLayout(fixture.activity).apply { orientation = LinearLayout.VERTICAL }
            val visibleHeight = fixture.toolbar.height - fixture.toolbar.getBottomOcclusion() -
                fixture.toolbar.appBarLayout.seslGetCollapsedHeight().toInt()
            detail = View(fixture.activity)
            inner.addView(detail, LinearLayout.LayoutParams(-1, visibleHeight - 100 + 70))
            root.addView(View(fixture.activity), LinearLayout.LayoutParams(-1, 100))
            root.addView(inner, LinearLayout.LayoutParams(-1, -1))
            scroll.removeAllViews()
            scroll.isFillViewport = true
            scroll.addView(root, FrameLayout.LayoutParams(-1, -1))
            delegate = FloatingScrollDelegate(object : FloatingScrollDelegate.FloatingScrollHost {
                override val lifecycle get() = fixture.activity.lifecycle
                override fun getScrollingView() = scroll
                override fun autoApplyBottomPadding() = true
            }, object : FloatingScrollDelegate.ToolbarLayoutHost {
                override fun getLayout() = fixture.toolbar
            })
            delegate.bind()
        }
        try {
            await("Automatic footer padding settles") {
                !scroll.isLayoutRequested && scroll.paddingBottom >= fixture.toolbar.getBottomOcclusion()
            }
            main {
                detail.layoutParams = LinearLayout.LayoutParams(-1,
                    scroll.height - scroll.paddingTop - scroll.paddingBottom - 100 + 70)
            }
            await("Filled form settles with automatic footer padding", details = {
                "h=${scroll.height} pad=${scroll.paddingBottom} child=${scroll.getChildAt(0).height} detail=${detail.height} bar=${fixture.toolbar.appBarLayout.bottom}"
            }) {
                !scroll.isLayoutRequested &&
                    scroll.getChildAt(0).height + scroll.paddingTop + scroll.paddingBottom > scroll.height &&
                    fixture.toolbar.appBarLayout.seslIsCollapsed()
            }
            block(fixture, scroll, detail)
        } finally {
            main { delegate.unbind() }
        }
    }

    @Test fun nativeUpwardScrollKeepsHeaderHiddenWithNestedMatchParentContent() = withFilledNestedContent { fixture, scroll, _ ->
        main {
            scroll.scrollTo(0, 70)
            assertTrue(scroll.startNestedScroll(ViewCompat.SCROLL_AXIS_VERTICAL, ViewCompat.TYPE_TOUCH))
            scroll.dispatchNestedPreScroll(0, fixture.toolbar.appBarLayout.seslGetCollapsedHeight().toInt() * 2,
                IntArray(2), null, ViewCompat.TYPE_TOUCH)
            scroll.stopNestedScroll(ViewCompat.TYPE_TOUCH)
        }
        instrumentation.waitForIdleSync()
        SystemClock.sleep(600)
        main {
            assertTrue("Viewport stretch must not undo the user's upward scroll",
                fixture.toolbar.appBarLayout.seslIsHided())
        }
    }

    @Test fun growingPanelKeepsUserHiddenHeaderInsideFilledViewport() = withFilledNestedContent { fixture, _, detail ->
        fixture.hide()
        main { detail.layoutParams = LinearLayout.LayoutParams(-1, detail.height + 40) }
        instrumentation.waitForIdleSync()
        SystemClock.sleep(600)
        main {
            assertTrue("Early expansion frames must preserve the user's hidden header",
                fixture.toolbar.appBarLayout.seslIsHided())
        }
    }

    @Test fun realContentShrinkStillRestoresHeaderInsideFilledViewport() = withFilledNestedContent { fixture, _, detail ->
        fixture.hide()
        main { detail.layoutParams = LinearLayout.LayoutParams(-1, 40) }
        fixture.awaitState(hidden = false)
    }

    @Test fun shrinkingScrolledNestedContentKeepsVisibleHeader() = withFixture { fixture ->
        var originalHeight = 0
        var expectedBottom = 0
        main {
            originalHeight = fixture.toolbar.height * 2
            fixture.nestedContent.minimumHeight = originalHeight
        }
        await("Tall content settles") { fixture.nestedContent.height == originalHeight }
        main {
            val scroll = fixture.scroll as NestedScrollView
            scroll.scrollTo(0, 200)
            expectedBottom = fixture.toolbar.appBarLayout.bottom
            fixture.nestedContent.minimumHeight = originalHeight - 100
        }
        await("Shortened content settles") {
            fixture.nestedContent.height == originalHeight - 100 && !fixture.scroll.isLayoutRequested
        }
        instrumentation.waitForIdleSync()
        main {
            assertEquals("Content height changes must not snap the header into HIDE",
                expectedBottom, fixture.toolbar.appBarLayout.bottom)
            assertEquals("The content retains its scroll position", 200, fixture.scroll.scrollY)
        }
    }

    @Test fun growingScrolledNestedContentKeepsVisibleHeader() = withFixture { fixture ->
        var originalHeight = 0
        var expectedBottom = 0
        main {
            originalHeight = fixture.toolbar.height * 2
            fixture.nestedContent.minimumHeight = originalHeight
        }
        await("Tall content settles") { fixture.nestedContent.height == originalHeight }
        main {
            (fixture.scroll as NestedScrollView).scrollTo(0, 200)
            expectedBottom = fixture.toolbar.appBarLayout.bottom
            fixture.nestedContent.minimumHeight = originalHeight + 100
        }
        await("Taller content settles") {
            fixture.nestedContent.height == originalHeight + 100 && !fixture.scroll.isLayoutRequested
        }
        instrumentation.waitForIdleSync()
        main {
            assertEquals("Content growth must not snap the header into HIDE",
                expectedBottom, fixture.toolbar.appBarLayout.bottom)
            assertEquals(200, fixture.scroll.scrollY)
        }
    }

    @Test fun shorterNestedContentCorrectsHideWithoutNavigation() = withFixture { fixture ->
        fixture.coverButton(20)
        fixture.hide()
        main { fixture.nestedContent.minimumHeight = 0 }
        fixture.awaitState(hidden = false)
    }

    @Test fun reattachedItemChildWithoutLayoutPassDoesNotBlockHideCorrection() = withFixture(nested = false) { fixture ->
        val recycler = fixture.scroll as RecyclerView
        fixture.coverButton(20)
        lateinit var item: FrameLayout
        lateinit var wrapper: FrameLayout
        val leaf = View(fixture.activity)
        main {
            item = recycler.findViewHolderForAdapterPosition(0)!!.itemView as FrameLayout
            wrapper = FrameLayout(fixture.activity).apply {
                addView(FrameLayout(context).apply { addView(leaf, FrameLayout.LayoutParams(-1, 1)) },
                    FrameLayout.LayoutParams(-1, 1))
            }
            item.addView(wrapper, FrameLayout.LayoutParams(-1, 1))
        }
        await("Item content is laid out") { leaf.isLaidOut && !recycler.isLayoutRequested }
        fixture.hide()
        main {
            // Like a RecyclerView row scrolled back in: detaching clears isLaidOut, and the
            // unchanged middle layout skips onLayout, so the leaf is never laid out again.
            item.removeView(wrapper)
            item.addView(wrapper, FrameLayout.LayoutParams(-1, 1))
        }
        await("Reattached item content settles with a stale leaf") {
            !recycler.isLayoutRequested && wrapper.isLaidOut && !leaf.isLaidOut && !leaf.isLayoutRequested
        }
        fixture.awaitState(hidden = true)
        main {
            fixture.adapter.leadingHeight = 1
            fixture.adapter.notifyItemChanged(0, Unit) // A payload keeps the same holder.
        }
        fixture.awaitState(hidden = false)
        main {
            assertSame(item, recycler.findViewHolderForAdapterPosition(0)!!.itemView)
            assertFalse("The leaf must stay without a layout pass", leaf.isLaidOut)
        }
    }

    @Test fun laterLayoutChangesStillCorrectHideWithoutRestoreTimeout() = withFixture { fixture ->
        fixture.coverButton(20)
        fixture.hide()
        SystemClock.sleep(500)
        main { fixture.footer.visibility = View.GONE }
        fixture.awaitState(hidden = false)
    }

    @Test fun reattachmentObservesNewFooterGeometry() = withFixture { fixture ->
        fixture.coverButton(20)
        fixture.hide()
        main {
            val parent = fixture.toolbar.parent as ViewGroup
            val params = fixture.toolbar.layoutParams
            parent.removeView(fixture.toolbar)
            fixture.footer.visibility = View.GONE
            parent.addView(fixture.toolbar, params)
        }
        fixture.awaitState(hidden = false)
    }

    @Test fun emptyNestedContentResetsInheritedHide() = withFixture { fixture ->
        fixture.hide()
        main {
            fixture.nestedContent.removeAllViews()
        }
        fixture.awaitState(hidden = false)
    }

    @Test fun singleChildNestedLayoutKeepsNativeConservativeEligibility() = withFixture { fixture ->
        main { fixture.nestedContent.removeViewAt(0) }
        await("Single-child content settles") { !fixture.scroll.isLayoutRequested }
        fixture.hide()
        fixture.awaitState(hidden = true)
    }

    @Test fun goneScrollableDoesNotKeepInheritedHide() = withFixture { fixture ->
        fixture.coverButton(20)
        fixture.hide()
        main {
            fixture.scroll.visibility = View.GONE
        }
        fixture.awaitState(hidden = false)
    }

    @Test fun hiddenHeaderOverShortContentSurvivesStopAndRestart() = withFixture { fixture ->
        fixture.coverButton(20)
        fixture.hide()
        // An opaque activity on top stops this one, which hides its window: nothing in it is shown.
        instrumentation.context.startActivity(Intent(instrumentation.context,
            ToolbarLayoutNoBgTestActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        var cover: Activity? = null
        await("Another activity covers this one") {
            cover = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                .firstOrNull { it !== fixture.activity }
            cover != null
        }
        await("Covered window is no longer shown") { !fixture.toolbar.isShown }
        SystemClock.sleep(300)
        main { cover!!.finish() }
        await("Window is shown again") { fixture.toolbar.isShown }
        SystemClock.sleep(300)
        fixture.awaitState(hidden = true)
    }

    @Test fun boundOutgoingContentDoesNotControlIncomingDestination() = withFixture { fixture ->
        fixture.coverButton(20)
        fixture.hide()
        main {
            val incoming = FrameLayout(fixture.activity).apply {
                addView(View(context), FrameLayout.LayoutParams(-1, 40))
            }
            fixture.toolbar.addView(incoming, ToolbarLayout.ToolbarLayoutParams(-1, -1))
            fixture.restore(incoming)
        }
        fixture.awaitRestored(hidden = false)
    }

    @Test fun explicitCollapsedStateWinsOverFooterOcclusion() = withFixture { fixture ->
        fixture.coverButton(20)
        fixture.hide()
        main { fixture.restore(savedHidden = false) }
        fixture.awaitRestored(hidden = false)
    }

    @Test fun explicitHiddenStateSurvivesEmptyLoadingContent() = withFixture { fixture ->
        main {
            fixture.nestedContent.removeAllViews()
            fixture.restore(savedHidden = true)
        }
        fixture.awaitRestored(hidden = true)
    }
}
