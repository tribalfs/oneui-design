package dev.oneuiproject.oneuiexample.ui.main.fragments.recyclerview.stargazers

import android.content.Intent
import android.content.res.Configuration
import android.graphics.drawable.Animatable
import android.os.Bundle
import android.util.LayoutDirection
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.SearchView
import androidx.core.graphics.toColorInt
import androidx.core.view.MenuProvider
import androidx.core.view.isVisible
import androidx.core.widget.SeslScrollable
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.picker.helper.getRoundedCornerColor
import androidx.recyclerview.widget.ItemTouchHelper.END
import androidx.recyclerview.widget.ItemTouchHelper.START
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.snackbar.Snackbar
import com.sec.sesl.tester.R
import com.sec.sesl.tester.databinding.FragmentStargazersBinding
import com.sec.sesl.tester.databinding.ViewStargazersOptionsDialogBinding
import dagger.hilt.android.AndroidEntryPoint
import dev.oneuiproject.oneui.dialog.ProgressDialog
import dev.oneuiproject.oneui.dialog.ProgressDialog.ProgressStyle
import dev.oneuiproject.oneui.ktx.dpToPx
import dev.oneuiproject.oneui.ktx.setBadge
import dev.oneuiproject.oneui.layout.Badge
import dev.oneuiproject.oneui.layout.NavDrawerLayout
import dev.oneuiproject.oneui.layout.ToolbarLayout
import dev.oneuiproject.oneui.layout.ToolbarLayout.SearchModeOnBackBehavior
import dev.oneuiproject.oneui.layout.ToolbarLayout.SearchModeOnBackBehavior.CLEAR_DISMISS
import dev.oneuiproject.oneui.layout.startActionMode
import dev.oneuiproject.oneui.recyclerview.ktx.configureItemSwipeAnimator
import dev.oneuiproject.oneui.recyclerview.ktx.enableCoreSeslFeatures
import dev.oneuiproject.oneui.recyclerview.ktx.hideSoftInputOnScroll
import dev.oneuiproject.oneui.utils.ItemDecorRule
import dev.oneuiproject.oneui.utils.SemItemDecoration
import dev.oneuiproject.oneui.utils.showTipPopUp
import dev.oneuiproject.oneui.widget.TipPopup
import dev.oneuiproject.oneuiexample.data.stargazers.model.ActionModeSearch
import dev.oneuiproject.oneuiexample.data.stargazers.model.FetchState
import dev.oneuiproject.oneuiexample.ui.main.MainViewModel
import dev.oneuiproject.oneuiexample.ui.main.core.base.OneUiAppBaseFragment
import dev.oneuiproject.oneuiexample.ui.main.core.base.OneUiAppMainLayoutHost
import dev.oneuiproject.oneui.ktx.autoCleared
import dev.oneuiproject.oneui.ktx.findViewOfType
import dev.oneuiproject.oneui.ktx.setSearchableInfoFrom
import dev.oneuiproject.oneui.ktx.updateMarginsRelative
import dev.oneuiproject.oneui.ktx.launchAndRepeatWithViewLifecycle
import dev.oneuiproject.oneuiexample.ui.main.core.util.suggestiveSnackBar
import dev.oneuiproject.oneuiexample.ui.main.fragments.recyclerview.RvParentViewModel
import dev.oneuiproject.oneuiexample.ui.main.fragments.recyclerview.stargazers.StargazerProfileActivity.Companion.KEY_STARGAZER
import dev.oneuiproject.oneuiexample.ui.main.fragments.recyclerview.stargazers.adapter.StargazersAdapter
import dev.oneuiproject.oneuiexample.ui.main.fragments.recyclerview.stargazers.model.StargazersListItemUiModel.StargazerItem
import dev.oneuiproject.oneuiexample.ui.main.fragments.recyclerview.stargazers.util.startAnimation
import dev.oneuiproject.oneuiexample.ui.main.fragments.recyclerview.stargazers.util.stopAnimation
import dev.oneuiproject.oneuiexample.ui.main.fragments.recyclerview.stargazers.util.toSearchOnActionMode
import dev.oneuiproject.oneuiexample.ui.main.fragments.recyclerview.stargazers.util.updateIndexer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import dev.oneuiproject.oneui.R as iconsLibR

