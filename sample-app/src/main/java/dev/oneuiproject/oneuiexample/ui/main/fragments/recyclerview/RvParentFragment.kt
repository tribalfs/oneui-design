package dev.oneuiproject.oneuiexample.ui.main.fragments.recyclerview

import android.os.Bundle
import android.view.View
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.viewpager2.adapter.FragmentStateAdapter
import com.sec.sesl.tester.R
import com.sec.sesl.tester.databinding.FragmentRecyclerBinding
import dev.oneuiproject.oneui.ktx.blockHoverScroll
import dev.oneuiproject.oneui.ktx.disablePenSelection
import dev.oneuiproject.oneui.ktx.disableSeslRecoil
import dev.oneuiproject.oneui.ktx.setBadge
import dev.oneuiproject.oneui.layout.Badge
import dev.oneuiproject.oneui.utils.TabPagerMediator
import dev.oneuiproject.oneuiexample.ui.main.core.base.OneUiAppBaseFragment
import dev.oneuiproject.oneuiexample.ui.main.core.base.OneUiAppMainLayoutHost
import dev.oneuiproject.oneui.ktx.autoCleared
import dev.oneuiproject.oneui.ktx.launchAndRepeatWithViewLifecycle
import dev.oneuiproject.oneuiexample.ui.main.fragments.recyclerview.apps.AppPickerFragment
import dev.oneuiproject.oneuiexample.ui.main.fragments.recyclerview.stargazers.StargazersFragment
import dev.oneuiproject.oneuiexample.ui.main.fragments.recyclerview.icons.IconsFragment
import kotlinx.coroutines.flow.collectLatest

class RvParentFragment : OneUiAppBaseFragment(R.layout.fragment_recycler) {
    private val binding by autoCleared { FragmentRecyclerBinding.bind(requireView()) }
    private val viewModel by viewModels<RvParentViewModel>()
    private var tabPagerMediator: TabPagerMediator? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        initTabbedViewPager()
        val titles = listOf("Icons", "Stargazers", "Apps")
        val host = requireActivity() as OneUiAppMainLayoutHost
        host.getRoundedTabs()?.let { tabs ->
            tabPagerMediator = TabPagerMediator(viewLifecycleOwner, tabs, binding.vp2) { tab, position ->
                tab.text = titles[position]
            }.synchronizeAppBar(host.getLayout(), childFragmentManager, viewModel.savedStateHandle)
            tabs.setBadge(3, Badge.DOT)
        }
        launchAndRepeatWithViewLifecycle {
            viewModel.isTabLayoutEnabledStateFlow
                .collectLatest {
                    tabPagerMediator?.setInteractionEnabled(it, false)
                }
        }
    }

    private fun initTabbedViewPager() {
        binding.vp2.apply {
            adapter = ViewPagerAdapter(this@RvParentFragment)
            //seslSetSuggestionPaging(true)
            disablePenSelection()
            blockHoverScroll()
            disableSeslRecoil()
        }

        //Conflicts with recyclerview's swipe item animator and
        //horizontal scrolling contents in pages
        binding.vp2.isUserInputEnabled = false
    }

    private class ViewPagerAdapter(fm: Fragment) : FragmentStateAdapter(fm) {
        override fun createFragment(position: Int): Fragment {
            return when (position) {
                0 -> IconsFragment()
                1 -> StargazersFragment()
                2 -> AppPickerFragment()
                else -> throw IllegalArgumentException("Invalid position")
            }
        }

        override fun getItemId(position: Int): Long {
            return position.toLong()
        }

        override fun getItemCount() = 3
    }

    //Child fragments will provide
    override fun getScrollingView() = null

    override fun onStart() {
        super.onStart()
        (requireActivity() as OneUiAppMainLayoutHost).apply{
            val tabs = getRoundedTabs() ?: return
            tabs.isVisible = true
        }
    }

    override fun onStop() {
        super.onStop()
        (requireActivity() as OneUiAppMainLayoutHost).apply{
            getRoundedTabs()?.isVisible = false
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        tabPagerMediator = null
    }
}
