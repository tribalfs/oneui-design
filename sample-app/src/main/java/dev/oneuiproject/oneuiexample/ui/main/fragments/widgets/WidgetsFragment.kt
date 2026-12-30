package dev.oneuiproject.oneuiexample.ui.main.fragments.widgets

import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.widget.SeslSwitchBar
import androidx.appcompat.widget.SwitchCompat
import androidx.core.view.MenuProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import com.sec.sesl.tester.R
import com.sec.sesl.tester.databinding.FragmentMiscWidgetsBinding
import dev.oneuiproject.oneui.ktx.dpToPx
import dev.oneuiproject.oneui.ktx.isOverflowButtonVisible
import dev.oneuiproject.oneui.ktx.isUpButtonVisible
import dev.oneuiproject.oneui.ktx.seslSetFillHorizontalPaddingEnabled
import dev.oneuiproject.oneui.ktx.setBadge
import dev.oneuiproject.oneui.ktx.setEntries
import dev.oneuiproject.oneui.ktx.setSearchableInfoFrom
import dev.oneuiproject.oneui.ktx.startPopOverActivity
import dev.oneuiproject.oneui.layout.Badge
import dev.oneuiproject.oneui.layout.NavDrawerLayout
import dev.oneuiproject.oneui.utils.DotViewPagerAdapter
import dev.oneuiproject.oneui.utils.DottedViewPagerHelper
import dev.oneuiproject.oneuiexample.ui.about.SampleAboutActivity
import dev.oneuiproject.oneuiexample.ui.main.core.base.OneUiAppBaseFragment
import dev.oneuiproject.oneuiexample.ui.main.core.base.OneUiAppMainLayoutHost
import dev.oneuiproject.oneui.ktx.autoCleared
import dev.oneuiproject.oneuiexample.ui.main.core.util.semToast
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

class WidgetsFragment : OneUiAppBaseFragment(R.layout.fragment_misc_widgets) {

    private val binding by autoCleared { FragmentMiscWidgetsBinding.bind(requireView()) }
    private var drawerLayout: NavDrawerLayout? = null

    private val listener by lazy {
        SeslSwitchBar.OnSwitchChangeListener { _: SwitchCompat?, _: Boolean ->
            binding.switchbar.apply {
                setProgressBarVisible(true)
                postDelayed({ setProgressBarVisible(false) }, 3000)
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        drawerLayout = (requireActivity() as OneUiAppMainLayoutHost).getLayout() as NavDrawerLayout
        requireActivity().addMenuProvider(menuProvider, viewLifecycleOwner, Lifecycle.State.RESUMED)

        binding.fragmentSpinner.apply {
            val entries = listOf("Item 1", "Item 2", "Item 3", "Item 4")
            setEntries(
                entries = entries,
                onSelect = { position, _ ->
                    if (this@WidgetsFragment.isResumed) {
                        position?.let { semToast("${entries[it]} clicked!") }
                    }
                }
            )
        }

        binding.searchview.apply {
            setSearchableInfoFrom(requireActivity())
            isUpButtonVisible = false
            isOverflowButtonVisible = true
            seslSetOnOverflowMenuButtonClickListener { semToast("SearchView more button clicked!") }
        }

        binding.nsv.apply {
            seslSetFillHorizontalPaddingEnabled(true)
            seslSetGoToTopEnabled(true)
        }

        binding.switchbar.addOnSwitchChangeListener(listener)
        binding.viewpager.seslSetSuggestionPaging(true)

        DottedViewPagerHelper(
            lifecycleOwner = viewLifecycleOwner,
            indicator = binding.indicator,
            viewPager2 = binding.viewpager,
            adapter = PageAdapter().apply { setData(pageTitles) }
        )
    }

    private class PageAdapter :
        DotViewPagerAdapter<String, PageAdapter.PageViewHolder>() {

        class PageViewHolder(val textView: TextView) : RecyclerView.ViewHolder(textView)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PageViewHolder {
            val context = parent.context
            val margin = (4 * context.resources.displayMetrics.density).toInt()
            val textView = TextView(context).apply {
                layoutParams = ViewGroup.MarginLayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                ).apply { setMargins(margin, margin, margin, margin) }
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                setTextColor(android.graphics.Color.WHITE)
                clipToOutline = true
            }
            return PageViewHolder(textView)
        }

        override fun onBindViewHolder(holder: PageViewHolder, position: Int) {
            val context = holder.textView.context
            val radius = 25.dpToPx(context.resources).toFloat()
            holder.textView.text = currentList[position]
            holder.textView.background = GradientDrawable().apply {
                cornerRadius = radius
                setColor(pageColors[position % pageColors.size])
            }
        }
    }

    companion object {
        private val pageTitles = listOf("Page 1", "Page 2", "Page 3", "Page 4")
        private val pageColors = listOf(
            0xFF4E87E8.toInt(),
            0xFF3FA878.toInt(),
            0xFFE8964E.toInt(),
            0xFF9A6FE0.toInt()
        )
    }

    private val menuProvider = object : MenuProvider {
        override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
            menuInflater.inflate(R.menu.menu_widgets, menu)
            val menuItemInfo = menu.findItem(R.id.menu_widgets_info)
            lifecycleScope.launch {
                delay(2.seconds)
                menuItemInfo.setBadge(Badge.NUMERIC(5))
                delay(2.seconds)
                menuItemInfo.setBadge(Badge.DOT)
            }
        }

        override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
            when(menuItem.itemId){
                R.id.menu_widgets_info -> {
                    requireActivity().startPopOverActivity(
                        Intent(requireActivity(), SampleAboutActivity::class.java))
                    return true
                }
            }
            return false
        }
    }

    override fun getScrollingView() = binding.nsv

    override fun autoApplyBottomPadding() = true
}




