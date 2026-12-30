package dev.oneuiproject.oneui.app

import android.view.View
import android.view.ViewGroup
import androidx.annotation.CallSuper
import androidx.annotation.LayoutRes
import androidx.appcompat.app.AppCompatActivity
import dev.oneuiproject.oneui.delegates.AppBarAwareYTranslator
import dev.oneuiproject.oneui.delegates.FloatingScrollDelegate
import dev.oneuiproject.oneui.delegates.FloatingScrollDelegate.FloatingScrollHost
import dev.oneuiproject.oneui.delegates.FloatingScrollDelegate.ToolbarLayoutHost
import dev.oneuiproject.oneui.delegates.ViewYTranslatableHost

/**
 * Base [AppCompatActivity] that automatically binds its scrolling view to the
 * content [dev.oneuiproject.oneui.layout.ToolbarLayout]'s floating layouts via [FloatingScrollDelegate],
 * and Y-translates its [ViewYTranslatableHost.getAppBarTranslationViews] with the
 * [dev.oneuiproject.oneui.layout.ToolbarLayout]'s app bar via [AppBarAwareYTranslator].
 *
 * Subclasses implement [FloatingScrollHost.getScrollingView] to provide the
 * scrollable, and may override [ViewYTranslatableHost.getAppBarTranslationViews]
 * to provide views (e.g., "No items" views) to keep centered as the app bar
 * scrolls. The binding is triggered on every `setContentView` /
 * `addContentView` call, so it works regardless of which overload is used.
 */
abstract class AbsFloatingScrollActivity: AppCompatActivity(),
    FloatingScrollHost, ToolbarLayoutHost, ViewYTranslatableHost {
    private val floatingDelegate by lazy {
        FloatingScrollDelegate(this@AbsFloatingScrollActivity,
            this@AbsFloatingScrollActivity)
    }

    private val yTranslator by lazy {
        AppBarAwareYTranslator(this@AbsFloatingScrollActivity,
            this@AbsFloatingScrollActivity)
    }

    @CallSuper
    override fun setContentView(view: View?) {
        super.setContentView(view)
        floatingDelegate.bind()
        yTranslator.bind(this)
    }

    @CallSuper
    override fun setContentView(@LayoutRes layoutResID: Int) {
        super.setContentView(layoutResID)
        floatingDelegate.bind()
        yTranslator.bind(this)
    }

    @CallSuper
    override fun setContentView(view: View?, params: ViewGroup.LayoutParams?) {
        super.setContentView(view, params)
        floatingDelegate.bind()
        yTranslator.bind(this)
    }

    @CallSuper
    override fun addContentView(view: View?, params: ViewGroup.LayoutParams?) {
        super.addContentView(view, params)
        floatingDelegate.bind()
        yTranslator.bind(this)
    }

    /**
     * Rebinds the [scrolling view][getScrollingView] to the [dev.oneuiproject.oneui.layout.ToolbarLayout]'s floating layouts.
     * Use after replacing or changing the scrollable at runtime.
     * This will call [getScrollingView] again.
     *
     * @see FloatingScrollDelegate.bind
     */
    fun rebindFloatingScrollView() = floatingDelegate.bind()

    /**
     * Rebinds the [ViewYTranslatableHost.getAppBarTranslationViews] to the app bar and
     * re-applies the current translation.
     * Use after replacing or changing the translatable views at runtime.
     *
     * @see AppBarAwareYTranslator.rebind
     */
    fun rebindYTranslation() = yTranslator.rebind(this)

    /**
     * Re-applies the fading edge settings from [FloatingScrollHost] to the current
     * scrolling view. Useful when the host's edge effect config (e.g.,
     * [FloatingScrollHost.shouldExtendEdgeEffectTop] or
     * [FloatingScrollHost.getFadingEdgeColor]) changes after bind.
     */
    fun refreshFadingEdges() = floatingDelegate.refreshFadingEdges()
}