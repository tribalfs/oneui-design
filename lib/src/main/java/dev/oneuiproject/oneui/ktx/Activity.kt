@file:Suppress("NOTHING_TO_INLINE")

package dev.oneuiproject.oneui.ktx

import android.annotation.SuppressLint
import android.app.Activity
import android.app.ActivityOptions
import android.content.Context.INPUT_METHOD_SERVICE
import android.content.Intent
import android.content.res.SemConfiguration
import android.os.Build.VERSION
import android.os.IBinder
import android.view.inputmethod.InputMethodManager
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.reflect.DeviceInfo
import androidx.reflect.DeviceInfo.isOneUI
import dev.oneuiproject.oneui.popover.PopOverOptions
import dev.rikka.tools.refine.Refine

/**Hide the soft input if showing and optionally clear focus on the text input view.*/
@JvmOverloads
inline fun Activity.hideSoftInput(
    clearFocus: Boolean = true,
    windowToken: IBinder? = window?.decorView?.windowToken
) {
    val decorView = window?.decorView ?: return

    with(getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager) {
        // Before API 30, insets miss the IME of a non-resizing window; an active editor suffices.
        if (!isAcceptingText && !decorView.isSoftKeyboardShowing) return
        if (isAcceptingText && clearFocus) {
            currentFocus?.clearFocus()
        }
        hideSoftInputFromWindow(windowToken ?: decorView.windowToken, 0)
    }
}

/** Whether this activity's window decor view fits system windows. */
inline val Activity.fitsSystemWindows get() = window.decorView.fitsSystemWindows

val Activity.isPopOver: Boolean get() = try {
        VERSION.SDK_INT >= 31 && isOneUI() &&
            Refine.unsafeCast<SemConfiguration>(resources.configuration).semIsPopOver()
    } catch (_: Throwable){ false }

/**
 * Starts an activity in PopOver mode. This mode is only available to large display
 * Samsung device with OneUI (API 28+). Otherwise, it behaves like a normal activity launch.
 *
 * This function provides a convenient way to launch an activity as a pop-over,
 * which is a floating window that appears on top of the current content.
 *
 * ## Example usage:
 * ```kotlin
 * startPopOverActivity(
 *     activityClass = SearchActivity::class.java,
 *     popOverOptions = PopOverOptions.topEndAnchored(context)
 *   )
 * )
 * ```
 *
 * @param activityClass The class of the [Activity] to start.
 * @param popOverOptions [PopOverOptions] configuration for the pop-over window.
 * Defaults to a [PopOverOptions.topCenterAnchored].
 *
 * @see PopOverOptions
 * @see startPopOverActivity
 * @see startPopOverActivityForResult
 */
@JvmOverloads
inline fun <T : Activity> Activity.startPopOverActivity(
    activityClass: Class<T>,
    popOverOptions: PopOverOptions = PopOverOptions.topCenterAnchored(this)
) {
    startPopOverActivity(
        Intent(this, activityClass),
        popOverOptions
    )
}

/**
 * Starts an activity in PopOver mode. This mode is only available to large display
 * Samsung device with OneUI (API 28+). Otherwise, it behaves like a normal activity launch.
 *
 * This function provides a convenient way to launch an activity as a pop-over,
 * which is a floating window that appears on top of the current content.
 *
 * ## Example usage:
 * ```kotlin
 * startPopOverActivity(
 *     intent = Intent(context, SearchActivity::class.java),
 *     popOverOptions = PopOverOptions.topEndAnchored(context)
 *   )
 * )
 * ```
 * @param intent The Intent for the activity to start.
 * @param popOverOptions [PopOverOptions] configuration for the pop-over window.
 * Defaults to a [PopOverOptions.topCenterAnchored].
 *
 * @see PopOverOptions
 * @see startPopOverActivity
 * @see startPopOverActivityForResult
 */
@JvmOverloads
fun Activity.startPopOverActivity(
    intent: Intent,
    popOverOptions: PopOverOptions = PopOverOptions.topCenterAnchored(this)
) {
    startActivity(
        intent,
        if (DeviceInfo.isOneUI() && !isPopOver) {
            @SuppressLint("NewApi")//OneUI starts from API 28
            ActivityOptions.makeBasic().apply {
                semSetPopOverOptions(
                    popOverOptions.popOverSize.getWidthArray(),
                    popOverOptions.popOverSize.getHeightArray(),
                    popOverOptions.anchor.getPointArray(),
                    popOverOptions.anchorPositions.getFlagArray(),
                )
            }.toBundle()
        } else null
    )
}

/**
 * Starts an activity in PopOver mode for a result. This mode is only available to large display
 * Samsung device with OneUI (API28+). Otherwise, it behaves like a normal activity launch.
 *
 * This function provides a convenient way to launch an activity as a pop-over,
 * which is a floating window that appears on top of the current content.
 *
 * ## Example usage:
 * ```kotlin
 * val searchLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
 *     // Handle the result
 * }
 *
 * startPopOverActivityForResult(
 *     intent = Intent(context, SearchActivity::class.java),
 *     popOverOptions = PopOverOptions.topEndAnchored(context)
 *     resultLauncher = searchLauncher
 * )
 * ```
 * @param intent The Intent for the activity to start.
 * @param popOverOptions See [PopOverOptions]
 * @param resultLauncher The [ActivityResultLauncher] to handle the activity result.
 *
 */
@JvmOverloads
inline fun Activity.startPopOverActivityForResult(
    intent: Intent,
    popOverOptions: PopOverOptions = PopOverOptions.topCenterAnchored(this),
    resultLauncher: ActivityResultLauncher<Intent>
) {
    resultLauncher.launch(
        intent.apply {
            if (isOneUI() && !isPopOver) {
                val activityOptionsBundle = ActivityOptions.makeBasic().apply {
                    semSetPopOverOptions(
                        popOverOptions.popOverSize.getWidthArray(),
                        popOverOptions.popOverSize.getHeightArray(),
                        popOverOptions.anchor.getPointArray(),
                        popOverOptions.anchorPositions.getFlagArray(),
                    )
                }.toBundle()
                putExtra(
                    ActivityResultContracts.StartActivityForResult.EXTRA_ACTIVITY_OPTIONS_BUNDLE,
                    activityOptionsBundle
                )
            }
        })
}
