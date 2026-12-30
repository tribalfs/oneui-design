package dev.oneuiproject.oneui.layout.internal.widget

import android.content.Context
import android.graphics.Color
import android.util.AttributeSet
import android.view.ContextThemeWrapper
import androidx.annotation.DrawableRes
import com.google.android.material.oneui.floatingactioncontainer.FloatingToolbarLayout
import com.google.android.material.oneui.floatingactioncontainer.FloatingToolbarLayout.FloatingToolbarAware
import androidx.appcompat.R as appcompatR

/**
 * Important: This view must be a direct child of [FloatingToolbarLayout].
 */
internal class SemSearchModeToolbar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = appcompatR.attr.toolbarStyle
) : SemToolbar(ContextThemeWrapper(context, androidx.appcompat.R.style.Theme_AppCompat_DayNight), attrs, defStyleAttr) {

    init {
        setBackgroundColor(Color.TRANSPARENT)
        setContentInsetsRelative(0, contentInsetEnd)
    }

    fun setupNavigation(@DrawableRes navButtonIcon: Int, navButtonClickListener: OnClickListener) {
        setNavigationIcon(navButtonIcon)
        setNavigationOnClickListener {
            navButtonClickListener.onClick(it)
        }
    }

    val floatingAware by lazy(LazyThreadSafetyMode.NONE) {
        require(parent is FloatingToolbarLayout) {
            "This view must be a direct child of [FloatingToolbarLayout]."
        }
        FloatingToolbarAware(parent as FloatingToolbarLayout)
    }

}
