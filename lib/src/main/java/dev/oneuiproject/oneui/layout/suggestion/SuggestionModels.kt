package dev.oneuiproject.oneui.layout.suggestion

import android.view.View
import com.google.android.material.appbar.model.AppBarModel
import com.google.android.material.appbar.model.view.AppBarView
/**
 * An action button of an app bar suggestion card.
 *
 * @property title The button text.
 * @property onClick Invoked with the clicked view and the suggestion's app bar model.
 */
data class ButtonData(
    val title: String,
    val onClick: (view: View, model: AppBarModel<out AppBarView>) -> Unit
)

/**
 * Content of a suggestion card shown in the app bar.
 *
 * @property title The card title, or null for none.
 * @property titleMaxLine Maximum number of lines for [title].
 * @property subTitle The card subtitle, or null for none.
 * @property subTitleMaxLine Maximum number of lines for [subTitle].
 * @property buttons The card's action buttons.
 * @property onCloseClick Invoked after the card is dismissed with its close button.
 * Only [SuggestionStyle.SUGGEST] and [SuggestionStyle.SUGGEST_WHITE_CASE] show a close button.
 */
data class SuggestAppBarData(
    val title: String? = null,
    val titleMaxLine: Int = Int.MAX_VALUE,
    val subTitle: String? = null,
    val subTitleMaxLine: Int = Int.MAX_VALUE,
    val buttons: List<ButtonData>,
    val onCloseClick: ((view: View, model: AppBarModel<out AppBarView>) -> Unit)? = null
)

/**
 * Visual style of the app bar suggestion cards.
 *
 * @see dev.oneuiproject.oneui.layout.ToolbarLayout.setAppBarSuggestion
 */
enum class SuggestionStyle {
    /** Standard cards without a close button. */
    BASIC,
    /** White-case cards without a close button. */
    BASIC_WHITE_CASE,
    /** Standard cards with a close button that dismisses the card. */
    SUGGEST,
    /** White-case cards with a close button that dismisses the card. */
    SUGGEST_WHITE_CASE
}
