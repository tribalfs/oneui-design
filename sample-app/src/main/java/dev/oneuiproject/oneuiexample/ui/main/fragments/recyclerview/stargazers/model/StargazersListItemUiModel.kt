package dev.oneuiproject.oneuiexample.ui.main.fragments.recyclerview.stargazers.model

import dev.oneuiproject.oneuiexample.data.stargazers.model.Stargazer


sealed class StargazersListItemUiModel{
    data class GroupItem(val groupName: String) : StargazersListItemUiModel(){
        companion object{ const val VIEW_TYPE = -1 }
    }

    data class StargazerItem(val stargazer: Stargazer) : StargazersListItemUiModel(){
        companion object{ const val VIEW_TYPE = 0 }
    }
    data class SeparatorItem(val indexText: String) : StargazersListItemUiModel(){
        companion object{ const val VIEW_TYPE = 1 }
    }

    data class TopBottomSpacer(val top: Boolean) : StargazersListItemUiModel(){
        companion object{ const val VIEW_TYPE = 999 }
    }
    fun toStableId(): Long{
        return when(this){
            is GroupItem -> groupName.hashCode().toLong()
            is StargazerItem -> stargazer.id.toLong()
            is SeparatorItem -> indexText.hashCode().toLong()
            is TopBottomSpacer -> if (top) -1111L else -9999L
        }
    }
}