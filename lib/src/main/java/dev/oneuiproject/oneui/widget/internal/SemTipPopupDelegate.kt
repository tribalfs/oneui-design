package dev.oneuiproject.oneui.widget.internal

import android.view.View
import android.widget.PopupWindow
import com.samsung.android.widget.SemTipPopup
import dev.oneuiproject.oneui.widget.TipPopup

/**
 * Delegates the [TipPopup] contract to the OneUI framework `SemTipPopup`.
 *
 * All references to the framework class are confined to this file so that on
 * non-OneUI devices the class is never verified. Instantiation failure is
 * propagated to the facade which then falls back to [TipPopupBasic].
 */
internal class SemTipPopupDelegate(
    parentView: View,
    mode: TipPopup.Mode,
) : TipPopupDelegate {

    private val semTipPopup = SemTipPopup(parentView, mode.toFramework())

    override val isShowing: Boolean
        get() = semTipPopup.isShowing

    override fun show(direction: TipPopup.Direction, dismissOnTimeout: Boolean) {
        // Framework self-schedules its hint timeout once the hint animation ends,
        // so dismissOnTimeout has no counterpart here.
        semTipPopup.show(direction.toFramework())
    }

    override fun setMessage(message: CharSequence?) = semTipPopup.setMessage(message)

    override fun setAction(actionText: CharSequence?, listener: View.OnClickListener?) =
        semTipPopup.setAction(actionText, listener)

    override fun semCallParentViewsOnClick(needToCall: Boolean) =
        semTipPopup.semCallParentViewsOnClick(needToCall)

    override fun dismiss(withAnimation: Boolean) = semTipPopup.dismiss(withAnimation)

    override fun setExpanded(expanded: Boolean) = semTipPopup.setExpanded(expanded)

    override fun setTargetPosition(x: Int, y: Int) = semTipPopup.setTargetPosition(x, y)

    override fun setHintDescription(hintDescription: CharSequence?) =
        semTipPopup.setHintDescription(hintDescription)

    override fun update(direction: TipPopup.Direction, dismissOnTimeout: Boolean) =
        semTipPopup.update(direction.toFramework(), dismissOnTimeout)

    override fun setMessageTextColor(color: Int) = semTipPopup.setMessageTextColor(color)

    override fun setActionTextColor(color: Int) = semTipPopup.setActionTextColor(color)

    override fun setBackgroundColor(color: Int) = semTipPopup.setBackgroundColor(color)

    override fun setBackgroundColorWithAlpha(color: Int) =
        semTipPopup.setBackgroundColorWithAlpha(color)

    override fun setIconTint(color: Int) = semTipPopup.setBorderColor(color)

    override fun setOutsideTouchEnabled(enabled: Boolean) =
        semTipPopup.setOutsideTouchEnabled(enabled)

    override fun setPopupWindowClippingEnabled(enabled: Boolean) =
        semTipPopup.setPopupWindowClippingEnabled(enabled)

    override fun setOnDismissListener(listener: TipPopup.OnDismissListener?) {
        // Explicit adapters let consumer keep rules match the framework interfaces
        // before R8 synthesizes/optimizes SAM lambda classes.
        semTipPopup.setOnDismissListener(listener?.let { callback ->
            object : SemTipPopup.OnDismissListener {
                override fun onDismiss() = callback.onDismiss()
            }
        })
    }

    override fun setOnStateChangeListener(listener: TipPopup.OnStateChangeListener?) {
        semTipPopup.setOnStateChangeListener(
            listener?.let { callback ->
                object : SemTipPopup.OnStateChangeListener {
                    override fun onStateChanged(i: Int) = callback.onStateChanged(i.toLibState())
                }
            }
        )
    }

    override fun semGetBubblePopupWindow(): PopupWindow? = semTipPopup.semGetBubblePopupWindow()

    override fun semGetBalloonPopupWindow(): PopupWindow? = semTipPopup.semGetBalloonPopupWindow()

}

private fun TipPopup.Mode.toFramework(): Int = when (this) {
    TipPopup.Mode.NORMAL -> SemTipPopup.MODE_NORMAL
    TipPopup.Mode.TRANSLUCENT -> SemTipPopup.MODE_TRANSLUCENT
}

// Lib enum order does not match the framework constants; map explicitly.
private fun TipPopup.Direction.toFramework(): Int = when (this) {
    TipPopup.Direction.DEFAULT -> SemTipPopup.DIRECTION_DEFAULT
    TipPopup.Direction.TOP_LEFT -> SemTipPopup.DIRECTION_TOP_LEFT
    TipPopup.Direction.TOP_RIGHT -> SemTipPopup.DIRECTION_TOP_RIGHT
    TipPopup.Direction.BOTTOM_LEFT -> SemTipPopup.DIRECTION_BOTTOM_LEFT
    TipPopup.Direction.BOTTOM_RIGHT -> SemTipPopup.DIRECTION_BOTTOM_RIGHT
}

private fun Int.toLibState(): TipPopup.State = when (this) {
    SemTipPopup.STATE_HINT -> TipPopup.State.HINT
    SemTipPopup.STATE_EXPANDED -> TipPopup.State.EXPANDED
    else -> TipPopup.State.DISMISSED
}
