package dev.oneuiproject.oneui.navigation

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentContainerView
import androidx.navigation.createGraph
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.fragment.fragment
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.layout.internal.controller.RestoreAppBarState
import dev.oneuiproject.oneui.layout.ToolbarLayout
import dev.oneuiproject.oneui.widget.BottomTabLayout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicInteger

class NavigationBindingTestActivity : AppCompatActivity() {
    lateinit var root: FrameLayout
    lateinit var toolbar: ToolbarLayout
    lateinit var tabs: BottomTabLayout
    lateinit var host: NavHostFragment
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
            android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
            android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        root = FrameLayout(this)
        toolbar = ToolbarLayout(this)
        tabs = BottomTabLayout(this, null)
        root.addView(toolbar)
        setContentView(root)
        host = addHost("first", "second")
        tabs.bottomTabLayoutMenu.add(0, 101, 0, "First")
        tabs.bottomTabLayoutMenu.add(0, 102, 0, "Second")
        toolbar.setupNavigation(tabs, host)
    }
    fun addHost(first: String, second: String): NavHostFragment {
        val container = FragmentContainerView(this).apply { id = View.generateViewId() }
        root.addView(container, FrameLayout.LayoutParams(1, 1))
        val navHost = NavHostFragment()
        supportFragmentManager.beginTransaction().add(container.id, navHost).commitNow()
        navHost.navController.graph = navHost.navController.createGraph(startDestination = 101) {
            fragment<Fragment>(101) { label = first }
            fragment<Fragment>(102) { label = second }
        }
        return navHost
    }
}

