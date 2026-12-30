package dev.oneuiproject.oneui.ktx

import android.app.Activity
import android.app.SearchManager
import android.content.Context
import android.view.View
import androidx.appcompat.widget.SearchView
import androidx.core.view.isVisible

/**
 * Sets the searchable information for this [SearchView] from the provided [Activity].
 *
 * This method retrieves the [SearchableInfo][android.app.SearchableInfo] associated with the activity and applies it to the [SearchView],
 * enabling the search functionality as defined in the searchable configuration.
 *
 * Searchable info metadata can be declared in the manifest like the following:
 *
 * AndroidManifest.xml:
 *  ```xml
 *       <activity
 *             android:name="dev.oneuiproject.oneuiexample.ui.main.MainActivity"
 *             android:launchMode="singleTop"
 *             android:exported="true">
 *             ...
 *             <meta-data
 *                 android:name="android.app.searchable"
 *                 android:resource="@xml/searchable_info" />
 *             ...
 *      </activiity>
 * ```
 * /res/xml/searchable_info.xml:
 * ```xml
 *      <searchable xmlns:android="http://schemas.android.com/apk/res/android"
 *         android:label="@string/app_name"
 *         android:hint="@string/sesl_searchview_description_search"
 *         android:imeOptions="flagNoExtractUi|actionSearch"
 *         android:voiceSearchMode="launchRecognizer|showVoiceSearchButton" />
 * ```
 * @param activity The [Activity] from which to obtain the searchable information.
 *
 * @see SearchView.setSearchableInfo
 *
 */
@JvmName("setupSearchableInfo")
fun SearchView.setSearchableInfoFrom(activity: Activity){
    val searchableInfo = (activity.getSystemService(Context.SEARCH_SERVICE) as SearchManager)
        .getSearchableInfo(activity.componentName)
    setSearchableInfo(searchableInfo)
}

/** Whether the overflow menu button of this search view is visible. */
var SearchView.isOverflowButtonVisible: Boolean
    get() = this.seslGetOverflowMenuButton().isVisible
    set(value) {
        seslSetOverflowMenuButtonVisibility(if (value) View.VISIBLE else View.GONE)
    }

/** Whether the up (back) button of this search view is visible. */
var SearchView.isUpButtonVisible: Boolean
    get() = this.seslGetUpButton().isVisible
    set(value) {
        seslSetUpButtonVisibility(if (value) View.VISIBLE else View.GONE)
    }
