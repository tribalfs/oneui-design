package dev.oneuiproject.oneuiexample.ui.main

import android.content.Intent
import android.os.SystemClock
import android.view.View
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import com.google.android.material.appbar.AppBarLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Covers the retained thumb-position refresh after rebuilding scrollbar geometry. */
@RunWith(AndroidJUnit4::class)
class FastScrollerLayoutTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)

    @Test fun topOffsetChangeKeepsThumbAtCurrentListPosition() = checkOffsetChange(top = true)
    @Test fun bottomOffsetChangeKeepsThumbAtCurrentListPosition() = checkOffsetChange(top = false)
    @Test fun offsetChangesKeepHiddenThumbHidden() = checkOffsetChange(top = true, hidden = true)

    private fun checkOffsetChange(top: Boolean, hidden: Boolean = false) {
        val activity = instrumentation.startActivitySync(Intent(instrumentation.targetContext,
            FastScrollerTestActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as FastScrollerTestActivity
        val recycler = activity.recycler
        val manager = recycler.layoutManager as LinearLayoutManager
        try {
            main { activity.toolbar.setExpanded(false, false) }
            await("Uniform fixture reaches collapsed layout") {
                recycler.childCount > 0 &&
                    activity.toolbar.appBarLayout.seslGetCurrentAppBarState() == AppBarLayout.SESL_STATE_COLLAPSED
            }
            main { manager.scrollToPositionWithOffset(100, -40) }
            await("Fixture reaches the middle of the list") { manager.findFirstVisibleItemPosition() == 100 }
            lateinit var scroller: Any
            lateinit var thumb: View
            fun field(name: String) = scroller.javaClass.getDeclaredField(name).apply { isAccessible = true }
            fun fraction() = (thumb.y + thumb.height / 2f - field("mThumbOffset").getFloat(scroller)) /
                field("mThumbRange").getFloat(scroller)
            main {
                recycler.scrollBy(0, 1)
                scroller = checkNotNull(RecyclerView::class.java.getDeclaredField("mFastScroller").apply {
                    isAccessible = true
                }.get(recycler))
                thumb = field("mThumbImage").get(scroller) as View
            }
            // Let the ordinary show animation finish, or the normal timeout hide the thumb.
            if (hidden) await("Thumb fades without a content scroll") {
                field("mState").getInt(scroller) == 0 && thumb.alpha == 0f
            } else SystemClock.sleep(200)
            main {
                val beforePosition = manager.findFirstVisibleItemPosition()
                val beforeTop = manager.getDecoratedTop(manager.findViewByPosition(beforePosition)!!)
                val beforeFraction = fraction()
                val beforeState = field("mState").getInt(scroller)
                val beforeAlpha = thumb.alpha
                assertTrue("The thumb represents a middle-list position", beforeFraction > .1f && beforeFraction < .9f)
                fun verify() {
                    assertEquals("Offsets preserve the thumb's list fraction", beforeFraction, fraction(), .0001f)
                    assertEquals("Offsets preserve visibility state", beforeState, field("mState").getInt(scroller))
                    assertEquals("Offsets preserve visibility alpha", beforeAlpha, thumb.alpha, 0f)
                    assertEquals("Offsets do not seek the list", beforePosition, manager.findFirstVisibleItemPosition())
                    assertEquals("Offsets preserve the row's pixel offset", beforeTop,
                        manager.getDecoratedTop(manager.findViewByPosition(beforePosition)!!))
                }
                if (top) {
                    recycler.seslSetScrollBarTopOffset(field("mScrollBarTopOffset").getInt(scroller) + 40)
                    verify()
                }
                if (!top || hidden) {
                    recycler.seslSetScrollBarBottomOffset(field("mScrollBarTopOffset").getInt(scroller) +
                        field("mScrollBarBottomOffset").getInt(scroller) + 40)
                    verify()
                }
            }
        } finally {
            main { activity.finish() }
            instrumentation.waitForIdleSync()
        }
    }

    private fun await(description: String, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 15_000
        var ready = false
        while (!ready && SystemClock.uptimeMillis() < deadline) {
            main { ready = condition() }
            if (!ready) SystemClock.sleep(20)
        }
        assertTrue(description, ready)
    }
}
