package dev.oneuiproject.oneui.app

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.NestedScrollView
import androidx.core.widget.SeslScrollable
import androidx.lifecycle.Lifecycle
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import dev.oneuiproject.oneui.delegates.FloatingScrollDelegate.ToolbarLayoutHost
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.layout.ToolbarLayout
import dev.oneuiproject.oneui.layout.ToolbarLayoutTestActivity
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

class FloatingScrollPauseTestActivity : AppCompatActivity(), ToolbarLayoutHost {
    lateinit var toolbar: ToolbarLayout
    lateinit var footer: View
    val fragment = PaddedScrollFragment()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
            android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
            android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        toolbar = ToolbarLayout(this)
        val content = FrameLayout(this).apply { id = View.generateViewId() }
        toolbar.addView(content, ViewGroup.LayoutParams(-1, -1))
        setContentView(toolbar)
        footer = View(this)
        toolbar.floatingBottomLayout.findViewById<FrameLayout>(R.id.tbl_footer_parent)
            .addView(footer, FrameLayout.LayoutParams(-1, 320))
        supportFragmentManager.beginTransaction().add(content.id, fragment).commitNow()
    }
    override fun getLayout(): ToolbarLayout = toolbar
}

class PaddedScrollFragment : AbsFloatingScrollFragment(0) {
    lateinit var scroll: NestedScrollView
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View =
        NestedScrollView(requireContext()).apply {
            scroll = this
            setPadding(0, 0, 0, BASE_PADDING)
            addView(View(context).apply { minimumHeight = 24000 }, FrameLayout.LayoutParams(-1, -2))
        }
    override fun getScrollingView() = scroll as SeslScrollable
    override fun autoApplyBottomPadding() = true

    companion object {
        const val BASE_PADDING = 34
    }
}

/**
 * A fragment is paused while still on screen, e.g. while the next activity animates in.
 * Its auto-applied bottom padding must stay, or a view scrolled to the end jumps.
 */
