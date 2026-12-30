package dev.oneuiproject.oneui.layout.internal.controller.navbuttons

import android.annotation.SuppressLint
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import android.util.Log
import android.view.View
import android.view.View.OnClickListener
import android.widget.ImageButton
import android.widget.TextView
import androidx.appcompat.widget.Toolbar
import androidx.core.content.ContextCompat
import androidx.core.view.doOnAttach
import androidx.core.view.isVisible
import androidx.customview.widget.Openable
import androidx.reflect.view.SeslViewReflector
import androidx.reflect.widget.SeslHoverPopupWindowReflector.getField_TYPE_NONE
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.ktx.semSetToolTipText
import dev.oneuiproject.oneui.layout.Badge
import dev.oneuiproject.oneui.layout.internal.NavigationBadgeIcon
import dev.oneuiproject.oneui.layout.internal.util.DrawerLayoutUtils.updateBadgeView

internal class NavButtonsControllerNavDrawerLayoutImpl(
    private val toolbar: Toolbar,
    private val openable: Openable,
    private var navRailDrawerButton: ImageButton?,
    private var navRailDrawerButtonBadgeView: TextView?,
    private var drawerHeaderButton: ImageButton?,
    private var drawerHeaderBadgeView: TextView?,
    private val isDrawerEnabled: () -> Boolean,
    private val isDrawerLocked: () -> Boolean,
    private val isHideDrawerOnCollapse: () -> Boolean,
    private val slideOffset: () -> Float
) : NavButtonsControllerToolbarLayoutImpl(toolbar) {

    private val badgeIcon by lazy(LazyThreadSafetyMode.NONE) { NavigationBadgeIcon(toolbar.context) }

    private var navDrawerButtonBadge: Badge = Badge.NONE
    private var headerButtonBadge: Badge = Badge.NONE
    private var navigationButtonTooltip: CharSequence? = null

    private val currentBadge get() =
        if (navDrawerButtonBadge != Badge.NONE) navDrawerButtonBadge else headerButtonBadge

    init {
        (openable as? View)?.doOnAttach {
            setNavigationButtonTooltip(navigationButtonTooltip
                ?: toolbar.context.getText(R.string.oui_des_navigation_drawer))
            disableRailButtonHoverPopup()
        }
        toolbar.doOnAttach { updateNavButton() }
    }

    /**
     * Re-points this controller to the views of a custom drawer header and reapplies the
     * current tooltip and badges to them.
     */
    fun setHeaderViews(
        navRailDrawerButton: ImageButton?,
        navRailDrawerButtonBadgeView: TextView?,
        drawerHeaderButton: ImageButton?,
        drawerHeaderBadgeView: TextView?
    ) {
        this.navRailDrawerButton = navRailDrawerButton
        this.navRailDrawerButtonBadgeView = navRailDrawerButtonBadgeView
        this.drawerHeaderButton = drawerHeaderButton
        this.drawerHeaderBadgeView = drawerHeaderBadgeView

        navigationButtonTooltip?.let { setNavigationButtonTooltip(it) }
        disableRailButtonHoverPopup()
        drawerHeaderBadgeView?.updateBadgeView(headerButtonBadge)
        navRailDrawerButtonBadgeView?.apply {
            updateBadgeView(currentBadge)
            if (navDrawerButtonBadge == Badge.NONE) updateNavBadgeScale()
        }
        updateNavButton()
    }

    /** Updates the badges that follow the drawer slide. */
    fun onDrawerSlide(slideOffset: Float) {
        if (navDrawerButtonBadge == Badge.NONE && headerButtonBadge != Badge.NONE) {
            updateNavBadgeScale()
        }
        if (slideOffset == 1f) badgeIcon.setBadge(currentBadge)
    }

    @SuppressLint("RestrictedApi")
    private fun disableRailButtonHoverPopup() {
        navRailDrawerButton?.let { SeslViewReflector.semSetHoverPopupType(it, getField_TYPE_NONE()) }
    }

    override var showNavigationButton: Boolean = true

    override fun setNavigationButtonOnClickListener(listener: OnClickListener?) = Unit

    override fun setNavigationButtonTooltip(tooltipText: CharSequence?) {
        navigationButtonTooltip = tooltipText
        navRailDrawerButton?.apply {
            contentDescription = tooltipText
            semSetToolTipText(tooltipText)
        }
    }

    override fun setNavigationButtonBadge(badge: Badge) {
        if (navDrawerButtonBadge == badge) return
        navDrawerButtonBadge = badge
        navRailDrawerButtonBadgeView?.apply {
            if (badge != Badge.NONE) {
                scaleX = 1f
                scaleY = 1f
                alpha = 1f
                updateBadgeView(badge)
            }else if (!openable.isOpen && headerButtonBadge != Badge.NONE){
                updateBadgeView(headerButtonBadge)
                updateNavBadgeScale()
            }
        }
        updateRailButtonState()
    }

    override fun setNavigationButtonIcon(icon: Drawable?) {
        navRailDrawerButton?.apply {
            setImageDrawable(icon)
            invalidate()
        }
    }

    override fun setHeaderButtonIcon(icon: Drawable?, tint: Int?) {
        drawerHeaderButton?.apply {
            setImageDrawable(icon)
            imageTintList = ColorStateList.valueOf(
                tint ?: ContextCompat.getColor(context, R.color.oui_des_drawerlayout_header_icon_tint))
        } ?: Log.e(TAG, "setHeaderButtonIcon: `drawer_header_button` id is not set in custom header view")
    }

    override fun setHeaderButtonTooltip(tooltipText: CharSequence?) {
        drawerHeaderButton?.semSetToolTipText(tooltipText)
            ?: Log.e(TAG, "setHeaderButtonTooltip: `drawer_header_button` id is not set in custom header view")
    }

    override fun setHeaderButtonOnClickListener(listener: OnClickListener?) {
        drawerHeaderButton?.setOnClickListener(listener)
            ?: Log.e(TAG, "setHeaderButtonOnClickListener: `drawer_header_button` id is not set in custom header view")
    }

    override fun setHeaderButtonBadge(badge: Badge) {
        val drawerHeaderBadgeView = drawerHeaderBadgeView
        if (drawerHeaderBadgeView != null) {
            if (headerButtonBadge == badge) return
            headerButtonBadge = badge

            drawerHeaderBadgeView.updateBadgeView(badge)
            if (navDrawerButtonBadge == Badge.NONE) {
                navRailDrawerButtonBadgeView?.updateBadgeView(badge)
                updateNavBadgeScale()
                updateRailButtonState()
                if (isDrawerEnabled() && isHideDrawerOnCollapse()){
                    badgeIcon.setBadge(badge)
                }
            }
        } else {
            Log.e(TAG, "setHeaderButtonBadge: `drawer_header_button_badge` id is not set in custom header view")
        }
    }

    @SuppressLint("VisibleForTests")
    public override fun updateNavButton() {
        updateRailButtonState()
        toolbar.apply {
            titleTextView?.translationX = 0f
            subtitleTextView?.translationX = 0f
        }
        if (showNavigationButtonAsBack) {
            super.updateNavButton()
            toolbar.navigationIcon?.alpha = 255
        } else {
            super.updateNavButton()
            if (isDrawerEnabled() && isHideDrawerOnCollapse()) {
                toolbar.apply {
                    navigationContentDescription = resources.getText(R.string.oui_des_navigation_drawer)
                    setNavigationOnClickListener {
                        navigationIcon = null
                        openable.open()
                    }
                    navigationIcon = if (openable.isOpen) null else createBadgeNavIcon()
                }
                badgeIcon.setBadge(currentBadge)
            } else {
                navRailDrawerButton?.alpha = 1f
                navRailDrawerButtonBadgeView?.alpha = 1f
                toolbar.apply {
                    navigationIcon = null
                    navigationContentDescription = null
                    setNavigationOnClickListener(null)
                }
            }
        }
    }

    private fun updateRailButtonState() {
        navRailDrawerButton?.apply {
            isVisible = true
            isEnabled = isDrawerEnabled() && !isDrawerLocked()
            if (showNavigationButtonAsBack) alpha = 1f
        }
        navRailDrawerButtonBadgeView?.apply {
            isVisible = navDrawerButtonBadge != Badge.NONE || headerButtonBadge != Badge.NONE
            if (showNavigationButtonAsBack) alpha = 1f
        }
    }

    fun createBadgeNavIcon() = navRailDrawerButton
        ?.let{ LayerDrawable(arrayOf(it.drawable.constantState?.newDrawable(), badgeIcon)) }
        ?.apply { setId(0, R.id.nav_button_icon_layer_id) }

    private fun updateNavBadgeScale() =
        navRailDrawerButtonBadgeView?.apply { (1f - slideOffset()).let{ scaleX = it; scaleY = it }}


    companion object {
        private const val TAG = "DrawerLayoutButtonsController"
    }
}