@AndroidEntryPoint
class StargazersFragment : OneUiAppBaseFragment(R.layout.fragment_stargazers) {

    private val binding by autoCleared { FragmentStargazersBinding.bind(requireView()) }
    private val viewModel: StargazersViewModel by viewModels()
    private val parentViewModel by viewModels<RvParentViewModel>({ requireParentFragment() })
    private lateinit var drawerLayout: NavDrawerLayout
    private val mainViewModel by activityViewModels<MainViewModel>()

    private val stargazersAdapter: StargazersAdapter by lazy {
        StargazersAdapter(
            onAllSelectorStateChanged = { viewModel.allSelectorStateFlow.value = it },
            onBlockActionMode = ::launchActionMode
        )
    }
    private var rvTipView: TipPopup? = null
    private var fabTipPopup: TipPopup? = null
    private var lastStateReceived: FetchState? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        drawerLayout = (requireActivity() as OneUiAppMainLayoutHost).getLayout() as NavDrawerLayout
        requireActivity().addMenuProvider(menuProvider, viewLifecycleOwner, Lifecycle.State.RESUMED)

        setupRecyclerView()
        configureSwipeRefresh()
        configureItemSwipeAnimator()
        observeUIState()

        if (viewModel.isSearchMode) drawerLayout.launchSearchMode(CLEAR_DISMISS)
        if (viewModel.isActionMode) {
            launchActionMode(viewModel.initialSelectedIds)
            viewModel.initialSelectedIds = null //not anymore needed
        }