@RunWith(AndroidJUnit4::class)
class AbsFloatingScrollFragmentPauseTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)

    private fun withActivity(test: (FloatingScrollPauseTestActivity) -> Unit) {
        val intent = Intent(instrumentation.context, FloatingScrollPauseTestActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val activity = instrumentation.startActivitySync(intent) as FloatingScrollPauseTestActivity
        instrumentation.waitForIdleSync()
        try {
            await("Fragment resumes with its padding applied") {
                activity.fragment.isResumed && activity.fragment.scroll.paddingBottom == expectedPadding(activity) &&
                    activity.toolbar.getBottomOcclusion() > 0 && laidOut(activity)
            }
            test(activity)
        } finally {
            main { activity.finish() }
            instrumentation.waitForIdleSync()
        }
    }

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

    private fun laidOut(activity: FloatingScrollPauseTestActivity) = activity.fragment.scroll.let {
        it.isLaidOut && !it.isLayoutRequested && !activity.toolbar.isLayoutRequested
    }

    private fun expectedPadding(activity: FloatingScrollPauseTestActivity): Int {
        val scroll = activity.fragment.scroll
        val toolbar = activity.toolbar
        val location = IntArray(2).also(scroll::getLocationInWindow)
        val toolbarLocation = IntArray(2).also(toolbar::getLocationInWindow)
        val clipped = (location[1] + scroll.height - toolbarLocation[1] - toolbar.height +
            toolbar.paddingBottom).coerceAtLeast(0)
        return PaddedScrollFragment.BASE_PADDING + toolbar.getBottomOcclusion() + clipped
    }

    private fun setMaxLifecycle(activity: FloatingScrollPauseTestActivity, state: Lifecycle.State) {
        activity.supportFragmentManager.beginTransaction()
            .setMaxLifecycle(activity.fragment, state).commitNow()
    }

    @Test fun pausedFragmentKeepsPaddingAndScrollPosition() = withActivity { activity ->
        val scroll = activity.fragment.scroll
        main { scroll.scrollTo(0, Int.MAX_VALUE) }
        await("Scrolled to the end") { laidOut(activity) && !scroll.canScrollVertically(1) }
        var padding = 0
        var scrollY = 0
        main {
            padding = scroll.paddingBottom
            scrollY = scroll.scrollY
            assertTrue("Occlusion padding is applied", padding > PaddedScrollFragment.BASE_PADDING)
            setMaxLifecycle(activity, Lifecycle.State.STARTED)
            // Lay out while paused, as the window does while the next activity animates in.
            scroll.requestLayout()
        }
        await("Paused layout settles") { laidOut(activity) }
        main {
            assertFalse(activity.fragment.isResumed)
            assertEquals("Padding while paused", padding, scroll.paddingBottom)
            assertEquals("Scroll position while paused", scrollY, scroll.scrollY)
            setMaxLifecycle(activity, Lifecycle.State.RESUMED)
        }
        await("Resumed layout settles") { activity.fragment.isResumed && laidOut(activity) }
        main {
            assertEquals("Padding after resume", padding, scroll.paddingBottom)
            assertEquals("Scroll position after resume", scrollY, scroll.scrollY)
        }
    }

    // A back gesture starts the activity underneath and draws it before resuming it.
    @Test fun restartedFragmentKeepsPaddingAndScrollPositionBeforeResume() = withActivity { activity ->
        val scroll = activity.fragment.scroll
        main { scroll.scrollTo(0, Int.MAX_VALUE) }
        await("Scrolled to the end") { laidOut(activity) && !scroll.canScrollVertically(1) }
        var padding = 0
        var scrollY = 0
        main {
            padding = scroll.paddingBottom
            scrollY = scroll.scrollY
            setMaxLifecycle(activity, Lifecycle.State.STARTED)
        }
        val cover = instrumentation.startActivitySync(Intent(instrumentation.context,
            ToolbarLayoutTestActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        await("Covered activity stops") { !activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) }
        main { cover.finish() }
        await("Fragment restarts without resuming", details = {
            "activity=${activity.lifecycle.currentState} fragment=${activity.fragment.lifecycle.currentState} " +
                "laidOut=${scroll.isLaidOut} pending=${scroll.isLayoutRequested}/${activity.toolbar.isLayoutRequested}"
        }) {
            activity.lifecycle.currentState == Lifecycle.State.RESUMED &&
                activity.fragment.lifecycle.currentState == Lifecycle.State.STARTED && laidOut(activity)
        }
        main {
            assertEquals("Padding after restart", padding, scroll.paddingBottom)
            assertEquals("Scroll position after restart", scrollY, scroll.scrollY)
            setMaxLifecycle(activity, Lifecycle.State.RESUMED)
        }
        await("Resumed layout settles") { activity.fragment.isResumed && laidOut(activity) }
        main {
            assertEquals("Padding after resume", expectedPadding(activity), scroll.paddingBottom)
            assertEquals("Scroll position after resume", scrollY, scroll.scrollY)
        }
    }

    @Test fun occlusionChangedWhilePausedAppliesOnResume() = withActivity { activity ->
        val scroll = activity.fragment.scroll
        var padding = 0
        main {
            padding = scroll.paddingBottom
            setMaxLifecycle(activity, Lifecycle.State.STARTED)
            activity.footer.layoutParams = FrameLayout.LayoutParams(-1, 520)
        }
        await("Footer grows while paused") {
            activity.footer.height == 520 && activity.toolbar.getBottomOcclusion() >= 520 && laidOut(activity)
        }
        main {
            assertEquals("Paused fragment doesn't follow occlusion changes", padding, scroll.paddingBottom)
            setMaxLifecycle(activity, Lifecycle.State.RESUMED)
        }
        await("Resume applies the new occlusion", details = {
            "before=$padding padding=${scroll.paddingBottom} expected=${expectedPadding(activity)} " +
                "occlusion=${activity.toolbar.getBottomOcclusion()} footer=${activity.footer.height} " +
                "resumed=${activity.fragment.isResumed}"
        }) {
            laidOut(activity) && scroll.paddingBottom == expectedPadding(activity) && scroll.paddingBottom > padding
        }
    }
}
