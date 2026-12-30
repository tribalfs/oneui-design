package dev.oneuiproject.oneui.layout.internal.controller

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.Dimension
import androidx.annotation.Px
import androidx.annotation.RestrictTo
import androidx.appcompat.widget.Toolbar
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.constraintlayout.widget.ConstraintSet
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.animation.doOnEnd
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsCompat.Type.navigationBars
import androidx.core.view.WindowInsetsCompat.Type.statusBars
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePaddingRelative
import com.google.android.material.oneui.responsivepane.ResponsiveDrawerLayout
import com.google.android.material.oneui.responsivepane.ResponsivePaneLayout
import com.google.android.material.oneui.responsivepane.behavior.ResponsiveDrawerResizeStrategy
import com.google.android.material.oneui.responsivepane.behavior.ResponsivePaneSlideOffsetCallback
import com.google.android.material.oneui.responsivepane.helper.ResponsivePanePresetConfigs
import com.google.android.material.oneui.common.helper.concept.elevation.SeslElevationTier
import com.google.android.material.oneui.floatingactioncontainer.FloatingBottomLayout
import com.google.android.material.oneui.responsivepane.controller.ResponsivePaneControllerImpl.Companion.LARGE_SCREEN_WIDTH
import com.google.android.material.oneui.responsivepane.helper.ResponsivePaneLayoutMode
import com.google.android.material.oneui.responsivepane.helper.ResponsivePanePresetConfigs.DEFAULT_CLOSED_WIDTH_DP
import com.google.android.material.oneui.responsivepane.model.ResponsiveConfig
import com.google.android.material.oneui.responsivepane.model.PaneState
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.ktx.appCompatActivity
import dev.oneuiproject.oneui.ktx.dpToPx
import dev.oneuiproject.oneui.ktx.updateLayoutParamsIf
import dev.oneuiproject.oneui.ktx.updateMarginsRelative
import dev.oneuiproject.oneui.layout.DrawerLayout.Companion.DEFAULT_DRAWER_WIDTH_STRATEGY
import dev.oneuiproject.oneui.layout.DrawerLayout.DrawerState
import dev.oneuiproject.oneui.layout.DrawerLayout.DrawerWidthStrategy
import dev.oneuiproject.oneui.layout.internal.backapi.BackHandlerDrawerLayoutImpl
import dev.oneuiproject.oneui.layout.internal.backapi.BackAnimatorNavDrawerImpl
import dev.oneuiproject.oneui.layout.internal.controller.navbuttons.NavButtonsControllerNavDrawerLayoutImpl
import dev.oneuiproject.oneui.layout.internal.util.DrawerLayoutUtils.getDrawerStateUpdate
import dev.oneuiproject.oneui.layout.internal.util.updateOrCreateOutline
import dev.oneuiproject.oneui.layout.internal.widget.OneUIDrawerLayout
import com.google.android.material.R as MaterialR

internal typealias ConstLP = ConstraintLayout.LayoutParams

/**
 * Connects [ResponsivePaneLayout] to the drawer, toolbar, and navigation-rail APIs.
 *
 * The native pane and its owned resize strategy handle drag gestures, width springs, elevation,
 * and blur interpolation. This delegate supplies application policy: locking, content sizing,
 * floating presentation, state notifications, and predictive-back integration. It installs the
 * strategy through the public pane API and does not access the pane's controller.
 *
 */
