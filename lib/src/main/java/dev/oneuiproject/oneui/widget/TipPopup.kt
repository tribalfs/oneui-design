package dev.oneuiproject.oneui.widget

import android.util.Log
import android.view.View
import android.widget.PopupWindow
import androidx.annotation.ColorInt
import androidx.reflect.DeviceInfo
import dev.oneuiproject.oneui.widget.internal.SemTipPopupDelegate
import dev.oneuiproject.oneui.widget.internal.TipPopupBasic
import dev.oneuiproject.oneui.widget.internal.TipPopupDelegate

/**
 * This class provides a pop-up window that can be used to display a message, a hint, or an
 * action button. It can be displayed in two modes: [Mode.NORMAL] and [Mode.TRANSLUCENT].
 * The pop-up can be shown with an arrow pointing to a specific direction. The arrow can be
 * positioned at the top-left, top-right, bottom-left, or bottom-right of the pop-up.
 * The pop-up can be dismissed by tapping outside of it by default, or by calling the [dismiss] method.
 *
 * ~~On OneUI devices the native framework `SemTipPopup` is used. On all other devices a
 * custom reimplementation is used instead. If the framework class cannot be instantiated
 * even on an OneUI device, the custom implementation is used as a fallback.~~
 *
 * It is possible to set a listener to be notified when the pop-up is dismissed,
 * or when its state changes from hint to expanded.
 *
 * @param parentView The view to which the pop-up will be anchored.
 * @param mode The mode of the pop-up. See [Mode] for more details.
 *
 * @see show
 * @see update
 * @see dismiss
 * @see setTargetPosition
 * @see setMessage
 * @see setAction
 * @see setExpanded
 */
class TipPopup(parentView: View, mode: Mode) {

    constructor(parentView: View) : this(parentView, Mode.NORMAL)

    /** Unreliable: some oneui devices have missing methods like
     * setOnDismissListener(OnDismissListener listener)*/
    private var useFramework = false//DeviceInfo.isOneUI()

    private val impl: TipPopupDelegate =
        if (useFramework) {
            try {
                SemTipPopupDelegate(parentView, mode)
            } catch (t: Throwable) {
                Log.w(TAG, "Framework SemTipPopup unavailable, falling back to custom impl", t)
                TipPopupBasic(parentView, mode)
            }
        } else {
            TipPopupBasic(parentView, mode)
        }

    /**
     * The visual style of the TipPopup.
     *
     * [NORMAL] displays the popup with a solid background color by default.
     * [TRANSLUCENT] displays the popup with a translucent background.
     */
    enum class Mode {
        NORMAL,
        TRANSLUCENT
    }

    /**
     * The direction of the TipPopup with respect to the parent/anchor view.
     * Choose either [DEFAULT], [BOTTOM_LEFT], [BOTTOM_RIGHT], [TOP_LEFT] or [TOP_RIGHT].
     */
    enum class Direction {
        /**
         * The default direction. The arrow direction will be converted into one
         * of the succeeding options based on the position of the parent/anchor view.
         */
        DEFAULT,
        /** The TipPopup will be shown at the bottom-left of the parent/anchor view. */
        BOTTOM_LEFT,
        /** The TipPopup will be shown at the bottom-right of the parent/anchor view. */
        BOTTOM_RIGHT,
        /** The TipPopup will be shown at the top-left of the parent/anchor view. */
        TOP_LEFT,
        /** The TipPopup will be shown at the top-right of the parent/anchor view. */
        TOP_RIGHT
    }

    /**
     * The state of the pop-up.
     * - [DISMISSED]: The pop-up is not showing.
     * - [EXPANDED]: The pop-up is showing with the message and action button.
     * - [HINT]: The pop-up is showing as a hint icon.
     */
    enum class State {
        DISMISSED,
        EXPANDED,
        HINT
    }

    /**
     * Interface definition for a callback to be invoked when a [TipPopup] is dismissed.
     */
    fun interface OnDismissListener {
        /** Called when the tip popup is dismissed. */
        fun onDismiss()
    }

