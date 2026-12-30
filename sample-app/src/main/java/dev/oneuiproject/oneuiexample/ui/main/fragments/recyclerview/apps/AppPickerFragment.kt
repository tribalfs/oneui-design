package dev.oneuiproject.oneuiexample.ui.main.fragments.recyclerview.apps

import android.os.Bundle
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.SearchView
import androidx.core.view.MenuProvider
import androidx.core.view.isVisible
import androidx.core.view.updatePaddingRelative
import androidx.core.widget.SeslScrollable
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.picker.di.AppPickerContext
import androidx.picker.model.AppInfo
import androidx.picker.model.AppInfoData
import androidx.picker.model.viewdata.AllAppsViewData
import androidx.picker.widget.AppPickerState.OnStateChangeListener
import androidx.picker.widget.SeslAppPickerGridView
import androidx.picker.widget.SeslAppPickerView
import androidx.picker.widget.SeslAppPickerView.Companion.ORDER_ASCENDING
import com.sec.sesl.tester.R
import com.sec.sesl.tester.databinding.FragmentApppickerBinding
import dagger.hilt.android.AndroidEntryPoint
import dev.oneuiproject.oneui.ktx.dpToPx
import dev.oneuiproject.oneui.ktx.setSearchableInfoFrom
import dev.oneuiproject.oneui.layout.DrawerLayout
import dev.oneuiproject.oneui.layout.ToolbarLayout
import dev.oneuiproject.oneuiexample.ui.main.core.base.OneUiAppBaseFragment
import dev.oneuiproject.oneuiexample.ui.main.core.base.OneUiAppMainLayoutHost
import dev.oneuiproject.oneui.ktx.autoCleared
import dev.oneuiproject.oneui.ktx.getRoundedCornerColor
import dev.oneuiproject.oneuiexample.ui.main.MainViewModel
import dev.oneuiproject.oneui.ktx.launchAndRepeatWithViewLifecycle
import dev.oneuiproject.oneuiexample.ui.main.core.util.semToast
import dev.oneuiproject.oneuiexample.ui.main.fragments.recyclerview.RvParentViewModel
import dev.oneuiproject.oneuiexample.ui.main.fragments.recyclerview.apps.model.ListTypes
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@AndroidEntryPoint
class AppPickerFragment : OneUiAppBaseFragment(R.layout.fragment_apppicker) {

    private val binding by autoCleared { FragmentApppickerBinding.bind(requireView()) }
    private lateinit var drawerLayout: DrawerLayout
    private val activityViewModel by activityViewModels<MainViewModel>()
    private val parentViewModel by viewModels<RvParentViewModel>({ requireParentFragment() })
    private val viewModel by viewModels<AppPickerViewModel>()
    private var currentPicker: SeslAppPickerView? = null
    private val packageManagerHelper by lazy { AppPickerContext(requireContext()).packageManagerHelper }

