package dev.oneuiproject.oneui.widget.internal

import android.view.View
import android.widget.PopupWindow
import dev.oneuiproject.oneui.widget.TipPopup

/**
 * Common contract shared by the framework-backed ([SemTipPopupDelegate]) and the
 * pure-view ([TipPopupBasic]) implementations behind the [TipPopup] facade.
 */
internal interface TipPopupDelegate {

    val isShowing: Boolean

    fun show(direction: TipPopup.Direction, dismissOnTimeout: Boolean)

    fun setMessage(message: CharSequence?)

    fun setAction(actionText: CharSequence?, listener: View.OnClickListener?)

    fun semCallParentViewsOnClick(needToCall: Boolean)

    fun dismiss(withAnimation: Boolean)

    fun setExpanded(expanded: Boolean)

    fun setTargetPosition(x: Int, y: Int)

    fun setHintDescription(hintDescription: CharSequence?)

    fun update(direction: TipPopup.Direction, dismissOnTimeout: Boolean)

    fun setMessageTextColor(color: Int)

    fun setActionTextColor(color: Int)

    fun setBackgroundColor(color: Int)

    fun setBackgroundColorWithAlpha(color: Int)

    fun setIconTint(color: Int)

    fun setOutsideTouchEnabled(enabled: Boolean)

    fun setPopupWindowClippingEnabled(enabled: Boolean)

    fun setOnDismissListener(listener: TipPopup.OnDismissListener?)

    fun setOnStateChangeListener(listener: TipPopup.OnStateChangeListener?)

    fun semGetBubblePopupWindow(): PopupWindow?

    fun semGetBalloonPopupWindow(): PopupWindow?
}
