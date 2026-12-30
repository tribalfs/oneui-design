package dev.oneuiproject.oneui.navigation

import android.animation.Animator
import android.animation.ObjectAnimator
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.SeslScrollable
import androidx.fragment.app.FragmentContainerView
import androidx.navigation.NavOptions
import androidx.navigation.createGraph
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.fragment.fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import com.google.android.material.appbar.AppBarLayout
import dev.oneuiproject.oneui.app.AbsFloatingScrollFragment
import dev.oneuiproject.oneui.delegates.FloatingScrollDelegate.ToolbarLayoutHost
import dev.oneuiproject.oneui.layout.ToolbarLayout
import dev.oneuiproject.oneui.widget.BottomTabLayout
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A list that switches with a slow fade-through: leaving, it fades out over the first half; arriving, it
 * stays transparent for that half, then fades in.
 */
class SharedAxisListDestination : AbsFloatingScrollFragment(0) {
    lateinit var list: RecyclerView

    override fun onCreateAnimator(transit: Int, enter: Boolean, nextAnim: Int): Animator =
        ObjectAnimator.ofFloat(null, View.ALPHA, *if (enter) floatArrayOf(0f, 0f, 1f) else floatArrayOf(1f, 0f, 0f))
            .setDuration(1_200)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        list = RecyclerView(requireContext()).apply {
            id = android.R.id.list
            layoutManager = LinearLayoutManager(context)
            adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
                override fun getItemCount() = 200
                override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
                    object : RecyclerView.ViewHolder(TextView(parent.context).apply {
                        layoutParams = RecyclerView.LayoutParams(-1, 120)
                    }) {}
                override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                    (holder.itemView as TextView).text = "Item $position"
                }
            }
        }
        return list
    }
    override fun getScrollingView() = list as SeslScrollable
}

class FadeThroughAppBarActivity : AppCompatActivity(), ToolbarLayoutHost {
    lateinit var toolbar: ToolbarLayout
    lateinit var host: NavHostFragment
    override fun getLayout() = toolbar

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        toolbar = ToolbarLayout(this)
        setContentView(toolbar)
        val container = FragmentContainerView(this).apply { id = View.generateViewId() }
        toolbar.addView(container, FrameLayout.LayoutParams(-1, -1))
        host = NavHostFragment()
        supportFragmentManager.beginTransaction().add(container.id, host).commitNow()
        host.navController.graph = host.navController.createGraph(startDestination = SHOWN) {
            fragment<SharedAxisListDestination>(SHOWN) { label = "Shown" }
            fragment<SharedAxisListDestination>(HIDDEN) { label = "Hidden" }
        }
        val tabs = BottomTabLayout(this, null)
        tabs.bottomTabLayoutMenu.add(0, SHOWN, 0, "Shown")
        tabs.bottomTabLayoutMenu.add(0, HIDDEN, 0, "Hidden")
        toolbar.setupNavigation(tabs, host)
    }

    companion object {
        /** A tab left with its app bar shown, as Home. */
        const val SHOWN = 101
        /** A tab scrolled until its app bar hid, as Transactions. */
        const val HIDDEN = 102
    }
}

/**
 * Tabs that switch with a fade-through (the previous destination fades out, then the new one fades in) and
 * keep different app-bar states. The shared content area moves with the app bar, so the app bar takes the new
 * destination's state only once the new destination shows: before that, the previous destination is still
 * fading out there and jumped by the app bar's height. The new destination is never shown under the previous
 * destination's app bar, and its title changes in the same frame.
 */
