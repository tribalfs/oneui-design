@file:Suppress("unused", "NOTHING_TO_INLINE")
package dev.oneuiproject.oneui.ktx

import android.graphics.Outline
import android.os.Build
import android.util.Log
import android.view.SemView
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.MarginLayoutParams
import android.view.ViewOutlineProvider
import androidx.annotation.ColorInt
import androidx.appcompat.util.SeslRoundedCorner.ROUNDED_CORNER_NONE
import androidx.appcompat.widget.TooltipCompat
import androidx.core.view.SemBlurCompat
import androidx.core.view.SemBlurCompat.BLUR_MODE_WINDOW
import androidx.core.view.SemBlurCompat.BLUR_UI_HIGH_ULTRA_THICK_DARK
import androidx.core.view.SemBlurCompat.BLUR_UI_HIGH_ULTRA_THICK_LIGHT
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.children
import androidx.core.view.updateLayoutParams
import androidx.reflect.DeviceInfo
import com.google.android.material.shape.MaterialShapeDrawable
import dev.oneuiproject.oneui.design.R
import dev.rikka.tools.refine.Refine
import dev.oneuiproject.oneui.utils.supports3DTransitionFlag
import kotlin.collections.addAll
import androidx.appcompat.R as appcompatR

/**
 * Convenience method to register [View.addOnAttachStateChangeListener]
 *
 * @param onChanged
 * @return [View.OnAttachStateChangeListener] created and registered with this view.
 */
inline fun View.doOnAttachedStateChanged(
    crossinline onChanged: (view: View, isAttached: Boolean) -> Unit
): View.OnAttachStateChangeListener {
    // Remove previously installed listener (if any)
    (getTag(R.id.tag_state_listener_attached) as? View.OnAttachStateChangeListener)?.let { old
        -> removeOnAttachStateChangeListener(old)
    }

    object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(view: View) = onChanged(view, true)
        override fun onViewDetachedFromWindow(view: View) = onChanged(view, false)
    }.also { listener ->
        addOnAttachStateChangeListener(listener)
        setTag(R.id.tag_state_listener_attached, listener)
        return listener
    }
}

/**
 * Checks if the soft keyboard is currently visible on the screen.
 */
val View.isSoftKeyboardShowing: Boolean
    get() = isSoftKeyboardShowing(false)

/**
 * Checks if the soft keyboard is currently visible on the screen.
 * Attempts to ignore floating shortcut bar, which is also reported
 * as WindowInsetsCompat.Type.ime(), by heuristic.
 */
@JvmOverloads
fun View.isSoftKeyboardShowing(
    ignoreFloatingShortcutBar: Boolean,
    windowInsets: WindowInsetsCompat? = null
): Boolean {
    val windowInsets = windowInsets ?: ViewCompat.getRootWindowInsets(this) ?: return false
    if (!windowInsets.isVisible(WindowInsetsCompat.Type.ime())) {
        return false
    }

    if (!ignoreFloatingShortcutBar) {
        return true
    }

    val imeBottom = windowInsets.getInsets(WindowInsetsCompat.Type.ime()).bottom
    val navBottom = windowInsets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
    val imeHeightPx = (imeBottom - navBottom).coerceAtLeast(0)
    val imeHeightDp = imeHeightPx.pxToDp(resources)
    val windowHeight = context.windowHeight
    if (windowHeight <= 0) return false

    val relativeHeight =
        imeHeightPx.toFloat() / windowHeight

    return imeHeightDp >= 150f &&
            relativeHeight >= 0.15f
}


/**
 * Sets a click listener that doesn't allow multiple invocations within a given interval.
 * @param interval The interval in milliseconds.
 * @param action The lambda function to perform.
 */
@JvmOverloads
inline fun <T: View>T.onSingleClick(interval: Long = 600, crossinline action: (T) -> Unit) {
    var lastClickTime = 0L
    setOnClickListener {
        val currentTime = System.currentTimeMillis()
        if (currentTime - lastClickTime > interval) {
            lastClickTime = currentTime
            action(this)
        }
    }
}

/**
 * Sets OneUI style tooltip text to this View.
 */
inline fun View.semSetToolTipText(toolTipText: CharSequence?) {
    TooltipCompat.setTooltipText(this, toolTipText)
}

/**
 * Retrieves the rounded corners of this View.
 *
 * This method is specifically designed for OneUI devices running API level 28 or higher.
 *
 * @return An integer representing the rounded corners of the View.
 *         Returns [ROUNDED_CORNER_NONE] if the method is not applicable or an error occurs.
 * @see SemView.semGetRoundedCorners
 * @see ROUNDED_CORNER_NONE
 */
inline fun View.semGetRoundedCorners(): Int {
    if (Build.VERSION.SDK_INT >= 28 && DeviceInfo.isOneUI()) {
        try {
            return Refine.unsafeCast<SemView>(this).semGetRoundedCorners()
        } catch (e: Throwable){
            Log.e(this::class.simpleName, "semGetRoundedCorners invocation error: ${e.message}")
        }
    } else {
        Log.w(this::class.simpleName, "semGetRoundedCorners method is available only on OneUI with " +
                "api 28 and above"
        )
    }
    return ROUNDED_CORNER_NONE
}

