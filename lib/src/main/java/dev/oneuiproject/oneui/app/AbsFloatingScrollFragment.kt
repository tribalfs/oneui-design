package dev.oneuiproject.oneui.app

import androidx.annotation.CallSuper
import androidx.annotation.LayoutRes
import androidx.fragment.app.Fragment
import dev.oneuiproject.oneui.delegates.AppBarAwareYTranslator
import dev.oneuiproject.oneui.delegates.FloatingScrollDelegate
import dev.oneuiproject.oneui.delegates.FloatingScrollDelegate.FloatingScrollHost
import dev.oneuiproject.oneui.delegates.FloatingScrollDelegate.ToolbarLayoutHost
import dev.oneuiproject.oneui.delegates.ViewYTranslatableHost

/**
 * Base [Fragment] that automatically binds its scrolling view to the host
 * [dev.oneuiproject.oneui.layout.ToolbarLayout]'s floating layouts via [FloatingScrollDelegate],
 * and Y-translates its [ViewYTranslatableHost.getAppBarTranslationViews] with the
 * [dev.oneuiproject.oneui.layout.ToolbarLayout]'s app bar via [AppBarAwareYTranslator].
 *
 * Subclasses implement [FloatingScrollHost.getScrollingView] to provide the
 * scrollable, and may override [ViewYTranslatableHost.getAppBarTranslationViews]
 * to provide views (e.g., "No items" views) to keep centered as the app bar
 * scrolls. The host activity must implement [ToolbarLayoutHost].
 */
abstract class AbsFloatingScrollFragment(@LayoutRes layoutResId: Int) :
    Fragment(layoutResId), FloatingScrollHost, ViewYTranslatableHost {

    private val floatingDelegate by lazy {
        FloatingScrollDelegate(this, requireActivity() as ToolbarLayoutHost)
    }

    private val yTranslator by lazy {
        AppBarAwareYTranslator(this, requireActivity() as ToolbarLayoutHost)
    }

    override fun onStart() {
        //Try to set as early as possible to minimize log
        floatingDelegate.bind()
        super.onStart()
    }

    @CallSuper
    override fun onResume() {
        //Fallback: Handle cases fragments which those hosted by ViewPager2
        floatingDelegate.bind()
        yTranslator.bind(viewLifecycleOwner)
        super.onResume()
    }

    @CallSuper
    override fun onPause() {
        super.onPause()
        // Still on screen while the next activity animates in; keep the padding.
        floatingDelegate.unbind(restorePadding = false)
    }

    /**
     * Rebinds the [scrolling view][getScrollingView] to the [dev.oneuiproject.oneui.layout.ToolbarLayout]'s floating layouts.
     * Use after replacing or changing the scrollable at runtime.
     * This will call [getScrollingView] again.
     *
     * @see FloatingScrollDelegate.bind
     */
    @CallSuper
    open fun rebindFloatingScrollView() {
        if (isResumed) {
            floatingDelegate.bind()
        }
    }

    /**
     * Rebinds the [ViewYTranslatableHost.getAppBarTranslationViews] to the app bar and
     * re-applies the current translation.
     * Use after replacing or changing the translatable views at runtime.
     *
     * @see AppBarAwareYTranslator.rebind
     */
    @CallSuper
    open fun rebindYTranslation() {
        if (isResumed) {
            yTranslator.rebind(viewLifecycleOwner)
        }
    }

    /**
     * Re-applies the fading edge settings from [FloatingScrollHost] to the current
     * scrolling view. Useful when the host's edge effect config (e.g.,
     * [FloatingScrollHost.shouldExtendEdgeEffectTop] or
     * [FloatingScrollHost.getFadingEdgeColor]) changes after bind.
     */
    fun refreshFadingEdges() = floatingDelegate.refreshFadingEdges()

    @CallSuper
    override fun onDestroyView() {
        (requireActivity() as ToolbarLayoutHost).getLayout()
            .adpCoordinatorLayout.seslSetNestedScrollingChild(null)
        super.onDestroyView()
    }
}
