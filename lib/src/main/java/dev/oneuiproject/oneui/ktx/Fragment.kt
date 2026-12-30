@file:Suppress("NOTHING_TO_INLINE")

package dev.oneuiproject.oneui.ktx

import android.graphics.drawable.Drawable
import android.os.IBinder
import android.view.View
import androidx.annotation.DrawableRes
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.view.MenuProvider
import androidx.fragment.app.Fragment
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.properties.ReadOnlyProperty
import kotlin.reflect.KProperty

/**
 * Property delegate that automatically clears it's value
 * on the Fragment's onDestroyView as required in
 * https://developer.android.com/topic/libraries/view-binding#fragments
 */
fun <T> Fragment.autoCleared(
    initializer: () -> T
): ReadOnlyProperty<Fragment, T> =
    object : ReadOnlyProperty<Fragment, T> {

        private var value: T? = null

        override fun getValue(thisRef: Fragment, property: KProperty<*>): T {
            check(thisRef.view != null) {
                "Attempting to access ${thisRef::class.java.simpleName} views outside of view lifecycle " +
                        "(i.e. onCreateView() has not completed or onDestroyView() has already run)."
            }

            return value ?: initializer().also { initialized ->
                value = initialized
                thisRef.viewLifecycleOwner.lifecycle.addObserver(
                    object : DefaultLifecycleObserver {
                        override fun onDestroy(owner: LifecycleOwner) {
                            value = null
                        }
                    }
                )
            }
        }
    }

/**
 * Shorthand for
 * ```
 * viewLifecycleOwner.lifecycleScope.launch {
 *    viewLifecycleOwner.lifecycle.repeatOnLifecycle(minActiveState){
 *
 *    }
 * }
 * ```
 */
inline fun Fragment.launchAndRepeatWithViewLifecycle(
    minActiveState: Lifecycle.State = Lifecycle.State.STARTED,
    crossinline block: suspend CoroutineScope.() -> Unit
) = viewLifecycleOwner.launchAndRepeatWithLifecycle(minActiveState, block)

/**
 * Adds a [MenuProvider] to the host activity's menu, so a Fragment can populate
 * the Activity toolbar without going through [requireActivity] at every call site.
 *
 * The provider defaults to being tied to [viewLifecycleOwner], so its menu items
 * are removed automatically when the Fragment's view is destroyed.
 */
@JvmOverloads
inline fun Fragment.addMenuProvider(
    provider: MenuProvider,
    owner: LifecycleOwner = viewLifecycleOwner,
    state: Lifecycle.State = Lifecycle.State.STARTED
) = requireActivity().addMenuProvider(provider, owner, state)

/** Convenience accessor for the host activity's [android.view.MenuInflater]. */
inline val Fragment.menuInflater get() = requireActivity().menuInflater

/** Whether the current layout direction is right-to-left. */
inline val Fragment.isLayoutRTL get() =
    resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL

/**
 * Loads a drawable via [AppCompatResources.getDrawable], which supports
 * vector drawables and theme attributes on all API levels.
 */
inline fun Fragment.getDrawable(@DrawableRes id: Int): Drawable? =
    AppCompatResources.getDrawable(requireContext(), id)

/**Hide the soft input if showing and optionally clear focus on the text input view.*/
@JvmOverloads
inline fun Fragment.hideSoftInput(clearFocus: Boolean = true, windowToken: IBinder? = null)
    = activity?.hideSoftInput(clearFocus, windowToken)