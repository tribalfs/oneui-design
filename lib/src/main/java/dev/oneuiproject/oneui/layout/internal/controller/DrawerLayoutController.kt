package dev.oneuiproject.oneui.layout.internal.controller

import android.view.View
import android.view.ViewGroup
import androidx.annotation.Dimension
import androidx.annotation.Px
import androidx.annotation.RestrictTo
import androidx.core.view.WindowInsetsCompat
import dev.oneuiproject.oneui.layout.DrawerLayout
import dev.oneuiproject.oneui.layout.DrawerLayout.DrawerState
import dev.oneuiproject.oneui.layout.DrawerLayout.DrawerWidthStrategy
import dev.oneuiproject.oneui.layout.internal.backapi.BackHandlerDrawerLayoutImpl

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal interface DrawerLayoutController{
    fun applyWindowInsets(insets: WindowInsetsCompat)
    fun open(animate: Boolean = true)
    fun close(animate: Boolean = true)
    fun setDrawerCornerRadius(@Dimension dp: Float)
    fun setDrawerCornerRadius(@Px px: Int)
    fun setCustomHeader(headerView: View, params: ViewGroup.LayoutParams)
    fun addDrawerContent(child: View, params: ViewGroup.LayoutParams)
    fun setOnDrawerStateChangedListener(listener: ((DrawerState)-> Unit)?)
    fun getDrawerPane(): View
    fun getContentPane(): View
    var isLocked: Boolean
    val isDrawerOpen: Boolean
    val isDrawerOpenOrIsOpening: Boolean
    fun getDrawerSlideOffset(): Float
    fun getOrCreateBackHandler(drawerLayout: DrawerLayout): BackHandlerDrawerLayoutImpl<DrawerLayout>
    /**
     * Sets a custom [DrawerWidthStrategy] to determine the drawer's width.
     *
     * @param drawerWidthStrategy The provider to use for calculating drawer width.
     */
    fun setDrawerWidthStrategy(drawerWidthStrategy: DrawerWidthStrategy)
}