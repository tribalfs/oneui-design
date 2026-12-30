package dev.oneuiproject.oneui.layout.internal.controller

import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.animation.AccelerateDecelerateInterpolator
import androidx.annotation.Px
import androidx.annotation.RestrictTo
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.FloatPropertyCompat
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import dev.oneuiproject.oneui.utils.internal.areAnimatorsEnabledCompat
import kotlin.math.roundToInt

/**
 * Morphs the floating search [content] between the HomeSearchView and the SearchView, as
 * One UI Home does with its apps search bar: [content] springs to the new width while the
 * views fill it. Layout widths are restored once the morph ends, before the end action runs.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY)
internal class SearchWidthAnimator(private val content: ViewGroup) {
    private var outgoing: View? = null
    private var incoming: View? = null
    private var endAction: (() -> Unit)? = null
    // Uptime at which resizeThenSwap swaps the views while the resize goes on.
    private var swapAt = NO_SWAP
    private val originalWidths = HashMap<View, Int>(3)
    private val fadeInterpolator = AccelerateDecelerateInterpolator()

    private val widthSpring = SpringAnimation(content, object : FloatPropertyCompat<ViewGroup>("width") {
        override fun getValue(view: ViewGroup): Float = view.layoutParams.width.toFloat()
        override fun setValue(view: ViewGroup, value: Float) {
            view.updateLayoutParams { width = value.roundToInt() }
        }
    }).apply {
        spring = SpringForce()
            .setDampingRatio(SpringForce.DAMPING_RATIO_NO_BOUNCY)
            .setStiffness(STIFFNESS)
        minimumVisibleChange = DynamicAnimation.MIN_VISIBLE_CHANGE_PIXELS
        addUpdateListener { _, _, _ ->
            if (swapAt != NO_SWAP && SystemClock.uptimeMillis() >= swapAt) swapViews()
        }
        addEndListener { _, canceled, _, _ -> if (!canceled) finish() }
    }

    val isRunning: Boolean get() = endAction != null

    /** Whether a running swap ends on [view]. */
    fun isSwappingTo(view: View?): Boolean = view != null && incoming === view

    fun canAnimate(view: View): Boolean =
        view.isVisible && view.isLaidOut && view.width > 0 &&
            content.isAttachedToWindow && view.context.areAnimatorsEnabledCompat()

    /**
     * Springs [content] to [targetWidth] while [outgoing] cross-fades to [incoming], then
     * hides [outgoing] and runs [endAction]. A running swap continues from its current
     * width and velocity, and its end action is replaced.
     *
     * Both views draw their own opaque background, so only the upper one fades over the
     * lower one, which stays opaque: fading both would let the content behind show through.
     */
    fun swap(outgoing: View, incoming: View, @Px targetWidth: Int, endAction: () -> Unit) {
        prepare(outgoing, incoming, endAction)
        fillContent(outgoing)
        fillContent(incoming)
        val incomingOnTop = content.indexOfChild(incoming) > content.indexOfChild(outgoing)
        val lower = if (incomingOnTop) outgoing else incoming
        lower.animate().cancel()
        lower.alpha = 1f
        if (!incoming.isVisible) {
            incoming.alpha = if (incomingOnTop) 0f else 1f
            incoming.isVisible = true
        }
        if (incomingOnTop) {
            incoming.animate().setInterpolator(fadeInterpolator)
                .setStartDelay(FADE_IN_DELAY).setDuration(FADE_IN_DURATION).alpha(1f).start()
            // Once covered, fade out what still shows around the incoming view (shadow,
            // glow) instead of dropping it when the swap ends.
            outgoing.animate().setInterpolator(fadeInterpolator)
                .setStartDelay(FADE_IN_DELAY + FADE_IN_DURATION).setDuration(FADE_IN_DURATION)
                .alpha(0f).start()
        } else {
            outgoing.animate().setInterpolator(fadeInterpolator)
                .setStartDelay(0).setDuration(FADE_OUT_DURATION).alpha(0f).start()
        }
        widthSpring.animateToFinalPosition(targetWidth.toFloat())
    }

    /**
     * Springs [content] to [targetWidth] with [outgoing] alone filling it. [swapDelay] ms in,
     * when the resize is nearly done, [incoming] replaces [outgoing] and fills [content] for
     * the rest of the spring's long settle. [endAction] runs once the resize settles.
     * Use when [incoming] looks like [outgoing] at the target width. A running morph
     * continues from its current width and velocity.
     */
    fun resizeThenSwap(
        outgoing: View,
        incoming: View,
        @Px targetWidth: Int,
        swapDelay: Long,
        endAction: () -> Unit
    ) {
        prepare(outgoing, incoming, endAction)
        fillContent(outgoing)
        swapAt = SystemClock.uptimeMillis() + swapDelay
        outgoing.animate().cancel()
        outgoing.alpha = 1f
        // A reversed cross-fade may have left the incoming view showing.
        if (incoming.isVisible) {
            incoming.animate().setInterpolator(fadeInterpolator)
                .setStartDelay(0).setDuration(FADE_IN_DURATION).alpha(0f).start()
        }
        widthSpring.animateToFinalPosition(targetWidth.toFloat())
    }

    /** Jumps a running morph to its end state, running its end action. */
    fun end() {
        if (!isRunning) return
        widthSpring.cancel()
        finish()
    }

    private fun prepare(outgoing: View, incoming: View, endAction: () -> Unit) {
        if (!isRunning) {
            // Pin the current width before the views fill it, so it cannot jump
            // ahead of the spring's first frame.
            originalWidths[content] = content.layoutParams.width
            content.updateLayoutParams { width = content.width }
        }
        swapAt = NO_SWAP
        this.outgoing = outgoing
        this.incoming = incoming
        this.endAction = endAction
    }

    private fun fillContent(view: View) {
        if (view in originalWidths) return
        originalWidths[view] = view.layoutParams.width
        view.updateLayoutParams { width = MATCH_PARENT }
    }

    private fun swapViews() {
        swapAt = NO_SWAP
        val outgoing = outgoing ?: return
        val incoming = incoming ?: return
        fillContent(incoming)
        incoming.animate().cancel()
        incoming.alpha = 1f
        incoming.isVisible = true
        outgoing.animate().cancel()
        outgoing.isVisible = false
        outgoing.alpha = 1f
    }

    private fun finish() {
        val endAction = endAction ?: return
        val outgoing = outgoing!!
        val incoming = incoming!!
        this.endAction = null
        this.outgoing = null
        this.incoming = null
        swapAt = NO_SWAP
        for ((view, originalWidth) in originalWidths) view.updateLayoutParams { width = originalWidth }
        originalWidths.clear()
        outgoing.animate().cancel()
        outgoing.isVisible = false
        outgoing.alpha = 1f
        incoming.animate().cancel()
        incoming.alpha = 1f
        incoming.isVisible = true
        endAction()
    }

    private companion object {
        // One UI Home's apps search bar (FinderElementAnimation) values.
        const val STIFFNESS = 1200f
        // Both fades end at One UI Home's cross-fade window (35 + 100ms).
        const val FADE_OUT_DURATION = 135L
        const val FADE_IN_DELAY = 35L
        const val FADE_IN_DURATION = 100L
        const val NO_SWAP = -1L
    }
}
