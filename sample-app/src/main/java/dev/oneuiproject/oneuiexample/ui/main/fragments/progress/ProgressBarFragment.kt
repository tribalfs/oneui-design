package dev.oneuiproject.oneuiexample.ui.main.fragments.progress

import android.os.Bundle
import android.view.View
import androidx.appcompat.widget.SeslProgressBar
import androidx.lifecycle.Lifecycle
import com.sec.sesl.tester.R
import com.sec.sesl.tester.databinding.FragmentProgressBinding
import dev.oneuiproject.oneuiexample.ui.main.core.base.OneUiAppBaseFragment
import dev.oneuiproject.oneui.ktx.autoCleared
import dev.oneuiproject.oneui.ktx.launchAndRepeatWithViewLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.time.Duration.Companion.milliseconds

class ProgressBarFragment : OneUiAppBaseFragment(R.layout.fragment_progress) {

    private val binding by autoCleared { FragmentProgressBinding.bind(requireView()) }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val progressBars = listOf(
            binding.fragmentProgressbar1,
            binding.fragmentProgressbar2,
            binding.fragmentProgressbar3,
            binding.fragmentProgressbar4,
            binding.fragmentProgressbar5
        )

        progressBars.forEachIndexed { i, item ->
            if (i in 0..3) item.setMode(SeslProgressBar.MODE_GRADIENT_CIRCLE)
            if (i == 4) item.setMode(SeslProgressBar.MODE_GRADIENT_HORIZONTAL)
        }

        launchAndRepeatWithViewLifecycle(Lifecycle.State.RESUMED) {
            var progress = 0
            while (isActive) {
                progressBars.forEach { item ->
                    item.progress = progress
                    if (progress < 100) {
                        progress++
                    } else {
                        progress = 1
                    }
                    delay(50.milliseconds)
                }
            }
        }
    }

    override fun getScrollingView() = binding.root
    override fun autoApplyBottomPadding() = true
}