@RunWith(AndroidJUnit4::class)
class FadeThroughAppBarTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)

    private val asTab = NavOptions.Builder()
        .setLaunchSingleTop(true)
        .setRestoreState(true)
        .setPopUpTo(FadeThroughAppBarActivity.SHOWN, inclusive = false, saveState = true)
        .build()

    /** One drawn frame while switching: how much the new destination shows, the app-bar state and the title. */
    private data class Frame(val incomingAlpha: Float, val hidden: Boolean, val title: String)

    @Test fun appBarAndTitleChangeWhenTheNewDestinationShows() {
        val activity = instrumentation.startActivitySync(Intent(instrumentation.context, FadeThroughAppBarActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as FadeThroughAppBarActivity
        val layout = activity.toolbar
        fun destination() = activity.host.childFragmentManager.primaryNavigationFragment
        fun hidden() = layout.appBarLayout.seslHasAppBarState(AppBarLayout.SESL_STATE_HIDE)
        try {
            fun settled(title: String) = (destination() as? SharedAxisListDestination)?.list?.isLaidOut == true &&
                destination()?.view?.alpha == 1f && layout.expandedTitle.toString() == title && !layout.isLayoutRequested
            await("the first tab") { settled("Shown") }
            main { layout.setExpanded(false, false) }
            await("the first tab's app bar shown") { !hidden() && !layout.isLayoutRequested }
            main { activity.host.navController.navigate(FadeThroughAppBarActivity.HIDDEN, null, asTab) }
            await("the second tab") {
                destination()?.tag == activity.host.navController.currentBackStackEntry?.id && settled("Hidden")
            }
            main {
                val list = (destination() as SharedAxisListDestination).list
                (list.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(100, -20)
                layout.appBarLayout.seslSetHide(false, true)
            }
            await("the second tab scrolled under a hidden app bar") { hidden() && !layout.isLayoutRequested }

            // Back to the first tab: its app bar shows again.
            val toShown = switch(activity, FadeThroughAppBarActivity.SHOWN)
            assertAppBarFollowsTheNewDestination(toShown, oldHidden = true, newTitle = "Shown")

            // To the scrolled tab: its app bar hides again.
            val toHidden = switch(activity, FadeThroughAppBarActivity.HIDDEN)
            assertAppBarFollowsTheNewDestination(toHidden, oldHidden = false, newTitle = "Hidden")
        } finally {
            main { activity.finish() }
            instrumentation.waitForIdleSync()
        }
    }

    /** Switches tabs and records every drawn frame until the new destination is fully shown and settled. */
    private fun switch(activity: FadeThroughAppBarActivity, to: Int): List<Frame> {
        val layout = activity.toolbar
        val frames = mutableListOf<Frame>()
        fun incoming() = activity.host.childFragmentManager
            .findFragmentByTag(activity.host.navController.currentBackStackEntry?.id)?.view
        val recorder = ViewTreeObserver.OnDrawListener {
            incoming()?.takeIf { it.isAttachedToWindow }?.let {
                frames += Frame(it.alpha, layout.appBarLayout.seslHasAppBarState(AppBarLayout.SESL_STATE_HIDE),
                    layout.expandedTitle.toString())
            }
        }
        main {
            layout.viewTreeObserver.addOnDrawListener(recorder)
            activity.host.navController.navigate(to, null, asTab)
        }
        await({ "the new destination shown: $frames" }) {
            incoming()?.alpha == 1f && !layout.isLayoutRequested && frames.size > 3
        }
        main { layout.viewTreeObserver.removeOnDrawListener(recorder) }
        return frames
    }

    private fun assertAppBarFollowsTheNewDestination(frames: List<Frame>, oldHidden: Boolean, newTitle: String) {
        val fading = frames.filter { it.incomingAlpha == 0f }
        val shown = frames.filter { it.incomingAlpha > 0f }
        assertTrue("No fade-through was drawn, so nothing was checked: $frames", fading.isNotEmpty() && shown.isNotEmpty())
        assertTrue("The app bar changed while the previous destination was still fading out: $frames",
            fading.all { it.hidden == oldHidden && it.title != newTitle })
        assertTrue("The new destination showed under the previous app bar or title: $frames",
            shown.all { it.hidden != oldHidden && it.title == newTitle })
    }

    private fun await(description: String, condition: () -> Boolean) = await({ description }, condition)

    private fun await(description: () -> String, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        var ready = false
        while (!ready && SystemClock.uptimeMillis() < deadline) {
            main { ready = condition() }
            if (!ready) SystemClock.sleep(20)
        }
        var message = ""
        main { message = description() }
        assertTrue(message, ready)
    }
}
