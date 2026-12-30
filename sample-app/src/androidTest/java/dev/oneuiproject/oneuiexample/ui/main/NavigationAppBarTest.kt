package dev.oneuiproject.oneuiexample.ui.main

import android.content.Intent
import android.os.SystemClock
import androidx.navigation.fragment.NavHostFragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import com.google.android.material.appbar.AppBarLayout
import com.sec.sesl.tester.R
import dev.oneuiproject.oneui.widget.BottomTabLayout
import dev.oneuiproject.oneui.delegates.FloatingScrollDelegate.FloatingScrollHost
import dev.oneuiproject.oneuiexample.ui.main.fragments.recyclerview.apps.AppPickerFragment
import dev.oneuiproject.oneui.widget.RoundedTabLayout
import dev.oneuiproject.oneuiexample.ui.main.fragments.recyclerview.icons.IconsFragment
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NavigationAppBarTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)

    @Test fun iconsAndAppsPagesRestoreIndependentHeaderStates() {
        val activity = instrumentation.startActivitySync(Intent(instrumentation.targetContext, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) as MainActivity
        val layout = activity.getLayout()
        val host = activity.supportFragmentManager.findFragmentById(R.id.nav_host_main) as NavHostFragment
        val pages = activity.findViewById<RoundedTabLayout>(R.id.rounded_tabs)
        fun activePage() = host.childFragmentManager.primaryNavigationFragment?.childFragmentManager?.fragments
            ?.firstOrNull { it.isResumed && it is FloatingScrollHost }
        fun await(message: String, check: () -> Boolean) {
            val deadline = SystemClock.uptimeMillis() + 8000
            var ready = false
            var details = ""
            while (!ready && SystemClock.uptimeMillis() < deadline) {
                main {
                    details = "page=${activePage()?.javaClass?.simpleName}, " +
                        "active=${layout.activeScrollable?.javaClass?.simpleName}, " +
                        "state=${layout.appBarLayout.seslGetCurrentAppBarState()}"
                    ready = check()
                }
                if (!ready) SystemClock.sleep(10)
            }
            assertTrue("$message: $details", ready)
        }
        fun isBound() = (activePage() as? FloatingScrollHost)?.getScrollingView() === layout.activeScrollable
        fun hidden() = layout.appBarLayout.seslHasAppBarState(AppBarLayout.SESL_STATE_HIDE)
        try {
            await("Icons binds and loads") {
                val list = layout.activeScrollable as? RecyclerView
                activePage() is IconsFragment && isBound() && list != null &&
                    (list.adapter?.itemCount ?: 0) > 200 && list.childCount > 0 && !list.hasPendingAdapterUpdates()
            }
            main { (layout.activeScrollable as RecyclerView).smoothScrollBy(0, 1500) }
            await("Icons reaches native hidden state") { hidden() }
            repeat(4) {
                main { pages.getTabAt(2)!!.select() }
                await("Apps resumes with its own collapsed state") {
                    activePage() is AppPickerFragment && isBound() && !hidden() && !layout.isLayoutRequested
                }
                SystemClock.sleep(300)
                main { pages.getTabAt(0)!!.select() }
                await("Icons restores its hidden header") {
                    activePage() is IconsFragment && isBound() && hidden() && !layout.isLayoutRequested
                }
            }
            main { layout.setExpanded(false, false) }
            await("Icons returns to collapsed") { !hidden() && !layout.isLayoutRequested }
            main { pages.getTabAt(2)!!.select() }
            await("Apps binds before return") { activePage() is AppPickerFragment && isBound() }
            main { pages.getTabAt(0)!!.select() }
            await("Icons keeps its updated collapsed state") {
                activePage() is IconsFragment && isBound() && !hidden() && !layout.isLayoutRequested
            }
        } finally {
            main { activity.finish() }
        }
    }

    @Test fun switchingRecyclerAndProgressTabsRestoresHiddenAppBar() {
        val activity = instrumentation.startActivitySync(Intent(instrumentation.targetContext, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) as MainActivity
        val layout = activity.getLayout()
        val host = activity.supportFragmentManager.findFragmentById(R.id.nav_host_main) as NavHostFragment
        val tabs = activity.findViewById<BottomTabLayout>(R.id.bottomTab)
        val trace = ArrayDeque<String>()
        fun recycler(): RecyclerView? = host.childFragmentManager.primaryNavigationFragment
            ?.childFragmentManager?.fragments?.filterIsInstance<IconsFragment>()
            ?.firstOrNull { it.view != null }?.getScrollingView() as? RecyclerView
        fun snapshot(): String {
            val recycler = recycler()
            val manager = recycler?.layoutManager as? LinearLayoutManager
            return "dest=${host.navController.currentDestination?.id}, state=${layout.appBarLayout.seslGetCurrentAppBarState()}, " +
                "saved=${host.navController.currentBackStackEntry?.savedStateHandle?.get<Boolean>("dev.oneuiproject.oneui.navigation.appBarHidden")}, " +
                "active=${layout.activeScrollable?.javaClass?.simpleName}, items=${recycler?.adapter?.itemCount}, " +
                "shown=${recycler?.isShown}, up=${recycler?.canScrollVertically(-1)}, " +
                "pos=${manager?.findFirstVisibleItemPosition()}, toolbar=${layout.floatingToolbarLayout.projectionView.alpha}, " +
                "top=${layout.floatingTopLayout.projectionView.alpha}"
        }
        fun await(message: String, check: () -> Boolean) {
            val deadline = SystemClock.uptimeMillis() + 8000
            var ready = false
            while (!ready && SystemClock.uptimeMillis() < deadline) {
                main {
                    val current = snapshot()
                    if (trace.lastOrNull() != current) {
                        trace.addLast(current)
                        if (trace.size > 50) trace.removeFirst()
                    }
                    ready = check()
                }
                if (!ready) SystemClock.sleep(10)
            }
            assertTrue("$message\n${trace.joinToString("\n")}", ready)
        }
        try {
            await("Icons list loads") {
                val list = recycler()
                list != null && (list.adapter?.itemCount ?: 0) > 200 && list.childCount > 0 &&
                    list.isShown && list.height > 0 && !list.isLayoutRequested && !list.hasPendingAdapterUpdates()
            }
            main {
                recycler()!!.smoothScrollBy(0, recycler()!!.height * 2)
            }
            await("Initial list position and hidden app bar") {
                recycler()?.scrollState == RecyclerView.SCROLL_STATE_IDLE &&
                    layout.appBarLayout.seslHasAppBarState(AppBarLayout.SESL_STATE_HIDE)
            }
            repeat(12) { round ->
                main { tabs.findTab(R.id.progressbar_dest)!!.select() }
                await("Progress tab collapses app bar, round $round") {
                    host.navController.currentDestination?.id == R.id.progressbar_dest &&
                        layout.appBarLayout.seslGetCurrentAppBarState() == AppBarLayout.SESL_STATE_COLLAPSED
                }
                SystemClock.sleep(2000)
                main { tabs.findTab(R.id.recyclerview_dest)!!.select() }
                await("Recycler tab restores hidden app bar, round $round") {
                    recycler()?.isShown == true &&
                        layout.activeScrollable === recycler() &&
                        layout.appBarLayout.seslHasAppBarState(AppBarLayout.SESL_STATE_HIDE) &&
                        layout.floatingToolbarLayout.projectionView.alpha == 1f &&
                        layout.floatingTopLayout.projectionView.alpha == 1f
                }
            }
        } finally {
            main { activity.finish() }
        }
    }
}
