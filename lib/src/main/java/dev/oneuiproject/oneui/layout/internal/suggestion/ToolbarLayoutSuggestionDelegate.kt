package dev.oneuiproject.oneui.layout.internal.suggestion

import androidx.annotation.RestrictTo
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.findViewTreeLifecycleOwner
import com.google.android.material.appbar.model.AppBarModel
import com.google.android.material.appbar.model.SuggestAppBarItemModel
import com.google.android.material.appbar.model.SuggestAppBarItemWhiteCaseModel
import com.google.android.material.appbar.model.view.AppBarView
import dev.oneuiproject.oneui.layout.ToolbarLayout
import dev.oneuiproject.oneui.layout.suggestion.SuggestAppBarData
import dev.oneuiproject.oneui.layout.suggestion.SuggestionStyle
import java.lang.ref.WeakReference

@RestrictTo(RestrictTo.Scope.LIBRARY)
internal class ToolbarLayoutSuggestionDelegate(
    private val toolbarLayout: ToolbarLayout
) {
    private var suggestionLifecycleOwner: WeakReference<LifecycleOwner>? = null
    private var suggestionLifecycleObserver: DefaultLifecycleObserver? = null
    private var activeSuggestionModel: AppBarModel<out AppBarView>? = null

    private fun unbindSuggestionLifecycle() {
        suggestionLifecycleObserver?.let { observer ->
            suggestionLifecycleOwner?.get()?.lifecycle?.removeObserver(observer)
        }
        suggestionLifecycleObserver = null
        suggestionLifecycleOwner = null
    }

    /**
     * Clears the suggestion view and releases all callback references and lifecycle observers.
     */
    fun clearAppBarSuggestion() {
        unbindSuggestionLifecycle()
        toolbarLayout.setAppBarSuggestView(null)
        (activeSuggestionModel as? ToolbarSuggestionViewModel)?.clear()
        activeSuggestionModel = null
    }

    /**
     * Sets the suggestion view for the AppBarLayout in a lifecycle-aware manner.
     *
     * @param appbarData List of [SuggestAppBarData] to display, or `null` to clear suggestions.
     * @param lifecycleOwner The [LifecycleOwner] observing this suggestion (e.g. Fragment's `viewLifecycleOwner`).
     *                       If `null`, attempts to resolve via [findViewTreeLifecycleOwner].
     * @param style The [SuggestionStyle] to apply.
     */
    fun setAppBarSuggestion(
        appbarData: List<SuggestAppBarData>?,
        lifecycleOwner: LifecycleOwner? = null,
        style: SuggestionStyle = SuggestionStyle.SUGGEST_WHITE_CASE
    ) {
        clearAppBarSuggestion()

        if (appbarData.isNullOrEmpty()) return

        val owner = lifecycleOwner ?: toolbarLayout.findViewTreeLifecycleOwner()
        val model = createSuggestAppBarModel(appbarData, style) ?: return

        activeSuggestionModel = model
        toolbarLayout.setAppBarSuggestView(model)

        owner?.lifecycle?.let { lifecycle ->
            val observer = object : DefaultLifecycleObserver {
                override fun onDestroy(owner: LifecycleOwner) {
                    clearAppBarSuggestion()
                }
            }
            lifecycle.addObserver(observer)
            suggestionLifecycleObserver = observer
            suggestionLifecycleOwner = WeakReference(owner)
        }
    }

    private fun createSuggestAppBarModel(
        models: List<SuggestAppBarData>,
        style: SuggestionStyle
    ): AppBarModel<out AppBarView>? {
        if (models.isEmpty()) return null

        val context = toolbarLayout.context

        return when (style) {
            SuggestionStyle.SUGGEST_WHITE_CASE -> {
                lateinit var suggestionViewPager: ViewPagerAppBarWhiteCaseModel
                val items = models.map { item ->
                    SuggestAppBarItemWhiteCaseModel.Builder(context).apply {
                        setTitle(item.title, item.titleMaxLine)
                        setSubTitle(item.subTitle, item.subTitleMaxLine)
                        setButtonsData(*item.buttons.toTypedArray())
                        setCloseClickListener { v, m ->
                            suggestionViewPager.apply {
                                removeSuggestItemView(m)
                                if (isEmpty()) clearAppBarSuggestion()
                            }
                            item.onCloseClick?.invoke(v, m)
                        }
                    }.build()
                }
                ViewPagerAppBarWhiteCaseModel(context, items).also { suggestionViewPager = it }
            }
            SuggestionStyle.BASIC_WHITE_CASE -> {
                val items = models.map { item ->
                    SuggestAppBarItemWhiteCaseModel.Builder(context).apply {
                        setTitle(item.title, item.titleMaxLine)
                        setSubTitle(item.subTitle, item.subTitleMaxLine)
                        setButtonsData(*item.buttons.toTypedArray())
                    }.build()
                }
                ViewPagerAppBarWhiteCaseModel(context, items)
            }
            SuggestionStyle.SUGGEST -> {
                lateinit var suggestionViewPager: ViewPagerAppBarStandardModel
                val items = models.map { item ->
                    SuggestAppBarItemModel.Builder(context).apply {
                        setTitle(item.title, item.titleMaxLine)
                        setSubTitle(item.subTitle, item.subTitleMaxLine)
                        setButtonsData(*item.buttons.toTypedArray())
                        setCloseClickListener { v, m ->
                            suggestionViewPager.apply {
                                removeSuggestItemView(m)
                                if (isEmpty()) clearAppBarSuggestion()
                            }
                            item.onCloseClick?.invoke(v, m)
                        }
                    }.build()
                }
                ViewPagerAppBarStandardModel(context, items).also { suggestionViewPager = it }
            }
            SuggestionStyle.BASIC -> {
                val items = models.map { item ->
                    SuggestAppBarItemModel.Builder(context).apply {
                        setTitle(item.title, item.titleMaxLine)
                        setSubTitle(item.subTitle, item.subTitleMaxLine)
                        setButtonsData(*item.buttons.toTypedArray())
                    }.build()
                }
                ViewPagerAppBarStandardModel(context, items)
            }
        }
    }

    fun getItemCount(): Int {
        return (activeSuggestionModel as? ToolbarSuggestionViewModel)?.getItemCount() ?: 0
    }
}