    /**
     * Interface definition for a callback to be invoked when the state of the TipPopup changes.
     * The state can be [State.DISMISSED], [State.EXPANDED], or [State.HINT].
     */
    fun interface OnStateChangeListener {
        /** Called with the new [State] of the tip popup. */
        fun onStateChanged(i: State)
    }

    /**
     * Shows the pop-up.
     *
     * @param direction (Optional) The direction of the arrow.
     * If not specified, the direction will be calculated based on the position of the parent/anchor view.
     * @param dismissOnTimeout (Optional) Dismisses the [hint][State.HINT] after
     * a timeout. Defaults to false. Note that the framework `SemTipPopup` always
     * auto-dismisses the hint on its own schedule, so this flag only takes effect
     * on the non-OneUI fallback implementation.
     */
    @JvmOverloads
    fun show(direction: Direction = Direction.DEFAULT, dismissOnTimeout: Boolean = false) {
        impl.show(direction, dismissOnTimeout)
    }

    /**
     * Sets the message to display in the expanded pop-up.
     * If this invoked after [show], the message will be reflected only once
     * [update] is called.
     *
     * @param message The message to set.
     */
    fun setMessage(message: CharSequence?) {
        impl.setMessage(message)
    }

    /**
     * Sets the action button text and listener.
     * If this invoked after [show], the action params will be reflected only once
     * [update] is called.
     *
     * @param actionText The text to display on the action button.
     * @param listener The listener to be invoked when the action button is clicked.
     */
    fun setAction(actionText: CharSequence?, listener: View.OnClickListener?) {
        impl.setAction(actionText, listener)
    }

    /**
     * Sets whether a click on the expanded pop-up will be passed to the
     * parent (anchor) view. Default is false.
     *
     * @param needToCall
     */
    fun semCallParentViewsOnClick(needToCall: Boolean) {
        impl.semCallParentViewsOnClick(needToCall)
    }

    /** Returns whether the pop-up, either as hint or expanded, is currently showing. */
    val isShowing: Boolean
        get() = impl.isShowing

    /**
     * Dismisses the pop-up.
     *
     * @param withAnimation True to dismiss with animation, false otherwise.
     * Default is true.
     */
    @JvmOverloads
    fun dismiss(withAnimation: Boolean = true) {
        impl.dismiss(withAnimation)
    }

    /**
     * Sets the state of the tip popup.
     *
     * @param expanded True to set the state to [State.EXPANDED], false to set the state
     * to [State.HINT] and apply a scale margin.
     */
    fun setExpanded(expanded: Boolean) {
        impl.setExpanded(expanded)
    }

    /**
     * Sets a custom position for the arrow of the TipPopup.
     * Setting a custom position disables the default behavior of anchoring the arrow to the [parentView].
     *
     * @param x The absolute X coordinate of the desired position for the pop-up's arrow.
     * @param y The absolute Y coordinate of the desired position for the pop-up's arrow.
     */
    fun setTargetPosition(x: Int, y: Int) {
        impl.setTargetPosition(x, y)
    }

    /**
     * Set the hint description.
     *
     * @param hintDescription The description to set.
     */
    fun setHintDescription(hintDescription: CharSequence?) {
        impl.setHintDescription(hintDescription)
    }

    /**
     * Updates the pop-up's size, position and arrow position if currently showing.
     * This is typically called on configuration changes of an activity or fragment.
     *
     * @param direction (Optional) The new [Direction] of the arrow.
     * @param dismissOnTimeout (Optional) Dismisses the [hint][State.HINT] after
     * a timeout. Defaults to false.
     */
    @JvmOverloads
    fun update(direction: Direction = Direction.DEFAULT, dismissOnTimeout: Boolean = false) {
        impl.update(direction, dismissOnTimeout)
    }

    /**
     * Set the text color of the message.
     *
     * @param color The color to set. Note that the alpha channel
     * is ignored, and the color will be applied as fully opaque.
     */
    fun setMessageTextColor(@ColorInt color: Int) {
        impl.setMessageTextColor(color)
    }

