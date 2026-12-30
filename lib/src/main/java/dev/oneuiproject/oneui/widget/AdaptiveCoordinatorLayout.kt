@file:Suppress("unused", "NOTHING_TO_INLINE")

package dev.oneuiproject.oneui.widget

import android.content.Context
import android.content.res.Configuration
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import androidx.annotation.Px
import androidx.coordinatorlayout.widget.CoordinatorLayout
import com.google.android.material.oneui.floatingactioncontainer.FloatingGroupLayout
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.ktx.activity
import dev.oneuiproject.oneui.ktx.dpToPx
import dev.oneuiproject.oneui.ktx.pxToDp
import dev.oneuiproject.oneui.ktx.updateLayoutParamsIf
import dev.oneuiproject.oneui.layout.internal.util.ToolbarLayoutUtils.updateStatusBarVisibility

/**
 * Extension of [CoordinatorLayout]  which automatically hides the status bar based
 * on the display size and orientation and dynamically updates the side margins
 * of the specified child views.
 *
 * @param context The Context the view is running in, through which it can access the
 * current theme, resources, etc.
 * @param attrs (Optional) The attributes of the XML tag that is inflating the view.
 * @param defStyleAttr (Optional) An attribute in the current theme that contains a
 * reference to a style resource that supplies default values for the view.
 *
 * @see setSideInsetStrategy
 * @see DEFAULT_SIDE_INSET_STRATEGY
 * @see ZERO_SIDE_INSET_STRATEGY
 */
open class AdaptiveCoordinatorLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = androidx.coordinatorlayout.R.attr.coordinatorLayoutStyle,
) : CoordinatorLayout(context, attrs, defStyleAttr) {

    /**
     * The screen height threshold for hiding the status bar in landscape mode.
     *
     * In landscape mode, the status bar will be hidden if the screen height in px
     * is lesser than or equal to this threshold. The default value is 420.
     *
     * Set to `0` to always show the status bar, or
     * a large value (like `Integer.MAX_VALUE`) to effectively disable hiding.
     */
    @Px
    var landscapeHeightForStatusBar: Int = 420
        set(value) {
            field = value
            if (isAttachedToWindow) {
                activity?.updateStatusBarVisibility(value)
            }
        }

    /**
     * Interface for providing side margin parameters to [AdaptiveCoordinatorLayout].
     * Can be used to implement custom logic for determining the side margins
     * of child views.
     */
    fun interface SideInsetStrategy {
        /**
         * Returns the horizontal inset, in pixels, to apply on each side of the content.
         *
         * @param context The layout's context.
         * @param parentWidth The width of the parent, in pixels.
         */
        fun getSideInset(context: Context, parentWidth: Int): Int
    }

    private var sideInsetStrategyImpl: SideInsetStrategy = DEFAULT_SIDE_INSET_STRATEGY

    private var sideInsetViews: Set<View>? = null

    private val activity by lazy(LazyThreadSafetyMode.NONE) { context.activity }

    private val floatingWidthChangeListener = OnLayoutChangeListener { view, left, _, right, _, oldLeft, _, oldRight, _ ->
        if (oldRight > oldLeft && right - left != oldRight - oldLeft) {
            // The parent already supplies the resize motion (for example, a drawer
            // spring). Match the new content bounds before draw instead of starting
            // another background spring that trails behind on every frame.
            (view as FloatingGroupLayout).startFloatingItemBackgroundRectAnimation(false)
        }
    }

    /**
     * This function allows you to define custom logic for calculating
     * side insets for the specified [setInsetViews] within this layout.
     *
     * @param sideInsetStrategy The custom [SideInsetStrategy] implementation to use.
     * If null, [DEFAULT_SIDE_INSET_STRATEGY] will be used.
     * @param setInsetViews The set of child [View]s to apply the side margins to.
     */
    fun setSideInsetStrategy(sideInsetStrategy: SideInsetStrategy?, setInsetViews: Set<View>?) {
        restoreWidth(setInsetViews)
        this@AdaptiveCoordinatorLayout.sideInsetViews = setInsetViews
        sideInsetStrategyImpl = sideInsetStrategy ?: DEFAULT_SIDE_INSET_STRATEGY
        // The tracked views may change even when the strategy returns the same inset.
        requestLayout()
    }

    /**
     * This function allows you to define custom logic for calculating
     * side insets for the specified [setInsetView] within this layout.
     *
     * @param sideInsetStrategy The custom [SideInsetStrategy] implementation to use.
     * If null, [DEFAULT_SIDE_INSET_STRATEGY] will be used.
     * @param setInsetView The childView to apply the side margins to.
     */
    inline fun setSideInsetStrategy(sideInsetStrategy: SideInsetStrategy?, setInsetView: View) {
        setSideInsetStrategy(sideInsetStrategy, setOf(setInsetView))
    }

    private fun restoreWidth(childViews: Set<View>?) {
        // Restore widths for any previously tracked views.
        val resetViews = sideInsetViews?.filter { childViews == null || it !in childViews } ?: return
        if (resetViews.isEmpty()) return

        resetViews.forEach { child ->
            child.updateLayoutParamsIf<LayoutParams> {
                val origWidth = child.getTag(R.id.tag_init_width_param) as Int
                val isChanged =  this.width != origWidth
                width = origWidth
                isChanged
            }
        }
        requestLayout()
    }

    override fun addView(child: View, index: Int, params: ViewGroup.LayoutParams) {
        child.setTag(R.id.tag_init_width_param, params.width)
        super.addView(child, index, params)
    }

    override fun onViewAdded(child: View) {
        super.onViewAdded(child)
        if (child is FloatingGroupLayout) {
            child.addOnLayoutChangeListener(floatingWidthChangeListener)
        }
    }

    override fun onViewRemoved(child: View) {
        child.removeOnLayoutChangeListener(floatingWidthChangeListener)
        super.onViewRemoved(child)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        sideInsetViews?.let { views ->
            // During rotation, width still describes the previous layout. Use the
            // incoming constraint and update before CoordinatorLayout or its behaviors
            // measure children, without scheduling another layout from inside measure.
            val parentWidth = MeasureSpec.getSize(widthMeasureSpec)
            val boundedWidth = MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED
            val childWidth = if (boundedWidth) {
                val inset = sideInsetStrategyImpl.getSideInset(context, parentWidth)
                parentWidth - paddingLeft - paddingRight - inset * 2
            } else null
            for (child in views) {
                if (child.parent !== this) continue
                val params = child.layoutParams as LayoutParams
                params.resolveLayoutDirection(child.layoutDirection)
                // An explicit width is not reduced by measureChildWithMargins.
                // Reserve both margins here so anchored children fit inside the parent.
                params.width = childWidth?.let {
                    (it - params.leftMargin - params.rightMargin).coerceAtLeast(0)
                } ?: (child.getTag(R.id.tag_init_width_param) as Int)
            }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        activity?.updateStatusBarVisibility(landscapeHeightForStatusBar)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        activity?.updateStatusBarVisibility(landscapeHeightForStatusBar)
        requestLayout()
    }

    companion object{
        private const val TAG = "ADPCoordinatorLayout"
        private const val CONTEXT_PANE_MAX_WIDTH_DP = 860

        /**
         * Default side inset strategy for adaptive layout.
         *
         * The side inset is calculated based on the screen width:
         * - If screen width < 860dp, 0 per-side.
         * - If screen height >= 860dp, (screen width - 860dp)/2 per-side.
         */
        @JvmField
        val DEFAULT_SIDE_INSET_STRATEGY = SideInsetStrategy { context, parentWidth ->
            val containerWidthDp = parentWidth.pxToDp(context.resources)

            return@SideInsetStrategy if (containerWidthDp >= CONTEXT_PANE_MAX_WIDTH_DP) {
                val margin = (containerWidthDp - CONTEXT_PANE_MAX_WIDTH_DP) / 2
                margin.dpToPx(context.resources)
            } else {
                0
            }
        }

        /** A [SideInsetStrategy] that provides zero side inset. */
        @JvmField
        val ZERO_SIDE_INSET_STRATEGY = SideInsetStrategy { _, _ -> 0 }
    }

}
