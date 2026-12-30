package dev.oneuiproject.oneuiexample.ui.main.core.base

import com.google.android.material.oneui.floatingactioncontainer.FloatingBottomLayout
import dev.oneuiproject.oneui.delegates.FloatingScrollDelegate.ToolbarLayoutHost
import dev.oneuiproject.oneui.widget.BottomTabLayout
import dev.oneuiproject.oneui.widget.RoundedTabLayout

interface OneUiAppMainLayoutHost: ToolbarLayoutHost {
    fun getRoundedTabs(): RoundedTabLayout? = null
    fun getBottomTab(): BottomTabLayout? = null
    fun getFabContainer(): FloatingBottomLayout? = null
}
