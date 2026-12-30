package dev.oneuiproject.oneui.layout.internal.controller.navbuttons

import android.graphics.drawable.Drawable
import android.view.View.OnClickListener
import androidx.annotation.ColorInt
import dev.oneuiproject.oneui.layout.Badge

internal interface NavButtonsController {
    var showNavigationButtonAsBack: Boolean
    var showNavigationButton: Boolean
    fun setNavigationButtonOnClickListener(listener: OnClickListener?)
    fun setNavigationButtonTooltip(tooltipText: CharSequence?)
    fun setNavigationButtonBadge(badge: Badge)
    fun setNavigationButtonIcon(icon: Drawable?)
    fun setHeaderButtonIcon(icon: Drawable?, @ColorInt tint: Int? = null)
    fun setHeaderButtonTooltip(tooltipText: CharSequence?)
    fun setHeaderButtonOnClickListener(listener: OnClickListener?)
    fun setHeaderButtonBadge(badge: Badge)
}
