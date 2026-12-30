package dev.oneuiproject.oneuiexample.ui.main.fragments.floatingdock

import android.graphics.Rect
import android.os.Bundle
import android.view.View
import androidx.core.view.isVisible
import com.google.android.material.oneui.floatingdock.FloatingPane.FloatingPaneMode
import com.google.android.material.oneui.floatingdock.IFloatingPaneCallback
import com.sec.sesl.tester.R
import com.sec.sesl.tester.databinding.FragmentFloatingDockBinding
import com.sec.sesl.tester.databinding.ViewFloatingPaneContentBinding
import dev.oneuiproject.oneui.ktx.addCallback
import dev.oneuiproject.oneui.ktx.dpToPx
import dev.oneuiproject.oneui.ktx.setContentView
import dev.oneuiproject.oneui.utils.DeviceLayoutUtil.isTabletLayout
import dev.oneuiproject.oneuiexample.ui.main.core.base.OneUiAppBaseFragment
import dev.oneuiproject.oneui.ktx.autoCleared
import dev.oneuiproject.oneuiexample.ui.main.core.util.semToast

class FloatingDockFragment : OneUiAppBaseFragment(R.layout.fragment_floating_dock) {

    private val binding by autoCleared { FragmentFloatingDockBinding.bind(requireView()) }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val paneBinding = ViewFloatingPaneContentBinding.inflate(layoutInflater, binding.floatingPaneLayout, false)
        binding.floatingPaneLayout.setContentView(paneBinding.root)
        binding.floatingPaneLayout.setMinHeight(FloatingPaneMode.MODE_BOTTOM, 300.dpToPx(resources))
        paneBinding.btnPaneClose.setOnClickListener {
            binding.floatingPaneLayout.hide(true)
            binding.floatingPaneLayout.postDelayed( {
                updateStatusLog()
            }, 500)
        }

        binding.floatingPaneLayout.apply {
            setMinimizeBottomInset(300.dpToPx(resources))
            addCallback {
            onModeChanged {
                updateStatusLog()
                semToast("Dock mode changed")
            }
            onStateChanged { state ->
                updateStatusLog()
            }
            onMinimizedChanged { _, isMinimized ->
                updateStatusLog()
                semToast("Minimized changed: $isMinimized")
            }

            addCallback(object : IFloatingPaneCallback {
                override fun onPreInsert(rect: Rect) {}
                override fun onInsert(rect: Rect) {
                    binding.btnShow.isEnabled = !binding.floatingPaneLayout.isShowing()
                    updateStatusLog()
                }
            })
         }
        }

        binding.btnShow.apply {
            isEnabled = !binding.floatingPaneLayout.isShowing()
            setOnClickListener {
                binding.floatingPaneLayout.show(true)
                isEnabled = false
                updateStatusLog()
            }
        }

        if (isTabletLayout(resources)) {
            paneBinding.allowedModesContainer.isVisible = true
            paneBinding.allowedModesTitle.isVisible = true

            fun updateAllowedModes() {
                var modes: FloatingPaneMode = FloatingPaneMode.MODE_NONE
                if (paneBinding.cbAllowBottom.isChecked) {
                    modes = FloatingPaneMode(modes.type or FloatingPaneMode.MODE_BOTTOM.type)
                }
                if (paneBinding.cbAllowSide.isChecked) {
                    modes = FloatingPaneMode(modes.type or FloatingPaneMode.MODE_SIDE.type)
                }
                if (paneBinding.cbAllowFloating.isChecked) {
                    modes = FloatingPaneMode(modes.type or FloatingPaneMode.MODE_FLOATING.type)
                }
                binding.floatingPaneLayout.setAllowModes(modes)
                semToast("Allowed modes updated ($modes)")
            }

            paneBinding.cbAllowBottom.onCheckedChangedListener = { _, _ -> updateAllowedModes() }
            paneBinding.cbAllowSide.onCheckedChangedListener = { _, _ -> updateAllowedModes() }
            paneBinding.cbAllowFloating.onCheckedChangedListener = { _, _ -> updateAllowedModes() }
        }

        updateStatusLog()
    }

    private fun updateStatusLog() {
        val isShowing = binding.floatingPaneLayout.isShowing()
        val mode = binding.floatingPaneLayout.getPaneMode()
        val isMinimized = binding.floatingPaneLayout.isMinimizeView()
        binding.tvEventLog.text = "Status: ${if (isShowing) "Showing" else "Hidden"}\nMode: $mode\nMinimized: $isMinimized"
    }

    override fun getScrollingView() = binding.dockScrollView

    override fun autoApplyBottomPadding() = true
}