@SuppressLint("RestrictedApi")
@RestrictTo(RestrictTo.Scope.LIBRARY)
internal class NavRailDrawerLayoutController(
    private val context: Context
) : DrawerLayoutController {
    private val resources get() = context.resources
    private val layoutDirection get() = responsivePane.layoutDirection
    private val isAttachedToWindow get() = responsivePane.isAttachedToWindow
    private val isInEditMode get() = responsivePane.isInEditMode
    val paneLayout: ResponsivePaneLayout get() = responsivePane

    private fun <T : View> findViewById(id: Int): T = responsivePane.findViewById(id)

    private lateinit var toolbar: Toolbar
    private lateinit var drawerPane: LinearLayout
    private var drawerHeaderButton: ImageButton? = null
    private lateinit var coordinatorLayout: CoordinatorLayout
    private lateinit var mainContent: FrameLayout
    private lateinit var bottomFloatingLayout: FloatingBottomLayout
    private lateinit var bottomFloatingLayoutSearch: FloatingBottomLayout
    private var drawerHeaderLayout: View? = null
    private var drawerItemsContainer: FrameLayout? = null
    private var drawerHeaderButtonBadgeView: TextView? = null
    private lateinit var contentPane: FrameLayout

    private val drawerInset = resources.getDimensionPixelSize(R.dimen.oui_des_drawer_drawer_inset)

    private val drawerDefaultCornerRadius
        get() = resources.getDimensionPixelSize(R.dimen.oui_des_nav_drawer_corner_radius)

    internal var navRailDrawerButton: ImageButton? = null
        private set

    internal var navRailDrawerButtonBadgeView: TextView? = null
        private set

    @Volatile
    private var currentDrawerState: DrawerState = DrawerState.CLOSE

    @Volatile
    private var slideOffset = 0f

    private var drawerCornerRadius = -1

    /** Force hide the drawer pane when false. */
    private var drawerEnabled = true

    /** Applies when [drawerEnabled] is true. */
    private var hideDrawerOnCollapse = false

    private val activity by lazy(LazyThreadSafetyMode.NONE) { context.appCompatActivity }

    private var drawerWidthStrategy: DrawerWidthStrategy = DEFAULT_DRAWER_WIDTH_STRATEGY

    private val lockableDrawerStrategy = object : ResponsiveDrawerResizeStrategy() {
        private val isAllowed get() = drawerEnabled && !isLocked

        override fun shouldAllowDrag() = isAllowed && super.shouldAllowDrag()

        override fun onPaneDragged(
            parent: ResponsivePaneLayout, offset: Float,
            callback: ResponsivePaneSlideOffsetCallback?
        ) {
            if (isAllowed) super.onPaneDragged(parent, offset, callback)
        }

        override fun updateConstraintConnect(parent: ConstraintLayout) {
            super.updateConstraintConnect(parent)
            ConstraintSet().apply {
                clone(parent)
                val parentId = parent.id
                val contentPaneId = contentPane.id
                val lp = contentPane.layoutParams as ConstraintLayout.LayoutParams
                constrainWidth(contentPaneId, ConstLP.MATCH_CONSTRAINT)
                constrainHeight(contentPaneId, ConstLP.MATCH_CONSTRAINT)
                connect(contentPaneId, ConstraintSet.START, responsiveDrawer.id, ConstraintSet.END)
                connect(contentPaneId, ConstraintSet.END, parentId, ConstraintSet.END)
                connect(contentPaneId, ConstraintSet.TOP, parentId, ConstraintSet.TOP)
                connect(contentPaneId, ConstraintSet.BOTTOM, parentId, ConstraintSet.BOTTOM)
                setMargin(contentPaneId, ConstraintSet.START, lp.marginStart)
                setMargin(contentPaneId, ConstraintSet.TOP, lp.topMargin)
                setMargin(contentPaneId, ConstraintSet.END, lp.marginEnd)
                setMargin(contentPaneId, ConstraintSet.BOTTOM, lp.bottomMargin)
                applyTo(parent)
            }
        }
    }

    private val responsivePane = ResponsivePaneLayout(context).apply {
        id = View.generateViewId()
        // NavDrawerLayout owns outside dismissal and back policy,
        // including predictive animation.
        setOutsideTouchEnabled(true)
    }

    private lateinit var responsiveDrawer: ResponsiveDrawerLayout
    private var modeAnimator: ValueAnimator? = null
    private var restoringConfiguration = false
    private var drawerTop = 0
    private var drawerBottom = 0

    /** Requested endpoint until a matching native completion; null while no request is pending. */
    private var pendingOpen: Boolean? = null

    /** Native skip-to-end still takes a frame; suppress its intermediate public state events. */
    private var pendingImmediate = false
    private var tieredElevation = false
    private var collapsedWidth = DEFAULT_CLOSED_WIDTH_DP.dpToPx(resources)
    private var largeWidthThreshold = LARGE_SCREEN_WIDTH.dpToPx(resources)
    private var contentAccessibilityBlocked = false
    private var previousContentAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
    private var previousContentFocusability = ViewGroup.FOCUS_BEFORE_DESCENDANTS

    internal var isFloatingDrawerActive = false
        private set

    private val drawerHorizontalInset get() = if (drawerEnabled) drawerInset else 0

    private val floatingVerticalMargin
        get() = if (isFloatingDrawerActive)
            resources.getDimensionPixelSize(R.dimen.oui_des_nav_drawer_floating_margin_vertical) else 0

    internal lateinit var navButtonsController: NavButtonsControllerNavDrawerLayoutImpl
        private set

    init {
        setupViews()
    }

    private fun setupViews() {
        responsiveDrawer = ResponsiveDrawerLayout(context).apply {
            id = MaterialR.id.responsive_pane_drawer
            layoutParams = ConstraintLayout.LayoutParams(0, 0)
        }
        responsivePane.addView(responsiveDrawer)

        drawerPane =
            View.inflate(context, R.layout.oui_des_layout_drawer_panel, null) as LinearLayout
        drawerPane.clipToOutline = false

        contentPane = FrameLayout(context).apply {
            id = MaterialR.id.responsive_pane_content
            layoutParams = ConstraintLayout.LayoutParams(0, 0)
        }

        responsiveDrawer.addView(drawerPane, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        responsivePane.addView(contentPane)
        lockableDrawerStrategy.initPaneConfig(context)
        responsivePane.setStrategy(lockableDrawerStrategy)

        coordinatorLayout = (View.inflate(
            context,
            R.layout.oui_des_layout_tbl_content,
            null
        ) as CoordinatorLayout).apply {
            layoutParams = FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)
        }
        contentPane.addView(coordinatorLayout, 0)

        toolbar = coordinatorLayout.findViewById(R.id.toolbarlayout_main_toolbar)
        mainContent = coordinatorLayout.findViewById(R.id.tbl_main_content)
        bottomFloatingLayout = coordinatorLayout.findViewById(R.id.floating_bottom_layout)
        bottomFloatingLayoutSearch =
            coordinatorLayout.findViewById(R.id.floating_bottom_layout_search)

        drawerHeaderLayout = drawerPane.findViewById(R.id.header_layout)
        drawerItemsContainer = drawerPane.findViewById(R.id.drawer_items_container)
        drawerHeaderButton = drawerHeaderLayout?.findViewById(R.id.oui_des_drawer_header_button)
        drawerHeaderButtonBadgeView =
            drawerHeaderLayout?.findViewById(R.id.oui_des_drawer_header_button_badge)

        navRailDrawerButton = drawerPane.findViewById<ImageButton>(R.id.navDrawerButton).apply {
            isVisible = true
            setOnClickListener {
                if (isDrawerOpen) close(true) else open(true)
            }
        }

        navRailDrawerButtonBadgeView = drawerPane.findViewById(R.id.navDrawerButtonBadge)

        navButtonsController = NavButtonsControllerNavDrawerLayoutImpl(
            toolbar = toolbar,
            openable = paneLayout,
            navRailDrawerButton = navRailDrawerButton,
            navRailDrawerButtonBadgeView = navRailDrawerButtonBadgeView,
            drawerHeaderButton = drawerHeaderButton,
            drawerHeaderBadgeView = drawerHeaderButtonBadgeView,
            isDrawerEnabled = { drawerEnabled },
            isDrawerLocked = { isLocked },
            isHideDrawerOnCollapse = { hideDrawerOnCollapse },
            slideOffset = { slideOffset },
        )

        responsivePane.addResponsivePaneListener(PaneSlideListener())
        close(false)

        responsivePane.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(view: View) = onAttached()
                override fun onViewDetachedFromWindow(view: View) = onDetached()
            }
        )

        responsivePane.addOnLayoutChangeListener { _, l, _, r, _, ol, _, or, _ ->
            if (r - l != or - ol) updateDrawerWidth()
            updatePresentation()
            updateContentConstraints()
        }
    }

    /** Suppresses temporary endpoint callbacks while widths and presentation are reconfigured. */
    fun beginConfigurationChange(): Boolean {
        restoringConfiguration = true
        return pendingOpen ?: isDrawerOpen
    }

    /** Restores the requested state after resource/window changes, rather than native mode defaults. */
    fun endConfigurationChange(wasOpen: Boolean) {
        try {
            updateDrawerWidth()
            updatePresentation()
            pendingOpen = wasOpen
            if (wasOpen) {
                responsivePane.open(false)
            } else {
                responsivePane.close(true)
            }
            refreshContentGeometry()
        } finally {
            restoringConfiguration = false
        }
        dispatchDrawerStateChange(if (wasOpen) 1f else 0f)
    }

    private fun onAttached() {
        applyDrawerCornerRadius(drawerCornerRadius)
        updateDrawerWidth()
        updatePresentation()
        refreshContentGeometry()
        // Native cleanup can cancel an in-flight spring on detach.
        pendingOpen?.let { if (it) open(false) else close(false) }
        updateDrawerBlur()
    }

    private fun onDetached() {
        modeAnimator?.cancel()
    }

    override fun open(animate: Boolean) {
        pendingOpen = true
        pendingImmediate = !animate || isInEditMode
        responsivePane.open(animate && !isInEditMode)
        if (!animate || isInEditMode) dispatchDrawerStateChange(1f)
    }

    override fun close(animate: Boolean) {
        pendingOpen = false
        pendingImmediate = !animate || isInEditMode
        responsivePane.close(animate && !isInEditMode)
        if (!animate || isInEditMode) dispatchDrawerStateChange(0f)
    }

    /** Applies system insets and outer drawer margins, then reconciles native/content constraints. */
    internal fun refreshContentGeometry() {
        if (!::responsiveDrawer.isInitialized) return

        responsiveDrawer.updateMarginsRelative(
            start = drawerHorizontalInset,
            top = drawerTop + floatingVerticalMargin,
            end = drawerHorizontalInset,
            bottom = drawerBottom + floatingVerticalMargin
        )

        responsivePane.updateResponsiveLayout()
        updateContentConstraints()
    }

    /** Floating content reserves only the collapsed rail; inline content follows the drawer's end. */
    private fun updateContentConstraints() {
        if (!::contentPane.isInitialized) return

        val drawerFootPrint = collapsedWidth + drawerHorizontalInset
        contentPane.updatePaddingRelative(start = if (isFloatingDrawerActive) drawerFootPrint else 0)
        if (responsivePane.width == 0) return

        val targetStart = if (isFloatingDrawerActive) ConstLP.PARENT_ID else ConstLP.UNSET
        val targetDrawer = if (isFloatingDrawerActive) ConstLP.UNSET else responsiveDrawer.id

        contentPane.updateLayoutParamsIf<ConstLP> {
            val isChanged = startToStart != targetStart || startToEnd != targetDrawer
            startToStart = targetStart; startToEnd = targetDrawer
            isChanged
        }
    }

    internal fun getSlideRange() =
        (responsivePane.getPaneConfig(PaneState.OPENED).width - collapsedWidth).coerceAtLeast(0)

    override fun setDrawerCornerRadius(@Dimension dp: Float) =
        setDrawerCornerRadius(dp.dpToPx(resources))

    /** Set a custom radius for the drawer panel's edges.*/
    override fun setDrawerCornerRadius(@Px px: Int) {
        if (drawerCornerRadius == px) return
        drawerCornerRadius = px
        if (isAttachedToWindow) applyDrawerCornerRadius(px)
    }

    /**
     * Configures the sole clipping outline on the outer responsive drawer, including custom radii.
     * Rounded surfaces retain the background drawable's shadow opacity, so a fading surface
     * does not cast an opaque shadow. The outline alpha does not fade or hide foreground icons.
     */
    private fun applyDrawerCornerRadius(@Px px: Int) {
        responsiveDrawer.updateOrCreateOutline(px.takeIf { it != -1 } ?: drawerDefaultCornerRadius)
    }

    override fun setCustomHeader(headerView: View, params: ViewGroup.LayoutParams) {
        (drawerHeaderLayout as? ViewGroup)?.apply {
            drawerHeaderButton?.let { removeView(it) }
            drawerHeaderButtonBadgeView?.let { removeView(it) }
        }

        drawerPane.addView(headerView, 1, params)
        drawerHeaderButton = headerView.findViewById(R.id.oui_des_drawer_header_button)
        drawerHeaderButtonBadgeView =
            headerView.findViewById(R.id.oui_des_drawer_header_button_badge)

        navRailDrawerButton = headerView.findViewById<ImageButton?>(R.id.navDrawerButton)?.apply {
            isVisible = true
            isEnabled = !isLocked
            setOnClickListener { if (isDrawerOpen) close(true) else open(true) }
        }
        navRailDrawerButtonBadgeView = headerView.findViewById(R.id.navDrawerButtonBadge)

        navButtonsController.setHeaderViews(
            navRailDrawerButton = navRailDrawerButton,
            navRailDrawerButtonBadgeView = navRailDrawerButtonBadgeView,
            drawerHeaderButton = drawerHeaderButton,
            drawerHeaderBadgeView = drawerHeaderButtonBadgeView
        )

        if (drawerHeaderButton == null) {
            Log.e(TAG, "`drawer_header_button` id is missing or is not an ImageButton")
        }

        if (navRailDrawerButton == null) {
            Log.e(TAG, "`navRailDrawerButton` id is missing or is not a ImageButton")
        }

        if (drawerHeaderButtonBadgeView == null) {
            Log.e(TAG, "`drawer_header_button_badge` id is missing or is not a TextView")
        }
    }

    override fun addDrawerContent(child: View, params: ViewGroup.LayoutParams) =
        drawerItemsContainer!!.addView(child, params)

    override fun getDrawerPane(): View = drawerPane

    override fun getContentPane(): View = contentPane

    /**
     * Flag (dynamic) whether to allow drawer interaction or not.
     */
    override var isLocked: Boolean = false
        set(value) {
            field = value || !drawerEnabled
            navRailDrawerButton?.isEnabled = !field
        }

    override val isDrawerOpen: Boolean get() = currentDrawerState == DrawerState.OPEN

    override val isDrawerOpenOrIsOpening: Boolean
        get() = currentDrawerState == DrawerState.OPEN || currentDrawerState is DrawerState.OPENING

    private var drawerStateListener: ((state: DrawerState) -> Unit)? = null

    override fun setOnDrawerStateChangedListener(listener: ((DrawerState) -> Unit)?) {
        drawerStateListener = listener
    }

    override fun getDrawerSlideOffset(): Float = slideOffset

    private fun dispatchDrawerStateChange(newSlideOffset: Float) {
        if (restoringConfiguration || slideOffset == newSlideOffset) return

        val newState = getDrawerStateUpdate(slideOffset, newSlideOffset)
        slideOffset = newSlideOffset

        if (newState != currentDrawerState) {
            currentDrawerState = newState
            updateFloatingAccessibility()
            drawerStateListener?.invoke(newState)
        }

        if (drawerEnabled && hideDrawerOnCollapse && !navButtonsController.showNavigationButtonAsBack) {
            toolbar.apply {
                if (navigationIcon == null) {
                    navigationIcon = navButtonsController.createBadgeNavIcon()
                }
                navigationIcon?.apply {
                    @SuppressLint("VisibleForTests")
                    (NAV_BUTTON_ICON_SIZE.dpToPx(resources) * slideOffset).let {
                        titleTextView?.translationX = -it
                        subtitleTextView?.translationX = -it
                    }
                    (1f - (slideOffset * 15f)).coerceIn(0f, 1f).let {
                        alpha = (255 * it).toInt()
                        navRailDrawerButton?.alpha = 1f - it
                        navRailDrawerButtonBadgeView?.alpha = 1f - it
                    }
                }
            }
        }
        navButtonsController.onDrawerSlide(newSlideOffset)
    }

    private var backHandlerImpl: BackHandlerDrawerLayoutImpl<OneUIDrawerLayout>? = null

    override fun getOrCreateBackHandler(drawerLayout: OneUIDrawerLayout): BackHandlerDrawerLayoutImpl<OneUIDrawerLayout> =
        backHandlerImpl ?: BackHandlerDrawerLayoutImpl(drawerLayout, BackAnimatorNavDrawerImpl(this))
            .also { backHandlerImpl = it }

    override fun applyWindowInsets(insets: WindowInsetsCompat) {
        val basePadding = insets.getInsets(statusBars() or navigationBars())
        // IME animations dispatch insets every frame; the drawer only follows the system bars.
        if (drawerTop == basePadding.top && drawerBottom == basePadding.bottom) return
        drawerTop = basePadding.top
        drawerBottom = basePadding.bottom
        refreshContentGeometry()
    }

    /** Normalizes asynchronous native progress and rejects stale endpoints from cancelled springs. */
    private inner class PaneSlideListener : ResponsivePaneLayout.ResponsivePaneListener {
        override fun onDrawerClosed(drawer: View) {
            if (pendingOpen != true && drawer.layoutParams.width == responsivePane.getPaneConfig(
                    PaneState.CLOSED
                ).width
            ) {
                pendingOpen = null
                pendingImmediate = false
                dispatchDrawerStateChange(0f)
            }
        }

        override fun onDrawerOpened(drawer: View) {
            if (pendingOpen != false && drawer.layoutParams.width == responsivePane.getPaneConfig(
                    PaneState.OPENED
                ).width
            ) {
                pendingOpen = null
                pendingImmediate = false
                dispatchDrawerStateChange(1f)
            }
        }

        override fun onDrawerSlide(drawer: View, slideRatio: Float) {
            // The native concept changes drawable opacity before notifying this listener.
            // Drawable invalidation alone does not refresh Android's cached shadow outline.
            drawer.invalidateOutline()

            // Non-animated native requests still complete on animation frames.
            if (pendingImmediate && pendingOpen != null) {
                return
            }

            // A cancelled native spring reports its previous endpoint before the replacement starts.
            if (slideRatio == 0f && pendingOpen == true || slideRatio == 1f && pendingOpen == false) return
            dispatchDrawerStateChange(slideRatio)
        }
    }

    /**
     *
     * @return true if the drawer is enabled, false otherwise.
     */
    fun isDrawerEnabled() = drawerEnabled

    /**
     * Enable or disable the drawer.
     * When the drawer is disabled, the navigation button will be hidden
     * and the drawer pane will be hidden and will not be accessible.
     *
     * @param enabled True to enable the drawer, false to disable it.
     * @param hideOnCollapsed True to fully hide the drawer pane when it is collapsed, false otherwise.
     */
    @JvmOverloads
    fun setDrawerEnabled(
        enabled: Boolean,
        hideOnCollapsed: Boolean = false,
        animate: Boolean = true
    ) {
        if (this.drawerEnabled == enabled
            && this.hideDrawerOnCollapse == hideOnCollapsed
        ) return

        val enabledChanged = this.drawerEnabled != enabled
        this.drawerEnabled = enabled
        this.hideDrawerOnCollapse = hideOnCollapsed

        // The drawer's outer inset follows drawerEnabled, like the content padding does.
        if (enabledChanged) refreshContentGeometry()
        updateFloatingAccessibility()

        modeAnimator?.cancel()
        modeAnimator = null

        val targetDrawerWidth = if (enabled && !hideOnCollapsed) {
            DEFAULT_CLOSED_WIDTH_DP.dpToPx(resources)
        } else 0

        if (!enabled) {
            close(false)
        } else {
            responsiveDrawer.isVisible = true
            drawerPane.isVisible = true
        }

        fun finish() {
            responsiveDrawer.isVisible = enabled
            drawerPane.isVisible = enabled
            if (!(pendingOpen ?: isDrawerOpenOrIsOpening)) close(false)
            navButtonsController.updateNavButton()
        }

        if (animate && collapsedWidth != targetDrawerWidth) {
            modeAnimator = ValueAnimator.ofInt(collapsedWidth, targetDrawerWidth).apply {
                duration = 300
                addUpdateListener { updateContentPaneWidth(it.animatedValue as Int) }
                doOnEnd { finish() }
                start()
            }
        } else {
            updateContentPaneWidth(targetDrawerWidth)
            finish()
        }
    }

    private fun updateContentPaneWidth(newDrawerWidth: Int) {
        collapsedWidth = newDrawerWidth

        responsiveDrawer.updateLayoutParamsIf<ConstLP> {
            val isChanged = matchConstraintMinWidth != newDrawerWidth
            matchConstraintMinWidth = newDrawerWidth
            isChanged
        }

        val config = responsivePane.getPaneConfig(PaneState.CLOSED)
        // Keep the owned strategy's config in sync without restarting its current spring.
        lockableDrawerStrategy.setPaneConfig(PaneState.CLOSED, config.copy(width = newDrawerWidth))

        if (slideOffset == 0f) responsiveDrawer.updateLayoutParams { this.width = newDrawerWidth }

        updateContentConstraints()
    }

    override fun setDrawerWidthStrategy(drawerWidthStrategy: DrawerWidthStrategy) {
        // For functional interfaces (lambdas), equality is by reference, not by logic.
        if (this.drawerWidthStrategy === drawerWidthStrategy) return
        this.drawerWidthStrategy = drawerWidthStrategy
        updateDrawerWidth()
    }

    private fun updateDrawerWidth(configuration: Resources = resources) {
        val drawerWidth = drawerWidthStrategy.getWidth(
            configuration,
            true,
            activity?.isInMultiWindowMode == true
        )

        applyPaneConfigs(drawerWidth)
    }

    /** Native visual endpoints; background opacity changes independently of foreground opacity. */
    private fun paneConfig(state: PaneState, widthPx: Int): ResponsiveConfig =
        ResponsivePanePresetConfigs.paneConfigForTier(
            context = context,
            tier = if (tieredElevation) {
                ResponsivePanePresetConfigs.elevationTier(ResponsivePaneLayoutMode.MEDIUM, state)
            } else {
                SeslElevationTier.ELEVATION_LG
            },
            widthPx = widthPx
        )

    /** Reconfigures native endpoints without exposing temporary resets to drawer-state listeners. */
    private fun applyPaneConfigs(
        drawerWidth: Int = responsivePane.getPaneConfig(PaneState.OPENED).width,
        force: Boolean = false
    ) {
        val opened = paneConfig(PaneState.OPENED, drawerWidth)
        val closed = paneConfig(PaneState.CLOSED, collapsedWidth)

        if (!force && opened == responsivePane.getPaneConfig(PaneState.OPENED) &&
            closed == responsivePane.getPaneConfig(PaneState.CLOSED)
        ) return

        val wasOpen = pendingOpen ?: isDrawerOpenOrIsOpening
        val previouslyRestoring = restoringConfiguration
        restoringConfiguration = true

        try {
            responsiveDrawer.updateLayoutParamsIf<ConstLP> {
                val isChanged =
                    matchConstraintMaxWidth != drawerWidth || matchConstraintMinWidth != collapsedWidth
                matchConstraintMaxWidth = drawerWidth
                matchConstraintMinWidth = collapsedWidth
                isChanged
            }
            responsivePane.setPaneConfig(PaneState.OPENED, opened)
            responsivePane.setPaneConfig(PaneState.CLOSED, closed)
            pendingOpen = wasOpen
            if (wasOpen) open(false) else close(false)
            refreshContentGeometry()
        } finally {
            restoringConfiguration = previouslyRestoring
        }
        if (!previouslyRestoring) dispatchDrawerStateChange(if (wasOpen) 1f else 0f)
    }

    fun configureAppearance(tieredElevation: Boolean, @Px widthThreshold: Int) {
        this.tieredElevation = tieredElevation
        this.largeWidthThreshold = widthThreshold.coerceAtLeast(0)

        responsiveDrawer.background = getDrawerBackground()
        drawerPane.background = null

        updatePresentation(force = true)
    }

    /** Resolves presentation from actual pane width, falling back to resource width before layout. */
    private fun updatePresentation(force: Boolean = false) {
        val availableWidth = if (responsivePane.width > 0) responsivePane.width
        else (resources.configuration.screenWidthDp * resources.displayMetrics.density).toInt()
        val medium = availableWidth < largeWidthThreshold

        if (!force && isFloatingDrawerActive == medium) return

        isFloatingDrawerActive = medium

        // Clear before replacing the fallback drawable;
        // the native blur state retains that drawable.
        responsiveDrawer.clearBlurInfo(context)

        if (medium) responsiveDrawer.bringToFront() else contentPane.bringToFront()

        applyDrawerCornerRadius(drawerCornerRadius)
        // Reapply the native concept after clearing blur even when endpoint configs are unchanged.
        applyPaneConfigs(force = true)

        if (isAttachedToWindow) updateDrawerBlur()

        refreshContentGeometry()
        updateFloatingAccessibility()
    }

    private fun updateDrawerBlur() = responsiveDrawer.applyBlurInfo(context)

    private fun getDrawerBackground(): Drawable? =
        ContextCompat.getDrawable(context, R.drawable.oui_des_nav_drawer_background)?.mutate()

    /** Floating drawers temporarily block background navigation and restore the prior view settings. */
    private fun updateFloatingAccessibility() {
        val block = isFloatingDrawerActive && drawerEnabled && isDrawerOpenOrIsOpening
        if (block == contentAccessibilityBlocked) return
        contentAccessibilityBlocked = block

        if (block) {
            previousContentAccessibility = coordinatorLayout.importantForAccessibility
            previousContentFocusability = contentPane.descendantFocusability
            coordinatorLayout.importantForAccessibility =
                View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            contentPane.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        } else {
            coordinatorLayout.importantForAccessibility = previousContentAccessibility
            contentPane.descendantFocusability = previousContentFocusability
        }
    }

    fun closeFloatingDrawerIfAllowed(animate: Boolean) {
        if (isFloatingDrawerActive && drawerEnabled && !isLocked
            && isDrawerOpenOrIsOpening && pendingOpen != false
        ) close(animate)
    }

    fun isOutsideFloatingDrawer(x: Float, y: Float): Boolean =
        isFloatingDrawerActive && drawerEnabled && !isLocked && isDrawerOpenOrIsOpening &&
                (x < responsiveDrawer.left || x >= responsiveDrawer.right ||
                        y < responsiveDrawer.top || y >= responsiveDrawer.bottom)

    companion object {
        private const val TAG = "NavRailDrawerDelegate"

        private const val NAV_BUTTON_ICON_SIZE = 32
    }

}
