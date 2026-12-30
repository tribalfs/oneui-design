package dev.oneuiproject.oneui.widget

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.layout.ToolbarLayout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

class ScrollAwareFabTestActivity : AppCompatActivity() {
    lateinit var toolbar: ToolbarLayout
    lateinit var footer: View
    private var contentId = 0

    val fabFragment get() = supportFragmentManager.findFragmentByTag(FAB_TAG) as FabFragment

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
            android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
            android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        toolbar = ToolbarLayout(this)
        val content = FrameLayout(this).apply { id = View.generateViewId() }
        contentId = content.id
        toolbar.addView(content, ViewGroup.LayoutParams(-1, -1))
        setContentView(toolbar)
        footer = View(this)
        toolbar.floatingBottomLayout.findViewById<FrameLayout>(R.id.tbl_footer_parent)
            .addView(footer, FrameLayout.LayoutParams(-1, FOOTER_HEIGHT))
        supportFragmentManager.beginTransaction().add(contentId, FabFragment(), FAB_TAG).commitNow()
    }

    /** Destroys the FAB fragment's view while keeping the fragment on the back stack. */
    fun replaceFabFragment() {
        supportFragmentManager.beginTransaction()
            .replace(contentId, Fragment())
            .addToBackStack(null)
            .commit()
        supportFragmentManager.executePendingTransactions()
    }

    companion object {
        const val FAB_TAG = "fab"
        const val FOOTER_HEIGHT = 320
    }
}

class FabFragment : Fragment() {
    lateinit var recycler: RecyclerView
    lateinit var fab: ScrollAwareFloatingActionButton

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View =
        FrameLayout(requireContext()).apply {
            recycler = RecyclerView(context).apply {
                layoutManager = LinearLayoutManager(context)
                adapter = TextAdapter()
            }
            addView(recycler, FrameLayout.LayoutParams(-1, -1))
            fab = ScrollAwareFloatingActionButton(context)
            addView(fab, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END))
        }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        // Called before the FAB is attached, as fragments typically do.
        fab.hideOnScroll(recycler)
    }

    private class TextAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount() = 200
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            object : RecyclerView.ViewHolder(TextView(parent.context).apply { minHeight = 120 }) {}
        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            (holder.itemView as TextView).text = "Item $position"
        }
    }
}

@RunWith(AndroidJUnit4::class)
class ScrollAwareFloatingActionButtonTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)

    private fun withActivity(test: (ScrollAwareFabTestActivity) -> Unit) {
        val intent = Intent(instrumentation.context, ScrollAwareFabTestActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val activity = instrumentation.startActivitySync(intent) as ScrollAwareFabTestActivity
        instrumentation.waitForIdleSync()
        try {
            awaitFabAboveOcclusion(activity)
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

    private fun bottomInWindow(view: View) = IntArray(2).also(view::getLocationInWindow)[1] + view.height

    /** Bottom edge, in window coordinates, of the part of the main container left uncovered. */
    private fun expectedFabBottom(toolbar: ToolbarLayout): Int =
        minOf(bottomInWindow(toolbar.mainContainer), bottomInWindow(toolbar.adpCoordinatorLayout)) -
            toolbar.getBottomOcclusion()

    private fun awaitFabAboveOcclusion(activity: ScrollAwareFabTestActivity, minOcclusion: Int = 1) {
        val fab = activity.fabFragment.fab
        val toolbar = activity.toolbar
        await("FAB sits above the bottom occlusion", details = {
            "fabBottom=${bottomInWindow(fab)} expected=${expectedFabBottom(toolbar)} " +
                "translationY=${fab.translationY} occlusion=${toolbar.getBottomOcclusion()}"
        }) {
            fab.isAttachedToWindow && fab.isLaidOut && !toolbar.isLayoutRequested &&
                toolbar.getBottomOcclusion() >= minOcclusion &&
                bottomInWindow(fab) == expectedFabBottom(toolbar)
        }
    }

    @Test fun fabInFragmentIsOffsetByBottomOcclusion() = withActivity { activity ->
        main {
            val fab = activity.fabFragment.fab
            assertTrue("Footer contributes to the occlusion",
                activity.toolbar.getBottomOcclusion() >= ScrollAwareFabTestActivity.FOOTER_HEIGHT)
            assertTrue("FAB is lifted", fab.translationY < 0f)
        }
    }

    @Test fun fabFollowsOcclusionChanges() = withActivity { activity ->
        var translation = 0f
        main {
            translation = activity.fabFragment.fab.translationY
            activity.footer.layoutParams = FrameLayout.LayoutParams(-1, 520)
        }
        awaitFabAboveOcclusion(activity, minOcclusion = 520)
        main { assertTrue("FAB moved up with the footer", activity.fabFragment.fab.translationY < translation) }
    }

    @Test fun fabHidesOnScrollUpAndShowsOnScrollDown() = withActivity { activity ->
        val fragment = activity.fabFragment
        main {
            fragment.recycler.scrollBy(0, 300)
            assertTrue("Hidden while scrolling content up", fragment.fab.isOrWillBeHidden)
            fragment.recycler.scrollBy(0, -300)
            assertTrue("Shown while scrolling content down", fragment.fab.isOrWillBeShown)
        }
    }

    @Test fun fabRecreatedFromBackStackRebindsAndReleasesOldView() = withActivity { activity ->
        val oldFab = activity.fabFragment.fab
        main { activity.replaceFabFragment() }
        // The outgoing fragment view is removed on a later frame.
        await("Old FAB detaches") { !oldFab.isAttachedToWindow }
        main {
            assertEquals("Detached FAB drops its offset", 0f, oldFab.translationY)
            activity.footer.layoutParams = FrameLayout.LayoutParams(-1, 520)
        }
        await("Footer grows while the FAB fragment is on the back stack") {
            activity.footer.height == 520 && activity.toolbar.getBottomOcclusion() >= 520
        }
        main {
            assertEquals("Destroyed view no longer follows occlusion", 0f, oldFab.translationY)
            assertTrue(activity.supportFragmentManager.popBackStackImmediate())
        }
        awaitFabAboveOcclusion(activity, minOcclusion = 520)
        main {
            val fragment = activity.fabFragment
            assertNotSame(oldFab, fragment.fab)
            assertEquals(0f, oldFab.translationY)
            fragment.recycler.scrollBy(0, 300)
            assertTrue("Recreated FAB hides on scroll", fragment.fab.isOrWillBeHidden)
        }
    }
}
