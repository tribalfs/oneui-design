package dev.oneuiproject.oneui.utils

import android.view.View
import androidx.core.view.doOnLayout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import dev.oneuiproject.oneui.widget.TipPopup
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/**
 * Safely shows a [TipPopup] by handling lifecycle events and layout state.
 *
 * This function ensures the popup is displayed only when the anchor view is laid out and its
 * associated Activity is valid. This also automatically dismisses the popup when the [LifecycleOwner]
 * (Activity) is destroyed to prevent window leaks.
 *
 * @param message The text content to display in the popup.
 * @param expanded Whether the popup should be shown in its expanded state initially.
 * @param mode The visual mode of the popup (e.g., [TipPopup.Mode.TRANSLUCENT]).
 * @param direction The preferred direction for the popup to appear relative to the anchor.
 * @param dismissOnStop Auto dismiss when Fragment's lifecycle is below [Lifecycle.State.STARTED]
 * @param getAnchor A callback to be invoked to get the view to which the popup will be anchored.
 * @param onCreate A callback to be invoked with the [TipPopup] instance as the receiver.
 */
fun LifecycleOwner.showTipPopUp(
    message: CharSequence,
    expanded: Boolean = false,
    mode: TipPopup.Mode = TipPopup.Mode.TRANSLUCENT,
    direction: TipPopup.Direction = TipPopup.Direction.DEFAULT,
    dismissOnStop: Boolean = true,
    getAnchor: () -> View?,
    delay: Duration = 0.milliseconds,
    onCreate: TipPopup.() -> Unit = {}
) {
    fun LifecycleOwner.isValid() = (lifecycleScope.isActive  && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))

    fun LifecycleOwner.showTipPopInternal() {
        if (!this@showTipPopInternal.isValid()) return
        val anchor = getAnchor() ?: return

        val tipPopUp = TipPopup(anchor, mode).apply {
            setMessage(message)
            setExpanded(expanded)
            onCreate()
        }

        anchor.doOnLayout {
            if (!anchor.isAttachedToWindow) return@doOnLayout
            if (!isValid()) return@doOnLayout
            val observer =  object: LifecycleEventObserver {
                override fun onStateChanged(
                    source: LifecycleOwner,
                    event: Lifecycle.Event
                ) {
                    if (event == Lifecycle.Event.ON_DESTROY) {
                        lifecycle.removeObserver(this)
                        tipPopUp.setDismissCleanup(null)
                        tipPopUp.dismiss(false)
                    }
                    if (dismissOnStop && event == Lifecycle.Event.ON_STOP) {
                        lifecycle.removeObserver(this)
                        tipPopUp.setDismissCleanup(null)
                        tipPopUp.dismiss(true)
                    }
                }
            }
            tipPopUp.setDismissCleanup { lifecycle.removeObserver(observer) }
            lifecycle.addObserver(observer)
            try {
                tipPopUp.show(direction)
            } catch (exception: Exception) {
                lifecycle.removeObserver(observer)
                tipPopUp.setDismissCleanup(null)
                throw exception
            }
        }
    }

    if (delay > Duration.ZERO) {
        lifecycleScope.launch {
            delay(delay)
            showTipPopInternal()
        }
    } else {
        showTipPopInternal()
    }
}
