package dev.oneuiproject.oneuiexample.ui.main.fragments.seekbar

import android.os.Bundle
import android.view.View
import androidx.core.widget.SeslScrollable
import com.sec.sesl.tester.R
import com.sec.sesl.tester.databinding.FragmentSeekbarsBinding
import dev.oneuiproject.oneui.ktx.updateDualColorRange
import dev.oneuiproject.oneuiexample.ui.main.core.base.OneUiAppBaseFragment
import dev.oneuiproject.oneui.ktx.autoCleared

class SeekBarFragment : OneUiAppBaseFragment(R.layout.fragment_seekbars) {
    private val binding by autoCleared { FragmentSeekbarsBinding.bind(requireView()) }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val seekbarSeamless = binding.seekbarLevelSeamless
        seekbarSeamless.setSeamless(true)

        val seekBarOverlap = binding.fragmentSeekbarOverlap
        seekBarOverlap.updateDualColorRange(70)
    }

    override fun getScrollingView(): SeslScrollable = binding.nsv

    override fun autoApplyBottomPadding() = true
}