package dev.oneuiproject.oneui.utils

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentContainerView
import androidx.fragment.app.viewModels
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.appbar.AppBarLayout
import dev.oneuiproject.oneui.delegates.FloatingScrollDelegate.FloatingScrollHost
import dev.oneuiproject.oneui.delegates.FloatingScrollDelegate.ToolbarLayoutHost
import dev.oneuiproject.oneui.layout.ToolbarLayout
import dev.oneuiproject.oneui.navigation.AppBarScrollDestination
import dev.oneuiproject.oneui.navigation.AppBarShortDestination
import dev.oneuiproject.oneui.widget.RoundedTabLayout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

class PagerStateViewModel(val savedState: SavedStateHandle) : ViewModel()

class PagerAppBarTestActivity : AppCompatActivity(), ToolbarLayoutHost {
    lateinit var toolbar: ToolbarLayout
    lateinit var tabs: RoundedTabLayout
    override fun getLayout() = toolbar
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        toolbar = ToolbarLayout(this)
        tabs = RoundedTabLayout(this).apply { id = android.R.id.tabs }
        toolbar.addView(tabs, ToolbarLayout.ToolbarLayoutParams(-1, -2).apply {
            layoutLocation = ToolbarLayout.TOP_FLOATING
        })
        val container = FragmentContainerView(this).apply { id = android.R.id.custom }
        toolbar.addView(container, FrameLayout.LayoutParams(-1, -1))
        setContentView(toolbar)
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction().add(container.id, PagerStateFragment(), "pager").commitNow()
        }
    }
    val pageHost get() = supportFragmentManager.findFragmentByTag("pager") as PagerStateFragment
}

class StablePagerAdapter(fragment: Fragment, private val autoPad: Boolean = false) : FragmentStateAdapter(fragment) {
    var ids = listOf(10L, 20L, 30L)
    override fun getItemCount() = ids.size
    override fun getItemId(position: Int) = ids[position]
    override fun containsItem(itemId: Long) = itemId in ids
    override fun createFragment(position: Int): Fragment =
        (if (ids[position] == 30L) AppBarShortDestination() else AppBarScrollDestination()).apply {
            arguments = Bundle().apply {
                putLong("pageId", ids[position])
                putBoolean("nested", false)
                putBoolean("autoPad", autoPad)
            }
        }
}

class PagerStateFragment : Fragment() {
    val model by viewModels<PagerStateViewModel>()
    lateinit var pager: ViewPager2
    lateinit var pages: StablePagerAdapter
    val selectedCallbacks = mutableListOf<Int>()
    var idleCallbacks = 0
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        pages = StablePagerAdapter(this, requireActivity().intent.getBooleanExtra("autoPad", false))
        return ViewPager2(requireContext()).apply {
            id = android.R.id.tabcontent
            adapter = pages
        }.also { pager = it }
    }
    override fun onViewCreated(view: View, state: Bundle?) {
        val activity = requireActivity() as PagerAppBarTestActivity
        TabPagerMediator(viewLifecycleOwner, activity.tabs, pager,
            smoothScrollSelect = activity.intent.getBooleanExtra("smooth", false)) { tab, position ->
            tab.text = "Page ${pages.getItemId(position)}"
        }.synchronizeAppBar(activity.toolbar, childFragmentManager, model.savedState, "test.pager")
            .registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
                override fun onPageSelected(position: Int) { selectedCallbacks.add(position) }
                override fun onPageScrollStateChanged(state: Int) {
                    if (state == ViewPager2.SCROLL_STATE_IDLE) idleCallbacks++
                }
            })
    }
    fun currentPage(): Fragment? = childFragmentManager.fragments.firstOrNull {
        it.isResumed && it.arguments?.getLong("pageId") == pages.getItemId(pager.currentItem)
    }
}