        showTipPopUp(
            message = "Swipe left to call, swipe right to message.",
            delay = 1.seconds,
            getAnchor = { binding.recyclerView.layoutManager!!.findViewByPosition(2) },
            onCreate = {
                rvTipView = this
                setAction("Close") { }
            }
        )
        super.onViewCreated(view, savedInstanceState)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        rvTipView?.update()
        fabTipPopup?.update()
    }

    override fun onResume() {
        super.onResume()
        drawerLayout.showHomeSearchView(searchModeListener, searchViewStyle = searchViewStyle)
        (requireActivity() as OneUiAppMainLayoutHost).getFabContainer()?.apply {
            isVisible = true
            // actual fab
            findViewOfType<FloatingActionButton>()?.setOnClickListener {
                showTipPopUp(
                    message = "Star these github repositories: " +
                            "\n• OneUI Design lib" +
                            "\n• sesl-androidx " +
                            "\n• sesl-material.",
                    getAnchor = { it },
                    expanded = true,
                    mode = TipPopup.Mode.NORMAL,
                    dismissOnStop = false
                ) {
                    fabTipPopup = this
                    setBackgroundColorWithAlpha("#EAB65205".toColorInt())
                }
            }
        }
    }

    override fun onPause() {
        drawerLayout.hideHomeSearchView()
        (requireActivity() as OneUiAppMainLayoutHost).getFabContainer()?.apply {
            isVisible = false
            findViewOfType<FloatingActionButton>()?.setOnClickListener(null)
        }
        super.onPause()
    }


    override fun onDestroyView() {
        super.onDestroyView()
        stargazersAdapter.getSelectedIds().let {
            if (it.isNotEmpty()) {
                viewModel.initialSelectedIds = it
            }
        }
    }

    private fun setupRecyclerView() {
        binding.recyclerView.apply rv@{
            setLayoutManager(LinearLayoutManager(requireContext()))
            setAdapter(stargazersAdapter.also { it.setupOnClickListeners() })
            addItemDecoration(
                SemItemDecoration(
                    requireContext(),
                    dividerRule = ItemDecorRule.SELECTED {
                        it.itemViewType == StargazerItem.VIEW_TYPE
                    },
                    subHeaderRule = ItemDecorRule.SELECTED {
                        it.itemViewType != StargazerItem.VIEW_TYPE
                    }
                ).apply { setDividerInsetStart(78.dpToPx(resources)) }
            )
            setItemAnimator(null)
            enableCoreSeslFeatures(
                fastScrollerEnabled = false,
                indexTipTopPadding = 70.dpToPx(resources)
            )
            stargazersAdapter.configureWith(this)
            binding.indexscrollView.attachToRecyclerView(this@rv)
            hideSoftInputOnScroll()
        }
    }


    private fun configureSwipeRefresh() {
        binding.swiperefreshView.apply {
            setOnRefreshListener {
                viewModel.refreshStargazers()
                viewLifecycleOwner.lifecycleScope.launch {
                    delay(SWITCH_TO_MENU_LOADING_DELAY.milliseconds)
                    isRefreshing = false
                    //We are switching to less intrusive toolbar progress bar
                    //if refreshing is not yet completed at this moment
                    if (viewModel.stargazersListScreenStateFlow.value.fetchStatus == FetchState.REFRESHING) {
                        menuProvider.showLoading = true
                    }
                }
            }
        }

        binding.retryBtn.apply {
            setOnClickListener {
                viewModel.refreshStargazers()
            }
        }
    }

    private fun observeUIState() {
        launchAndRepeatWithViewLifecycle {
            launch {
                viewModel.stargazersListScreenStateFlow
                    .collectLatest {
                        val itemsList = it.itemsList

                        updateLoadingStateViews(it.fetchStatus, itemsList.isEmpty())
                        stargazersAdapter.submitList(itemsList)

                        if (itemsList.isNotEmpty()) {
                            updateRecyclerViewVisibility(true, it.noItemText)
                            binding.indexscrollView.updateIndexer(itemsList)
                        } else {
                            updateRecyclerViewVisibility(false, it.noItemText)
                        }

                        stargazersAdapter.highlightWord = it.query
                    }
            }

            launch {
                viewModel.showFabStateFlow
                    .collectLatest {
                        (requireActivity() as OneUiAppMainLayoutHost).getFabContainer()?.isVisible = it
                    }
            }

            launch {
                viewModel.stargazersSettingsStateFlow
                    .collectLatest {
                        binding.indexscrollView.apply {
                            setAutoHide(it.autoHideIndexScroll)
                            setIndexBarTextMode(it.isTextModeIndexScroll)
                        }

                        val shouldAutoRefresh = it.lastRefresh != 0L &&
                                (System.currentTimeMillis() - it.lastRefresh) > 1000 * 60 * 60 * 15

                        if (shouldAutoRefresh) {
                            //Just do it silently
                            viewModel.refreshStargazers(false)
                        }
                    }
            }

            launch {
                viewModel.userMessage
                    .collect {
                        if (it != null) {
                            suggestiveSnackBar(msg = it, duration = Snackbar.LENGTH_SHORT)
                            viewModel.setUserMessageShown()
                        }
                    }
            }

            launch {
                mainViewModel.isCtrlKeyPressed
                    .collect {
                        binding.recyclerView.seslSetCtrlkeyPressed(it)
                        parentViewModel.isTabLayoutEnabled =
                            !it && with(viewModel) { !isActionMode && !isSearchMode }
                    }
            }
        }
    }

    private fun updateLoadingStateViews(loadState: FetchState, isEmpty: Boolean) {
        if (lastStateReceived == loadState) return
        lastStateReceived = loadState

        when (loadState) {
            FetchState.NOT_INIT -> Unit
            FetchState.INITING -> {
                binding.loadingPb.isVisible = true
            }

            FetchState.INIT_ERROR,
            FetchState.REFRESH_ERROR -> {
                binding.loadingPb.isVisible = false
                menuProvider.showLoading = false
                binding.retryBtn.isVisible = isEmpty
            }

            FetchState.INITED,
            FetchState.REFRESHED -> {
                binding.loadingPb.isVisible = false
                menuProvider.showLoading = false
                binding.retryBtn.isVisible = false
            }

            FetchState.REFRESHING -> {
                binding.retryBtn.isVisible = false
            }
        }
    }

    private fun updateRecyclerViewVisibility(visible: Boolean, noItemText: String) {
        binding.tvNoItem.text = noItemText
        if (binding.recyclerView.isVisible != visible || binding.nsvNoItem.isVisible != !visible) {
            binding.nsvNoItem.isVisible = !visible
            binding.recyclerView.isVisible = visible
            binding.indexscrollView.isVisible = visible
            rebindFloatingScrollView()
        }
    }


    private fun StargazersAdapter.setupOnClickListeners() {
        onClickItem = { stargazer, position, vh ->
            if (isActionMode) {
                toggleItem(stargazer.toStableId(), position)
            } else {
                when (stargazer) {
                    is StargazerItem -> {
                        openProfileActivity(vh, stargazer)
                    }

                    else -> Unit
                }
            }
        }

        onLongClickItem = {
            if (!isActionMode) launchActionMode()
            binding.recyclerView.seslStartLongPressMultiSelection()
        }
    }

    private fun openProfileActivity(
        vh: StargazersAdapter.ItemViewHolder,
        stargazer: StargazerItem
    ) {
        requireActivity().startActivity(
            Intent(
                requireActivity(),
                StargazerProfileActivity::class.java
            ).apply {
                putExtra(KEY_STARGAZER, stargazer.stargazer)
            }
        )
    }

    private fun configureItemSwipeAnimator() {
        binding.recyclerView.configureItemSwipeAnimator(
            leftToRightLabel = "Call",
            rightToLeftLabel = "Message",
            leftToRightColor = "#11a85f".toColorInt(),
            rightToLeftColor = "#31a5f3".toColorInt(),
            leftToRightDrawableRes = iconsLibR.drawable.ic_oui_wifi_call,
            rightToLeftDrawableRes = iconsLibR.drawable.ic_oui_message,
            isLeftSwipeEnabled = { viewHolder ->
                viewHolder.itemViewType == StargazerItem.VIEW_TYPE
                        && !stargazersAdapter.isActionMode
            },
            isRightSwipeEnabled = { viewHolder ->
                viewHolder.itemViewType == StargazerItem.VIEW_TYPE
                        && !stargazersAdapter.isActionMode
            },
            onSwiped = { position, swipeDirection, _ ->
                val stargazer =
                    (stargazersAdapter.getItemByPosition(position) as StargazerItem).stargazer
                if (drawerLayout.layoutDirection == LayoutDirection.LTR) {
                    if (swipeDirection == START) showMessagingProgressDialog(
                        stargazer.name ?: stargazer.login
                    )
                    if (swipeDirection == END) showCallingProgressDialog(
                        stargazer.name ?: stargazer.login
                    )
                } else {
                    if (swipeDirection == END) showMessagingProgressDialog(
                        stargazer.name ?: stargazer.login
                    )
                    if (swipeDirection == START) showCallingProgressDialog(
                        stargazer.name ?: stargazer.login
                    )
                }
                true
            }
        )
    }

    private fun showCallingProgressDialog(name: String) {
        val dialog = ProgressDialog(requireContext()).apply {
            setMessage("Calling $name...")
            isIndeterminate = true
            setProgressStyle(ProgressStyle.HORIZONTAL)
            show()
        }
        viewLifecycleOwner.lifecycleScope.launch {
            delay(4_000.milliseconds)
            dialog.dismiss()
        }
    }

    private fun showMessagingProgressDialog(name: String) {
        val dialog = ProgressDialog(requireContext()).apply {
            setMessage("Sending message to $name...")
            isIndeterminate = false
            setProgressStyle(ProgressStyle.CIRCLE)
            show()
        }
        viewLifecycleOwner.lifecycleScope.launch {
            dialog.apply {
                for (p in 0..100) {
                    progress = p; delay(50.milliseconds)
                }
                dismiss()
            }
        }
    }


    private fun launchActionMode(selectedIds: Set<Long>? = null) {
        viewModel.isActionMode = true
        parentViewModel.isTabLayoutEnabled = false

        stargazersAdapter.toggleActionMode(true, selectedIds)

        val contactsSettings = viewModel.stargazersSettingsStateFlow.value
        drawerLayout.startActionMode(
            onInflateMenu = { menu, menuInflater ->
                menuInflater.inflate(R.menu.menu_stargazers_am, menu)
            },
            onEnd = {
                viewModel.isActionMode = false
                parentViewModel.isTabLayoutEnabled = !viewModel.isSearchMode
                stargazersAdapter.toggleActionMode(false)
            },
            onSelectMenuItem = {
                val selectedCount = stargazersAdapter.getSelectedIds().count()
                suggestiveSnackBar(
                    "$selectedCount contacts selected for ${it.title}",
                    duration = Snackbar.LENGTH_SHORT
                )
                this@StargazersFragment.drawerLayout.endActionMode()
                true
            },
            onSelectAll = { isChecked -> stargazersAdapter.onToggleSelectAll(isChecked) },
            allSelectorStateFlow = viewModel.allSelectorStateFlow,
            searchOnActionMode = contactsSettings.searchOnActionMode.toSearchOnActionMode(
                searchModeListener
            ),
            showCancel = contactsSettings.actionModeShowCancel
        )
    }

    private val menuProvider = object : MenuProvider {
        private var loadingMenuItem: MenuItem? = null

        var showLoading = false
            set(value) {
                field = value
                updateLoadingAnimation(value)
            }

        private fun updateLoadingAnimation(show: Boolean) {
            val menuItem = loadingMenuItem ?: return
            menuItem.isVisible = show
            if (show) {
                (menuItem.icon as Animatable).startAnimation()
            } else {
                (menuItem.icon as Animatable).stopAnimation()
            }
        }

        override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
            menuInflater.inflate(R.menu.menu_stargazers_list, menu)
            menu.findItem(R.id.menu_sg_options).setBadge(Badge.DOT)
            loadingMenuItem = menu.findItem(R.id.menu_sg_loading)
            updateLoadingAnimation(showLoading)
        }

        override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
            return when (menuItem.itemId) {
                R.id.menu_sg_options -> {
                    showOptionsDialog()
                    true
                }

                else -> false
            }
        }
    }

    private val searchModeListener by lazy {
        object : ToolbarLayout.SearchModeListener {
            override fun onQueryTextSubmit(query: String?): Boolean {
                viewModel.setQuery(query)
                return !query.isNullOrEmpty()
            }

            override fun onQueryTextChange(newText: String?): Boolean {
                viewModel.setQuery(newText)
                return true
            }

            override fun onSearchModeToggle(searchView: SearchView, isActive: Boolean) {
                if (isActive) {
                    searchView.queryHint = "Search stargazer"
                    searchView.setSearchableInfoFrom(requireActivity())
                } else {
                    viewModel.setQuery("")
                }
                parentViewModel.isTabLayoutEnabled = !(isActive || viewModel.isActionMode)
                viewModel.isSearchMode = isActive
            }
        }
    }

    private fun ToolbarLayout.launchSearchMode(onBackBehavior: SearchModeOnBackBehavior) {
        startSearchMode(searchModeListener, onBackBehavior, searchViewStyle = searchViewStyle)
    }

    private val searchViewStyle
        get() = if (viewModel.stargazersSettingsStateFlow.value.aiSearchViewStyle) {
            ToolbarLayout.SearchViewStyle.AI
        } else {
            ToolbarLayout.SearchViewStyle.DEFAULT
        }

    private fun showOptionsDialog() {
        val contactSettings = viewModel.stargazersSettingsStateFlow.value
        val dialogBinding = ViewStargazersOptionsDialogBinding.inflate(layoutInflater).apply {
            swShowLetters.isChecked = contactSettings.isTextModeIndexScroll
            swAutohide.isChecked = contactSettings.autoHideIndexScroll
            swShowCancel.isChecked = contactSettings.actionModeShowCancel
            swAiSearchStyle.isChecked = contactSettings.aiSearchViewStyle
            amsOptionsRg.check(
                when (contactSettings.searchOnActionMode) {
                    ActionModeSearch.DISMISS -> R.id.amsDismiss
                    ActionModeSearch.NO_DISMISS -> R.id.amsNoDismiss
                    ActionModeSearch.CONCURRENT -> R.id.amsConcurrent
                }
            )
        }

        AlertDialog.Builder(requireContext()).apply {
            setTitle("Stargazers options")
            setView(dialogBinding.root)
            setNegativeButton("Cancel") { d, w -> d.dismiss() }
            setPositiveButton("Apply") { d, w ->
                viewModel.setTextMode(dialogBinding.swShowLetters.isChecked)
                viewModel.setAutoHide(dialogBinding.swAutohide.isChecked)
                viewModel.setShowCancel(dialogBinding.swShowCancel.isChecked)
                viewModel.setAiSearchViewStyle(dialogBinding.swAiSearchStyle.isChecked)
                drawerLayout.showHomeSearchView(
                    searchModeListener,
                    searchViewStyle = if (dialogBinding.swAiSearchStyle.isChecked) {
                        ToolbarLayout.SearchViewStyle.AI
                    } else {
                        ToolbarLayout.SearchViewStyle.DEFAULT
                    }
                )
                viewModel.setActionModeSearchMode(
                    when (dialogBinding.amsOptionsRg.checkedRadioButtonId) {
                        R.id.amsNoDismiss -> ActionModeSearch.NO_DISMISS
                        R.id.amsConcurrent -> ActionModeSearch.CONCURRENT
                        else/*ActionModeSearch.DISMISS*/ -> ActionModeSearch.DISMISS
                    }
                )
            }
            show()
        }
    }

    override fun shouldExtendEdgeEffectTop() = true

    override fun getFadingEdgeColor(): Int = requireContext().getRoundedCornerColor()

    override fun onBottomOcclusionChanged(bottomOcclusion: Int, navBarInset: Int, ablCurrentHeight: Int) {
        val isvAdditionMargin = (ablCurrentHeight - drawerLayout.appBarLayout.seslGetCollapsedHeight().toInt()).coerceAtLeast(0)

        stargazersAdapter.footerHeight = bottomOcclusion + 10.dpToPx(resources)

        if (resources.configuration.screenWidthDp >= 500) {
            binding.indexscrollView.updateMarginsRelative(bottom = isvAdditionMargin)
        } else {
            val isvBaseMargin = resources.getDimensionPixelSize(R.dimen.indexscroll_base_bottom_margin)
            binding.indexscrollView.updateMarginsRelative(bottom = isvBaseMargin + isvAdditionMargin)
        }
    }

    override fun getScrollingView(): SeslScrollable {
        return if (viewModel.isEmptyList()) {
            binding.nsvNoItem
        } else {
            binding.recyclerView
        }
    }

    override fun getAppBarTranslationViews(): Set<View> = setOf(binding.noItemLayout, binding.loadingPb)

    companion object {
        const val SWITCH_TO_MENU_LOADING_DELAY = 1_500L
    }

}
