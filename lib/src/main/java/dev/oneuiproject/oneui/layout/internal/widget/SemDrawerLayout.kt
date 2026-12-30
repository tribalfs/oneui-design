package dev.oneuiproject.oneui.layout.internal.widget

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.util.AttributeSet
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.Dimension
import androidx.annotation.Px
import androidx.annotation.RestrictTo
import androidx.appcompat.util.SeslRoundedCorner.ROUNDED_CORNER_NONE
import androidx.core.graphics.Insets
import androidx.core.view.GravityCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsCompat.Type.displayCutout
import androidx.core.view.WindowInsetsCompat.Type.ime
import androidx.core.view.WindowInsetsCompat.Type.navigationBars
import androidx.core.view.WindowInsetsCompat.Type.statusBars
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePaddingRelative
import androidx.drawerlayout.widget.DrawerLayout
import androidx.reflect.view.SeslViewReflector
import androidx.reflect.widget.SeslHoverPopupWindowReflector.getField_TYPE_NONE
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.ktx.appCompatActivity
import dev.oneuiproject.oneui.ktx.dpToPx
import dev.oneuiproject.oneui.ktx.fitsSystemWindows
import dev.oneuiproject.oneui.ktx.semSetRoundedCorners
import dev.oneuiproject.oneui.ktx.updateLayoutParamsIf
import dev.oneuiproject.oneui.layout.DrawerLayout.Companion.DEFAULT_DRAWER_WIDTH_STRATEGY
import dev.oneuiproject.oneui.layout.DrawerLayout.DrawerState
import dev.oneuiproject.oneui.layout.DrawerLayout.DrawerWidthStrategy
import dev.oneuiproject.oneui.layout.internal.backapi.BackAnimatorDrawerImpl
import dev.oneuiproject.oneui.layout.internal.backapi.BackHandlerDrawerLayoutImpl
import dev.oneuiproject.oneui.layout.internal.controller.DrawerLayoutController
import dev.oneuiproject.oneui.layout.internal.controller.navbuttons.NavButtonsControllerDrawerLayoutImpl
import dev.oneuiproject.oneui.layout.internal.util.DrawerLayoutUtils.getDrawerStateUpdate
import dev.oneuiproject.oneui.layout.internal.util.updateOrCreateOutline
import dev.oneuiproject.oneui.layout.internal.widget.SemDrawerLayout.Companion.DEFAULT_DRAWER_RADIUS_DP
import dev.oneuiproject.oneui.widget.AdaptiveCoordinatorLayout
import androidx.appcompat.R as appcompatR

internal typealias OneUIDrawerLayout = dev.oneuiproject.oneui.layout.DrawerLayout

