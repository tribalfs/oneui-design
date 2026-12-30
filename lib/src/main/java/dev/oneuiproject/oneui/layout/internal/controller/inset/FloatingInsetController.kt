package dev.oneuiproject.oneui.layout.internal.controller.inset

import android.annotation.SuppressLint
import android.graphics.Rect
import android.util.Log
import android.view.View
import android.view.View.OnAttachStateChangeListener
import android.view.ViewTreeObserver.OnGlobalLayoutListener
import android.view.ViewTreeObserver.OnPreDrawListener
import androidx.annotation.RestrictTo
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.widget.NestedScrollView
import androidx.core.widget.SeslScrollable
import androidx.lifecycle.LifecycleOwner
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.oneui.floatingactioncontainer.FloatingBottomLayout
import com.google.android.material.oneui.floatingactioncontainer.FloatingGroupLayout
import com.google.android.material.oneui.floatingactioncontainer.FloatingTopLayout.Companion.UNSPECIFIED_BOUND
import com.google.android.material.oneui.floatingactioncontainer.manager.FloatingScrollableManager
import com.google.android.material.oneui.floatingactioncontainer.manager.FloatingScrollableManager.Companion.UNSET
import com.google.android.material.oneui.floatingactioncontainer.manager.SeslScrollableListener
import com.google.android.material.R as MaterialR
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.ktx.dpToPx
import dev.oneuiproject.oneui.ktx.isReduceTransparencySettingsOn
import dev.oneuiproject.oneui.ktx.updateMarginsRelative
import dev.oneuiproject.oneui.layout.ToolbarLayout
import dev.oneuiproject.oneui.layout.ToolbarLayout.OnBottomOcclusionChangedListener
import dev.oneuiproject.oneui.layout.internal.util.ToolbarLayoutUtils.hasVisibleChild
import java.lang.ref.WeakReference
import dev.oneuiproject.oneui.utils.internal.LifecycleListenerRegistry
import dev.oneuiproject.oneui.utils.supports3DTransitionFlag

