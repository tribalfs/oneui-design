@file:Suppress("unused", "MemberVisibilityCanBePrivate")

package dev.oneuiproject.oneui.layout


import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.os.Parcel
import android.os.Parcelable
import android.os.Parcelable.ClassLoaderCreator
import android.util.AttributeSet
import android.view.MotionEvent
import androidx.core.content.withStyledAttributes
import androidx.customview.view.AbsSavedState
import com.google.android.material.oneui.responsivepane.controller.ResponsivePaneControllerImpl.Companion.LARGE_SCREEN_WIDTH
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.ktx.dpToPx
import dev.oneuiproject.oneui.ktx.isSoftKeyboardShowing
import dev.oneuiproject.oneui.layout.DrawerLayout
import dev.oneuiproject.oneui.layout.internal.controller.NavRailDrawerLayoutController
import dev.oneuiproject.oneui.layout.internal.controller.DrawerLayoutController
import dev.oneuiproject.oneui.layout.internal.controller.navbuttons.NavButtonsController
import dev.oneuiproject.oneui.utils.DeviceLayoutUtil.isTabletLayout
import dev.oneuiproject.oneui.layout.DrawerLayout as OneUIDrawerLayout

/**
 * OneUI-styled layout that implements a DrawerLayout interface on smaller devices and a Navigation Rail interface on larger devices,
 * similar to the Samsung Apps experience.
 *
 * **Important:**
 * - This view must be hosted within an [AppCompatActivity][androidx.appcompat.app.AppCompatActivity] as it relies on AppCompat-specific features and theming.
 * Otherwise, it will result to runtime exceptions.
 * - To use this layout, ensure your activity does *not* handle `smallestScreenSize` in `android:configChanges`.
 * Otherwise, adaptive layout changes based on screen size will not function correctly.
 *
 * ## XML Attributes
 * The following XML attributes are supported in addition to attributes of [DrawerLayout]:
 *
 * - `app:drawerBackAnimation`: Enable or disable drawer's predictive back animation.
 *       This applies only to api34+. This is set to false by default.
 * - `app:tieredDrawerElevation`: Use the OneUI LG elevation tier for the expanded drawer
 *       and ZERO for the collapsed drawer. LARGE inline drawers have a 10dp edge inset.
 *       The background fades away when fully collapsed. Default: true.
 * - `app:navRailFloatingDrawer`: Overlay a rounded drawer below the width threshold;
 *       use an inline rail at or above it. Default: true. Outside taps and handled menu selections
 *       dismiss an unlocked floating drawer.
 * - `app:inlineDrawerWidthThreshold`: Available pane width at which the drawer becomes inline
 *       and stops using background blur. Default: 960dp. These options apply only to navigation rail mode.
 *
 * Floating drawers retain [closeNavRailOnBack], drawer locking, and predictive-back policies.
 *
 *  ## Setting the locations of the direct child views
 *  The locations of direct child views can be set by setting any of the following values to the
 *  `app:layout_location` attribute of the child view in addition to the location values allowed in [ToolbarLayout]:
 *
 * - `drawer_header` - Sets the view as a custom header row within the drawer panel.
 *    Serves as the topmost element in the drawer.
 * - `drawer_panel` - Adds the view to inside the drawer panel below the `drawer_header`.
 */
class NavDrawerLayout @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : OneUIDrawerLayout(context, attrs) {

    private var hideNavRailDrawerOnCollapseState: FeatureState = FeatureState.UNSET
    private var navRailDrawerLayoutController: NavRailDrawerLayoutController? = null
    private var consumingFloatingOutsideTouch = false

    init {
        context.withStyledAttributes(attrs, R.styleable.NavDrawerLayout) {
            navRailDrawerLayoutController?.configureAppearance(
                tieredElevation = getBoolean(R.styleable.NavDrawerLayout_tieredDrawerElevation, true),
                widthThreshold = getDimensionPixelSize(R.styleable.NavDrawerLayout_inlineDrawerWidthThreshold,
                    LARGE_SCREEN_WIDTH.dpToPx(resources))
            )
        }
    }

    /**Returns true if the current interface is in navigation rail mode*/
    val isLargeScreenMode get() = isTabletLayout(resources)

    override fun inflateDefaultView() {
        if (isLargeScreenMode) {
            navRailDrawerLayoutController = NavRailDrawerLayoutController(context).apply {
                paneLayout.layoutParams = ToolbarLayoutParams(
                    LayoutParams.MATCH_PARENT,
                    LayoutParams.MATCH_PARENT
                ).apply {
                    layoutLocation = DIRECT_CHILD
                }
            }
            addView(navRailDrawerLayoutController!!.paneLayout, 0)
        } else {
            super.inflateDefaultView()
        }
    }

