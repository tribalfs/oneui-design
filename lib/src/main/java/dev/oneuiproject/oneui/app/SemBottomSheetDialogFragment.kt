@file:Suppress("NOTHING_TO_INLINE")

package dev.oneuiproject.oneui.app

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.annotation.CallSuper
import androidx.annotation.LayoutRes
import androidx.annotation.StyleRes
import androidx.core.view.updatePadding
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.bottomsheet.BottomSheetDragHandleView
import dev.oneuiproject.oneui.ktx.dpToPx
import dev.oneuiproject.oneui.ktx.isReduceTransparencySettingsOn
import dev.oneuiproject.oneui.ktx.pxToDp
import dev.oneuiproject.oneui.ktx.semSetBackgroundBlurEnabled
import dev.oneuiproject.oneui.ktx.setRoundedCorners
import dev.oneuiproject.oneui.utils.DeviceLayoutUtil.isTabletLayoutOrDesktop
import dev.oneuiproject.oneui.utils.internal.updateWidth
import com.google.android.material.R as materialR
import androidx.appcompat.R as appcompatR

/**
 * A [BottomSheetDialogFragment] that provides the Samsung One UI bottom sheet design.
 *
 * Features:
 * - **Skip Half Expanded State:** The bottom sheet directly expands to the fully expanded state.
 * - **Max Width Calculation:** Dynamically calculates and sets the maximum width of the bottom sheet
 *   based on the screen size, adhering to One UI design guidelines.
 * - **Configuration Change Handling:** Adjusts the maximum width when the device configuration (e.g., orientation) changes.
 *
 * This class is designed to be extended by specific bottom sheet dialog implementations.
 */
open class SemBottomSheetDialogFragment : BottomSheetDialogFragment {

    constructor() : super()

    @SuppressLint("ValidFragment")
    constructor(@LayoutRes contentLayoutId: Int) : super(contentLayoutId)

    @CallSuper
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        // BottomSheetDialogFragment's own onCreateDialog only makes a BottomSheetDialog(context, theme).
        return DragHandlePressDialog(requireContext(), theme).apply {
            behavior.apply {
                skipCollapsed = true
                significantVelocityThreshold = 2_000
                setReleaseLowOffset(200)
                forceExpandOnNestedScrollStop(true)
                setRetainOriginalPaddings(true)
            }
        }
    }


    @CallSuper
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        view.rootView.apply {
            resources.getDimensionPixelSize(appcompatR.dimen.sesl_dialog_background_inset_horizontal).let {
                updatePadding(left = it, right = it)
            }
            findViewById<ViewGroup>(materialR.id.design_bottom_sheet).apply {
                if (!semSetBackgroundBlurEnabled() ||  requireContext().isReduceTransparencySettingsOn()) {
                    setRoundedCorners(resources.getDimension(appcompatR.dimen.sesl_dialog_background_corner_radius))
                }
            }
        }
        super.onViewCreated(view, savedInstanceState)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        updateWidth()
        super.onConfigurationChanged(newConfig)
    }

    override fun onStart() {
        fullyExpand()
        super.onStart()
        updateWidth()
        setupSystemUI()
    }

    private fun fullyExpand() {
        (dialog as? BottomSheetDialog)?.apply {
            behavior.state = BottomSheetBehavior.STATE_EXPANDED
        }
    }

    private fun setupSystemUI() {
        @Suppress("DEPRECATION")
        dialog?.window?.apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                isNavigationBarContrastEnforced = false
            }
        }
    }

    private fun updateWidth() {
        (dialog as? BottomSheetDialog)?.apply {
            if (isTabletLayoutOrDesktop(context)) {
                updateWidth()
            } else {
                //https://m3.material.io/components/bottom-sheets/specs
                val widthInDp = resources.displayMetrics.widthPixels.pxToDp(resources)
                val width = if (widthInDp > 640.0f) {
                    (widthInDp - (56 * 2)).dpToPx(resources)
                } else {
                    widthInDp.dpToPx(resources)
                }
                behavior.maxWidth = width
            }
        }
    }
}

/**
 * Presses the sheet's [BottomSheetDragHandleView] (its tint takes the primary color when pressed) from a
 * touch down on it until that gesture ends, a tap or a drag alike.
 *
 * The handle can't do it itself: its touch code only feeds its tap detector and never presses it, and once
 * the touch turns into a drag the sheet's behavior takes the gesture and the handle only gets a cancel.
 * The dialog sees the whole gesture. No listener is set on the handle, since one would turn off its own
 * tap and double-tap handling.
 */
private class DragHandlePressDialog(context: Context, @StyleRes theme: Int) : BottomSheetDialog(context, theme) {
    private var pressedHandle: View? = null

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            releaseHandle()
            pressedHandle = findViewById<View>(materialR.id.design_bottom_sheet)
                ?.findDragHandleAt(ev.x, ev.y, IntArray(2))
                ?.also { it.isPressed = true }
        }
        try {
            return super.dispatchTouchEvent(ev)
        } finally {
            when (ev.actionMasked) {
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> releaseHandle()
            }
        }
    }

    private fun releaseHandle() {
        pressedHandle?.isPressed = false
        pressedHandle = null
    }
}

/** The visible drag handle under the point, in window coordinates, as a dialog's touch events are. */
private fun View.findDragHandleAt(windowX: Float, windowY: Float, location: IntArray): BottomSheetDragHandleView? {
    if (visibility != View.VISIBLE) return null
    if (this is BottomSheetDragHandleView) {
        getLocationInWindow(location)
        return takeIf {
            windowX >= location[0] && windowX < location[0] + width &&
                windowY >= location[1] && windowY < location[1] + height
        }
    }
    if (this is ViewGroup) {
        for (i in 0 until childCount) getChildAt(i).findDragHandleAt(windowX, windowY, location)?.let { return it }
    }
    return null
}