package dev.oneuiproject.oneui.layout.internal.suggestion

import android.content.Context
import android.util.AttributeSet
import android.view.ViewGroup
import androidx.annotation.RestrictTo
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.appbar.model.AppBarModel
import com.google.android.material.appbar.model.ButtonModel
import com.google.android.material.appbar.model.SuggestAppBarItemModel
import com.google.android.material.appbar.model.SuggestAppBarItemWhiteCaseModel
import com.google.android.material.appbar.model.SuggestAppBarModel
import com.google.android.material.appbar.model.ViewPagerAppBarModel
import com.google.android.material.appbar.model.adapter.BasicAppBarViewPagerAdapter
import com.google.android.material.appbar.model.view.AppBarView
import com.google.android.material.appbar.model.view.SuggestAppBarItemView
import com.google.android.material.appbar.model.view.SuggestAppBarItemWhiteCaseView
import com.google.android.material.appbar.model.view.ViewPagerAppBarView
import com.google.android.material.appbar.model.view.ViewPagerAppBarWhiteCaseView
import dev.oneuiproject.oneui.layout.suggestion.ButtonData

@RestrictTo(RestrictTo.Scope.LIBRARY)
internal interface ToolbarSuggestionViewModel {
    fun isEmpty(): Boolean
    fun removeSuggestItemView(appBarModel: AppBarModel<out AppBarView>)
    fun clear()
    fun getItemCount(): Int
}

@RestrictTo(RestrictTo.Scope.LIBRARY)
internal class ToolbarViewPagerAppBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : ViewPagerAppBarWhiteCaseView(context, attrs) {

    private val pageChangeCallback = object : ViewPager2.OnPageChangeCallback() {
        override fun onPageSelected(position: Int) {
            indicator?.selectedPosition = position
        }
    }

    private fun addIndicator() {
        indicator?.addIndicator()
    }

    fun initIndicator(count: Int) {
        if (count > 1) {
            repeat(count) {
                addIndicator()
            }
        }
        viewpager?.registerOnPageChangeCallback(pageChangeCallback)
    }

    fun removeIndicator(position: Int) {
        indicator?.removeIndicator(position)
    }

    fun setAdapter(viewPagerAdapter: ViewPagerAdapterWhiteCase) {
        viewpager?.adapter = viewPagerAdapter
    }
}

@RestrictTo(RestrictTo.Scope.LIBRARY)
internal class ViewPagerAdapterWhiteCase(context: Context) : BasicAppBarViewPagerAdapter<
        SuggestAppBarItemWhiteCaseView, ViewPagerAdapterWhiteCase.ViewHolderWhiteCase>(context) {

    class ViewHolderWhiteCase(appBarModuleView: SuggestAppBarItemWhiteCaseView) :
        BasicViewHolder<SuggestAppBarItemWhiteCaseView>(appBarModuleView)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolderWhiteCase {
        val suggestAppBarItemWhiteCaseView = SuggestAppBarItemWhiteCaseView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        return ViewHolderWhiteCase(suggestAppBarItemWhiteCaseView)
    }
}

@RestrictTo(RestrictTo.Scope.LIBRARY)
internal class ViewPagerAppBarWhiteCaseModel(
    context: Context,
    private val models: List<SuggestAppBarModel<SuggestAppBarItemWhiteCaseView>>
) : ViewPagerAppBarModel<ToolbarViewPagerAppBarView>(
    ToolbarViewPagerAppBarView::class,
    context,
    models
), ToolbarSuggestionViewModel {

    private var appBarView: ToolbarViewPagerAppBarView? = null
    private var viewPagerAdapter: ViewPagerAdapterWhiteCase? = null

    override fun isEmpty(): Boolean = viewPagerAdapter?.itemCount == 0

    override fun removeSuggestItemView(appBarModel: AppBarModel<out AppBarView>) {
        val adapter = viewPagerAdapter ?: return
        val index = adapter.find(appBarModel)
        if (index == -1) return

        // The adapter already dispatches notifyItemRemoved for this model.
        adapter.removeDataModel(appBarModel)

        val newCount = adapter.itemCount
        if (newCount > 0) {
            val viewPager = appBarView?.viewpager
            if (viewPager != null) {
                val current = viewPager.currentItem
                val target = if (current >= newCount) newCount - 1 else current
                viewPager.setCurrentItem(target, true)
            }
        }

        appBarView?.removeIndicator(index)
        if (newCount == 1) {
            appBarView?.removeIndicator(0)
        }
    }

    override fun init(moduleView: ToolbarViewPagerAppBarView): ToolbarViewPagerAppBarView {
        val context = moduleView.context
        viewPagerAdapter = ViewPagerAdapterWhiteCase(context).apply {
            setDataModel(models)
        }
        val initializedView = super.init(moduleView).apply {
            setAdapter(viewPagerAdapter!!)
            initIndicator(models.size)
        }
        appBarView = initializedView
        return initializedView
    }

    override fun clear() {
        appBarView = null
        viewPagerAdapter = null
    }

    override fun getItemCount() = viewPagerAdapter?.itemCount ?: 0
}