    override val containerLayout: DrawerLayoutController get() =
        navRailDrawerLayoutController ?: super.containerLayout

    override val navButtonsController: NavButtonsController get() =
        navRailDrawerLayoutController?.navButtonsController ?: super.navButtonsController

    override fun updateOnBackCallbackState() {
        //Don't interrupt animation if it has already started.
        if (backHandler.isBackProgressStarted()) return
        super.updateOnBackCallbackState()
    }

    /**
     * Set whether or not back button press or gesture closes the drawer/nav rail pane if it's opened.
     * This applies only when on [largeScreenMode][isLargeScreenMode].
     * This is false by default.
     */
    var closeNavRailOnBack = false
        set(value) {
            if (field == value) return
            field = value
            updateOnBackCallbackState()
        }

    override fun getBackCallbackStateUpdate(): Boolean =
        if (containerLayout is NavRailDrawerLayoutController) {
            !isSoftKeyboardShowing(true) && super.getBackCallbackStateUpdate()
        } else {
            super.getBackCallbackStateUpdate()
        }


    override val shouldCloseDrawer: Boolean get() =
        (containerLayout as? NavRailDrawerLayoutController)?.let {
            it.isDrawerOpenOrIsOpening && closeNavRailOnBack
                    && !isDrawerLocked() && !isActionMode && !isSearchMode
        } ?: super.shouldCloseDrawer