/**
 * Coordinates bottom geometry between the ToolbarLayout's floating containers and the
 * bound scrollable content: insets/margins between the floating bottom bars, the
 * GoToTop button padding, and the active bottom floating's IME inset ramp.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY)
internal class FloatingInsetController(private val toolbarLayout: ToolbarLayout) {

    private val floatingToolbarLayout get() = toolbarLayout.floatingToolbarLayout
    private val floatingTopLayout get() = toolbarLayout.floatingTopLayout
    private val floatingBottomLayout get() = toolbarLayout.floatingBottomLayout
    private val floatingBottomLayoutSearch get() = toolbarLayout.floatingBottomLayoutSearch
    private val toolbarFloatingLayout get() = toolbarLayout.toolbarFloatingLayout

    // toolbarFloatingLayout isn't bound to the scrollable (its consumers drive its visibility), so SESL never
    // re-records its pill's blur as content scrolls under it, as a bound group's onScrolled does. This does,
    // only while the pill shows (the app bar hides).
    private val toolbarFloatingBlurListener = SeslScrollableListener { _, _, _ ->
        val bar = toolbarFloatingLayout
        if (bar.isVisible && bar.alpha != 0f && bar.projectionView.alpha != 0f) bar.invalidateBlurTargetView()
    }
    private var toolbarFloatingBlurManager: WeakReference<FloatingScrollableManager>? = null

    /** User-added [FloatingBottomLayout] children placed at the coordinator root. */
    internal val customBottomFloatingLayouts = mutableListOf<FloatingBottomLayout>()

    private val resources = toolbarLayout.resources

    /**
     * Provides bottom overlap from all [FloatingBottomLayout] in this class.
     **/
    private val bottomOcclusionListeners =
        LifecycleListenerRegistry<OnBottomOcclusionChangedListener>()

    private val supportBlur by lazy(LazyThreadSafetyMode.NONE) {
        supports3DTransitionFlag && !toolbarLayout.context.isReduceTransparencySettingsOn()
    }

    private var lastDispatchedOcclusion: Int ? = null
    private var lastDispatchedNavBarInsetBottom: Int? = null
    private var lastDispatchedCurrentAblHeight: Int? = null

    private var navBarInsetBottom = 0
    private var currentAblHeight: Int = 0

    private var visualGap = 8.dpToPx(resources)
    private var minBottomInset = 8.dpToPx(resources)
    //Let the consuming app control this aspect
    private val minOcclusionInset = 0

    private var bottomInsetUpdatePending = false
    private var configurationOcclusionDispatchPending = false
    private var revealImeFocusPending = false
    private val focusedRect = Rect()
    private var imeScrollView: NestedScrollView? = null
    private var imeScrollViewSmoothScrolling = true

    private val bottomGeometryPreDraw = OnPreDrawListener {
        // Child layout/visibility and animation callbacks share the SESL manager.
        // Apply our geometry in the same frame, after those callbacks and before draw.
        applyFloatingBottomGeometry()
        if (revealImeFocusPending || toolbarLayout.isImeAnimationRunning) {
            revealImeFocusPending = false
            revealImeFocus()
        }
        toolbarLayout.appBarContentStateController.onBottomGeometryReady()
    }

    private val globalLayoutListener = OnGlobalLayoutListener { updateFloatingBottomInset() }

    init {
        toolbarLayout.addOnAttachStateChangeListener(object : OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) {
                view.viewTreeObserver.removeOnPreDrawListener(bottomGeometryPreDraw)
                view.viewTreeObserver.addOnPreDrawListener(bottomGeometryPreDraw)
                view.viewTreeObserver.removeOnGlobalLayoutListener(globalLayoutListener)
                view.viewTreeObserver.addOnGlobalLayoutListener(globalLayoutListener)
                val imeInset = ViewCompat.getRootWindowInsets(view)
                    ?.getInsets(WindowInsetsCompat.Type.ime())?.bottom ?: 0
                updateBottomFloatBaseline(imeInset)
                updateFloatingBottomInset()
            }
            override fun onViewDetachedFromWindow(view: View) {
                view.viewTreeObserver.removeOnPreDrawListener(bottomGeometryPreDraw)
                view.viewTreeObserver.removeOnGlobalLayoutListener(globalLayoutListener)
                toolbarLayout.removeCallbacks(bottomInsetUpdate)
                bottomInsetUpdatePending = false
            }
        })

        // The delegate is lazy and may first be created during/after attachment.
        if (toolbarLayout.isAttachedToWindow) {
            toolbarLayout.viewTreeObserver.addOnPreDrawListener(bottomGeometryPreDraw)
            toolbarLayout.viewTreeObserver.addOnGlobalLayoutListener(globalLayoutListener)
        }

        toolbarLayout.appBarLayout.addOnOffsetChangedListener { appBarLayout, verticalOffset ->
            currentAblHeight = (verticalOffset + appBarLayout.height).coerceAtLeast(0)
            dispatchOnBottomOcclusionIfChanged()
        }
    }

    private var knownImeInsetBottom = 0
    private var currentImeInsetBottom = 0
    private var bottomFloatBaseline = 0

    fun bindScrollable(scrollable: SeslScrollable) {
        unsetBottomWindowInset()
        // Forget custom layouts that were removed from the ToolbarLayout.
        customBottomFloatingLayouts.removeAll { it.parent !== toolbarLayout.adpCoordinatorLayout }

        when (scrollable) {
            is RecyclerView -> {
                floatingToolbarLayout.setRecyclerView(scrollable)
                floatingTopLayout.setRecyclerView(scrollable)
                floatingBottomLayout.setRecyclerView(scrollable)
                floatingBottomLayoutSearch.setRecyclerView(scrollable)
                for (layout in customBottomFloatingLayouts) {
                    if (layout.getTag(R.id.tag_bind_scrollable) != true) continue
                    layout.setRecyclerView(scrollable)
                }
            }

            is NestedScrollView -> {
                floatingToolbarLayout.setNestedScrollView(scrollable)
                floatingTopLayout.setNestedScrollView(scrollable)
                floatingBottomLayout.setNestedScrollView(scrollable)
                floatingBottomLayoutSearch.setNestedScrollView(scrollable)
                for (layout in customBottomFloatingLayouts) {
                    if (layout.getTag(R.id.tag_bind_scrollable) != true) continue
                    layout.setNestedScrollView(scrollable)
                }
            }
        }

        // Binding each floating layout updates the shared manager. Reconcile the
        // active bottom geometry before returning, rather than waiting a frame.
        syncBottomScrollGeometry()

        updateFloatingBottomInset()

        if (supportBlur) {
            // Refresh blur for the new background
            floatingTopLayout.applyBlurInfo(toolbarLayout.context)
            toolbarFloatingLayout.applyBlurInfo(toolbarLayout.context)
            // The manager is the scrollable's, shared by the groups bound to it.
            toolbarFloatingBlurManager?.get()?.removeSeslScrollableListener(toolbarFloatingBlurListener)
            toolbarFloatingBlurManager = WeakReference(
                floatingToolbarLayout.getFloatingScrollableManager().also {
                    it.addSeslScrollableListener(toolbarFloatingBlurListener)
                }
            )
            floatingBottomLayout.applyBlurInfo(toolbarLayout.context)
            floatingBottomLayoutSearch.applyBlurInfo(toolbarLayout.context)
            for (layout in customBottomFloatingLayouts) {
                layout.applyBlurInfo(toolbarLayout.context)
            }

            // The restored button may have rendered before onResume bound it.
            // Resample its background after the final geometry is installed.
            when (scrollable) {
                is RecyclerView -> scrollable.seslUpdateGoToTopBlur()
                is NestedScrollView -> scrollable.seslUpdateGoToTopBlur()
            }
        }
    }

    /**
     * Forces to recalculate windowInsetBottom on the next
     * call to [updateFloatingBottomInset].
     */
    fun unsetBottomWindowInset() {
        floatingBottomLayout.windowInsetBottom = UNSET
        floatingBottomLayoutSearch.windowInsetBottom = UNSET
    }

    /**
     * Reconciles the floating search container immediately after its SearchView or
     * HomeSearchView child changes visibility. This avoids drawing one frame with a
     * bottom margin left over from the previously active tab or search state.
     */
    fun onSearchContentVisibilityChanged() {
        unsetBottomWindowInset()

        // Keep the container in the next measure/layout pass even when it was GONE
        // while another ViewPager page was active.
        floatingBottomLayoutSearch.isVisible =
            floatingBottomLayoutSearch.hasVisibleChild(true)

        if (toolbarLayout.isAttachedToWindow) {
            applyFloatingBottomGeometry()
        }
        updateFloatingBottomInset()
    }

    fun onConfigurationChanged() {
        visualGap = 8.dpToPx(resources)
        minBottomInset = 8.dpToPx(resources)
        // Consumers can choose different placement rules for the new window
        // configuration even when the numeric occlusion values are unchanged.
        configurationOcclusionDispatchPending = true
        updateFloatingBottomInset()
    }


    /**
     * The bottom space (in pixels) occupied by built-in
     * occluding floating bottom layouts overlaying the main content area
     * or the system navigation bottom inset, whichever is higher.
     */
    @Volatile
    var bottomOcclusion = 0
        private set

    // Read current geometry once, after all layout/inset changes in this frame.
    private val bottomInsetUpdate = Runnable {
        bottomInsetUpdatePending = false
        if (!toolbarLayout.isAttachedToWindow) return@Runnable

        applyFloatingBottomGeometry()
    }

    private fun applyFloatingBottomGeometry() {
        val searchShowing = floatingBottomLayoutSearch.hasVisibleChild(true)
            .also { floatingBottomLayoutSearch.isVisible = it }
        val footerShowing = floatingBottomLayout.hasVisibleChild(true)
        val bottomInset = computeBottomInsetForAvailableBound(searchShowing, footerShowing)

        bottomOcclusion = maxOf(minOcclusionInset, navBarInsetBottom)

        if (footerShowing) {
            floatingBottomLayout.updateMarginsRelative(bottom = bottomInset)
            bottomOcclusion = bottomOcclusion.coerceAtLeast(bottomInset + floatingBottomLayout.height)
        }

        if (searchShowing) {
            floatingBottomLayoutSearch.updateMarginsRelative(bottom = floatingBottomLayoutSearch.getVisualBottomMargin())
            bottomOcclusion = bottomOcclusion.coerceAtLeast(bottomInset + floatingBottomLayoutSearch.height)
        }

        syncBottomScrollGeometry(footerShowing, searchShowing, bottomInset)
        val forceDispatch = configurationOcclusionDispatchPending
        configurationOcclusionDispatchPending = false
        dispatchOnBottomOcclusionIfChanged(forceDispatch)
    }

    private fun updateFloatingBottomInset() {
        if (bottomInsetUpdatePending) return
        bottomInsetUpdatePending = true
        toolbarLayout.postOnAnimation(bottomInsetUpdate)
    }

    /**
     * Recomputes [bottomFloatBaseline]: where floating bottom bars rest, measured from the
     * window bottom. The baseline sits 8dp above whatever occludes the bottom edge — the
     * keyboard when it is up, the navigation bar (floored at 8dp) when it is down — so
     * with the keyboard hidden it never drops below 16dp. Interpolates between both states
     * while the keyboard animates, ramping against [knownImeInsetBottom].
     */
    fun updateBottomFloatBaseline(imeInsetBottom: Int) {
        if (imeInsetBottom > currentImeInsetBottom) revealImeFocusPending = true
        currentImeInsetBottom = imeInsetBottom
        // Capture the full keyboard height only from settled states so the
        // ramp has a stable reference during the next show/hide animation.
        if (!toolbarLayout.isImeAnimationRunning) knownImeInsetBottom = imeInsetBottom

        val hiddenPadding = navBarInsetBottom.coerceAtLeast(minBottomInset) + visualGap

        bottomFloatBaseline = when {
            //Ime hidden
            imeInsetBottom <= 0 -> hiddenPadding
            //Ime animating
            knownImeInsetBottom > imeInsetBottom -> {
                val progress = imeInsetBottom.toFloat() / knownImeInsetBottom
                visualGap + ((hiddenPadding - visualGap) * (1f - progress)).toInt()
            }
            //Ime fully showing
            else -> visualGap
        }
        updateFloatingBottomInset()
    }

    private fun revealImeFocus() {
        if (!toolbarLayout.hasWindowFocus() ||
            (currentImeInsetBottom == 0 && !toolbarLayout.isImeAnimationRunning)) return
        val scrollable = toolbarLayout.activeScrollable as? android.view.ViewGroup ?: return
        val focused = scrollable.findFocus() ?: return
        if (!focused.onCheckIsTextEditor()) return
        // NestedScrollView's size callback runs before SESL's available bounds are
        // updated. Request visibility after publishing the footer's bounds, using
        // immediate scrolling so a second animation cannot lag behind the IME.
        focused.getDrawingRect(focusedRect)
        toolbarLayout.offsetDescendantRectToMyCoords(focused, focusedRect)
        // The app-bar scrolling child can extend below the coordinator's visible
        // bottom. Its own available bounds alone do not describe that clipped area.
        val visibleBottom = toolbarLayout.height - toolbarLayout.paddingBottom - bottomOcclusion
        val overlap = focusedRect.bottom - visibleBottom
        if (overlap > 0) scrollable.scrollBy(0, overlap)
    }

    fun onImeAnimationStart() {
        if (imeScrollView != null) return
        val scroll = toolbarLayout.activeScrollable as? NestedScrollView ?: return
        imeScrollView = scroll
        imeScrollViewSmoothScrolling = scroll.isSmoothScrollingEnabled
        // onSizeChanged otherwise starts a second, slower scroll animation on
        // every IME frame, which can undo the focus correction before the next draw.
        scroll.isSmoothScrollingEnabled = false
        // Reserve the app-bar child's clipped extent before the first IME frame.
        // Waiting for changed insets leaves the editor behind the footer at inset 0.
        dispatchOnBottomOcclusionIfChanged(true)
        revealImeFocus()
        scroll.smoothScrollBy(0, 0, 0)
    }

    fun onImeAnimationEnd() {
        imeScrollView?.isSmoothScrollingEnabled = imeScrollViewSmoothScrolling
        imeScrollView = null
        if (currentImeInsetBottom > 0) revealImeFocusPending = true
    }

    @SuppressLint("PrivateResource")
    private fun syncBottomScrollGeometry(
        footerShowing: Boolean = floatingBottomLayout.hasVisibleChild(true),
        searchShowing: Boolean = floatingBottomLayoutSearch.hasVisibleChild(true),
        bottomInset: Int = computeBottomInsetForAvailableBound(searchShowing, footerShowing)
    ) {
        val scrollable = toolbarLayout.activeScrollable ?: return

        val activeLayout = when {
            footerShowing -> floatingBottomLayout
            searchShowing -> floatingBottomLayoutSearch
            else -> null
        }

        // All bound bottom layouts share this manager, including when both built-in
        // bars are empty. Still restore the inset and clear stale bar geometry.
        val manager = (activeLayout ?: floatingBottomLayout).getFloatingScrollableManager()
        val goToTopGap = resources.getDimensionPixelSize(
            MaterialR.dimen.sesl_floating_bottom_layout_top_bottom_padding_for_go_to_top
        )
        val previousBounds = scrollable.seslGetAvailableBounds()
        val previousGoToTopPadding = scrollable.seslGetGoToTopBottomPadding()
        // SESL keys bottom bounds by class name, so another bound FloatingBottomLayout
        // (such as a FAB container) can overwrite this entry during layout. Reassert
        // the active built-in bar's geometry after every layout, even if its inset
        // is unchanged. An empty container's elevation padding is not an occluder.
        // The inset setter immediately publishes GTT padding using the previous
        // bar offset. Hold those writes until all components describe this frame.
        val managesGoToTop = manager.manageGoToTopOffset
        manager.manageGoToTopOffset = false
        try {
            if (manager.windowInsetBottom != bottomInset) {
                manager.windowInsetBottom = bottomInset
            }
            manager.applyAvailBound(
                UNSPECIFIED_BOUND, activeLayout?.height ?: 0, FloatingBottomLayout::class.java.simpleName,
                dispatchFakeScroll = false
            )
            manager.setFloatingBottomLayoutHeight(
                activeLayout?.let { it.height - it.paddingBottom + goToTopGap } ?: 0
            )
        } finally {
            manager.manageGoToTopOffset = managesGoToTop
        }
        // Publish once, with the new inset and new bar offset together.
        manager.setBottomBarAnimOffset(
            activeLayout?.let {
                2 * goToTopGap + it.height - it.paddingTop - it.paddingBottom -
                    scrollable.seslGetGoToTopDefaultBottomPadding()
            } ?: 0
        )
        // Available bounds do not invalidate the scrollable in SESL. A posted
        // update must repaint too, even if no further layout or scrolling occurs.
        if (previousBounds != scrollable.seslGetAvailableBounds() ||
            previousGoToTopPadding != scrollable.seslGetGoToTopBottomPadding()) {
            (scrollable as? View)?.invalidate()
        }
    }

    /**
     * Bottom margin that parks this container's visible edge [bottomFloatBaseline] above the
     * window bottom. With floating background enabled, sesl's setPaddingForElevation grows
     * [paddingBottom] to house the shadow, so it is subtracted: bounds extend past the
     * visible edge.
     */
    private fun FloatingGroupLayout.getVisualBottomMargin(): Int = bottomFloatBaseline - paddingBottom

    private fun computeBottomInsetForAvailableBound(
        isBottomFloatingSearchShowing: Boolean,
        isBottomFloatingShowing: Boolean
    ): Int = when {
        isBottomFloatingSearchShowing && isBottomFloatingShowing -> {
            // Park the footer's visible edge visualGap above the search's visible top edge.
            val floatingSearchVisualHeight = with(floatingBottomLayoutSearch) { height - paddingTop - paddingBottom }
            floatingBottomLayout.getVisualBottomMargin() + floatingSearchVisualHeight + visualGap
        }

        isBottomFloatingSearchShowing -> floatingBottomLayoutSearch.getVisualBottomMargin()

        isBottomFloatingShowing -> floatingBottomLayout.getVisualBottomMargin()

        //take back added visual gap
        else -> (bottomFloatBaseline - visualGap).coerceAtLeast(minBottomInset)
    }

    @JvmOverloads
    fun addOnBottomOcclusionChangedListener(
        lifeCycleOwner: LifecycleOwner? = null,
        listener: OnBottomOcclusionChangedListener
    ) {
        if (!bottomOcclusionListeners.add(lifeCycleOwner, listener)) return
        lastDispatchedOcclusion?.let {
            listener.onBottomOcclusionChanged(it, navBarInsetBottom, currentAblHeight)
        } ?: dispatchOnBottomOcclusionIfChanged(true)
    }

    fun removeOnBottomOcclusionChangedListener(listener: OnBottomOcclusionChangedListener) {
        bottomOcclusionListeners.remove(listener)
    }

    internal fun dispatchOnBottomOcclusionIfChanged(force: Boolean = false) {
        val bottomOcclusion = bottomOcclusion
        val navBarInsetBottom = navBarInsetBottom
        val currentAblHeight = currentAblHeight

        if (lastDispatchedOcclusion == bottomOcclusion
            && lastDispatchedNavBarInsetBottom == navBarInsetBottom
            && lastDispatchedCurrentAblHeight == currentAblHeight
            && !force
        ) return

        bottomOcclusionListeners.forEach { listener ->
            try {
                listener.onBottomOcclusionChanged(bottomOcclusion, navBarInsetBottom, currentAblHeight)
            } catch (t: IllegalStateException) {
                Log.w(TAG, "Bottom occlusion listener is in invalid state; removing it.")
                bottomOcclusionListeners.remove(listener)
            }
        }

        lastDispatchedOcclusion = bottomOcclusion
        lastDispatchedNavBarInsetBottom = navBarInsetBottom
        lastDispatchedCurrentAblHeight = currentAblHeight
    }

    fun onBottomNavigationInsetChanged(bottomInset: Int) {
        if (navBarInsetBottom == bottomInset) return
        navBarInsetBottom = bottomInset
        updateBottomFloatBaseline(currentImeInsetBottom)
        bottomOcclusion = bottomOcclusion.coerceAtLeast(bottomInset)
        dispatchOnBottomOcclusionIfChanged()
    }

    companion object {
        const val TAG = "FloatingInsetsDelegate"
    }
}
