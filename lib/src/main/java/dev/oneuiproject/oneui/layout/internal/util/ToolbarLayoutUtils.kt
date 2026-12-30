@file:Suppress("NOTHING_TO_INLINE")

package dev.oneuiproject.oneui.layout.internal.util

import android.app.Activity
import android.content.res.Configuration.ORIENTATION_LANDSCAPE
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.ViewStub
import android.view.WindowInsets.Type
import android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
import android.view.WindowManager.LayoutParams.FLAG_ALLOW_LOCK_WHILE_SCREEN_ON
import android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN
import androidx.annotation.RequiresApi
import androidx.annotation.RestrictTo
import androidx.core.view.isVisible
import com.google.android.material.oneui.floatingactioncontainer.FloatingAware
import com.google.android.material.oneui.floatingactioncontainer.FloatingGroupLayout
import com.google.android.material.oneui.floatingactioncontainer.FloatingTopLayout
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.ktx.findAncestorOfType
import dev.oneuiproject.oneui.ktx.isDescendantOf
import dev.oneuiproject.oneui.ktx.semAddExtensionFlags
import dev.oneuiproject.oneui.ktx.semClearExtensionFlags
import dev.oneuiproject.oneui.layout.ToolbarLayout
import dev.oneuiproject.oneui.utils.DeviceLayoutUtil.isScreenWidthLarge
import dev.oneuiproject.oneui.utils.DeviceLayoutUtil.isTabletBuildOrIsDeskTopMode
import android.view.SemWindowManager.LayoutParams.SEM_EXTENSION_FLAG_RESIZE_FULLSCREEN_WINDOW_ON_SOFT_INPUT as FLAG_RESIZE_FULLSCREEN_WINDOW_ON_SOFT_INPUT

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal object ToolbarLayoutUtils {

    inline fun Activity.updateStatusBarVisibility(landscapeHeightForStatusBar: Int) {
        if (isTabletBuildOrIsDeskTopMode(this)) return
        if (Build.VERSION.SDK_INT >= 30){
            updateStatusBarVisibilityApi30(landscapeHeightForStatusBar)
        }else {
            updateStatusBarVisibilityApi21(landscapeHeightForStatusBar)
        }
    }

    @RequiresApi(30)
    private fun Activity.updateStatusBarVisibilityApi30(landscapeHeightForStatusBar: Int) {
        val orientation = resources.configuration.orientation
        if (orientation == ORIENTATION_LANDSCAPE) {
            if (isInMultiWindowMode || isScreenWidthLarge(this, landscapeHeightForStatusBar)) {
                window.insetsController?.show(Type.statusBars())
                window.clearFlags(FLAG_ALLOW_LOCK_WHILE_SCREEN_ON)
            } else {
                window.insetsController?.apply {
                    hide(Type.statusBars())
                    systemBarsBehavior =  BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                }
            }
            window.semAddExtensionFlags(FLAG_RESIZE_FULLSCREEN_WINDOW_ON_SOFT_INPUT)
        } else {
            window.insetsController?.show(Type.statusBars())
            window.clearFlags(FLAG_ALLOW_LOCK_WHILE_SCREEN_ON)
            window.semClearExtensionFlags(FLAG_RESIZE_FULLSCREEN_WINDOW_ON_SOFT_INPUT)
        }
    }

    @Suppress("DEPRECATION")
    private fun Activity.updateStatusBarVisibilityApi21(statusBarVisibilityThreshold: Int) {
        val orientation = resources.configuration.orientation
        if (orientation == ORIENTATION_LANDSCAPE) {
            if (isInMultiWindowMode || isScreenWidthLarge(this, statusBarVisibilityThreshold)) {
                window.clearFlags(FLAG_FULLSCREEN or FLAG_ALLOW_LOCK_WHILE_SCREEN_ON)
            } else {
                window.addFlags(FLAG_FULLSCREEN)
            }
            window.semAddExtensionFlags(FLAG_RESIZE_FULLSCREEN_WINDOW_ON_SOFT_INPUT)
        } else {
            window.clearFlags(FLAG_FULLSCREEN or FLAG_ALLOW_LOCK_WHILE_SCREEN_ON)
            window.semClearExtensionFlags(FLAG_RESIZE_FULLSCREEN_WINDOW_ON_SOFT_INPUT)
        }
    }

    internal data class InternalLayoutInfo(
        val isInsideTBLMainContainer: Boolean,
        val tblParent: ToolbarLayout? = null
    )

    internal fun View.getLayoutLocationInfo(): InternalLayoutInfo{
        return findAncestorOfType<ToolbarLayout>()?.let {
            InternalLayoutInfo(this.isDescendantOf(it.mainContainer), it)
        } ?: InternalLayoutInfo(false)
    }

    fun FloatingGroupLayout.hasVisibleChild(evaluateSubchildren: Boolean): Boolean =
        hasVisibleDescendant(evaluateSubchildren)

    // Runs on every pre-draw; walk the children in place instead of queueing them.
    private fun ViewGroup.hasVisibleDescendant(evaluateSubchildren: Boolean): Boolean {
        for (index in 0 until childCount) {
            val view = getChildAt(index)
            if (view is ViewStub || view is FloatingGroupLayout.SeslProjectionView || !view.isVisible) continue
            if (view !is ViewGroup || !evaluateSubchildren) return true
            if (view.hasVisibleDescendant(true)) return true
        }
        return false
    }

    fun FloatingGroupLayout.setEnableFloatingItemBackground(show: Boolean) {
        if (isInEditMode && this is FloatingTopLayout) {
            // Keep app-bar layout and state callbacks from overriding preview visibility.
            enableToolbarItemBackgroundTransition(false)
        }
        if (!show && getTag(R.id.tag_floating_elevation_padding_set) != true) {
            // Force top and bottom padding for layout consistency
            // whether floating background is enabled or not
            setPaddingForElevation()
            setTag(R.id.tag_floating_elevation_padding_set, true)
        }
        if (show == isShowingFloatingItemBackground() && showBackgroundAtFirst == show) return
        showBackgroundAtFirst = show
        // Layout preview must render the requested state without waiting for animation frames.
        showFloatingItemBackground(show, animate = !isInEditMode)
    }


    internal fun FloatingGroupLayout.setCustomFloatingAwareIfNone(floatingAware: FloatingAware) {
        if (getTag(R.id.tag_custom_floating_aware_set) !is FloatingAware) {
            setTag(R.id.tag_custom_floating_aware_set, floatingAware)
            this.floatingAware = floatingAware
            startFloatingItemBackgroundRectAnimation(animate = false)
        }
    }

    internal fun FloatingGroupLayout.reapplyCustomFloatingAware() {
        (getTag(R.id.tag_custom_floating_aware_set) as? FloatingAware)?.let {
            this.floatingAware = it
            startFloatingItemBackgroundRectAnimation(animate = false)
        }
    }

    internal fun FloatingGroupLayout.hasCustomFloatingAware(): Boolean =
        getTag(R.id.tag_custom_floating_aware_set) is FloatingAware

}