    override fun dispatchConfigurationChanged(newConfig: Configuration) {
        val delegate = navRailDrawerLayoutController
        val wasOpen = delegate?.beginConfigurationChange()
        try {
            super.dispatchConfigurationChanged(newConfig)
        } finally {
            if (wasOpen != null) delegate.endConfigurationChange(wasOpen)
        }
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            consumingFloatingOutsideTouch = false
            navRailDrawerLayoutController?.let { delegate ->
                val pane = delegate.paneLayout
                if (delegate.isOutsideFloatingDrawer(event.x - pane.left, event.y - pane.top)) {
                    consumingFloatingOutsideTouch = true
                    delegate.close(true)
                    return true
                }
            }
        }
        return super.onInterceptTouchEvent(event)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!consumingFloatingOutsideTouch) return super.onTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            consumingFloatingOutsideTouch = false
        }
        return true
    }

    override fun updateDrawerLock() {
        (containerLayout as? NavRailDrawerLayoutController)?.apply {
            val newLockState = lockNavRailOnActionMode && isActionMode
                    || lockNavRailOnSearchMode && isSearchMode
                    || drawerEnabledState == FeatureState.DISABLED
            val wasLocked = isLocked
            isLocked = newLockState
            // A disabled rail stays locked until the controller applies the enabled state.
            if (isLocked != wasLocked) drawerLockListener?.onLockChanged(isLocked)
           } ?: super.updateDrawerLock()
    }

    /**
     * Sets whether to lock the navigation rail or not when action mode is active.
     * When the navigation rail is locked, it can't be closed or opened by the user.
     * This applies only when in [largeScreenMode][isLargeScreenMode].
     *
     * **Important:** The management of enabling and disabling descendant views within the
     * drawer pane (such as drawer items) is not handled by this component.
     * This responsibility must be managed separately. For instance, if drawer items
     * are implemented using a RecyclerView, this task can be delegated to the RecyclerView adapter.
     *
     * @see setDrawerLockListener
     * @see lockNavRailOnSearchMode
     * @see isActionMode
     * @see startActionMode
     */
    var lockNavRailOnActionMode = false
        set(value) {
            if (value == field) return
            field = value
            if (isLargeScreenMode) {
                updateDrawerLock()
            }
        }

    /**
     * Sets whether to lock the navigation rail when search mode is active.
     * When the navigation rail is locked, it can't be closed or opened by the user.
     * This applies only when in [largeScreenMode][isLargeScreenMode].
     *
     * **Important:** The management of enabling and disabling descendant views within the
     * drawer pane (such as drawer items) is not handled by this component.
     * This responsibility must be managed separately. For instance, if drawer items
     * are implemented using a RecyclerView, this task can be delegated to the RecyclerView adapter.
     *
     * @see setDrawerLockListener
     * @see lockNavRailOnActionMode
     * @see isSearchMode
     * @see startSearchMode
     */
    var lockNavRailOnSearchMode = false
        set(value) {
            if (value == field) return
            field = value
            if (isLargeScreenMode) {
                updateDrawerLock()
            }
        }

    /**The slide range of the nav rail from the closed state to the open state or vice versa.
     * This applies only when in [largeScreenMode][isLargeScreenMode].
     * Otherwise, it will always return 0.*/
    fun getNavRailSlideRange(): Int =
        (containerLayout as? NavRailDrawerLayoutController)?.getSlideRange() ?: 0

    internal fun closeFloatingResponsiveDrawer(animate: Boolean = true) =
        (containerLayout as? NavRailDrawerLayoutController)?.closeFloatingDrawerIfAllowed(animate)

    /**
     * Returns true if the nav-rail drawer currently opens as a floating pane over the content.
     *
     * This happens in [largeScreenMode][isLargeScreenMode] when the available width is too narrow
     * for an inline drawer.
     */
    fun isFloatingDrawerActive() =
        (containerLayout as? NavRailDrawerLayoutController)?.isFloatingDrawerActive == true

    /**
     * Sets whether the nav rail is hidden while the drawer is collapsed in
     * [largeScreenMode][isLargeScreenMode]. The drawer is then opened from the toolbar navigation button.
     */
    fun setHideNavRailDrawerOnCollapse(hideOnCollapse: Boolean){
        val hideOnCollapseState = if (hideOnCollapse) FeatureState.ENABLED else FeatureState.DISABLED
        if (this.hideNavRailDrawerOnCollapseState == hideOnCollapseState) return
        this.hideNavRailDrawerOnCollapseState = hideOnCollapseState
        updateDrawerState()
    }

    override fun updateDrawerState(animate: Boolean) {
        (containerLayout as? NavRailDrawerLayoutController)?.apply {
            val drawerEnabled = drawerEnabledState != FeatureState.DISABLED
            val hideOnCollapsed = hideNavRailDrawerOnCollapseState == FeatureState.ENABLED

            setDrawerEnabled(
                enabled = drawerEnabled,
                hideOnCollapsed = hideOnCollapsed,
                animate = animate
            )

            if (drawerEnabled) {
                updateDrawerLock()
            }else{
                if (!isLocked) isLocked = true
            }

            return
        }
        super.updateDrawerState(animate)
    }

    override fun onSaveInstanceState(): Parcelable {
        val superState = super.onSaveInstanceState()
        return SavedState(superState).apply {
            hideNavRailDrawerOnCollapse = this@NavDrawerLayout.hideNavRailDrawerOnCollapseState.ordinal
            this.isDrawerOpen = containerLayout.isDrawerOpen
            this.previousIsLargeScreen = isLargeScreenMode
        }
    }

    override fun onRestoreInstanceState(state: Parcelable?) {
        if (state !is SavedState) {
            super.onRestoreInstanceState(state)
            return
        }

        if (hideNavRailDrawerOnCollapseState == FeatureState.UNSET &&
            FeatureState.entries[state.hideNavRailDrawerOnCollapse] == FeatureState.ENABLED) {
            setHideNavRailDrawerOnCollapse(true)
        }

        if (!state.previousIsLargeScreen || isLargeScreenMode) {
            if (state.isDrawerOpen && !containerLayout.isDrawerOpen) {
                containerLayout.open(false)
            }
        }
        super.onRestoreInstanceState(state.superState)
    }

    private class SavedState : AbsSavedState {
        var hideNavRailDrawerOnCollapse: Int = 0
        var isDrawerOpen = false
        var previousIsLargeScreen = false

        constructor(superState: Parcelable?) : super(superState!!)
        constructor(parcel: Parcel, loader: ClassLoader?) : super(parcel, loader) {
            hideNavRailDrawerOnCollapse = parcel.readInt()
            isDrawerOpen = parcel.readInt() != 0
            previousIsLargeScreen = parcel.readInt() != 0
        }

        override fun writeToParcel(out: Parcel, flags: Int) {
            super.writeToParcel(out, flags)
            out.writeInt(hideNavRailDrawerOnCollapse)
            out.writeInt(if (isDrawerOpen) 1 else 0)
            out.writeInt(if (previousIsLargeScreen) 1 else 0)
        }

        companion object {
            @JvmField
            val CREATOR: Parcelable.Creator<SavedState> =
                object :
                    ClassLoaderCreator<SavedState> {
                    override fun createFromParcel(parcel: Parcel,
                                                  loader: ClassLoader): SavedState = SavedState(parcel, loader)
                    override fun createFromParcel(parcel: Parcel): SavedState = SavedState(parcel, SavedState::class.java.classLoader)
                    override fun newArray(size: Int): Array<SavedState?> = arrayOfNulls(size)
                }
        }
    }

    companion object {
        /** @see [com.google.android.material.oneui.responsivepane.ResponsiveDrawerLayout.maxWidth] */
        const val DEFAULT_NAV_RAIL_DETAILS_WIDTH = -1
    }

}


