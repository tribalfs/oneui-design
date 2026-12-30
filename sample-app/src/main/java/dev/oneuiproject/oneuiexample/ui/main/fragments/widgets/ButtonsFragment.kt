package dev.oneuiproject.oneuiexample.ui.main.fragments.widgets

import android.os.Bundle
import android.view.View
import androidx.lifecycle.lifecycleScope
import com.sec.sesl.tester.R
import com.sec.sesl.tester.databinding.FragmentButtonsBinding
import dev.oneuiproject.oneui.ktx.hideProgress
import dev.oneuiproject.oneuiexample.ui.main.core.base.OneUiAppBaseFragment
import dev.oneuiproject.oneui.ktx.autoCleared
import dev.oneuiproject.oneui.ktx.setOnClickListenerWithProgress
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

class ButtonsFragment : OneUiAppBaseFragment(R.layout.fragment_buttons) {

    private val binding by autoCleared { FragmentButtonsBinding.bind(requireView()) }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        listOf(binding.fragmentBtn1, binding.fragmentBtn2, binding.fragmentBtn3).forEach {
            it.setOnClickListenerWithProgress(false) { btn, _ ->
                lifecycleScope.launch {
                    delay(5.seconds)
                    btn?.hideProgress()
                }
            }
        }

        listOf(binding.fragmentBtn4, binding.fragmentBtn5, binding.fragmentBtn6, binding.fragmentBtn7).forEach {
            it.setOnClickListenerWithProgress(true) { btn, _ ->
                lifecycleScope.launch {
                    delay(5.seconds)
                    btn?.hideProgress()
                }
            }
        }
    }

    override fun getScrollingView() = binding.nsv

    override fun autoApplyBottomPadding() = true
}
