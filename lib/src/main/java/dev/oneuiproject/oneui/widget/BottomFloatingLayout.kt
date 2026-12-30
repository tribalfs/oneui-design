package dev.oneuiproject.oneui.widget

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.animation.AnimationUtils
import android.widget.LinearLayout
import androidx.appcompat.animation.SeslAnimationUtils
import androidx.core.content.withStyledAttributes
import androidx.core.view.doOnLayout
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.lifecycle.findViewTreeLifecycleOwner
import dev.oneuiproject.oneui.ktx.setListener
import dev.oneuiproject.oneui.layout.internal.util.ToolbarLayoutUtils.InternalLayoutInfo
import dev.oneuiproject.oneui.layout.internal.util.ToolbarLayoutUtils.getLayoutLocationInfo
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.layout.ToolbarLayout.OnBottomOcclusionChangedListener

/**
 * A custom [LinearLayout] designed to provide a floating container, typically positioned at the
 * bottom of the screen.
 *
 * This layout allows constraining the width of its children via the `maxChildWidth` attribute,
 * which is particularly useful for maintaining readability and consistent UI on wide screens or
 *
 * **Important** : Don't confuse this with sesl-material [FloatingBottomLayout][com.google.android.material.oneui.floatingactioncontainer.FloatingBottomLayout]
 */
class BottomFloatingLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
    defStyleRes: Int = 0
) : LinearLayout(context, attrs, defStyleAttr, defStyleRes) {

    companion object  {
        private const val TAG = "BottomFloatingLayout"
    }

    private var isShowAnimating = false
    private var maxChildWidth: Int = -1
    private var layoutLocationInfo: InternalLayoutInfo? = null

    init {
        context.withStyledAttributes(attrs, R.styleable.BottomFloatingLayout) {
            maxChildWidth = getDimensionPixelSize(
                R.styleable.BottomFloatingLayout_maxChildWidth,
                -1
            )
        }

        fitsSystemWindows = false
    }
    /** Upward shift that keeps this layout above the visible bottom edge of the main container. */
    private var floatingOffset = 0f

    private val bottomOcclusionListener: OnBottomOcclusionChangedListener by lazy(LazyThreadSafetyMode.NONE) {
        OnBottomOcclusionChangedListener { occlusion, _, ablCurrentHeight ->
            val tbl = layoutLocationInfo?.tblParent ?: return@OnBottomOcclusionChangedListener
            // The main container sits below the visible part of the app bar and may be taller
            // than the space left under it (a hideable app bar sizes it to the full height),
            // so its bottom can extend past the coordinator's bottom edge.
            val containerOverflow = (ablCurrentHeight + tbl.mainContainer.height -
                    tbl.adpCoordinatorLayout.height).coerceAtLeast(0)
            floatingOffset = -(containerOverflow + occlusion).toFloat()
            translationY = floatingOffset
        }
    }

    override fun measureChildWithMargins(
        child: View,
        parentWidthMeasureSpec: Int,
        widthUsed: Int,
        parentHeightMeasureSpec: Int,
        heightUsed: Int
    ) {
        if (maxChildWidth <= 0) {
            super.measureChildWithMargins(
                child,
                parentWidthMeasureSpec,
                widthUsed,
                parentHeightMeasureSpec,
                heightUsed
            )
            return
        }

        val lp = child.layoutParams as LayoutParams

        val isHorizontal = orientation == HORIZONTAL
        val hasWeight = lp.weight > 0f

        // Let LinearLayout handle weighted distribution first
        if (isHorizontal && hasWeight) {
            super.measureChildWithMargins(
                child,
                parentWidthMeasureSpec,
                widthUsed,
                parentHeightMeasureSpec,
                heightUsed
            )
            return
        }

        // Check if we need to clamp width before measurement to avoid double measurement
        val childWidthSpec = getChildMeasureSpec(parentWidthMeasureSpec, 
            paddingLeft + paddingRight + lp.leftMargin + lp.rightMargin + widthUsed, lp.width)
        
        val childHeightSpec = getChildMeasureSpec(parentHeightMeasureSpec,
            paddingTop + paddingBottom + lp.topMargin + lp.bottomMargin + heightUsed, lp.height)

        val targetWidth = if (maxChildWidth > 0) {
            val specSize = MeasureSpec.getSize(childWidthSpec)
            val specMode = MeasureSpec.getMode(childWidthSpec)
            
            when {
                specMode == MeasureSpec.AT_MOST && specSize > maxChildWidth -> maxChildWidth
                specMode == MeasureSpec.UNSPECIFIED -> maxChildWidth
                specMode == MeasureSpec.EXACTLY && specSize > maxChildWidth -> maxChildWidth
                else -> specSize
            }
        } else {
            MeasureSpec.getSize(childWidthSpec)
        }

        val finalWidthSpec = MeasureSpec.makeMeasureSpec(targetWidth, MeasureSpec.getMode(childWidthSpec))
        child.measure(finalWidthSpec, childHeightSpec)
    }

    // ---------------- Animations (unchanged) ----------------

    private val slideDownAnim by lazy(LazyThreadSafetyMode.NONE) {
        AnimationUtils.loadAnimation(context, R.anim.oui_des_bottom_tab_slide_down).apply {
            interpolator = SeslAnimationUtils.SINE_IN_OUT_90
            duration = 200L
            setListener(
                onEnd = {
                    if (isShowAnimating) return@setListener
                    this@BottomFloatingLayout.isGone = true
                }
            )
        }
    }

    private val slideUpAnim by lazy(LazyThreadSafetyMode.NONE) {
        AnimationUtils.loadAnimation(context, R.anim.oui_des_bottom_tab_slide_up).apply {
            interpolator = SeslAnimationUtils.SINE_IN_OUT_90
            duration = 200
        }
    }

    /** Hides this layout, sliding it down if [animate] is true. */
    fun hide(animate: Boolean) {
        isShowAnimating = false
        clearAnimation()
        if (isGone) return
        if (animate) {
            startAnimation(slideDownAnim)
        } else {
            isGone = true
        }
    }

    /** Shows this layout, sliding it up if [animate] is true. */
    fun show(animate: Boolean) {
        isShowAnimating = true
        clearAnimation()
        translationY = floatingOffset
        if (isVisible) return
        isVisible = true
        if (animate) {
            startAnimation(slideUpAnim)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        doOnLayout {
            registerTBLBottomOffsetListener(true)
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        registerTBLBottomOffsetListener(false)
    }

    private fun registerTBLBottomOffsetListener(register: Boolean) {
        layoutLocationInfo = layoutLocationInfo ?: getLayoutLocationInfo()
        layoutLocationInfo?.takeIf { it.isInsideTBLMainContainer }?.tblParent?.apply {
            if (register) {
                addOnBottomOcclusionChangedListener(findViewTreeLifecycleOwner(), bottomOcclusionListener)
            } else {
                removeOnBottomOcclusionChangedListener(bottomOcclusionListener)
                layoutLocationInfo = null
            }
        } ?: run { layoutLocationInfo = null }
    }
}