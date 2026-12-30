package dev.oneuiproject.oneui.navigation

import android.animation.Animator
import android.animation.ValueAnimator
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.Choreographer
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentContainerView
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavOptions
import androidx.navigation.createGraph
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.fragment.fragment
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import dev.oneuiproject.oneui.layout.ToolbarLayout
import dev.oneuiproject.oneui.widget.BottomTabLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

/** Takes a while to build its view, as a heavy list screen does. */
class SlowViewDestination : Fragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        SystemClock.sleep(150)
        return TextView(inflater.context)
    }

    // No animation: SESL's default fragment fade would otherwise decide when the view shows.
    override fun onCreateAnimator(transit: Int, enter: Boolean, nextAnim: Int): Animator =
        ValueAnimator.ofFloat(0f, 1f).setDuration(0)
}

class NavigationToolbarTimingActivity : AppCompatActivity() {
    lateinit var toolbar: ToolbarLayout
    lateinit var host: NavHostFragment

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        toolbar = ToolbarLayout(this)
        setContentView(toolbar)
        val container = FragmentContainerView(this).apply { id = View.generateViewId() }
        toolbar.addView(container, FrameLayout.LayoutParams(-1, -1))
        host = NavHostFragment()
        supportFragmentManager.beginTransaction().add(container.id, host).commitNow()
        host.navController.graph = host.navController.createGraph(startDestination = START) {
            fragment<SlowViewDestination>(START) { label = "First" }
            fragment<SlowViewDestination>(SECOND) { label = "Second" }
            fragment<Fragment>(VIEWLESS) { label = "Viewless" }
        }
        val tabs = BottomTabLayout(this, null)
        tabs.bottomTabLayoutMenu.add(0, START, 0, "First")
        tabs.bottomTabLayoutMenu.add(0, SECOND, 0, "Second")
        tabs.bottomTabLayoutMenu.add(0, VIEWLESS, 0, "Viewless")
        toolbar.setupNavigation(tabs, host)
    }

    companion object {
        const val START = 101
        const val SECOND = 102
        const val VIEWLESS = 103
    }
}

/**
 * The title changes in the frame where the new destination's view first shows, not when navigation is
 * requested. A tab tap runs inside a frame (input), so a title set right away was drawn in that frame,
 * over the previous destination, until the new one was built.
 */
@RunWith(AndroidJUnit4::class)
class NavigationToolbarTimingTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)

    /** One drawn frame: the title, and the labels of the destinations whose views are on screen. */
    private data class Frame(val title: String, val shown: List<String>)

    private fun NavigationToolbarTimingActivity.shownDestinations(): List<String> {
        val entries = host.navController.currentBackStack.value
        return host.childFragmentManager.fragments
            .filter { it.view?.isAttachedToWindow == true }
            .mapNotNull { f -> entries.firstOrNull { it.id == f.tag }?.destination?.label?.toString() }
    }

    private fun withActivity(block: (NavigationToolbarTimingActivity) -> Unit) {
        val activity = instrumentation.startActivitySync(
            Intent(instrumentation.context, NavigationToolbarTimingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ) as NavigationToolbarTimingActivity
        try {
            await("the start destination") {
                activity.lifecycle.currentState == Lifecycle.State.RESUMED &&
                    activity.shownDestinations() == listOf("First") && activity.toolbar.expandedTitle.toString() == "First"
            }
            block(activity)
        } finally {
            main { activity.finish() }
            instrumentation.waitForIdleSync()
        }
    }

    private fun await(description: String, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (SystemClock.uptimeMillis() < deadline) {
            var ready = false
            main { ready = condition() }
            if (ready) return
            SystemClock.sleep(10)
        }
        fail("Timed out waiting for $description")
    }

    /** Runs [navigate] inside a frame, as a tap does, and records every frame until [shown] is on screen and settled. */
    private fun NavigationToolbarTimingActivity.framesFor(shown: String, navigate: () -> Unit): List<Frame> {
        val frames = mutableListOf<Frame>()
        // Drawn frames only: a frame skipped in pre-draw never shows.
        val recorder = ViewTreeObserver.OnDrawListener {
            frames += Frame(toolbar.expandedTitle.toString(), shownDestinations())
        }
        main {
            toolbar.viewTreeObserver.addOnDrawListener(recorder)
            Choreographer.getInstance().postFrameCallback { navigate() }
        }
        await("$shown on screen") {
            toolbar.invalidate() // Switches that cancel out redraw nothing.
            shownDestinations() == listOf(shown) && frames.any { it.shown == listOf(shown) }
        }
        // A few more frames, so a late title change would be recorded too.
        repeat(3) { main { toolbar.invalidate() }; SystemClock.sleep(20) }
        main { toolbar.viewTreeObserver.removeOnDrawListener(recorder) }
        return frames
    }

    private fun assertTitleMatchesContent(frames: List<Frame>, shown: String) {
        val mismatched = frames.filter { it.shown.size == 1 && it.title != it.shown.single() }
        assertTrue("Frames with another destination's title: $mismatched (all: $frames)", mismatched.isEmpty())
        assertTrue("No frame showed $shown: $frames", frames.any { it.shown == listOf(shown) && it.title == shown })
    }

    private val asTab = NavOptions.Builder()
        .setLaunchSingleTop(true)
        .setRestoreState(true)
        .setPopUpTo(NavigationToolbarTimingActivity.START, inclusive = false, saveState = true)
        .build()

    @Test fun titleWaitsForTheNewDestinationsFirstFrame() = withActivity { activity ->
        val frames = activity.framesFor("Second") { activity.host.navController.navigate(NavigationToolbarTimingActivity.SECOND, null, asTab) }
        assertTitleMatchesContent(frames, "Second")
    }

    @Test fun titleWaitsWhenReturningToTheStartDestination() = withActivity { activity ->
        activity.framesFor("Second") { activity.host.navController.navigate(NavigationToolbarTimingActivity.SECOND, null, asTab) }
        val frames = activity.framesFor("First") { activity.host.navController.navigate(NavigationToolbarTimingActivity.START, null, asTab) }
        assertTitleMatchesContent(frames, "First")
    }

    @Test fun titleWaitsWhenPoppingBack() = withActivity { activity ->
        activity.framesFor("Second") { activity.host.navController.navigate(NavigationToolbarTimingActivity.SECOND) }
        val frames = activity.framesFor("First") { activity.host.navController.popBackStack() }
        assertTitleMatchesContent(frames, "First")
    }

    @Test fun rapidSwitchesEndOnTheLastDestinationsTitle() = withActivity { activity ->
        val frames = activity.framesFor("First") {
            activity.host.navController.navigate(NavigationToolbarTimingActivity.SECOND, null, asTab)
            activity.host.navController.navigate(NavigationToolbarTimingActivity.START, null, asTab)
        }
        assertTitleMatchesContent(frames, "First")
        main { assertEquals("First", activity.toolbar.expandedTitle.toString()) }
    }

    @Test fun viewlessDestinationGetsItsTitleWhenStarted() = withActivity { activity ->
        main { activity.host.navController.navigate(NavigationToolbarTimingActivity.VIEWLESS, null, asTab) }
        await("the viewless destination's title") { activity.toolbar.expandedTitle.toString() == "Viewless" }
    }
}
