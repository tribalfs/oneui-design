package dev.oneuiproject.oneuiexample.ui.main.fragments.navi

import android.os.Bundle
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.graphics.toColorInt
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.tabs.TabLayout
import com.sec.sesl.tester.R
import com.sec.sesl.tester.databinding.FragmentNaviBinding
import dagger.hilt.android.AndroidEntryPoint
import dev.oneuiproject.oneui.ktx.addTab
import dev.oneuiproject.oneui.ktx.selectTabAt
import dev.oneuiproject.oneui.utils.showTipPopUp
import dev.oneuiproject.oneui.widget.TipPopup
import dev.oneuiproject.oneuiexample.data.SettingsRepo
import dev.oneuiproject.oneuiexample.ui.main.core.base.OneUiAppBaseFragment
import dev.oneuiproject.oneui.ktx.autoCleared
import dev.oneuiproject.oneui.ktx.launchAndRepeatWithViewLifecycle
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

@AndroidEntryPoint
class NaviFragment : OneUiAppBaseFragment(R.layout.fragment_navi) {
    private val binding by autoCleared { FragmentNaviBinding.bind(requireView()) }
    @Inject lateinit var settingsRepo: SettingsRepo

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.nsv.seslSetGoToTopEnabled(true)
        setupRoundedTabs()
        setupSubTabs(view)
        setupPillarTabs()
        setupKeyboardToggle()
    }

    private fun setupKeyboardToggle() {
        val controller = WindowInsetsControllerCompat(requireActivity().window, binding.root)
        binding.dividerBtns.setOnMenuItemClickListener { item ->
            if (item.itemId == R.id.menu_icons_search) {
                binding.editText.requestFocus()
                controller.show(WindowInsetsCompat.Type.ime())
            } else {
                controller.hide(WindowInsetsCompat.Type.ime())
            }
            true
        }
    }

    private fun setupRoundedTabs() {
        launchAndRepeatWithViewLifecycle {
            settingsRepo.isDrawerModeFlow()
                .collect { isDrawerMode ->
                    binding.roundedTabs.selectTabAt(if (isDrawerMode) 0 else 1)
                }
        }

        binding.roundedTabs.addOnTabSelectedListener(
            object: TabLayout.OnTabSelectedListener {
                override fun onTabSelected(p0: TabLayout.Tab) {
                    lifecycleScope.launch {
                        settingsRepo.setDrawerMode(p0.position == 0)
                    }
                }
                override fun onTabUnselected(p0: TabLayout.Tab?) {}
                override fun onTabReselected(p0: TabLayout.Tab?) {
                }

            })

        showTipPopUp(
            delay = 400.milliseconds,
            getAnchor = { binding.roundedTabs },
            mode = TipPopup.Mode.NORMAL,
            message = "This toggles navigation mode except for tablets.",
            onCreate = {
                setBackgroundColorWithAlpha("#EAB65205".toColorInt())
            }
        )
    }

    private fun setupSubTabs(view: View) {
        binding.tabsSubtab.apply {
            addTab("Subtab 4")
            addTab("Subtab 5")
            addTab("Subtab 6")
            addTab("Subtab 7")
            addTab("Subtab 8")
        }
    }

    private fun setupPillarTabs() {
        binding.pillarTabLayout.apply {
            addTab(null, ContextCompat.getDrawable(requireContext(), R.drawable.ic_clock_alarm_tab))
            addTab(null, ContextCompat.getDrawable(requireContext(), R.drawable.ic_clock_stopwatch_tab))
            addTab(null, ContextCompat.getDrawable(requireContext(), R.drawable.ic_clock_timer_tab))
        }

        binding.pillarTabLayoutText.apply {
            addTab("Tab 1", null)
            addTab("Tab 2", null)
            addTab("Tab 3", null)
        }
    }

    override fun getScrollingView() = binding.nsv

    override fun autoApplyBottomPadding() = true
}