/**
 * Modal phone drawer with Notes-style visible card spacing.
 *
 * Notes pads its phone drawer container with system insets and uses a background inset by 10dp.
 * Here vertical spacing is represented by drawer-child margins, and horizontal card gutters by
 * padding plus the outline. DrawerLayout positions sliding children itself, so horizontal margins
 * do not provide a reliable gap. The parent ToolbarLayout handles side system-bar/cutout insets.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY)
internal class SemDrawerLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyle: Int = 0
): DrawerLayout(context, attrs, defStyle), DrawerLayoutController {

    //This changes with size and orientation
    @Suppress("PrivateResource")
    private val defaultActionBarTopPadding get() =
        resources.getDimensionPixelSize(appcompatR.dimen.sesl_action_bar_top_padding)
    private val drawerListener = DrawerListener()

    private lateinit var drawerPane: LinearLayout
    private lateinit var drawerItemsContainer: FrameLayout
    private lateinit var coordinatorLayout: AdaptiveCoordinatorLayout
    private lateinit var headerView: View
    private var drawerHeaderButton: ImageButton? = null
    private var drawerHeaderBadgeView: TextView? = null
    internal var naDrawerButton: ImageButton? = null
    internal var navButtonsController: NavButtonsControllerDrawerLayoutImpl
        private set

    private val activity by lazy(LazyThreadSafetyMode.NONE) {  context.appCompatActivity }
    private var drawerWidthStrategy: DrawerWidthStrategy = DEFAULT_DRAWER_WIDTH_STRATEGY
    private val drawerInset = resources.getDimensionPixelSize(R.dimen.oui_des_drawer_drawer_inset)
    @Volatile
    private var slideOffset = 0f
    private var currentState: DrawerState = DrawerState.CLOSE
    private var _backHandler: BackHandlerDrawerLayoutImpl<OneUIDrawerLayout>? = null

    // Block gestures inside the drawer panel from passing through to
    // the content pane underneath.
    private var isTouchDownAboveDrawerPane = false


    init {
        setBackInvokedCallbackEnabled(false)
        setupViews()
        setDrawerCornerRadius(DEFAULT_DRAWER_RADIUS_DP)

        navButtonsController = NavButtonsControllerDrawerLayoutImpl(
            toolbar = findViewById(R.id.toolbarlayout_main_toolbar),
            openable = this@SemDrawerLayout,
            isDrawerClosed = { currentState == DrawerState.CLOSE },
            headerView = headerView,
            drawerHeaderButton = drawerHeaderButton,
            drawerHeaderBadgeView = drawerHeaderBadgeView
        )
        addDrawerListener(drawerListener)

        if (!isInEditMode) {
            activity!!.window.decorView.semSetRoundedCorners(ROUNDED_CORNER_NONE)
        }
    }

    private fun setupViews() {
        drawerPane = inflate(context,
            R.layout.oui_des_layout_drawer_panel,
            null
        ).apply {
            layoutParams = LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.MATCH_PARENT
            ).apply {
                gravity = GravityCompat.START
                @SuppressLint("PrivateResource")
                topMargin = context.resources
                    .getDimensionPixelSize(appcompatR.dimen.sesl_action_bar_top_padding)
            }
            updatePaddingRelative(start = drawerInset, end = drawerInset)
        } as LinearLayout

        coordinatorLayout = inflate(context,
            R.layout.oui_des_layout_tbl_content,
            null
        ).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT)
        } as AdaptiveCoordinatorLayout

        addView(coordinatorLayout, 0)
        addView(drawerPane, 1)

        headerView = drawerPane.findViewById(R.id.header_layout)
        drawerItemsContainer = drawerPane.findViewById(R.id.drawer_items_container)

        drawerHeaderButton = headerView.findViewById(R.id.oui_des_drawer_header_button)
        drawerHeaderBadgeView = headerView.findViewById(R.id.oui_des_drawer_header_button_badge)

        if (naDrawerButton == null) {
            naDrawerButton =
                drawerPane.findViewById<ImageButton>(R.id.navDrawerButton).apply {
                    isVisible = true
                    setOnClickListener {
                        if (isDrawerOpen) close(animate = true) else open(animate = true)
                    }
                }

            @SuppressLint("RestrictedApi")
            SeslViewReflector.semSetHoverPopupType(
                naDrawerButton!!,
                getField_TYPE_NONE()
            )
        }

        seslSetDrawerViewFloatingBlur(context, drawerPane)
    }

    override fun onFinishInflate() {
        super.onFinishInflate()
        navButtonsController.updateNavBadgeVisibility()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateDrawerWidthAndState()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        removeCallbacks(ensureDrawerOpenState)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!isAttachedToWindow) return
        updateDrawerWidthAndState()
    }


    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (oldw == w || !isAttachedToWindow) return
        updateDrawerWidthAndState()
    }

    private fun updateDrawerWidthAndState(){
        updateDrawerWidth()
        if (isOpen) {
            removeCallbacks(ensureDrawerOpenState)
            postDelayed(ensureDrawerOpenState, 50)
        }
    }

    private val ensureDrawerOpenState = Runnable {
        if (isOpen) openDrawer(drawerPane, false)
    }

    private fun updateDrawerWidth() {
        val drawerWidth = drawerWidthStrategy.getWidth(
            resources,
            isLargeScreenMode = false,
            isMultiWindow = false
        ) + drawerInset * 2

        drawerPane.updateLayoutParamsIf<MarginLayoutParams> {
            val isChanged = width != drawerWidth
            width = drawerWidth
            isChanged
        }
    }

    override fun setDrawerWidthStrategy(drawerWidthStrategy: DrawerWidthStrategy) {
        // For functional interfaces (lambdas), equality is by reference, not by logic.
        if (this.drawerWidthStrategy === drawerWidthStrategy) return
        this.drawerWidthStrategy = drawerWidthStrategy
        updateDrawerWidth()
    }

    override fun open(animate: Boolean) = openDrawer(drawerPane, animate)
        .also { dispatchTerminalStateIfSettled(1f, animate) }

    override fun close(animate: Boolean) = closeDrawer(drawerPane, animate)
        .also { dispatchTerminalStateIfSettled(0f, animate) }

    override fun close() = close(true)

    /**
     * An animated transition reports its states through [DrawerListener] as it slides;
     * dispatching the end state up front would make the first slide frame look like a reversal.
     * Before the first layout the offset is applied without callbacks, so dispatch it directly.
     */
    private fun dispatchTerminalStateIfSettled(offset: Float, animate: Boolean) {
        if (!animate || !isAttachedToWindow || !isLaidOut) dispatchDrawerStateChange(offset)
    }

    override fun setDrawerCornerRadius(@Dimension dp: Float) {
        setDrawerCornerRadius(dp.dpToPx(resources))
    }

    /**
     * Set a custom radius for the drawer panel's edges.
     * Set to -1 to reset the [default][DEFAULT_DRAWER_RADIUS_DP].
     */
    override fun setDrawerCornerRadius(@Px px: Int) {
        drawerPane.updateOrCreateOutline(
            px.takeIf { it != -1 } ?: DEFAULT_DRAWER_RADIUS_DP.dpToPx(resources),
            drawerInset,
            drawerInset
        )
    }

    override fun setCustomHeader(headerView: View, params: ViewGroup.LayoutParams){
        if (this@SemDrawerLayout.headerView === headerView) return
        if (this@SemDrawerLayout.headerView.parent === drawerPane) {
            drawerPane.removeView(this@SemDrawerLayout.headerView)
        }
        drawerHeaderButton = null
        drawerHeaderBadgeView = null
        navButtonsController.clearHeaderViews()
        drawerPane.addView(headerView, 0, params)
        this@SemDrawerLayout.headerView = drawerPane.getChildAt(0)
    }

    override fun addDrawerContent(child: View, params: ViewGroup.LayoutParams){
        drawerItemsContainer.addView(child, params)
    }

    private var drawerStateListener: ((state: DrawerState)-> Unit)? = null

    override fun setOnDrawerStateChangedListener(listener: ((DrawerState) -> Unit)?) {
        drawerStateListener = listener
    }

    override fun getDrawerPane(): View = drawerPane

    override fun getContentPane(): View = coordinatorLayout

    private fun dispatchDrawerStateChange(newSlideOffset: Float) {
        if (slideOffset == newSlideOffset) return
        val newState = getDrawerStateUpdate(slideOffset, newSlideOffset)
        slideOffset = newSlideOffset

        if (newState != currentState) {
            currentState = newState
            drawerStateListener?.invoke(newState)

            navButtonsController.updateNavBadgeVisibility()
        }
    }

    private inner class DrawerListener : SimpleDrawerListener() {
        override fun onDrawerSlide(drawerView: View, slideOffset: Float) {
            super.onDrawerSlide(drawerView, slideOffset)
            dispatchDrawerStateChange(slideOffset)
        }

        override fun onDrawerOpened(drawerView: View) {
            super.onDrawerOpened(drawerView)
            dispatchDrawerStateChange(1f)
        }

        override fun onDrawerClosed(drawerView: View) {
            super.onDrawerClosed(drawerView)
            dispatchDrawerStateChange(0f)
        }
    }

    override var isLocked: Boolean
        set(lock){
            if (lock){
                setDrawerLockMode(LOCK_MODE_LOCKED_CLOSED)
            }else{
                setDrawerLockMode(LOCK_MODE_UNLOCKED)
            }
        }
        @SuppressLint("RtlHardcoded")
        get() = getDrawerLockMode(Gravity.LEFT) != LOCK_MODE_UNLOCKED

    override val isDrawerOpen: Boolean get() = (currentState == DrawerState.OPEN)

    override val isDrawerOpenOrIsOpening: Boolean
        get() = currentState == DrawerState.OPEN || currentState is DrawerState.OPENING

    override fun getDrawerSlideOffset(): Float = slideOffset

    override fun getOrCreateBackHandler(drawerLayout: OneUIDrawerLayout) : BackHandlerDrawerLayoutImpl<OneUIDrawerLayout> {
        return _backHandler
            ?: BackHandlerDrawerLayoutImpl(drawerLayout, BackAnimatorDrawerImpl(this@SemDrawerLayout))
                .also { _backHandler = it }
    }

    override fun applyWindowInsets(insets: WindowInsetsCompat) {
        val currentActivity = activity ?: return
        val systemAndCutoutInsets = insets.getInsets(navigationBars() or displayCutout() or statusBars())
        val imeInsetBottom = insets.getInsets(ime()).bottom

        if (currentActivity.fitsSystemWindows) {
            applyInsetsForFitSystemWindows(imeInsetBottom)
        } else {
            applyInsetsForEdgeToEdge(systemAndCutoutInsets)
        }
    }

    private fun applyInsetsForFitSystemWindows(imeInsetBottom: Int) {
        val rootLp = layoutParams as MarginLayoutParams
        if (rootLp.leftMargin != 0 || rootLp.rightMargin != 0) {
            updateLayoutParams<MarginLayoutParams> { leftMargin = 0; rightMargin = 0 }
        }

        val actionBarTopPadding = defaultActionBarTopPadding
        val drawerLp = drawerPane.layoutParams as MarginLayoutParams
        drawerPane.updateLayoutParamsIf<MarginLayoutParams> {
            val isChanged = drawerLp.topMargin != actionBarTopPadding || drawerLp.bottomMargin != imeInsetBottom
            topMargin = actionBarTopPadding; bottomMargin = imeInsetBottom
            isChanged
        }
    }

    private fun applyInsetsForEdgeToEdge(systemAndCutoutInsets: Insets) {
        val topInset = (systemAndCutoutInsets.top + defaultActionBarTopPadding).coerceAtLeast(drawerInset)
        val bottomInset = systemAndCutoutInsets.bottom.coerceAtLeast(drawerInset)

        drawerPane.updateLayoutParamsIf<MarginLayoutParams> {
            val isChanged = topMargin != topInset || bottomMargin != bottomInset
            topMargin = topInset
            bottomMargin = bottomInset
            isChanged
        }
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            isTouchDownAboveDrawerPane = ::drawerPane.isInitialized && ev.y < drawerPane.y
        }
        if (isTouchDownAboveDrawerPane || (::drawerPane.isInitialized && ev.y < drawerPane.y)) {
            if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
                isTouchDownAboveDrawerPane = false
            }
            return false
        }
        return super.onInterceptTouchEvent(ev)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (isTouchDownAboveDrawerPane || (::drawerPane.isInitialized && ev.y < drawerPane.y)) {
            if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
                isTouchDownAboveDrawerPane = false
            }
            return false
        }
        return super.onTouchEvent(ev)
    }

    companion object{
        private const val TAG = "SemDrawerLayout"
        private const val DEFAULT_DRAWER_RADIUS_DP = 22f
    }
}

