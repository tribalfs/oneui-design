package dev.oneuiproject.oneui.navigation

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.NestedScrollView
import androidx.core.widget.SeslScrollable
import androidx.fragment.app.FragmentContainerView
import androidx.fragment.app.Fragment
import androidx.navigation.createGraph
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.fragment.fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import com.google.android.material.appbar.AppBarLayout
import dev.oneuiproject.oneui.app.AbsFloatingScrollFragment
import dev.oneuiproject.oneui.delegates.FloatingScrollDelegate.ToolbarLayoutHost
import dev.oneuiproject.oneui.layout.ToolbarLayout
import dev.oneuiproject.oneui.widget.BottomTabLayout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

class AppBarNavigationRestoreActivity : AppCompatActivity(), ToolbarLayoutHost {
    lateinit var toolbar: ToolbarLayout
    lateinit var host: NavHostFragment
    override fun getLayout() = toolbar

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        toolbar = ToolbarLayout(this)
        setContentView(toolbar)
        val container = FragmentContainerView(this).apply { id = View.generateViewId() }
        toolbar.addView(container, FrameLayout.LayoutParams(-1, -1))
        toolbar.addView(View(this), ToolbarLayout.ToolbarLayoutParams(-1, 80).apply {
            layoutLocation = ToolbarLayout.TOP_FLOATING
        })
        host = NavHostFragment()
        supportFragmentManager.beginTransaction().add(container.id, host).commitNow()
        host.navController.graph = host.navController.createGraph(startDestination = 101) {
            if (intent.getBooleanExtra("pager", false)) {
                fragment<AppBarPagerDestination>(101) { label = "Paged scrollable" }
            } else {
                fragment<AppBarScrollDestination>(101) {
                    label = "Scrollable"
                    argument("nested") { defaultValue = intent.getBooleanExtra("nested", false) }
                }
            }
            fragment<AppBarShortDestination>(102) { label = "Short content" }
        }
        val tabs = BottomTabLayout(this, null)
        tabs.bottomTabLayoutMenu.add(0, 101, 0, "Scrollable")
        tabs.bottomTabLayoutMenu.add(0, 102, 0, "Short content")
        toolbar.setupNavigation(tabs, host)
    }
}

class AppBarPagerDestination : Fragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?) =
        ViewPager2(requireContext()).apply {
            id = android.R.id.tabs
            adapter = object : FragmentStateAdapter(this@AppBarPagerDestination) {
                override fun getItemCount() = 1
                override fun createFragment(position: Int) = AppBarScrollDestination().apply {
                    arguments = Bundle().apply { putBoolean("nested", false) }
                }
            }
        }
}

class AppBarScrollDestination : AbsFloatingScrollFragment(0) {
    lateinit var scroll: View
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        scroll = if (requireArguments().getBoolean("nested")) NestedScrollView(requireContext()).apply {
            id = android.R.id.list
            addView(View(context).apply { minimumHeight = 24000 }, FrameLayout.LayoutParams(-1, -2))
        } else RecyclerView(requireContext()).apply {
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
        return scroll
    }
    override fun getScrollingView() = scroll as SeslScrollable
    override fun autoApplyBottomPadding() = arguments?.getBoolean("autoPad") == true
}

class AppBarShortDestination : AbsFloatingScrollFragment(0) {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?) =
        NestedScrollView(requireContext()).apply {
            val content = if (requireActivity().intent.getBooleanExtra("nonemptyShort", false)) {
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(TextView(context).apply { text = "Short content" })
                    addView(TextView(context).apply { text = "Still fits without scrolling" })
                }
            } else View(context)
            addView(content, FrameLayout.LayoutParams(-1, -2))
        }
    override fun getScrollingView() = requireView() as NestedScrollView
}