/**
 * Sets the rounded corners of this View.
 *
 * This method only works on OneUI with API level 28 and above.
 *
 * @param corners A bitmask of the corners to round.
 *                See [androidx.appcompat.util.SeslRoundedCorner] for available constants.
 * @param radius The radius of the rounded corners in pixels. If null, the default radius is used.
 * @see androidx.appcompat.util.SeslRoundedCorner
 */
@JvmOverloads
inline fun View.semSetRoundedCorners(corners: Int, radius: Int? = null) {
    if (Build.VERSION.SDK_INT >= 28 && DeviceInfo.isOneUI()) {
        try {
            radius?.let {
                Refine.unsafeCast<SemView>(this).semSetRoundedCorners(corners, it)
            } ?: Refine.unsafeCast<SemView>(this).semSetRoundedCorners(corners)
        } catch (e: Throwable){
            Log.e(this::class.simpleName, "semSetRoundedCorners invocation error: ${e.message}")
        }
    } else {
        Log.w(this::class.simpleName, "semSetRoundedCorners method is available only on OneUI with " +
                "api 28 and above"
        )
    }

}

/**
 * Sets the rounded corner color for the specified corners of this View.
 *
 * This method only works on OneUI devices with API level 28 and above.
 * If called on other devices or lower API levels, a warning will be logged.
 *
 * @param corners An integer representing the corners to apply the color to.
 *                Use constants from `androidx.appcompat.util.SeslRoundedCorner`
 *                (e.g., `SeslRoundedCorner.ROUNDED_CORNER_TOP_LEFT`).
 * @param color The color to set for the rounded corners, as an integer.
 *              Use `@ColorInt` annotation to ensure a valid color is passed.
 */
inline fun View.semSetRoundedCornerColor(
    corners: Int, @ColorInt color: Int
) {
    if (DeviceInfo.isOneUI() && Build.VERSION.SDK_INT >= 28) {
        try {
            return Refine.unsafeCast<SemView>(this).semSetRoundedCornerColor(corners, color)
        } catch (e: Throwable){
            Log.e(this::class.simpleName, "semSetRoundedCornerColor invocation error: ${e.message}")
        }
    } else {
        Log.w(this::class.simpleName, "semSetRoundedCornerColor method is available only on OneUI with " +
                "api 28 and above"
        )
    }
}


/**
 * Traverses up the view hierarchy to find the first ancestor of the specified type.
 *
 * @param T The type of the ancestor to find.
 * @return The first ancestor of type [T], or null if no such ancestor is found.
 */
inline fun <reified T: View> View.findAncestorOfType(): T?{
    var targetParent: T? = null
    var parent = this.parent
    while (parent is ViewGroup) {
        if (parent is T) {
            targetParent = parent
            break
        }
        parent = parent.parent
    }
    return targetParent
}

/**
 * Returns this view, or its first descendant in breadth-first order, that is an instance of [T];
 * null if there is none.
 */
inline fun <reified T : View> View.findViewOfType(): T? {
    if (this is T) return this
    val queue = ArrayDeque<View>()
    queue.add(this)
    while (queue.isNotEmpty()) {
        val view = queue.removeFirst()
        if (view is T) return view
        if (view is ViewGroup) {
            queue.addAll(view.children)
        }
    }
    return null
}

/**
 * Checks if this View is a descendant of the given [parentView].
 *
 * This function traverses up the view hierarchy from the current view and checks if
 * any of its ancestors match the provided [parentView].
 *
 * @param parentView The [ViewGroup] to check if it's an ancestor of this view.
 * @return `true` if this view is a descendant of [parentView], `false` otherwise.
 */
@JvmName("isViewDescendant")
fun View.isDescendantOf(parentView: ViewGroup): Boolean {
    var parent = this.parent
    while (parent is ViewGroup) {
        if (parent == parentView) {
            return true
        }
        parent = parent.parent
    }
    return false
}

/**
 * Sets a click listener that invokes the given action only after the view has been clicked
 * a specific number of times within a specified interval.
 *
 * This is useful for implementing features like "Easter eggs" or developer options that
 * are triggered by multiple rapid clicks.
 *
 * @param clickCount The number of clicks required to trigger the action. Defaults to 7.
 * @param maxClickIntervalMillis The maximum time in milliseconds allowed between consecutive clicks
 * for them to be considered part of the same multi-click sequence. If the time between
 * clicks exceeds this value, the click count resets. Defaults to 1000 milliseconds (1 second).
 * @param action The lambda function to be executed when the required number of clicks is reached
 * within the specified interval.
 */
