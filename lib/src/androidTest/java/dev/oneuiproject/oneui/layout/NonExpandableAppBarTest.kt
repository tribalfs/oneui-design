package dev.oneuiproject.oneui.layout

import android.content.Intent
import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.updatePadding
import androidx.core.widget.NestedScrollView
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.google.android.material.appbar.AppBarLayout
import dev.oneuiproject.oneui.app.AbsFloatingScrollActivity
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import dev.oneuiproject.oneui.design.test.R as TestR

/** A details screen with `app:expandable="false"`; pads its page by the bottom occlusion only, as consumers do. */
class NonExpandableAppBarTestActivity : AbsFloatingScrollActivity() {
    lateinit var toolbarLayout: ToolbarLayout
    lateinit var scroll: NestedScrollView
    lateinit var lastRow: TextView
    lateinit var bottomBar: View
    private lateinit var content: LinearLayout
    private var contentBottom = 0

    override fun getLayout() = toolbarLayout
    override fun getScrollingView() = scroll

    override fun onBottomOcclusionChanged(bottomOcclusion: Int, navBarInset: Int, ablCurrentHeight: Int) {
        content.updatePadding(bottom = contentBottom + bottomOcclusion)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = layoutInflater.inflate(TestR.layout.test_toolbar_non_expandable, null)
        toolbarLayout = root.findViewById(TestR.id.test_non_expandable_toolbar)
        scroll = root.findViewById(TestR.id.test_non_expandable_scroll)
        content = root.findViewById(TestR.id.test_non_expandable_content)
        bottomBar = root.findViewById(TestR.id.test_non_expandable_bottom_bar)
        contentBottom = content.paddingBottom
        // About three screens of rows, so the page scrolls well past the bar's height.
        val rowHeight = (72 * resources.displayMetrics.density).toInt()
        val rows = 3 * resources.displayMetrics.heightPixels / rowHeight
        repeat(rows) { index ->
            content.addView(TextView(this).apply { text = "Row $index" }, LinearLayout.LayoutParams(-1, rowHeight))
        }
        lastRow = TextView(this).apply { text = "Last row" }
        content.addView(lastRow, LinearLayout.LayoutParams(-1, rowHeight))
        setContentView(root)
    }
}

/**
 * A ToolbarLayout that can't expand opens with its collapsed bar, hides it while the page scrolls, shows it again
 * at the top, and lets the end of the page clear the floating bottom bar. Its bar was once shorter than its own
 * collapsed height (the status bar inset left out), so it opened hidden, and the top of the page pushed it down to
 * a collapsed state it could not leave.
 */
