package dev.oneuiproject.oneui.ktx

import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import com.google.android.material.oneui.floatingdock.FloatingPane
import com.google.android.material.R as materialR
import com.google.android.material.oneui.floatingdock.FloatingPaneLayout
import com.google.android.material.oneui.floatingdock.IFloatingPaneCallback

/**
 * Builder class for constructing an [IFloatingPaneCallback] using Kotlin lambdas.
 */
class FloatingPaneCallbackBuilder {
    private var onModeChanged: ((mode: FloatingPane.FloatingPaneMode) -> Unit)? = null
    private var onStateChanged: ((state: FloatingPane.FloatingPaneState) -> Unit)? = null
    private var onMinimizedChanged: ((mode: FloatingPane.FloatingPaneMode, isMinimized: Boolean) -> Unit)? = null
    private var onVisibilityChanged: ((visibility: Int) -> Unit)? = null
    private var onFloatingMoved: ((left: Int, top: Int) -> Unit)? = null
    private var onLayoutChanged: ((left: Int, top: Int, right: Int, bottom: Int) -> Unit)? = null
    private var onPreInsert: ((rect: Rect) -> Unit)? = null
    private var onInsert: ((rect: Rect) -> Unit)? = null
    private var onResizeAnimate: ((from: Rect, to: Rect, duration: Long) -> Unit)? = null

    /** Sets the action invoked when the pane's [mode][FloatingPane.FloatingPaneMode] changes. */
    fun onModeChanged(action: (mode: FloatingPane.FloatingPaneMode) -> Unit) { onModeChanged = action }

    /** Sets the action invoked when the pane's [state][FloatingPane.FloatingPaneState] changes. */
    fun onStateChanged(action: (state: FloatingPane.FloatingPaneState) -> Unit) { onStateChanged = action }

    /** Sets the action invoked when the pane is minimized or restored. */
    fun onMinimizedChanged(action: (mode: FloatingPane.FloatingPaneMode, isMinimized: Boolean) -> Unit) { onMinimizedChanged = action }

    /** Sets the action invoked when the pane's visibility changes. */
    fun onVisibilityChanged(action: (visibility: Int) -> Unit) { onVisibilityChanged = action }

    /** Sets the action invoked when the floating pane is moved to a new position. */
    fun onFloatingMoved(action: (left: Int, top: Int) -> Unit) { onFloatingMoved = action }

    /** Sets the action invoked when the pane's layout bounds change. */
    fun onLayoutChanged(action: (left: Int, top: Int, right: Int, bottom: Int) -> Unit) { onLayoutChanged = action }

    /** Sets the action invoked before the pane is inserted, with its target bounds. */
    fun onPreInsert(action: (rect: Rect) -> Unit) { onPreInsert = action }

    /** Sets the action invoked when the pane is inserted, with its bounds. */
    fun onInsert(action: (rect: Rect) -> Unit) { onInsert = action }

    /** Sets the action invoked when the pane animates a resize between two bounds. */
    fun onResizeAnimate(action: (from: Rect, to: Rect, duration: Long) -> Unit) { onResizeAnimate = action }

    /** Builds an [IFloatingPaneCallback] that forwards to the actions set on this builder. */
    fun build(): IFloatingPaneCallback = object : IFloatingPaneCallback {
        override fun onModeChanged(newMode: FloatingPane.FloatingPaneMode) {
            onModeChanged?.invoke(newMode)
        }

        override fun onStateChanged(state: FloatingPane.FloatingPaneState) {
            onStateChanged?.invoke(state)
        }

        override fun onMinimizedChanged(mode: FloatingPane.FloatingPaneMode, isMinimized: Boolean) {
            onMinimizedChanged?.invoke(mode, isMinimized)
        }

        override fun onVisibilityChanged(visibility: Int) {
            onVisibilityChanged?.invoke(visibility)
        }

        override fun onFloatingMoved(left: Int, top: Int) {
            onFloatingMoved?.invoke(left, top)
        }

        override fun onLayoutChanged(left: Int, top: Int, right: Int, bottom: Int) {
            onLayoutChanged?.invoke(left, top, right, bottom)
        }

        override fun onPreInsert(rect: Rect) {
            onPreInsert?.invoke(rect)
        }

        override fun onInsert(rect: Rect) {
            onInsert?.invoke(rect)
        }

        override fun onResizeAnimate(from: Rect, to: Rect, duration: Long) {
            onResizeAnimate?.invoke(from, to, duration)
        }
    }
}

/**
 * Adds an [IFloatingPaneCallback] to this [FloatingPaneLayout] configured via a DSL block.
 *
 * @return The created [IFloatingPaneCallback] instance, which can be passed to [FloatingPaneLayout.removeCallback].
 */
inline fun FloatingPaneLayout.addCallback(
    builderAction: FloatingPaneCallbackBuilder.() -> Unit
): IFloatingPaneCallback {
    val callback = FloatingPaneCallbackBuilder().apply(builderAction).build()
    addCallback(callback)
    return callback
}

/**
 * Sets the content view for this [FloatingPaneLayout] by assigning the required
 * [com.google.android.material.R.id.result_layout_content] ID to [view] before adding.
 */
fun FloatingPaneLayout.setContentView(view: View, params: ViewGroup.LayoutParams? = null) {
    view.id = materialR.id.result_layout_content
    if (params != null) {
        addView(view, params)
    } else {
        addView(view)
    }
}

/**
 * Sets the minimize view for this [FloatingPaneLayout] by assigning the required
 * [com.google.android.material.R.id.result_layout_minimize] ID to [view] before adding.
 */
fun FloatingPaneLayout.setCustomMinimizeView(view: View, params: ViewGroup.LayoutParams? = null) {
    view.id = materialR.id.result_layout_minimize
    if (params != null) {
        addView(view, params)
    } else {
        addView(view)
    }
}
