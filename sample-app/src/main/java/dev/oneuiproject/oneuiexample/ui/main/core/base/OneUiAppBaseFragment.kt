package dev.oneuiproject.oneuiexample.ui.main.core.base

import android.os.Bundle
import android.view.View
import androidx.annotation.LayoutRes
import androidx.core.widget.NestedScrollView
import androidx.recyclerview.widget.RecyclerView
import dev.oneuiproject.oneui.app.AbsFloatingScrollFragment
import dev.oneuiproject.oneuiexample.debugging.debugFlag_drawAvailableRect
import dev.oneuiproject.oneuiexample.debugging.setDebugDrawAvailRect

abstract class OneUiAppBaseFragment(@LayoutRes layoutResId: Int) :
    AbsFloatingScrollFragment(layoutResId) {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        seslSetPredictiveBackEnabled(true)
    }

    override fun onResume() {
        super.onResume()
        updateDebugFlag()
    }

    override fun rebindFloatingScrollView() {
        super.rebindFloatingScrollView()
        updateDebugFlag()
    }

    private fun updateDebugFlag() {
        if (debugFlag_drawAvailableRect) {
            when (val sv = getScrollingView()) {
                is RecyclerView -> sv.setDebugDrawAvailRect(true)
                is NestedScrollView -> sv.setDebugDrawAvailRect(true)
            }
        }
    }
}