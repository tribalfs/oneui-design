@file:Suppress("NOTHING_TO_INLINE")

package dev.oneuiproject.oneui.ktx

import android.view.View
import android.view.ViewStub


/**
 * Inflates this stub and returns the inflated view cast to [T].
 *
 * The stub can be inflated only once; it is replaced by its layout in the parent.
 */
inline fun <T: View>ViewStub.asInflated(): T {
    @Suppress("UNCHECKED_CAST")
    return inflate() as T
}