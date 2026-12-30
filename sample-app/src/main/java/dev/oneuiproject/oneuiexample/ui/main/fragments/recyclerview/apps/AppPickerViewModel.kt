package dev.oneuiproject.oneuiexample.ui.main.fragments.recyclerview.apps

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.picker.model.AppInfoData
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.oneuiproject.oneuiexample.ui.main.fragments.recyclerview.apps.model.ListTypes
import dev.oneuiproject.oneuiexample.ui.main.fragments.recyclerview.apps.util.getAppList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class AppPickerUiState(
    val isSelectLayout: Boolean = true,
    val listType: ListTypes = ListTypes.LIST_TYPE,
    val appList: List<AppInfoData> = emptyList(),
    val isLoading: Boolean = true
)

@HiltViewModel
class AppPickerViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val isSelectLayoutState: StateFlow<Boolean> =
        savedStateHandle.getStateFlow(KEY_IS_SELECT_LAYOUT_MODE, true)
    private val listTypeState: StateFlow<ListTypes> =
        savedStateHandle.getStateFlow(KEY_LIST_TYPE, ListTypes.LIST_TYPE)

    var isSelectLayout
        get() = isSelectLayoutState.value
        set(value) {
            savedStateHandle[KEY_IS_SELECT_LAYOUT_MODE] = value
        }

    var listType
        get() = listTypeState.value
        set(value) {
            savedStateHandle[KEY_LIST_TYPE] = value
        }

    private val cache = mutableMapOf<ListTypes, List<AppInfoData>>()

    val uiState: StateFlow<AppPickerUiState> = combine(
        isSelectLayoutState,
        listTypeState
    ) { isSelectLayout, listType ->
        val targetType = if (isSelectLayout) ListTypes.TYPE_LIST_CHECKBOX else listType
        val packages = cache.getOrPut(targetType) {
            getAppList(appContext, targetType)
        }
        AppPickerUiState(
            isSelectLayout = isSelectLayout,
            listType = listType,
            appList = packages,
            isLoading = false
        )
    }
        .flowOn(Dispatchers.IO)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = AppPickerUiState(
                isSelectLayout = isSelectLayoutState.value,
                listType = listTypeState.value,
                appList = emptyList(),
                isLoading = true
            )
        )

    companion object {
        const val KEY_IS_SELECT_LAYOUT_MODE = "isSelectLayout"
        const val KEY_LIST_TYPE = "listType"
    }
}
