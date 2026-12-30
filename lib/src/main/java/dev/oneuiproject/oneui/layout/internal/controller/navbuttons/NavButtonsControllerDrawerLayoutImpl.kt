package dev.oneuiproject.oneui.layout.internal.controller.navbuttons

import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.util.Log
import android.view.View
import android.view.View.OnClickListener
import android.widget.ImageButton
import android.widget.TextView
import androidx.annotation.ColorInt
import androidx.appcompat.widget.Toolbar
import androidx.core.content.ContextCompat
import androidx.core.view.doOnAttach
import androidx.core.view.isVisible
import androidx.customview.widget.Openable
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.ktx.semSetToolTipText
import dev.oneuiproject.oneui.layout.Badge
import dev.oneuiproject.oneui.layout.internal.util.DrawerLayoutUtils.updateBadgeView

internal class NavButtonsControllerDrawerLayoutImpl(
    toolbar: Toolbar,
    private val openable: Openable,
    private val isDrawerClosed: () -> Boolean,
    private val headerView: View,
    private var drawerHeaderButton: ImageButton?,
    private var drawerHeaderBadgeView: TextView?
) : NavButtonsControllerToolbarLayoutImpl(toolbar) {
    private var navDrawerButtonBadge: Badge = Badge.NONE
    private var headerButtonBadge: Badge = Badge.NONE

    init {
        setNavigationButtonOnClickListener { openable.open() }
        setNavigationButtonTooltip(toolbar.context.getText(R.string.oui_des_navigation_drawer))
        toolbar.doOnAttach { updateNavButton() }
    }

    override fun setNavigationButtonBadge(badge: Badge) {
        if (navDrawerButtonBadge == badge) return
        navDrawerButtonBadge = badge
        if (badge != Badge.NONE) {
            super.setNavigationButtonBadge(badge)
        } else if (isDrawerClosed() && headerButtonBadge != Badge.NONE) {
            super.setNavigationButtonBadge(headerButtonBadge)
        }
        updateNavBadgeVisibility()
    }

    override fun setHeaderButtonIcon(icon: Drawable?, @ColorInt tint: Int?) {
        drawerHeaderButton?.apply {
            setImageDrawable(icon)
            imageTintList = ColorStateList.valueOf(
                tint
                    ?: ContextCompat.getColor(
                        context,
                        R.color.oui_des_drawerlayout_header_icon_tint
                    )
            )
            headerView.isVisible = icon != null
        } ?: Log.e(
            TAG, "setHeaderButtonIcon: this method can be used " +
                    "only with the default header view"
        )
    }

    override fun setHeaderButtonTooltip(tooltipText: CharSequence?) {
        drawerHeaderButton?.semSetToolTipText(tooltipText)
            ?: Log.e(
                TAG, "setDrawerButtonTooltip: this method can be used " +
                        "only with the default header view"
            )
    }


    override fun setHeaderButtonOnClickListener(listener: OnClickListener?) {
        drawerHeaderButton?.setOnClickListener(listener)
            ?: Log.e(
                TAG, "setDrawerButtonOnClickListener: this method can be used " +
                        "only with the default header view"
            )
    }

    override fun setHeaderButtonBadge(badge: Badge) {
        if (headerButtonBadge == badge) return
        headerButtonBadge = badge
        drawerHeaderBadgeView?.apply {
            updateBadgeView(badge)
            updateNavBadgeVisibility()
        } ?: Log.e(
            TAG, "setDrawerButtonBadge: this method can be used " +
                "only with the default header view")

    }

    /** Detaches the default header views once a custom header replaces them. */
    fun clearHeaderViews() {
        drawerHeaderButton = null
        drawerHeaderBadgeView = null
    }

    fun updateNavBadgeVisibility() {
        if (!isDrawerClosed()) {
            super.setNavigationButtonBadge(Badge.NONE)
        } else {
            if (navDrawerButtonBadge != Badge.NONE) {
                super.setNavigationButtonBadge(navDrawerButtonBadge)
            } else {
                super.setNavigationButtonBadge(headerButtonBadge)
            }
        }
    }

    companion object {
        private const val TAG = "DrawerLayoutButtonsController"
    }
}