inline fun View.onMultiClick(clickCount: Int = 7, maxClickIntervalMillis: Long = 1_000, crossinline action: () -> Unit) {
    var currentCount = 0
    val resetCount = Runnable { currentCount = 0 }
    isClickable = true
    setOnClickListener {
        removeCallbacks(resetCount)
        currentCount++
        if (currentCount >= clickCount) {
            currentCount = 0
            action()
            return@setOnClickListener
        }
        postDelayed(resetCount, maxClickIntervalMillis)
    }
}

/**
 * Applies a OneUI-style background blur effect to this View.
 *
 * This effect is typically used for dialogs and other floating windows to blur the content
 * behind them. The function automatically determines the appropriate blur style (light/dark)
 * based on the current theme and applies it.
 *
 * This function will only have an effect on devices that support the necessary blur features.
 *
 * @return `true` if the blur effect was successfully applied, `false` otherwise (e.g., if the
 *         device does not support the feature).
 * @see SemBlurCompat.setBlurEffectPreset
 */
fun View.semSetBackgroundBlurEnabled(): Boolean {
    if (Build.VERSION.SDK_INT >= 35) {
        if (!supports3DTransitionFlag) return false

        val isLightTheme = context.isLightMode()
        val colorCurve: Int = if (isLightTheme) BLUR_UI_HIGH_ULTRA_THICK_LIGHT else BLUR_UI_HIGH_ULTRA_THICK_DARK
        val blurColor: Int = context.getColor(appcompatR.color.sesl_dialog_blur_background_color)
        val blurRadius = context.resources.getDimensionPixelSize(appcompatR.dimen.sesl_dialog_background_corner_radius).toFloat()

        return SemBlurCompat.setBlurEffectPreset(
            this,
            BLUR_MODE_WINDOW,
            colorCurve,
            blurColor,
            blurRadius
        )
    } else {
        return false
    }
}

/**
 * Applies rounded corners to this View.
 *
 * This function handles two cases:
 * 1. If the View's background is a [MaterialShapeDrawable], it updates the shape appearance model
 *    to set the corner radius. This is the preferred method as it respects the existing shape.
 * 2. If the background is not a [MaterialShapeDrawable] (or is null), it sets a custom
 *    [ViewOutlineProvider] to clip the View to a rounded rectangle shape.
 *
 * In both cases, `clipToOutline` is set to `true` to enable the clipping.
 *
 * @param radius The corner radius in pixels.
 * @see semSetRoundedCorners
 */
fun View.setRoundedCorners(radius: Float) {
    (background as? MaterialShapeDrawable)?.let { shapeDrawable ->
        shapeDrawable.shapeAppearanceModel = shapeDrawable.shapeAppearanceModel
            .toBuilder()
            .setAllCornerSizes(radius)
            .build()
        this.outlineProvider = ViewOutlineProvider.BACKGROUND
        this.clipToOutline = true
    } ?: run {
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                val width = view.width
                val height = view.height
                // Ensure width and height are positive
                if (width > 0 && height > 0) {
                    outline.setRoundRect(0, 0, view.width, view.height, radius)
                } else {
                    outline.setEmpty()
                }
            }
        }
        clipToOutline = true
    }
}

/**
 * Updates only the specified relative margins of this View, leaving unrequested axes intact.
 *
 * Passing null for an axis means "don't touch it" - the setter is never invoked for that side.
 *
 * No-op if [layoutParams] are not [MarginLayoutParams], or if all requested values already
 * match the current margins.
 *
 * @param start The start margin in pixels, or null to leave unchanged.
 * @param top The top margin in pixels, or null to leave unchanged.
 * @param end The end margin in pixels, or null to leave unchanged.
 * @param bottom The bottom margin in pixels, or null to leave unchanged.
 */
@JvmOverloads
inline fun View.updateMarginsRelative(
    start: Int? = null,
    top: Int? = null,
    end: Int? = null,
    bottom: Int? = null
) {
    val lp = (layoutParams as? MarginLayoutParams) ?: return
    if ((start == null || start == lp.marginStart)
        && (top == null || top == lp.topMargin)
        && (end == null || end == lp.marginEnd)
        && (bottom == null || bottom == lp.bottomMargin)) return

    updateLayoutParams<MarginLayoutParams> {
        if (start != null) marginStart = start
        if (top != null) topMargin = top
        if (end != null) marginEnd = end
        if (bottom != null) bottomMargin = bottom
    }
}


/**
 * Executes [block] with a typed version of the View's layoutParams and reassigns the layoutParams
 * with the updated version if the block return's true.
 *
 * @throws NullPointerException If no `LayoutParams` is set on the view.
 * @throws ClassCastException If the `LayoutParams` type is not `T` or a subtype of `T`.
 * @see View.getLayoutParams
 * @see View.setLayoutParams
 */
@JvmName("updateLayoutParamsTyped")
inline fun <reified T : ViewGroup.LayoutParams> View.updateLayoutParamsIf(
    block: T.() -> Boolean
) {
    val params = layoutParams as T
    if (!block(params)) return
    layoutParams = params
}