@RunWith(AndroidJUnit4::class)
class NavigationBindingTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)
    private fun await(condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (SystemClock.uptimeMillis() < deadline) {
            var ready = false
            main { ready = condition() }
            if (ready) return
            SystemClock.sleep(10)
        }
        fail("Timed out waiting for navigation content")
    }
    private fun addContent(activity: NavigationBindingTestActivity, height: Int): FrameLayout {
        val scroll = NestedScrollView(activity).apply {
            addView(View(activity).apply { minimumHeight = height }, FrameLayout.LayoutParams(-1, -2))
        }
        return FrameLayout(activity).apply {
            addView(scroll, FrameLayout.LayoutParams(-1, -1))
            activity.root.addView(this, FrameLayout.LayoutParams(300, 300))
        }
    }
    private fun withActivity(block: (NavigationBindingTestActivity) -> Unit) {
        val activity = instrumentation.startActivitySync(Intent(instrumentation.context, NavigationBindingTestActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as NavigationBindingTestActivity
        val readyDeadline = SystemClock.uptimeMillis() + 5_000
        var ready = false
        while (!ready && SystemClock.uptimeMillis() < readyDeadline) {
            main { ready = activity.lifecycle.currentState == androidx.lifecycle.Lifecycle.State.RESUMED &&
                activity.toolbar.isAttachedToWindow && !activity.supportFragmentManager.isStateSaved }
            if (!ready) SystemClock.sleep(10)
        }
        try { assertTrue("Navigation test activity did not resume", ready); block(activity) } finally { main { activity.finish() }; instrumentation.waitForIdleSync() }
    }

    @Test fun rebindingDisconnectsOldControllerAndDestructionClearsBinding() = withActivity { activity ->
        main {
            val old = activity.host
            val replacement = activity.addHost("replacement", "replacement second")
            activity.toolbar.setupNavigation(activity.tabs, replacement)
            // A destination's title is shown with the destination, so let its transaction run.
            replacement.childFragmentManager.executePendingTransactions()
            assertEquals("replacement", activity.toolbar.expandedTitle.toString())
            old.navController.navigate(102)
            old.childFragmentManager.executePendingTransactions()
            assertEquals("replacement", activity.toolbar.expandedTitle.toString())
            activity.toolbar.setupNavigation(activity.tabs, replacement)
            replacement.navController.navigate(102)
            replacement.childFragmentManager.executePendingTransactions()
            assertEquals("replacement second", activity.toolbar.expandedTitle.toString())
        }
        main { activity.finish() }
        instrumentation.waitForIdleSync()
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (!activity.isDestroyed && SystemClock.uptimeMillis() < deadline) SystemClock.sleep(10)
        main { assertNull(activity.toolbar.getTag(R.id.tag_bottom_navigation_binding)) }
    }

    @Test fun detachedToolbarStopsUpdatesAndReattachmentSynchronizesCurrentDestination() = withActivity { activity ->
        main {
            assertEquals("first", activity.toolbar.expandedTitle.toString())
            activity.root.removeView(activity.toolbar)
            activity.host.navController.navigate(102)
            activity.host.childFragmentManager.executePendingTransactions()
            assertEquals("first", activity.toolbar.expandedTitle.toString())
            activity.root.addView(activity.toolbar)
            assertEquals("second", activity.toolbar.expandedTitle.toString())
        }
    }

    @Test fun savedCollapsedStateStopsWaitingWhenAppBarCannotChange() = withActivity { activity ->
        val attempts = AtomicInteger()
        lateinit var content: FrameLayout
        lateinit var restoreAppBarState: RestoreAppBarState
        main { content = addContent(activity, 50) }
        await { content.isLaidOut && !content.isLayoutRequested }
        main {
            restoreAppBarState = RestoreAppBarState(activity.toolbar, { true }, { attempts.incrementAndGet() }, { content }, restoreHidden = { false })
            restoreAppBarState.schedule()
        }
        SystemClock.sleep(500)
        val settledAttempts = attempts.get()
        assertTrue("Restoration must attempt to apply the saved collapsed state", settledAttempts > 0)
        SystemClock.sleep(250)
        assertEquals(settledAttempts, attempts.get())
        main { restoreAppBarState.schedule(); restoreAppBarState.cancel() }
        SystemClock.sleep(250)
        assertEquals(settledAttempts, attempts.get())
    }

    @Test fun savedCollapsedStateWaitsForDestinationAttachment() = withActivity { activity ->
        val attempts = AtomicInteger()
        var destination: View? = null
        lateinit var content: FrameLayout
        lateinit var reset: RestoreAppBarState
        main {
            content = addContent(activity, 50)
            reset = RestoreAppBarState(activity.toolbar, { attempts.get() == 0 },
                { attempts.incrementAndGet() }, { destination }, restoreHidden = { false })
            reset.schedule()
            activity.toolbar.viewTreeObserver.dispatchOnPreDraw() // Navigation may still be waiting for its fragment transaction.
            assertEquals(0, attempts.get())
            destination = FrameLayout(activity) // The incoming view is not attached yet.
            activity.toolbar.viewTreeObserver.dispatchOnPreDraw()
            assertEquals(0, attempts.get())
            destination = content
        }
        await { attempts.get() == 1 }
        main { reset.cancel() }
    }

    @Test fun initialStateWaitsForLayoutCorrectionToSettle() = withActivity { activity ->
        lateinit var content: FrameLayout
        main { content = addContent(activity, 50) }
        await { content.isLaidOut && !content.isLayoutRequested }
        main {
            var settled = false
            var hidden = true
            var restored = false
            val reset = RestoreAppBarState(activity.toolbar, { hidden }, { hidden = false }, { content },
                isContentSettled = { settled }, onStateRestored = { restored = true })
            reset.schedule()
            activity.toolbar.viewTreeObserver.dispatchOnPreDraw()
            assertTrue(hidden)
            assertFalse(restored)
            assertTrue(reset.isPending())
            settled = true
            activity.toolbar.viewTreeObserver.dispatchOnPreDraw()
            activity.toolbar.viewTreeObserver.dispatchOnPreDraw()
            assertTrue(hidden)
            assertTrue(restored)
            assertFalse(reset.isPending())
        }
    }

}
