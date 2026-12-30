package dev.oneuiproject.oneui.layout

import android.content.Intent
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import com.google.android.material.appbar.AppBarLayout
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Covers native floating-container feedback when fast scrolling starts with a hidden app bar. */
@RunWith(AndroidJUnit4::class)
class FloatingFastScrollTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)

    @Test fun alreadyHiddenFastScrollRestoresProjectionAfterRelease() = checkScroll()
    @Test fun canceledFastScrollRestoresHiddenAppBarProjection() = checkScroll(cancelGesture = true)
    @Test fun flingFromExpandedShowsHiddenAppBarProjection() = checkScroll(expanded = true, fling = true)
    @Test fun flingFromCollapsedShowsHiddenAppBarProjection() = checkScroll(fling = true)

    private fun checkScroll(expanded: Boolean = false, fling: Boolean = false, cancelGesture: Boolean = false) {
        val activity = instrumentation.startActivitySync(Intent(instrumentation.context,
            ToolbarLayoutTestActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as ToolbarLayoutTestActivity
        val layout = activity.toolbarLayout
        lateinit var recycler: RecyclerView
        var pressed = false
        var x = 0f
        var y = 0f
        var downTime = 0L
        try {
            main {
                recycler = RecyclerView(layout.context).apply {
                    layoutManager = LinearLayoutManager(context)
                    adapter = RowsAdapter()
                    seslSetFastScrollerEnabled(true)
                }
                layout.addView(recycler, FrameLayout.LayoutParams(-1, -1))
                layout.addView(View(layout.context), ToolbarLayout.ToolbarLayoutParams(-1, 80).apply {
                    layoutLocation = ToolbarLayout.TOP_FLOATING
                })
                layout.bindScrollable(recycler)
            }
            await("RecyclerView and floating bar layout") {
                recycler.hasWindowFocus() && recycler.isLaidOut && recycler.childCount > 0 &&
                    layout.floatingTopLayout.isLaidOut && !layout.isLayoutRequested
            }
            main { layout.setExpanded(expanded, false) }
            val initialState = if (expanded) AppBarLayout.SESL_STATE_EXPANDED else AppBarLayout.SESL_STATE_COLLAPSED
            await("Initial app-bar state") { layout.appBarLayout.seslGetCurrentAppBarState() == initialState }

            if (fling) {
                main {
                    x = recycler.width / 2f
                    y = recycler.height * .85f
                    downTime = SystemClock.uptimeMillis()
                    touch(recycler, downTime, MotionEvent.ACTION_DOWN, x, y)
                    pressed = true
                }
                repeat(4) {
                    SystemClock.sleep(16)
                    main {
                        y -= recycler.height * .18f
                        touch(recycler, downTime, MotionEvent.ACTION_MOVE, x, y)
                    }
                }
                SystemClock.sleep(16)
                main {
                    touch(recycler, downTime, MotionEvent.ACTION_UP, x, y)
                    pressed = false
                }
                await("RecyclerView fling settles") { recycler.scrollState == RecyclerView.SCROLL_STATE_IDLE }
            } else {
                main {
                    layout.appBarLayout.seslSetHide(false)
                    (recycler.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(100, 0)
                }
                await("Hidden app bar and middle list position") {
                    layout.appBarLayout.seslGetCurrentAppBarState() == AppBarLayout.SESL_STATE_HIDE &&
                        (recycler.layoutManager as LinearLayoutManager).findFirstVisibleItemPosition() == 100 &&
                        layout.floatingTopLayout.projectionView.alpha == 1f
                }
                main {
                    recycler.scrollBy(0, 1)
                    val scroller = RecyclerView::class.java.getDeclaredField("mFastScroller").apply {
                        isAccessible = true
                    }.get(recycler)
                    val thumb = scroller.javaClass.getDeclaredField("mThumbImage").apply {
                        isAccessible = true
                    }.get(scroller) as View
                    x = thumb.x + thumb.width / 2f
                    y = thumb.y + thumb.height / 2f
                    downTime = SystemClock.uptimeMillis()
                    touch(recycler, downTime, MotionEvent.ACTION_DOWN, x, y)
                    pressed = true
                    assertTrue("The native fast-scroll thumb is pressed", thumb.isPressed)
                }
                await("Both floating containers hide while the thumb is held") {
                    layout.floatingToolbarLayout.alpha == 0f && layout.floatingTopLayout.alpha == 0f
                }
                main {
                    touch(recycler, downTime,
                        if (cancelGesture) MotionEvent.ACTION_CANCEL else MotionEvent.ACTION_UP, x, y)
                    pressed = false
                }
            }
            await("Hidden app bar and projection background after scrolling") {
                layout.appBarLayout.seslHasAppBarState(AppBarLayout.SESL_STATE_HIDE) &&
                    layout.floatingToolbarLayout.alpha == 1f && layout.floatingTopLayout.alpha == 1f &&
                    layout.floatingTopLayout.projectionView.alpha == 1f
            }
        } finally {
            main {
                if (pressed) touch(recycler, downTime, MotionEvent.ACTION_CANCEL, x, y)
                activity.finish()
            }
            instrumentation.waitForIdleSync()
        }
    }

    private class RowsAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount() = 200
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            object : RecyclerView.ViewHolder(TextView(parent.context).apply {
                layoutParams = RecyclerView.LayoutParams(-1, 120)
            }) {}
        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            (holder.itemView as TextView).text = "Item $position"
        }
    }

    private fun touch(recycler: RecyclerView, downTime: Long, action: Int, x: Float, y: Float) {
        val event = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, x, y, 0).apply {
            source = InputDevice.SOURCE_TOUCHSCREEN
        }
        try { assertTrue("RecyclerView handles the gesture", recycler.dispatchTouchEvent(event)) }
        finally { event.recycle() }
    }

    private fun await(description: String, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        var ready = false
        while (!ready && SystemClock.uptimeMillis() < deadline) {
            main { ready = condition() }
            if (!ready) SystemClock.sleep(20)
        }
        assertTrue(description, ready)
    }
}
