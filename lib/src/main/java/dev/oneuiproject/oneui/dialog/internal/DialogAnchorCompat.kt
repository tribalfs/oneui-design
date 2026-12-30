package dev.oneuiproject.oneui.dialog.internal

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.res.Configuration
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewTreeObserver
import android.view.Window
import androidx.annotation.RestrictTo
import androidx.annotation.VisibleForTesting
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.ktx.AnchorType
import dev.oneuiproject.oneui.ktx.activity
import androidx.appcompat.R as appcompatR

/**
 * Non-One UI counterpart of `SemDialog.semSetAnchor`, mirroring the framework's
 * `Dialog.alignToAnchor()`: on large screens the dialog window is placed just below the anchor,
 * horizontally centered on it, and re-aligned when the configuration or the app window size changes.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY)
internal object DialogAnchorCompat {

    /** Overrides the large-screen check when non-null. */
    @VisibleForTesting
    internal var largeScreenOverride: Boolean? = null

    fun setAnchor(dialog: Dialog, anchor: View, anchorType: AnchorType) {
        val window = dialog.window ?: return
        val decor = window.decorView
        val state = decor.getTag(R.id.tag_dialog_anchor) as? AnchorState
            ?: if (isLargeScreen(dialog)) {
                AnchorState(dialog, window, decor).also { decor.setTag(R.id.tag_dialog_anchor, it) }
            } else return
        state.setAnchor(anchor, anchorType)
    }

    // Mirrors bool/sem_config_dialogLargeScreen (sw600dp).
    internal fun isLargeScreen(dialog: Dialog) =
        largeScreenOverride ?: (dialog.context.resources.configuration.smallestScreenWidthDp >= 600)

    /**
     * Returns the window position, relative to the dialog's parent frame, that places a dialog of
     * [dialogWidth] x [dialogHeight] below the anchor and centered on it, clamped to the container.
     * [dialogHeight] is `0` when unknown.
     */
    internal fun computePosition(
        anchorLeft: Int,
        anchorTop: Int,
        anchorWidth: Int,
        anchorHeight: Int,
        containerWidth: Int,
        containerHeight: Int,
        dialogWidth: Int,
        dialogHeight: Int,
        anchorType: AnchorType,
        isRtl: Boolean,
        toolbarAnchorWidth: Int,
        marginTop: Int
    ): Position {
        var refLeft = anchorLeft
        var refWidth = anchorWidth
        if (anchorType == AnchorType.TOOLBAR) {
            // Center on the overflow button at the end of the toolbar.
            if (!isRtl) refLeft += anchorWidth - toolbarAnchorWidth
            refWidth = toolbarAnchorWidth
        }
        val x = (refLeft - (dialogWidth - refWidth) / 2)
            .coerceIn(0, (containerWidth - dialogWidth).coerceAtLeast(0))
        var y = anchorTop + anchorHeight + marginTop
        if (dialogHeight > 0) y = y.coerceAtMost(containerHeight - dialogHeight).coerceAtLeast(0)
        return Position(x, y)
    }

    internal data class Position(val x: Int, val y: Int)

    @VisibleForTesting
    internal class AnchorState(
        private val dialog: Dialog,
        private val window: Window,
        private val decor: View
    ) : View.OnAttachStateChangeListener, View.OnLayoutChangeListener,
        ViewTreeObserver.OnPreDrawListener {

        private val originalGravity: Int
        private val originalX: Int
        private val originalY: Int

        private var anchor: View? = null
        private var anchorType = AnchorType.REGULAR
        private var observedRoot: View? = null

        private var needsUpdate = false
        private var canSkipFrame = false
        private var alignedOrientation = Configuration.ORIENTATION_UNDEFINED
        private var alignedSwDp = Configuration.SMALLEST_SCREEN_WIDTH_DP_UNDEFINED
        private var alignedRootWidth = -1
        private var alignedRootHeight = -1
        private var alignedDialogWidth = -1
        private var alignedDialogHeight = -1

        @get:VisibleForTesting
        internal val isObservingRoot get() = observedRoot != null

        init {
            window.attributes.let {
                originalGravity = it.gravity
                originalX = it.x
                originalY = it.y
            }
            decor.addOnAttachStateChangeListener(this)
            if (decor.isAttachedToWindow) onViewAttachedToWindow(decor)
        }

        fun setAnchor(anchor: View, anchorType: AnchorType) {
            this.anchor = anchor
            this.anchorType = anchorType
            needsUpdate = true
            if (decor.isAttachedToWindow) observeRoot(appRootOf(anchor))
            align()
        }

        override fun onViewAttachedToWindow(v: View) {
            needsUpdate = true
            canSkipFrame = true
            decor.viewTreeObserver.addOnPreDrawListener(this)
            anchor?.let { observeRoot(appRootOf(it)) }
        }

        override fun onViewDetachedFromWindow(v: View) {
            decor.viewTreeObserver.removeOnPreDrawListener(this)
            observeRoot(null)
        }

        override fun onLayoutChange(
            v: View, left: Int, top: Int, right: Int, bottom: Int,
            oldLeft: Int, oldTop: Int, oldRight: Int, oldBottom: Int
        ) {
            val config = dialog.context.resources.configuration
            if (needsUpdate || config.orientation != alignedOrientation ||
                config.smallestScreenWidthDp != alignedSwDp ||
                v.width != alignedRootWidth || v.height != alignedRootHeight
            ) {
                needsUpdate = true
                decor.invalidate()
            }
        }

        override fun onPreDraw(): Boolean {
            val moved = (needsUpdate || decor.width != alignedDialogWidth ||
                decor.height != alignedDialogHeight) && align()
            // Skip the first frame if the window moves, so that it is first drawn in place.
            val skip = moved && canSkipFrame
            canSkipFrame = false
            return !skip
        }

        private fun observeRoot(root: View?) {
            if (root === observedRoot) return
            observedRoot?.removeOnLayoutChangeListener(this)
            root?.addOnLayoutChangeListener(this)
            observedRoot = root
        }

        /** Returns true if the window attributes changed. */
        @SuppressLint("RtlHardcoded") // x is measured from the left edge in every layout direction.
        private fun align(): Boolean {
            val anchor = anchor ?: return false
            val root = appRootOf(anchor)
            if (!isLargeScreen(dialog)) {
                markAligned(root)
                return applyAttributes(originalGravity, originalX, originalY)
            }
            if (!anchor.isAttachedToWindow || !anchor.isLaidOut) return false // Retried on next layout.

            val rootLocation = IntArray(2).also { root.getLocationOnScreen(it) }
            val anchorLocation = IntArray(2).also { anchor.getLocationOnScreen(it) }
            val insets = ViewCompat.getRootWindowInsets(root)
                ?.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
                ?: Insets.NONE
            val res = dialog.context.resources
            val position = computePosition(
                anchorLeft = anchorLocation[0] - rootLocation[0] - insets.left,
                anchorTop = anchorLocation[1] - rootLocation[1] - insets.top,
                anchorWidth = anchor.width,
                anchorHeight = anchor.height,
                containerWidth = root.width - insets.left - insets.right,
                containerHeight = root.height - insets.top - insets.bottom,
                dialogWidth = decor.width.takeIf { it > 0 } ?: estimateDialogWidth(),
                dialogHeight = decor.height,
                anchorType = anchorType,
                isRtl = anchor.layoutDirection == View.LAYOUT_DIRECTION_RTL,
                toolbarAnchorWidth = res.getDimensionPixelSize(R.dimen.oui_des_dialog_anchor_toolbar_width),
                marginTop = res.getDimensionPixelSize(R.dimen.oui_des_dialog_anchor_margin_top)
            )
            markAligned(root)
            return applyAttributes(Gravity.TOP or Gravity.LEFT, position.x, position.y)
        }

        private fun markAligned(root: View) {
            needsUpdate = false
            dialog.context.resources.configuration.let {
                alignedOrientation = it.orientation
                alignedSwDp = it.smallestScreenWidthDp
            }
            alignedRootWidth = root.width
            alignedRootHeight = root.height
            alignedDialogWidth = decor.width
            alignedDialogHeight = decor.height
        }

        private fun applyAttributes(gravity: Int, x: Int, y: Int): Boolean {
            val lp = window.attributes
            if (lp.gravity == gravity && lp.x == x && lp.y == y) return false
            lp.gravity = gravity
            lp.x = x
            lp.y = y
            window.attributes = lp
            return true
        }

        // Mirrors the framework's semGetDialogWidth(), corrected in onPreDraw once laid out.
        private fun estimateDialogWidth(): Int {
            window.attributes.width.let { if (it > 0) return it }
            val context = dialog.context
            val metrics = context.resources.displayMetrics
            val isPortrait = metrics.widthPixels < metrics.heightPixels
            val value = TypedValue()
            val attrs = if (isPortrait) {
                intArrayOf(appcompatR.attr.windowFixedWidthMinor, appcompatR.attr.windowMinWidthMinor)
            } else {
                intArrayOf(appcompatR.attr.windowFixedWidthMajor, appcompatR.attr.windowMinWidthMajor)
            }
            for (attr in attrs) {
                if (!context.theme.resolveAttribute(attr, value, true)) continue
                val width = when (value.type) {
                    TypedValue.TYPE_DIMENSION -> value.getDimension(metrics)
                    TypedValue.TYPE_FRACTION -> value.getFraction(
                        metrics.widthPixels.toFloat(), metrics.widthPixels.toFloat())
                    else -> 0f
                }.toInt()
                if (width > 0) return width
            }
            return 0
        }

        private fun appRootOf(anchor: View): View =
            anchor.context.activity?.window?.peekDecorView() ?: anchor.rootView
    }
}