@RunWith(AndroidJUnit4::class)
class PagerAppBarStateTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)
    private fun await(message: String, details: () -> String = { "" }, check: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 6000
        var ready = false
        while (!ready && SystemClock.uptimeMillis() < deadline) {
            main { ready = check() }
            if (!ready) SystemClock.sleep(10)
        }
        assertTrue("$message ${details()}", ready)
    }
    private inner class Fixture(var activity: PagerAppBarTestActivity) {
        val host get() = activity.pageHost
        val layout get() = activity.toolbar
        fun ready(id: Long) {
            await("Page $id resumes, binds and lays out") {
                val page = host.currentPage()
                val scrollable = (page as? FloatingScrollHost)?.getScrollingView()
                page?.arguments?.getLong("pageId") == id && scrollable === layout.activeScrollable &&
                    (scrollable as? View)?.isLaidOut == true && !layout.isLayoutRequested &&
                    host.pager.scrollState == ViewPager2.SCROLL_STATE_IDLE
            }
        }
        fun state(hidden: Boolean) {
            var observed = ""
            await("Selected page restores hidden=$hidden", details = { observed }) {
                val id = host.pages.getItemId(host.pager.currentItem)
                observed = "page=$id state=${layout.appBarLayout.seslGetCurrentAppBarState()} " +
                    "saved=${host.model.savedState.get<Boolean>("test.pager:$id")}"
                layout.appBarLayout.seslHasAppBarState(AppBarLayout.SESL_STATE_HIDE) == hidden &&
                    host.model.savedState.get<Boolean>("test.pager:$id") == hidden &&
                    !layout.isLayoutRequested
            }
        }
        fun select(id: Long, hidden: Boolean) {
            main { activity.tabs.getTabAt(host.pages.ids.indexOf(id))!!.select() }
            ready(id)
            state(hidden)
        }
        fun hide() {
            main { layout.appBarLayout.seslSetHide(false, true) }
            state(true)
        }
        fun collapse() {
            main { layout.setExpanded(false, false) }
            state(false)
        }
    }
    private fun withPager(smooth: Boolean = false, autoPad: Boolean = false, block: Fixture.() -> Unit) {
        val activity = instrumentation.startActivitySync(Intent(instrumentation.context, PagerAppBarTestActivity::class.java)
            .putExtra("smooth", smooth).putExtra("autoPad", autoPad)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as PagerAppBarTestActivity
        val fixture = Fixture(activity)
        try {
            fixture.ready(10)
            fixture.state(false)
            fixture.block()
        } finally {
            main { fixture.activity.finish() }
            instrumentation.waitForIdleSync()
        }
    }

    @Test fun immediateTabSelectionRestoresIndependentPageStates() = independentStates(false)
    @Test fun smoothTabSelectionRestoresIndependentStatesAndForwardsCallbacks() = independentStates(true)
    private fun independentStates(smooth: Boolean) = withPager(smooth) {
        hide() // Includes HIDE before the first row has moved.
        select(20, false)
        hide()
        select(30, false)
        select(10, true)
        collapse()
        select(20, true)
        select(10, false)
        main {
            assertTrue(host.selectedCallbacks.containsAll(listOf(0, 1, 2)))
            if (smooth) assertTrue("Smooth selection must forward idle callbacks", host.idleCallbacks > 0)
        }
    }

    @Test fun rapidSelectionsDoNotOverwriteSavedHiddenState() = withPager(true) {
        hide()
        select(20, false)
        repeat(10) { index ->
            main { host.pager.setCurrentItem(if (index % 2 == 0) 0 else 1, true) }
            SystemClock.sleep(listOf(1L, 8L, 32L)[index % 3])
        }
        main { host.pager.setCurrentItem(0, false) }
        ready(10)
        state(true)
        select(20, false)
    }

    @Test fun stableItemIdsKeepStatesWhenPagesMove() = withPager {
        hide()
        select(20, false)
        main {
            host.pages.ids = listOf(20L, 10L, 30L)
            host.pages.notifyDataSetChanged()
        }
        select(10, true)
        select(20, false)
    }

    @Test fun recreationRestoresPageStateAndReplacesViewCallbacks() = withPager {
        hide()
        select(20, false)
        select(10, true)
        val old = activity
        main { old.recreate() }
        await("Recreated activity resumes") {
            val replacement = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                .filterIsInstance<PagerAppBarTestActivity>().firstOrNull { it !== old }
            if (replacement != null) activity = replacement
            replacement != null
        }
        ready(10)
        state(true)
        select(20, false)
        select(10, true)
        main { assertEquals("Only the new view's callback receives selection", 1, host.selectedCallbacks.count { it == 1 }) }
    }

    // Occlusion padding relayouts the page on every offset frame of the glide. Those layouts
    // must not veto the draws, or the bar freezes and then snaps to the restored state.
    @Test fun immediateSelectionGlidesBetweenDifferentPageStatesWithAutoPadding() = glidesBetweenStates(false)
    @Test fun smoothSelectionGlidesBetweenDifferentPageStatesWithAutoPadding() = glidesBetweenStates(true)
    private fun glidesBetweenStates(smooth: Boolean) = withPager(smooth, autoPad = true) {
        hide()
        var hiddenBottom = 0
        main { hiddenBottom = layout.appBarLayout.bottom }
        select(20, false)
        var collapsedBottom = 0
        main { collapsedBottom = layout.appBarLayout.bottom }
        assertTrue("Collapsed bar sits below hidden bar", collapsedBottom > hiddenBottom)
        fun drawnBottoms(id: Long, hidden: Boolean): Set<Int> {
            val drawn = mutableSetOf<Int>()
            val listener = android.view.ViewTreeObserver.OnDrawListener { drawn += layout.appBarLayout.bottom }
            main { layout.viewTreeObserver.addOnDrawListener(listener) }
            try {
                select(id, hidden)
            } finally {
                main { layout.viewTreeObserver.removeOnDrawListener(listener) }
            }
            return drawn.filterTo(mutableSetOf()) { it in (hiddenBottom + 1) until collapsedBottom }
        }
        val toHidden = drawnBottoms(10, true)
        assertTrue("Glide to HIDE draws intermediate frames, drew $toHidden", toHidden.size >= 2)
        val toCollapsed = drawnBottoms(20, false)
        assertTrue("Glide to COLLAPSED draws intermediate frames, drew $toCollapsed", toCollapsed.size >= 2)
    }
}
