package dev.oneuiproject.oneuiexample.ui.main.fragments.suggestions

import android.os.Bundle
import android.view.View
import com.sec.sesl.tester.R
import com.sec.sesl.tester.databinding.FragmentSuggestionsBinding
import dev.oneuiproject.oneui.ktx.onProgressChanged
import dev.oneuiproject.oneui.layout.NavDrawerLayout
import dev.oneuiproject.oneuiexample.ui.main.core.base.OneUiAppBaseFragment
import dev.oneuiproject.oneuiexample.ui.main.core.base.OneUiAppMainLayoutHost
import dev.oneuiproject.oneui.ktx.autoCleared
import dev.oneuiproject.oneui.layout.suggestion.ButtonData
import dev.oneuiproject.oneui.layout.suggestion.SuggestAppBarData
import dev.oneuiproject.oneui.layout.suggestion.SuggestionStyle
import dev.oneuiproject.oneuiexample.ui.main.core.util.semToast

class SuggestionsFragment : OneUiAppBaseFragment(R.layout.fragment_suggestions) {

    private val binding by autoCleared { FragmentSuggestionsBinding.bind(requireView()) }
    private lateinit var drawerLayout: NavDrawerLayout

    private var pageCount: Int = 2
    private var currentStyle: SuggestionStyle = SuggestionStyle.SUGGEST_WHITE_CASE

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        drawerLayout = (requireActivity() as OneUiAppMainLayoutHost).getLayout() as NavDrawerLayout

        drawerLayout.setExpanded(expanded = true, animate = false)
        pageCount = binding.seekbarPagesCount.progress
        binding.seekbarValueText.text = pageCount.toString()

        binding.seekbarPagesCount.onProgressChanged { progress ->
            pageCount = progress
            binding.seekbarValueText.text = progress.toString()
            updateAppBarSuggestion()
        }

        binding.styleRadioGroup.setOnCheckedChangeListener { _, checkedId ->
            currentStyle = when (checkedId) {
                R.id.style_suggest_white_case -> SuggestionStyle.SUGGEST_WHITE_CASE
                R.id.style_basic_white_case -> SuggestionStyle.BASIC_WHITE_CASE
                R.id.style_suggest -> SuggestionStyle.SUGGEST
                R.id.style_basic -> SuggestionStyle.BASIC
                else -> SuggestionStyle.SUGGEST_WHITE_CASE
            }
            updateAppBarSuggestion()
        }

        binding.bottomTip.setOnLinkClickListener {
            semToast("More details clicked!")
        }
    }

    override fun onResume() {
        super.onResume()
        updateAppBarSuggestion()
    }

    private fun updateAppBarSuggestion() {
        val appbarData = (1..pageCount).map { index ->
            SuggestAppBarData(
                title = "Suggestion $index",
                buttons = listOf(
                    ButtonData("Option 1") { _, _ -> semToast("Suggestion $index Option 1 clicked!") },
                    ButtonData("Option 2") { _, _ -> semToast("Suggestion $index Option 2 clicked!") }
                ),
                onCloseClick = { _, _ ->
                    semToast("Suggestion $index closed!")
                    drawerLayout.post {
                        val count = drawerLayout.getAppBarSuggestionCount()
                        if (count > 0) {
                            binding.seekbarPagesCount.progress = count
                        }
                    }
                }
            )
        }
        drawerLayout.setAppBarSuggestion(
            appbarData = appbarData,
            lifecycleOwner = viewLifecycleOwner,
            style = currentStyle
        )
    }

    override fun getScrollingView() = binding.nsv

    override fun autoApplyBottomPadding() = true
}