    private val searchModeListener = object: ToolbarLayout.SearchModeListener {
        override fun onSearchModeToggle(
            searchView: SearchView,
            isActive: Boolean
        ) {
            if (isActive) {
                searchView.queryHint = "Search app"
                searchView.setSearchableInfoFrom(requireActivity())
                parentViewModel.isTabLayoutEnabled = false
            } else {
                applyFilter("")
                parentViewModel.isTabLayoutEnabled = true
            }
        }

        override fun onQueryTextSubmit(query: String?): Boolean {
            applyFilter(query ?: "")
            return true
        }

        override fun onQueryTextChange(newText: String?): Boolean {
            applyFilter(newText ?: "")
            return true
        }
    }
    
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        @Suppress("UNCHECKED_CAST")
        drawerLayout = (requireActivity() as OneUiAppMainLayoutHost).getLayout() as DrawerLayout
        requireActivity().addMenuProvider(menuProvider, viewLifecycleOwner, Lifecycle.State.RESUMED)
        binding.appPickerSelectLayout.appPickerStateView.apply {
            clipToPadding = false
            updatePaddingRelative(top = 46.dpToPx(resources))
            setBackgroundColor(requireContext().getRoundedCornerColor())
        }
        binding.appPickerView.seslHideTopFadingEdge(true)
        binding.appPickerGridView.seslHideTopFadingEdge(true)
        observeUiState()
    }

    private fun observeUiState() {
        launchAndRepeatWithViewLifecycle {
            launch {
                viewModel.uiState.collectLatest { state ->
                    showProgressBar(state.isLoading)
                    if (state.isLoading) return@collectLatest

                    binding.appPickerSelectLayout.isVisible = state.isSelectLayout
                    binding.simpleAppPickerFrame.isVisible = !state.isSelectLayout

                    if (state.isSelectLayout) {
                        configureSelectLayout()
                        binding.appPickerSelectLayout.submitList(state.appList)
                    } else {
                        currentPicker = when (state.listType) {
                            ListTypes.TYPE_GRID,
                            ListTypes.TYPE_GRID_CHECKBOX -> binding.appPickerGridView.also {
                                it.isVisible = true
                                binding.appPickerView.isVisible = false
                            }

                            else -> binding.appPickerView.also {
                                it.isVisible = true
                                binding.appPickerGridView.isVisible = false
                            }
                        }
                        configureAppPicker(currentPicker!!)
                        currentPicker!!.submitList(state.appList)
                        updateAppPickerVisibility(state.appList.isNotEmpty())
                    }

                    rebindFloatingScrollView()
                }
            }

            launch {
                activityViewModel.isDrawerMode.collectLatest {
                    binding.appPickerSelectLayout.setBottomSearchVisible(!it)
                }
            }
        }
    }

    private fun configureAppPicker(appPicker: SeslAppPickerView) {
        if (appPicker.getTag(R.id.tag_app_picker_configured) == true) return
        appPicker.setTag(R.id.tag_app_picker_configured, true)

        appPicker.apply {
            appListOrder = ORDER_ASCENDING
            seslSetFillHorizontalPaddingEnabled(true)
            seslSetIndexTipEnabled(true, 40.dpToPx(resources))

            setOnItemClickEventListener { _, appInfo ->
                semToast("${packageManagerHelper.getAppLabel(appInfo)} clicked!")
                if (appPicker is SeslAppPickerGridView){
                    setState(appInfo, !getState(appInfo))
                    true
                } else {
                    false
                }
            }

            setOnItemActionClickEventListener { _, appInfo ->
                semToast("${packageManagerHelper.getAppLabel(appInfo)} action clicked!")
                true
            }

            setOnStateChangeListener(
                object : OnStateChangeListener {
                    override fun onStateAllChanged(isAllSelected: Boolean) {
                        setStateAll(isAllSelected)
                    }

                    override fun onStateChanged(
                        appInfo: AppInfo,
                        isSelected: Boolean
                    ) {
                        val allItemsSelected = appPicker.appDataList.count { !(it as AppInfoData).selected } == 0
                        (headerFooterAdapter.getItem(0) as? AllAppsViewData)?.selectableItem?.setValueSilence(allItemsSelected)
                    }
                }
            )
        }
    }

    private fun showProgressBar(show: Boolean) {
        binding.apppickerProgress.isVisible = show
    }

    private fun showListTypeDialog() {
        val types = ListTypes.entries
        val typeNames = types.map { getString(it.description) }.toTypedArray()
        val currentTypeIndex = types.indexOf(viewModel.listType).coerceAtLeast(0)

        AlertDialog.Builder(requireContext())
            .setTitle(R.string.list_type)
            .setSingleChoiceItems(typeNames, currentTypeIndex) { dialog, which ->
                val selectedType = types[which]
                if (selectedType != viewModel.listType) {
                    viewModel.listType = selectedType
                }
                dialog.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun applyFilter(query: String) {
        if (viewModel.isSelectLayout) {
            binding.appPickerSelectLayout.setSearchFilter(query)
        } else {
            currentPicker?.setSearchFilter(query) {
                updateAppPickerVisibility(it > 0)
            }
        }
    }

    private fun updateAppPickerVisibility(visible: Boolean) {
        if (viewModel.isSelectLayout) return
        if (visible) {
            binding.nsvNoItem.isVisible = false
            currentPicker?.isVisible = true
        } else {
            binding.nsvNoItem.isVisible = true
            currentPicker?.isVisible = false
        }
    }

    private fun configureSelectLayout() {
        if (binding.appPickerSelectLayout.getTag(R.id.tag_app_picker_configured) != true) {
            binding.appPickerSelectLayout.setTag(R.id.tag_app_picker_configured, true)

            binding.appPickerSelectLayout.apply {
                enableSelectedAppPickerView(true)
                appPickerStateView.appListOrder = ORDER_ASCENDING
            }
        }
    }

    override fun getScrollingView(): SeslScrollable? = if (viewModel.isSelectLayout) {
            binding.appPickerSelectLayout.appPickerStateView
        } else (currentPicker as? SeslScrollable) ?: binding.appPickerView

    private val menuProvider = object : MenuProvider {
        override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
            menuInflater.inflate(R.menu.menu_apppicker, menu)
        }

        override fun onPrepareMenu(menu: Menu) {
            super.onPrepareMenu(menu)
            val isSelectLayout = viewModel.isSelectLayout
            menu.findItem(R.id.menu_apppicker_options).title = if (isSelectLayout) {
                "Select layout"
            } else {
                "Basic layout"
            }
            menu.findItem(R.id.menu_apppicker_list_type).isVisible = !isSelectLayout
        }

        override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
            return when (menuItem.itemId) {

                R.id.menu_apppicker_list_type -> {
                    showListTypeDialog()
                    true
                }

                R.id.menu_apppicker_options -> {
                    viewModel.isSelectLayout = !viewModel.isSelectLayout
                    requireActivity().invalidateOptionsMenu()
                    true
                }
                else -> false
            }
        }
    }

    companion object {
        private const val TAG = "AppPickerFragment"
    }

}