@RunWith(AndroidJUnit4::class)
class NonExpandableAppBarTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)
    private lateinit var activity: NonExpandableAppBarTestActivity
    private val appBar get() = activity.toolbarLayout.appBarLayout

    private fun await(description: String, details: () -> String = { describe() }, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (SystemClock.uptimeMillis() < deadline) {
            var ready = false
            main { ready = condition() }
            if (ready) return
            SystemClock.sleep(16)
        }
        var diagnostic = ""
        main { diagnostic = details() }
        fail("$description: $diagnostic")
    }

    private fun describe() = "top=${appBar.top}, bottom=${appBar.bottom}, height=${appBar.height}, " +
        "collapsedHeight=${appBar.seslGetCollapsedHeight()}, state=${appBar.seslGetCurrentAppBarState()}, " +
        "hided=${appBar.seslIsHided()}, scrollY=${activity.scroll.scrollY}"

    private fun withActivity(block: () -> Unit) {
        activity = instrumentation.startActivitySync(Intent(instrumentation.context,
            NonExpandableAppBarTestActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as NonExpandableAppBarTestActivity
        try {
            awaitLaidOut()
            block()
        } finally {
            main { activity.finish() }
            instrumentation.waitForIdleSync()
        }
    }

    private fun awaitLaidOut() = await("The page lays out") {
        activity.toolbarLayout.isLaidOut && !activity.toolbarLayout.isLayoutRequested && appBar.isLaidOut &&
            !appBar.isLayoutRequested && activity.lastRow.isLaidOut && activity.bottomBar.height > 0
    }

    private fun awaitCollapsed(description: String) = await(description) {
        appBar.height == appBar.seslGetCollapsedHeight().toInt() && appBar.top == 0 && !appBar.seslIsHided() &&
            appBar.seslGetCurrentAppBarState() == AppBarLayout.SESL_STATE_COLLAPSED && !appBar.isLayoutRequested
    }

    private fun awaitHidden(description: String) = await(description) { appBar.seslIsHided() && appBar.bottom == 0 }

    private fun touch(action: Int, down: Long, x: Float, y: Float) {
        val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0)
            .apply { source = InputDevice.SOURCE_TOUCHSCREEN }
        try { instrumentation.sendPointerSync(event) } finally { event.recycle() }
    }

    /** A finger drag over the page, between fractions of its visible height, so SESL sees real nested scrolls. */
    private fun drag(from: Float, to: Float) {
        val area = Rect()
        main { activity.scroll.getGlobalVisibleRect(area) }
        val x = area.exactCenterX()
        val fromY = area.top + area.height() * from
        val toY = area.top + area.height() * to
        val down = SystemClock.uptimeMillis()
        touch(MotionEvent.ACTION_DOWN, down, x, fromY)
        for (step in 1..20) {
            SystemClock.sleep(10)
            touch(MotionEvent.ACTION_MOVE, down, x, fromY + (toY - fromY) * step / 20)
        }
        touch(MotionEvent.ACTION_UP, down, x, toY)
        instrumentation.waitForIdleSync()
    }

    private fun dragUp() = drag(0.7f, 0.2f)

    /** Back to the top of the page, then a pull down from there, as a reader returning to the title does. */
    private fun dragToTop() {
        repeat(15) {
            var atTop = false
            main { atTop = !activity.scroll.canScrollVertically(-1) }
            if (atTop) return@repeat
            drag(0.2f, 0.8f)
        }
        drag(0.2f, 0.8f)
        SystemClock.sleep(300)
        instrumentation.waitForIdleSync()
    }

    private fun dragToEnd() {
        repeat(20) {
            var atEnd = false
            main { atEnd = !activity.scroll.canScrollVertically(1) }
            if (atEnd) return@repeat
            dragUp()
        }
        SystemClock.sleep(300)
        instrumentation.waitForIdleSync()
    }

    @Test fun opensCollapsedNotHidden() = withActivity {
        main {
            val toolbarHeight = activity.resources.getDimensionPixelSize(
                androidx.appcompat.R.dimen.sesl_action_bar_height_with_padding)
            // Edge to edge, the collapsed height includes the status bar; without it this test proves nothing.
            assertTrue("The collapsed height includes the status bar inset: ${describe()}",
                appBar.seslGetCollapsedHeight() > toolbarHeight)
        }
        awaitCollapsed("A non-expandable bar opens collapsed, as tall as its collapsed height")
    }

    @Test fun hidesWhileScrolledAndShowsAgainAtTheTop() = withActivity {
        awaitCollapsed("Opens collapsed")
        var highestOffset = Int.MIN_VALUE
        val listener = AppBarLayout.OnOffsetChangedListener { _, offset -> highestOffset = maxOf(highestOffset, offset) }
        main { appBar.addOnOffsetChangedListener(listener) }
        try {
            dragUp()
            awaitHidden("Scrolling the page up hides the bar")
            dragToTop()
            awaitCollapsed("At the top of the page the bar shows again, collapsed")
            dragUp()
            awaitHidden("Scrolling up again hides the bar again")
            main { assertTrue("The bar never moved below its collapsed place; highest offset $highestOffset", highestOffset <= 0) }
        } finally {
            main { appBar.removeOnOffsetChangedListener(listener) }
        }
    }

    @Test fun endOfThePageClearsTheBottomBarAfterReturningToTheTop() = withActivity {
        awaitCollapsed("Opens collapsed")
        dragUp()
        dragToTop()
        dragToEnd()
        await("The last row ends above the floating bottom bar", details = {
            val row = IntArray(2).also(activity.lastRow::getLocationInWindow)
            val bar = IntArray(2).also(activity.bottomBar::getLocationInWindow)
            "lastRowBottom=${row[1] + activity.lastRow.height}, bottomBarTop=${bar[1]}, ${describe()}"
        }) {
            val row = IntArray(2).also(activity.lastRow::getLocationInWindow)
            val bar = IntArray(2).also(activity.bottomBar::getLocationInWindow)
            !activity.scroll.canScrollVertically(1) && row[1] + activity.lastRow.height <= bar[1]
        }
    }

    @Test fun opensCollapsedAgainAfterRecreation() = withActivity {
        awaitCollapsed("Opens collapsed")
        val old = activity
        main { old.recreate() }
        await("The recreated activity resumes", details = { "" }) {
            val replacement = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                .filterIsInstance<NonExpandableAppBarTestActivity>().firstOrNull { it !== old }
            if (replacement != null) activity = replacement
            replacement != null
        }
        awaitLaidOut()
        awaitCollapsed("The recreated bar opens collapsed")
        dragUp()
        awaitHidden("The recreated bar still hides while the page scrolls")
    }
}