@RunWith(AndroidJUnit4::class)
class AppBarNavigationRestoreTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)

    @Test fun backToScrolledRecyclerRestoresAppBarAndBothBackgrounds() = checkBack(nested = false)
    @Test fun backToScrolledNestedViewRestoresAppBarAndBothBackgrounds() = checkBack(nested = true)
    @Test fun backToUnscrolledRecyclerKeepsAppBarCollapsed() = checkBack(nested = false, scrolled = false)
    @Test fun rapidSwitchesRestoreScrolledRecyclerWithoutMismatchedFrames() = checkBack(nested = false, rapid = true)
    @Test fun rapidSwitchesRestoreScrolledNestedViewWithoutMismatchedFrames() = checkBack(nested = true, rapid = true)
    @Test fun rapidSwitchesRestoreScrolledPagerPageWithoutMismatchedFrames() = checkBack(nested = false, rapid = true, pager = true)
    @Test fun backToHiddenHeaderWithFirstRowAtTopRestoresHiddenState() = checkBack(nested = false, scrolled = false, hiddenHeader = true)
    @Test fun rapidSwitchesKeepSavedHiddenHeaderWithFirstRowAtTop() = checkBack(nested = false, scrolled = false, hiddenHeader = true, rapid = true)
    @Test fun backAfterFullyScrollingUpKeepsCollapsedState() = checkBack(nested = false, returnToTop = true)
    @Test fun projectionBackgroundsAnimateDuringNavigationRestoration() = checkBack(nested = false, checkAnimation = true)
    @Test fun nonemptyShortDestinationCorrectsHeaderBeforeFirstDraw() = checkBack(nested = false, nonemptyShort = true)

    private fun checkBack(nested: Boolean, scrolled: Boolean = true, rapid: Boolean = false, pager: Boolean = false,
                          hiddenHeader: Boolean = false, returnToTop: Boolean = false, checkAnimation: Boolean = false,
                          nonemptyShort: Boolean = false) {
        val activity = instrumentation.startActivitySync(Intent(instrumentation.context,
            AppBarNavigationRestoreActivity::class.java).putExtra("nested", nested).putExtra("pager", pager)
            .putExtra("nonemptyShort", nonemptyShort)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as AppBarNavigationRestoreActivity
        val layout = activity.toolbar
        var shouldHide = scrolled || hiddenHeader
        fun destination() = activity.host.childFragmentManager.primaryNavigationFragment
        fun isScrollDestination() = destination() is AppBarScrollDestination || destination() is AppBarPagerDestination
        fun scroll(): View? {
            val incoming = destination()
            val fragment = incoming as? AppBarScrollDestination ?: incoming?.childFragmentManager?.fragments
                ?.filterIsInstance<AppBarScrollDestination>()?.firstOrNull { it.view != null }
            return fragment?.takeIf { it.view != null }?.scroll
        }
        fun isCollapsed() = layout.appBarLayout.seslGetCurrentAppBarState() == AppBarLayout.SESL_STATE_COLLAPSED
        val mismatchedFrames = mutableListOf<String>()
        var toolbarFadeSeen = false
        var topFadeSeen = false
        var checkingTransition = false
        val drawListener = ViewTreeObserver.OnDrawListener {
            if (checkingTransition) {
                val incoming = destination()
                val content = incoming?.view
                if (incoming?.tag == activity.host.navController.currentBackStackEntry?.id &&
                    content?.isLaidOut == true && !content.isLayoutRequested && !layout.isLayoutRequested) {
                    val expectedHidden = isScrollDestination() && shouldHide
                    val toolbarAlpha = layout.floatingToolbarLayout.projectionView.alpha
                    val topAlpha = layout.floatingTopLayout.projectionView.alpha
                    if (toolbarAlpha > 0f && toolbarAlpha < 1f) toolbarFadeSeen = true
                    if (topAlpha > 0f && topAlpha < 1f) topFadeSeen = true
                    if (layout.appBarLayout.seslIsHided() != expectedHidden) {
                        mismatchedFrames.add("${incoming.javaClass.simpleName}: " +
                            "state=${layout.appBarLayout.seslGetCurrentAppBarState()}, " +
                            "toolbar=$toolbarAlpha, top=$topAlpha")
                    }
                }
            }
        }
        try {
            main { layout.viewTreeObserver.addOnDrawListener(drawListener) }
            await("Initial scroll destination") {
                destination()?.isResumed == true && scroll()?.isLaidOut == true && !layout.isLayoutRequested
            }
            main { layout.setExpanded(false, false) }
            await("Initial collapsed app bar") { isCollapsed() }
            if (shouldHide) {
                main {
                    if (scrolled) {
                        when (val view = scroll()) {
                            is RecyclerView -> (view.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(100, -20)
                            is NestedScrollView -> view.scrollTo(0, 4000)
                        }
                    }
                    layout.appBarLayout.seslSetHide(false, true)
                }
                await("Scrolled content and hidden app bar") {
                    (!scrolled || scroll()?.canScrollVertically(-1) == true) &&
                        layout.appBarLayout.seslHasAppBarState(AppBarLayout.SESL_STATE_HIDE)
                }
            }
            if (returnToTop) {
                main {
                    (scroll() as RecyclerView).scrollToPosition(0)
                    layout.setExpanded(false, false)
                    shouldHide = false
                }
                await("Fully scrolled up and collapsed before leaving") {
                    scroll()?.canScrollVertically(-1) == false && isCollapsed()
                }
            }
            repeat(2) {
                var position = 0
                var offset = 0
                main {
                    when (val view = scroll()) {
                        is RecyclerView -> {
                            val manager = view.layoutManager as LinearLayoutManager
                            position = manager.findFirstVisibleItemPosition()
                            offset = manager.findViewByPosition(position)!!.top
                        }
                        is NestedScrollView -> offset = view.scrollY
                    }
                    checkingTransition = true
                    activity.host.navController.navigate(102)
                }
                if (rapid) {
                    repeat(6) { index ->
                        SystemClock.sleep(listOf(1L, 8L, 32L)[index % 3])
                        main {
                            assertTrue(activity.host.navController.popBackStack())
                        }
                        SystemClock.sleep(listOf(1L, 8L, 32L)[(index + 1) % 3])
                        main { activity.host.navController.navigate(102) }
                    }
                }
                await("Short destination resets app bar to collapsed") {
                    destination() is AppBarShortDestination && destination()?.isResumed == true && isCollapsed()
                }
                main { assertTrue(activity.host.navController.popBackStack()) }
                await("Back restores the expected app-bar state and backgrounds") {
                    isScrollDestination() && destination()?.isResumed == true &&
                        scroll()?.isLaidOut == true && !layout.isLayoutRequested &&
                        (if (shouldHide) layout.appBarLayout.seslHasAppBarState(AppBarLayout.SESL_STATE_HIDE) else isCollapsed()) &&
                        layout.floatingToolbarLayout.projectionView.alpha == (if (shouldHide) 1f else 0f) &&
                        layout.floatingTopLayout.projectionView.alpha == (if (shouldHide) 1f else 0f)
                }
                main {
                    assertTrue("Incoming content must draw with the correct app-bar state: $mismatchedFrames",
                        mismatchedFrames.isEmpty())
                    when (val view = scroll()) {
                        is RecyclerView -> {
                            val manager = view.layoutManager as LinearLayoutManager
                            assertEquals(position, manager.findFirstVisibleItemPosition())
                            assertEquals(offset, manager.findViewByPosition(position)!!.top)
                        }
                        is NestedScrollView -> assertEquals(offset, view.scrollY)
                    }
                }
            }
            if (checkAnimation) {
                main {
                    assertTrue("Toolbar projection must fade across drawn frames", toolbarFadeSeen)
                    assertTrue("Top projection must fade across drawn frames", topFadeSeen)
                }
            }
        } finally {
            main {
                layout.viewTreeObserver.removeOnDrawListener(drawListener)
                activity.finish()
            }
            instrumentation.waitForIdleSync()
        }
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