@RestrictTo(RestrictTo.Scope.LIBRARY)
internal class ToolbarStandardViewPagerAppBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : ViewPagerAppBarView(context, attrs) {

    private val pageChangeCallback = object : ViewPager2.OnPageChangeCallback() {
        override fun onPageSelected(position: Int) {
            indicator?.selectedPosition = position
        }
    }

    private fun addIndicator() {
        indicator?.addIndicator()
    }

    fun initIndicator(count: Int) {
        if (count > 1) {
            repeat(count) {
                addIndicator()
            }
        }
        viewpager?.registerOnPageChangeCallback(pageChangeCallback)
    }

    fun removeIndicator(position: Int) {
        indicator?.removeIndicator(position)
    }

    fun setAdapter(viewPagerAdapter: ViewPagerAdapterStandard) {
        viewpager?.adapter = viewPagerAdapter
    }
}

@RestrictTo(RestrictTo.Scope.LIBRARY)
internal class ViewPagerAdapterStandard(context: Context) : BasicAppBarViewPagerAdapter<
        SuggestAppBarItemView, ViewPagerAdapterStandard.ViewHolderStandard>(context) {

    class ViewHolderStandard(appBarModuleView: SuggestAppBarItemView) :
        BasicViewHolder<SuggestAppBarItemView>(appBarModuleView)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolderStandard {
        val suggestAppBarItemView = SuggestAppBarItemView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        return ViewHolderStandard(suggestAppBarItemView)
    }
}

@RestrictTo(RestrictTo.Scope.LIBRARY)
internal class ViewPagerAppBarStandardModel(
    context: Context,
    private val models: List<SuggestAppBarModel<SuggestAppBarItemView>>
) : ViewPagerAppBarModel<ToolbarStandardViewPagerAppBarView>(
    ToolbarStandardViewPagerAppBarView::class,
    context,
    models
), ToolbarSuggestionViewModel {

    private var appBarView: ToolbarStandardViewPagerAppBarView? = null
    private var viewPagerAdapter: ViewPagerAdapterStandard? = null

    override fun isEmpty(): Boolean = viewPagerAdapter?.itemCount == 0

    override fun removeSuggestItemView(appBarModel: AppBarModel<out AppBarView>) {
        val adapter = viewPagerAdapter ?: return
        val index = adapter.find(appBarModel)
        if (index == -1) return

        // The adapter already dispatches notifyItemRemoved for this model.
        adapter.removeDataModel(appBarModel)

        val newCount = adapter.itemCount
        if (newCount > 0) {
            val viewPager = appBarView?.viewpager
            if (viewPager != null) {
                val current = viewPager.currentItem
                val target = if (current >= newCount) newCount - 1 else current
                viewPager.setCurrentItem(target, true)
            }
        }

        appBarView?.removeIndicator(index)
        if (newCount == 1) {
            appBarView?.removeIndicator(0)
        }
    }

    override fun init(moduleView: ToolbarStandardViewPagerAppBarView): ToolbarStandardViewPagerAppBarView {
        val context = moduleView.context
        viewPagerAdapter = ViewPagerAdapterStandard(context).apply {
            setDataModel(models)
        }
        val initializedView = super.init(moduleView).apply {
            setAdapter(viewPagerAdapter!!)
            initIndicator(models.size)
        }
        appBarView = initializedView
        return initializedView
    }

    override fun clear() {
        appBarView = null
        viewPagerAdapter = null
    }

    override fun getItemCount() = viewPagerAdapter?.itemCount ?: 0
}

internal fun SuggestAppBarItemWhiteCaseModel.Builder.setButtonsData(vararg buttonData: ButtonData) {
    setButtons(
        buttonData.map { data ->
            ButtonModel(
                text = data.title,
                clickListener = { v, m -> data.onClick.invoke(v, m) }
            )
        }
    )
}

internal fun SuggestAppBarItemModel.Builder.setButtonsData(vararg buttonData: ButtonData) {
    setButtons(
        buttonData.map { data ->
            ButtonModel(
                text = data.title,
                clickListener = { v, m -> data.onClick.invoke(v, m) }
            )
        }
    )
}
