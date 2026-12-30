package dev.oneuiproject.oneui.layout.internal.controller

import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import androidx.core.widget.SeslScrollable
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.SavedStateHandle
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.appbar.AppBarLayout
import dev.oneuiproject.oneui.delegates.FloatingScrollDelegate.FloatingScrollHost
import dev.oneuiproject.oneui.ktx.isDescendantOf
import dev.oneuiproject.oneui.layout.ToolbarLayout
import java.lang.ref.WeakReference

/** Grants the selected, resumed fragment ownership of the shared app-bar restorer. */
internal class PagerAppBarBinding(
    private val lifecycleOwner: LifecycleOwner,
    private val pager: ViewPager2,
    private val layout: ToolbarLayout,
    private val fragments: FragmentManager,
    private val savedState: SavedStateHandle,
    private val stateKey: String
) : DefaultLifecycleObserver, View.OnAttachStateChangeListener {
    private val restorer = AppBarStateRestorer.get(layout)
    private var activeId: Long? = null
    private var activeFragment: WeakReference<Fragment>? = null
    private var observer: ViewTreeObserver? = null
    private var started = false
    private var disposed = false
    private val preDraw = ViewTreeObserver.OnPreDrawListener {
        activateSelectedPage()
        true
    }
    /**
     * The state the active page's restore glides to, until the app bar lands. The restore reports
     * done as the glide starts, and the glide from HIDE to COLLAPSED passes HIDE|COLLAPSED, which
     * would otherwise be recorded as hidden for the page that is restoring COLLAPSED.
     */
    private var restoringHidden: Boolean? = null
    private val appBarListener = AppBarLayout.AppBarStateChangedListener { _, newState ->
        if (newState.isSettled()) restoringHidden = null
        remember((newState and AppBarLayout.SESL_STATE_HIDE) != 0)
    }
    private val pageCallback = object : ViewPager2.OnPageChangeCallback() {
        override fun onPageScrollStateChanged(state: Int) {
            // Activation may have run during SETTLING; record the final state once landed.
            if (state == ViewPager2.SCROLL_STATE_IDLE && started) rememberCurrentState()
        }
    }

    init {
        pager.addOnAttachStateChangeListener(this)
        pager.registerOnPageChangeCallback(pageCallback)
        lifecycleOwner.lifecycle.addObserver(this)
    }

    private fun selectedId(): Long? {
        val adapter = pager.adapter ?: return null
        return pager.currentItem.takeIf { it in 0 until adapter.itemCount }?.let(adapter::getItemId)
    }

    fun onPageSelected() {
        if (activeId != selectedId()) {
            // State changes were recorded while the outgoing page owned the app bar.
            // Do not snapshot an incoming page's native layout into the old page.
            restorer.cancel(this)
            activeId = null
            activeFragment = null
            restoringHidden = null
        }
        pager.invalidate()
    }

    private fun Fragment.isSelectedPageOf(container: ViewGroup, settling: Boolean) =
        (isResumed || settling) && view?.isDescendantOf(container) == true

    private fun activateSelectedPage() {
        if (!started || !pager.isShown) return
        // Activate while the settle is in flight: the app-bar glide then overlaps
        // the horizontal landing instead of trailing it. IDLE-only activation made
        // the vertical adjustment arrive visibly late after each swipe.
        if (pager.scrollState != ViewPager2.SCROLL_STATE_IDLE &&
            pager.scrollState != ViewPager2.SCROLL_STATE_SETTLING) return
        val settling = pager.scrollState == ViewPager2.SCROLL_STATE_SETTLING
        if (!restorer.isInCurrentDestination(pager)) return
        val itemId = selectedId() ?: return
        // Resolve the fragment through the selected holder, rather than FragmentStateAdapter's
        // private fragment tags or a neighboring page retained in STARTED state.
        val recycler = pager.getChildAt(0) as? RecyclerView ?: return
        val holder = recycler.findViewHolderForAdapterPosition(pager.currentItem) ?: return
        val container = holder.itemView as? ViewGroup ?: return
        // Runs on every pre-draw: skip the fragment list copy while the active page still owns the app bar.
        if (activeId == itemId && restorer.owns(this) &&
            activeFragment?.get()?.isSelectedPageOf(container, settling) == true) return
        // During SETTLING the target page is already committed, but ViewPager2 only
        // promotes its fragment to RESUMED once the settle completes. Accept a
        // STARTED page so the app-bar glide can start at release instead of after landing.
        val fragment = fragments.fragments.firstOrNull { it.isSelectedPageOf(container, settling) } ?: return
        if (activeId == itemId && activeFragment?.get() === fragment && restorer.owns(this)) return
        val scrollingView = content(fragment) ?: return
        // isLaidOut stays false on a page that ViewPager2 detached and reattached,
        // even while its geometry is already resolved; width + no pending layout
        // are the checks that actually describe a usable view here.
        if (!scrollingView.isAttachedToWindow || scrollingView.width == 0 || scrollingView.isLayoutRequested) return
        if (scrollingView is RecyclerView && scrollingView.hasPendingAdapterUpdates()) return
        val hidden = savedState.get<Boolean>("$stateKey:$itemId") ?: scrollingView.canScrollVertically(-1)
        if (scrollingView is SeslScrollable && layout.activeScrollable !== scrollingView) {
            val appBar = layout.appBarLayout
            if (!hidden && appBar.useFloatingToolbar() && appBar.seslIsHided()) {
                // Rebinding a top-scrolled page resets HIDE instantly during the
                // following layout. Queue an animated COLLAPSED first so that
                // same layout resolves the state change as a glide, not a snap.
                appBar.setExpanded(false, true)
            }
            layout.bindScrollable(scrollingView)
        }
        if (!restorer.isInCurrentDestination(pager)) return
        activeId = itemId
        activeFragment = WeakReference(fragment)
        restoringHidden = hidden
        restorer.restore(
            token = this,
            // STARTED (not just RESUMED): reconcile can run mid-settle, before the
            // pager promotes the fragment. STARTED means its view is live and laid out.
            content = {
                if (selectedId() == itemId && fragment.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) content(fragment) else null
            },
            hidden = hidden,
            // A page swap lands while the user watches; glide to the saved app-bar
            // state instead of snapping between HIDE and COLLAPSED.
            animate = true,
            onRestored = {
                val state = layout.appBarLayout.seslGetCurrentAppBarState()
                if (state.isSettled() && ((state and AppBarLayout.SESL_STATE_HIDE) != 0) == hidden) restoringHidden = null
                rememberCurrentState()
            }
        )
    }

    private fun content(fragment: Fragment): View? {
        if (fragment.view == null) return null
        return (fragment as? FloatingScrollHost)?.getScrollingView() as? View ?: fragment.view
    }

    private fun remember(hidden: Boolean) {
        if (!restorer.isPending()) rememberCurrentState(hidden)
    }

    private fun rememberCurrentState(
        hidden: Boolean = layout.appBarLayout.seslHasAppBarState(AppBarLayout.SESL_STATE_HIDE)
    ) {
        val itemId = activeId ?: return
        if (restorer.owns(this) && selectedId() == itemId &&
            activeFragment?.get()?.isResumed == true && pager.scrollState == ViewPager2.SCROLL_STATE_IDLE) {
            savedState["$stateKey:$itemId"] = restoringHidden ?: hidden
        }
    }

    override fun onResume(owner: LifecycleOwner) {
        if (disposed || started) return
        started = true
        layout.appBarLayout.seslAddAppBarStateChangedListener(appBarListener)
        observeDraws()
    }

    private fun observeDraws() {
        if (!started || !pager.isAttachedToWindow || observer != null) return
        observer = pager.viewTreeObserver.also { it.addOnPreDrawListener(preDraw) }
        pager.invalidate()
    }

    override fun onPause(owner: LifecycleOwner) = stop()

    private fun stop() {
        if (!started) return
        remember(layout.appBarLayout.seslHasAppBarState(AppBarLayout.SESL_STATE_HIDE))
        started = false
        restorer.cancel(this)
        layout.appBarLayout.seslRemoveAppBarStateChangedListener(appBarListener)
        removeDrawObserver()
        activeId = null
        activeFragment = null
        restoringHidden = null
    }

    private fun removeDrawObserver() {
        observer?.takeIf { it.isAlive }?.removeOnPreDrawListener(preDraw)
        observer = null
    }

    override fun onViewAttachedToWindow(view: View) = observeDraws()
    override fun onViewDetachedFromWindow(view: View) {
        restorer.cancel(this)
        removeDrawObserver()
    }

    override fun onDestroy(owner: LifecycleOwner) = dispose()

    fun dispose() {
        if (disposed) return
        stop()
        disposed = true
        pager.removeOnAttachStateChangeListener(this)
        pager.unregisterOnPageChangeCallback(pageCallback)
        lifecycleOwner.lifecycle.removeObserver(this)
    }
}

/** EXPANDED, COLLAPSED or HIDE alone: the app bar has landed rather than passing between them. */
private fun Int.isSettled() = this == AppBarLayout.SESL_STATE_EXPANDED ||
    this == AppBarLayout.SESL_STATE_COLLAPSED || this == AppBarLayout.SESL_STATE_HIDE