    /**
     * Set the text color of the action button.
     *
     * @param color The color to set. Note that the alpha channel
     * is ignored, and the color will be applied as fully opaque.
     */
    fun setActionTextColor(@ColorInt color: Int) {
        impl.setActionTextColor(color)
    }

    /**
     * Set the background color when on [Mode.NORMAL].
     *
     * @param color The color to set. Note that the alpha channel
     * is ignored, and the color will be applied as fully opaque.
     *
     * @see setBackgroundColorWithAlpha
     */
    fun setBackgroundColor(@ColorInt color: Int) {
        impl.setBackgroundColor(color)
    }

    /**
     * Set the background color when on [Mode.NORMAL].
     *
     * @param color The color to set including the alpha channel.
     */
    fun setBackgroundColorWithAlpha(@ColorInt color: Int) {
        impl.setBackgroundColorWithAlpha(color)
    }

    /**
     * **A MISNOMER**. This should be better called `setIconTint`.
     *
     * Set the tint color of the icon for both [State.HINT] and [State.EXPANDED]
     * when on [Mode.NORMAL].
     *
     * @param color The color to set. Note that the alpha channel
     * is ignored, and the color will be applied as fully opaque.
     */
    @Deprecated("Use setIconTint", ReplaceWith("setIconTint(color)"))
    fun setBorderColor(@ColorInt color: Int) {
        impl.setIconTint(color)
    }

    /**
     * Set the tint color of the icon for both [TipPopup.State.HINT] and [TipPopup.State.EXPANDED]
     * when on [TipPopup.Mode.NORMAL].
     *
     * @param color The color to set. Note that the alpha channel
     * is ignored, and the color will be applied as fully opaque.
     */
    fun setIconTint(@ColorInt color: Int) {
        impl.setIconTint(color)
    }

    /**
     * Sets whether the pop-up can be dismissed by tapping outside of it.
     * This is set to true by default.
     *
     * @param enabled True to enable, false to disable.
     */
    fun setOutsideTouchEnabled(enabled: Boolean) {
        impl.setOutsideTouchEnabled(enabled)
    }

    /**
     * Allows the popup window to extend beyond the bounds of the screen.
     *
     * @param enabled Set to false if the pop-up window should be
     * allowed to extend outside of the screen
     */
    fun setPopupWindowClippingEnabled(enabled: Boolean) {
        impl.setPopupWindowClippingEnabled(enabled)
    }

    /**
     * Sets a listener to receive callbacks when the pop-up changes state.
     *
     * @param changeListener The listener to set.
     */
    fun setOnStateChangeListener(changeListener: OnStateChangeListener?) {
        impl.setOnStateChangeListener(changeListener)
    }

    /** Sets a listener invoked when the pop-up is dismissed. */
    fun setOnDismissListener(onDismissListener: OnDismissListener?) {
        dismissListener = onDismissListener
        updateDismissListener()
    }

    private var dismissListener: OnDismissListener? = null
    private var dismissCleanup: (() -> Unit)? = null

    internal fun setDismissCleanup(cleanup: (() -> Unit)?) {
        dismissCleanup = cleanup
        updateDismissListener()
    }

    private fun updateDismissListener() {
        impl.setOnDismissListener(if (dismissListener == null && dismissCleanup == null) null else {
            OnDismissListener {
                val cleanup = dismissCleanup
                dismissCleanup = null
                cleanup?.invoke()
                dismissListener?.onDismiss()
            }
        })
    }

    /** Returns the window of the small hint bubble, or null if the implementation does not expose it. */
    fun semGetBubblePopupWindow(): PopupWindow? = impl.semGetBubblePopupWindow()

    /** Returns the window of the expanded message balloon, or null if the implementation does not expose it. */
    fun semGetBalloonPopupWindow(): PopupWindow? = impl.semGetBalloonPopupWindow()

    private companion object {
        const val TAG = "TipPopup"
    }
}
