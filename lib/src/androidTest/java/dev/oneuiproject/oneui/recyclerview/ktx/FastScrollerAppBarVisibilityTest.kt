package dev.oneuiproject.oneui.recyclerview.ktx

import android.content.Intent
import android.os.SystemClock
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import com.google.android.material.appbar.AppBarLayout
import dev.oneuiproject.oneui.layout.ToolbarLayout
import dev.oneuiproject.oneui.layout.ToolbarLayoutTestActivity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FastScrollerAppBarVisibilityTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)

    @Test fun enablingFastScrollerDisablesNativeVerticalScrollBar() = withRecycler(false) { _, _, recycler ->
        main {
            recycler.isVerticalScrollBarEnabled = true
            recycler.enableCoreSeslFeatures()
            assertFalse(recycler.isVerticalScrollBarEnabled)
        }
    }

    @Test fun defaultShowsFastScrollerOnlyWithHiddenAppBar() = withRecycler(false) { _, toolbar, recycler ->
        expanded(toolbar, true)
        main {
            recycler.enableCoreSeslFeatures()
            assertFalse(recycler.seslIsFastScrollerEnabled())
        }
        expanded(toolbar, false)
        main { assertFalse(recycler.seslIsFastScrollerEnabled()) }
        hidden(toolbar)
        main {
            assertTrue(recycler.seslIsFastScrollerEnabled())
            assertFalse(recycler.isVerticalScrollBarEnabled)
        }
    }

    @Test fun optionShowsFastScrollerOnlyWhileAppBarIsHidden() = withRecycler(true) { _, toolbar, recycler ->
        expanded(toolbar, true)
        main { assertFalse(recycler.seslIsFastScrollerEnabled()) }
        expanded(toolbar, false)
        main {
            assertFalse(recycler.seslIsFastScrollerEnabled())
            assertFalse(recycler.isVerticalScrollBarEnabled)
        }
        hidden(toolbar)
        main {
            assertTrue(recycler.seslIsFastScrollerEnabled())
            assertFalse(recycler.isVerticalScrollBarEnabled)
        }
        expanded(toolbar, false)
        main {
            assertFalse(recycler.seslIsFastScrollerEnabled())
            assertFalse(recycler.isVerticalScrollBarEnabled)
        }
        val samples = mutableListOf<Pair<Int, Boolean>>()
        val observer = AppBarLayout.AppBarStateChangedListener { _, state ->
            samples.add(state to recycler.seslIsFastScrollerEnabled())
        }
        main {
            toolbar.appBarLayout.seslAddAppBarStateChangedListener(observer)
            toolbar.appBarLayout.seslSetHide(true, true)
        }
        try {
            await { toolbar.appBarLayout.seslGetCurrentAppBarState() == AppBarLayout.SESL_STATE_HIDE }
            main { toolbar.setExpanded(true, true) }
            await { toolbar.appBarLayout.seslGetCurrentAppBarState() == AppBarLayout.SESL_STATE_EXPANDED }
            main {
                assertTrue("Hide and expansion transitions produce state samples", samples.isNotEmpty())
                assertTrue("Fast scrolling follows the HIDE bit during transitions: $samples",
                    samples.all { (state, enabled) -> enabled == ((state and AppBarLayout.SESL_STATE_HIDE) != 0) })
            }
        } finally { main { toolbar.appBarLayout.seslRemoveAppBarStateChangedListener(observer) } }
    }

    @Test fun enablingOptionAfterAttachmentSynchronizesImmediately() = withRecycler(false) { _, toolbar, recycler ->
        expanded(toolbar, true)
        main {
            recycler.enableCoreSeslFeatures(showFastScrollerOnlyOnHiddenAppBar = true)
            assertFalse(recycler.seslIsFastScrollerEnabled())
        }
    }

    @Test fun repeatedConfigurationThenOptingOutRemovesThePolicy() = withRecycler(true) { _, toolbar, recycler ->
        main { repeat(3) { recycler.enableCoreSeslFeatures(showFastScrollerOnlyOnHiddenAppBar = true) } }
        expanded(toolbar, false)
        main {
            assertFalse(recycler.seslIsFastScrollerEnabled())
            recycler.enableCoreSeslFeatures(showFastScrollerOnlyOnHiddenAppBar = false)
        }
        expanded(toolbar, true)
        main { assertTrue("Old bindings must not disable scrolling after opting out", recycler.seslIsFastScrollerEnabled()) }
    }

    @Test fun disablingFastScrollingPreventsReenablingOnAppBarChanges() = withRecycler(true) { _, toolbar, recycler ->
        expanded(toolbar, false)
        main {
            recycler.enableCoreSeslFeatures(fastScrollerEnabled = false, showFastScrollerOnlyOnHiddenAppBar = true)
            assertFalse(recycler.seslIsFastScrollerEnabled())
        }
        expanded(toolbar, true)
        expanded(toolbar, false)
        main { assertFalse(recycler.seslIsFastScrollerEnabled()) }
    }

    @Test fun movingBetweenToolbarsDisconnectsTheOldAppBar() = withRecycler(true) { activity, toolbar, recycler ->
        expanded(toolbar, true)
        lateinit var replacement: ToolbarLayout
        main {
            val root = wrapToolbar(activity, toolbar)
            replacement = ToolbarLayout(activity)
            root.addView(replacement, FrameLayout.LayoutParams(-1, -1))
        }
        await { replacement.isLaidOut && !replacement.isLayoutRequested }
        hidden(replacement)
        main {
            (recycler.parent as ViewGroup).removeView(recycler)
            replacement.addView(recycler, FrameLayout.LayoutParams(-1, -1))
        }
        await { recycler.isLaidOut && recycler.canScrollVertically(1) }
        main { assertTrue(recycler.seslIsFastScrollerEnabled()) }
        expanded(toolbar, false)
        expanded(toolbar, true)
        main { assertTrue("The previous toolbar must no longer control this RecyclerView", recycler.seslIsFastScrollerEnabled()) }
        expanded(replacement, true)
        main { assertFalse(recycler.seslIsFastScrollerEnabled()) }
    }

    @Test fun navigationContentOutsideToolbarUsesTheRootAppBar() = withRecycler(true) { activity, toolbar, recycler ->
        main {
            val root = wrapToolbar(activity, toolbar)
            (recycler.parent as ViewGroup).removeView(recycler)
            root.addView(recycler, FrameLayout.LayoutParams(-1, -1))
        }
        expanded(toolbar, true)
        main { assertFalse(recycler.seslIsFastScrollerEnabled()) }
        expanded(toolbar, false)
        main { assertFalse(recycler.seslIsFastScrollerEnabled()) }
        hidden(toolbar)
        main { assertTrue(recycler.seslIsFastScrollerEnabled()) }
    }

    @Test fun reattachingWithoutAnAppBarEnablesFastScrolling() = withRecycler(true) { activity, toolbar, recycler ->
        expanded(toolbar, true)
        main {
            assertFalse(recycler.seslIsFastScrollerEnabled())
            (recycler.parent as ViewGroup).removeView(recycler)
            val root = FrameLayout(activity)
            activity.setContentView(root)
            root.addView(recycler, FrameLayout.LayoutParams(-1, -1))
        }
        await { recycler.isLaidOut && recycler.canScrollVertically(1) }
        main {
            assertTrue("A list without an app bar keeps its fast scroller", recycler.seslIsFastScrollerEnabled())
            assertFalse(recycler.isVerticalScrollBarEnabled)
        }
    }

    @Test fun lifecycleDestroyDisposesBindingAndUnregistersListeners() = withRecycler(true) { activity, toolbar, recycler ->
        val lifecycleRegistry = LifecycleRegistry(activity)
        main {
            lifecycleRegistry.currentState = Lifecycle.State.RESUMED
            recycler.setViewTreeLifecycleOwner(object : LifecycleOwner {
                override val lifecycle: Lifecycle get() = lifecycleRegistry
            })
            recycler.showFastScrollerOnlyOnHiddenAppBar(true)
            org.junit.Assert.assertNotNull(recycler.getTag(dev.oneuiproject.oneui.design.R.id.tag_rv_fast_scroller_app_bar))
        }

        expanded(toolbar, true)
        main { assertFalse(recycler.seslIsFastScrollerEnabled()) }

        main {
            lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
            org.junit.Assert.assertNull(recycler.getTag(dev.oneuiproject.oneui.design.R.id.tag_rv_fast_scroller_app_bar))
        }

        expanded(toolbar, false)
        expanded(toolbar, true)
    }

    @Test fun garbageCollectedRecyclerViewUnregistersFromAppBar() = withRecycler(false) { activity, toolbar, _ ->
        lateinit var recyclerRef: java.lang.ref.WeakReference<RecyclerView>
        main { recyclerRef = createAndDetachRecycler(activity, toolbar) }

        for (i in 1..10) {
            main {
                Runtime.getRuntime().gc()
                System.gc()
            }
            SystemClock.sleep(50)
            if (recyclerRef.get() == null) break
        }

        main {
            org.junit.Assert.assertNull("RecyclerView should be garbage collected", recyclerRef.get())
        }

        expanded(toolbar, true)
        expanded(toolbar, false)
    }

    private fun createAndDetachRecycler(activity: ToolbarLayoutTestActivity, toolbar: ToolbarLayout): java.lang.ref.WeakReference<RecyclerView> {
        val recycler = RecyclerView(activity).apply {
            layoutManager = LinearLayoutManager(context)
            adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
                override fun getItemCount() = 100
                override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
                    object : RecyclerView.ViewHolder(TextView(parent.context)) {}
                override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {}
            }
        }
        toolbar.addView(recycler, FrameLayout.LayoutParams(-1, -1))
        recycler.showFastScrollerOnlyOnHiddenAppBar(true)
        (recycler.parent as ViewGroup).removeView(recycler)
        return java.lang.ref.WeakReference(recycler)
    }

    private fun wrapToolbar(activity: ToolbarLayoutTestActivity, toolbar: ToolbarLayout): FrameLayout {
        (toolbar.parent as ViewGroup).removeView(toolbar)
        val root = FrameLayout(activity)
        root.addView(toolbar, FrameLayout.LayoutParams(-1, -1))
        activity.setContentView(root)
        return root
    }

    private fun hidden(toolbar: ToolbarLayout) {
        main { toolbar.appBarLayout.seslSetHide(false, true) }
        await { toolbar.appBarLayout.seslGetCurrentAppBarState() == AppBarLayout.SESL_STATE_HIDE }
    }

    private fun expanded(toolbar: ToolbarLayout, expanded: Boolean) {
        main { toolbar.setExpanded(expanded, false) }
        val state = if (expanded) AppBarLayout.SESL_STATE_EXPANDED else AppBarLayout.SESL_STATE_COLLAPSED
        await { toolbar.appBarLayout.seslGetCurrentAppBarState() == state }
    }

    private fun withRecycler(hiddenAppBarOnly: Boolean,
        block: (ToolbarLayoutTestActivity, ToolbarLayout, RecyclerView) -> Unit) {
        val activity = instrumentation.startActivitySync(Intent(instrumentation.context,
            ToolbarLayoutTestActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as ToolbarLayoutTestActivity
        val toolbar = activity.toolbarLayout
        lateinit var recycler: RecyclerView
        try {
            main {
                recycler = RecyclerView(activity).apply {
                    layoutManager = LinearLayoutManager(context)
                    adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
                        override fun getItemCount() = 200
                        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
                            object : RecyclerView.ViewHolder(TextView(parent.context).apply {
                                layoutParams = RecyclerView.LayoutParams(-1, 120)
                            }) {}
                        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {}
                    }
                    // Configure before attachment, as fragment view setup commonly does.
                    enableCoreSeslFeatures(showFastScrollerOnlyOnHiddenAppBar = hiddenAppBarOnly)
                }
                toolbar.addView(recycler, FrameLayout.LayoutParams(-1, -1))
            }
            await { recycler.hasWindowFocus() && recycler.isLaidOut && recycler.canScrollVertically(1) &&
                !toolbar.isLayoutRequested }
            block(activity, toolbar, recycler)
        } finally { main { activity.finish() }; instrumentation.waitForIdleSync() }
    }

    private fun await(condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (SystemClock.uptimeMillis() < deadline) {
            var ready = false
            main { ready = condition() }
            if (ready) return
            SystemClock.sleep(20)
        }
        assertTrue("Timed out waiting for the app-bar or RecyclerView layout", false)
    }
}
