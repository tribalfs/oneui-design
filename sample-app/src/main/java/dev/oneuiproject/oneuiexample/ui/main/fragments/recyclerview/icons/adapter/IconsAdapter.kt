package dev.oneuiproject.oneuiexample.ui.main.fragments.recyclerview.icons.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.R
import androidx.core.graphics.drawable.toDrawable
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.sec.sesl.tester.databinding.ViewIconListviewItemBinding
import dev.oneuiproject.oneui.ktx.getThemeAttributeValue
import dev.oneuiproject.oneui.layout.ToolbarLayout.AllSelectorState
import dev.oneuiproject.oneui.recyclerview.adapter.IndexedSelectableListAdapter
import dev.oneuiproject.oneui.recyclerview.model.AdapterItem
import dev.oneuiproject.oneui.utils.SearchHighlighter
import dev.oneuiproject.oneui.widget.SelectableLinearLayout
import dev.oneuiproject.oneuiexample.ui.main.fragments.recyclerview.icons.IconListItemUiModel
import dev.oneuiproject.oneuiexample.ui.main.fragments.recyclerview.stargazers.adapter.StargazersAdapter

class IconsAdapter(
    onAllSelectorStateChanged: ((AllSelectorState) -> Unit),
    onBlockActionMode: (() -> Unit)
):
    IndexedSelectableListAdapter<IconListItemUiModel, RecyclerView.ViewHolder, Int>(
        indexLabelExtractor,
        onAllSelectorStateChanged,
        onBlockActionMode,
        selectableIdsProvider,
        selectionIdProvider,
        isSelectable,
        null,
        false,
        diffCallback,
        prepareMetadataInBackground = true,
) {

    var onClickItem: ((IconListItemUiModel, Int) -> Unit)? = null
    var onLongClickItem: (() -> Unit)? = null

    var highlightWord: String = ""
        set(value) {
            if (value != field) {
                field = value
                notifyItemRangeChanged(0, itemCount, StargazersAdapter.Payload.HIGHLIGHT)
            }
        }

    var footerHeight: Int = 0
        set(value) {
            if (field != value) {
                field = value
                if (itemCount > 0) {
                    notifyItemChanged(itemCount - 1)
                }
            }
        }

    override fun getItemCount(): Int {
        val count = super.getItemCount()
        // Plus top and bottom spacers
        return if (count == 0) 0 else count + 2
    }

    override fun getItemViewType(position: Int): Int {
        return when (position) {
            0 -> VIEW_TYPE_TOP_SPACER
            itemCount - 1 -> VIEW_TYPE_BOTTOM_SPACER
            else -> VIEW_TYPE_ITEM
        }
    }

    override fun getPositionForSection(sectionIndex: Int): Int {
        return super.getPositionForSection(sectionIndex) + 1
    }

    override fun getSectionForPosition(position: Int): Int {
        return super.getSectionForPosition((position - 1).coerceAtLeast(0))
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return when (viewType) {
            VIEW_TYPE_TOP_SPACER -> {
                val view = View(parent.context).apply {
                    layoutParams = RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        resources.getDimensionPixelSize(com.sec.sesl.tester.R.dimen.spacing_for_floating_tab)
                    )
                    val color = context.getThemeAttributeValue(R.attr.roundedCornerColor)?.data ?: 0
                    foreground = color.toDrawable()
                }
                SpacerViewHolder(view)
            }
            VIEW_TYPE_BOTTOM_SPACER -> {
                val view = View(parent.context).apply {
                    layoutParams = RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        footerHeight
                    )
                    val color = context.getThemeAttributeValue(R.attr.roundedCornerColor)?.data ?: 0
                    foreground = color.toDrawable()
                }
                SpacerViewHolder(view)
            }
            VIEW_TYPE_ITEM -> {
                val binding = ViewIconListviewItemBinding.inflate(
                    LayoutInflater.from(parent.context), parent, false
                )
                ItemViewHolder(binding).apply {
                    itemView.apply {
                        setOnClickListener {
                            val pos = bindingAdapterPosition
                            if (pos != RecyclerView.NO_POSITION && pos > 0) {
                                val itemPos = pos - 1
                                onClickItem?.invoke(getItem(itemPos), pos)
                            }
                        }
                        setOnLongClickListener {
                            onLongClickItem?.invoke()
                            true
                        }
                    }
                }
            }
            else -> throw IllegalArgumentException("Invalid view type: $viewType")
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        if (holder is ItemViewHolder) {
            holder.bind(getItem(position - 1))
        } else if (holder is SpacerViewHolder && position == itemCount - 1) {
            val lp = holder.itemView.layoutParams
            if (lp == null) {
                holder.itemView.layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    footerHeight
                )
            } else if (lp.height != footerHeight) {
                lp.height = footerHeight
                holder.itemView.layoutParams = lp
            }
        }
    }

    override fun onBindViewHolder(
        holder: RecyclerView.ViewHolder,
        position: Int,
        payloads: MutableList<Any>
    ) {
        if (payloads.isEmpty()) {
            onBindViewHolder(holder, position)
        } else if (holder is ItemViewHolder) {
            val item = getItem(position - 1)
            for (payload in payloads.toSet()) {
                when (payload) {
                    StargazersAdapter.Payload.SELECTION_MODE -> holder.bindSelected(item)
                    StargazersAdapter.Payload.HIGHLIGHT -> holder.bindText(item.name)
                }
            }
        }
    }

    class SpacerViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView)

    inner class ItemViewHolder internal constructor(binding: ViewIconListviewItemBinding) :
        RecyclerView.ViewHolder(binding.root) {
        private val stringHighlight = SearchHighlighter(binding.root.context)
        private var imageView: ImageView = binding.iconListItemIcon
        private var textView: TextView = binding.iconListItemText

        fun bind(item: IconListItemUiModel) {
            bindSelected(item)
            bindText(item.name)
            imageView.setImageResource(item.id)
            (itemView as? SelectableLinearLayout)?.apply {
                isSelectionMode = isActionMode
                setSelected(isSelected(item.id))
            }
        }

        fun bindText(itemName: String) {
            textView.text = stringHighlight(itemName, highlightWord)
        }

        fun bindSelected(item: IconListItemUiModel) {
            itemView.setSelected(isSelected(item.id))
        }
    }

    companion object {
        const val VIEW_TYPE_TOP_SPACER = 0
        const val VIEW_TYPE_ITEM = 1
        const val VIEW_TYPE_BOTTOM_SPACER = 2

        private val indexLabelExtractor: (IconListItemUiModel) -> CharSequence =
            { item ->
                val firstChar = item.name.replace("ic_oui_", "")[0]
                if (Character.isDigit(firstChar)) {
                    "#"
                } else {
                    firstChar.toString().uppercase()
                }
            }

        private val isSelectable: ((RecyclerView, AdapterItem) -> Boolean) =
            { rv, item ->
                val adapter = rv.adapter as IconsAdapter
                item.position > 0 && item.position < adapter.itemCount - 1
            }

        private val selectableIdsProvider: (currentList: List<IconListItemUiModel>) -> List<Int> =
            { list -> list.map { it.id } }

        private val diffCallback = object : DiffUtil.ItemCallback<IconListItemUiModel>() {
            override fun areItemsTheSame(oldItem: IconListItemUiModel, newItem: IconListItemUiModel) = oldItem.id == newItem.id
            override fun areContentsTheSame(oldItem: IconListItemUiModel, newItem: IconListItemUiModel) = oldItem.name == newItem.name
        }

        private val selectionIdProvider: ((RecyclerView, AdapterItem) -> Int) =
            { rv, item ->
                val adapter = rv.adapter as IconsAdapter
                val dataPos = item.position - 1
                if (dataPos in 0 until adapter.currentList.size) {
                    adapter.getItem(dataPos).id
                } else {
                    -1
                }
            }
    }
}
