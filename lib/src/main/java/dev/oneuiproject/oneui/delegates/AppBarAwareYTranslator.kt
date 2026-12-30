package dev.oneuiproject.oneui.delegates

import android.util.Log
import android.view.View
import androidx.core.view.isVisible
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.google.android.material.appbar.AppBarLayout
import java.lang.ref.WeakReference

/**
 * Binds a host's [ViewYTranslatableHost.getAppBarTranslationViews] to the
 * [ToolbarLayoutHost]'s [AppBarLayout], translating the views' Y positions in
 * the opposite scroll direction of the `AppBarLayout` with a sensitivity of 50%.
 *
 * This is designed to center "No items" views or similar views to show when a
 * RecyclerView is empty. The behavior ensures that the views remain visible and
 * centered even as the `AppBarLayout` is scrolled.
 *
 * The `AppBarLayout` is resolved from [ToolbarLayoutHost.getLayout]'s
 * [dev.oneuiproject.oneui.layout.ToolbarLayout.appBarLayout]. The offset listener
 * is added and removed on `START`/`STOP` of the provided [LifecycleOwner], and
 * all references are cleared on `DESTROY`.
 *
 * ## Example usage:
 * ```
 * class IconsFragment : AbsFloatingScrollFragment(R.layout.fragment_icons) {
 *
 *     // For a single view
 *     override fun getYTranslatableViews(): Set<View>? =
 *         binding?.let { setOf(it.tvNoItem) }
 *
 *     // or for multiple views
 *     // override fun getYTranslatableViews(): Set<View>? =
 *     //     binding?.let { setOf(it.tvNoItem, it.progressBar) }
 * }
 * ```
 * [dev.oneuiproject.oneui.app.AbsFloatingScrollFragment] and
 * [dev.oneuiproject.oneui.app.AbsFloatingScrollActivity] call [bind] / [rebind]
 * automatically, so subclasses only override
 * [ViewYTranslatableHost.getAppBarTranslationViews].
 */
class AppBarAwareYTranslator(
    private val host: ViewYTranslatableHost,
    private val toolbarLayoutHost: FloatingScrollDelegate.ToolbarLayoutHost
) : AppBarLayout.OnOffsetChangedListener {

    private var appBarLayout: AppBarLayout? = null
    private val translationViews: MutableSet<View> = mutableSetOf()
    private var lifecycleOwnerWR: WeakReference<LifecycleOwner>? = null
    private var isObserverAddedToLifecycle = false
    private var lastVerticalOffset: Int = 0

    private val lifecycleObserver = object: DefaultLifecycleObserver{
        override fun onStart(owner: LifecycleOwner) {
            appBarLayout?.addOnOffsetChangedListener(this@AppBarAwareYTranslator)
        }

        override fun onStop(owner: LifecycleOwner) {
            appBarLayout?.removeOnOffsetChangedListener(this@AppBarAwareYTranslator)
        }

        override fun onDestroy(owner: LifecycleOwner) = clearReferences()
    }

    /**
     * Binds the host's [ViewYTranslatableHost.getAppBarTranslationViews] to the
     * [AppBarLayout] of [toolbarLayoutHost].
     *
     * The views are re-read from the host on every call, and the
     * [AppBarLayout.OnOffsetChangedListener] is attached/detached on
     * `START`/`STOP` of [lifecycleOwner].
     */
    fun bind(lifecycleOwner: LifecycleOwner) {
        resolveAppBarLayout()
        updateTranslationViews()
        updateLifecycleOwner(lifecycleOwner)
    }

    /**
     * Rebinds after the host's views have changed at runtime (e.g., a swapped
     * empty-state view). Re-reads the views from the host, updates the binding,
     * and immediately re-applies the current translation.
     *
     * @see bind
     */
    fun rebind(lifecycleOwner: LifecycleOwner) {
        bind(lifecycleOwner)
        dispatchCurrentTranslation()
    }

    /**
     * Unbinds, removes the offset listener from the [AppBarLayout], and clears
     * all references to prevent memory leaks.
     */
    fun unbind() {
        clearReferences()
    }

    override fun onOffsetChanged(appBarLayout: AppBarLayout, verticalOffset: Int) {
        lastVerticalOffset = verticalOffset
        dispatchCurrentTranslation()
    }

    private fun resolveAppBarLayout() {
        val newAbl = runCatching { toolbarLayoutHost.getLayout().appBarLayout }.getOrNull()
        if (appBarLayout === newAbl) return
        if (newAbl == null) {
            Log.w(TAG, "No AppBarLayout found on the ToolbarLayout; skipping binding.")
        }
        appBarLayout?.removeOnOffsetChangedListener(this)
        appBarLayout = newAbl
        if (newAbl != null) {
            // The app bar's current y position equals its current scroll offset
            // (0 when expanded, negative when scrolled).
            lastVerticalOffset = newAbl.y.toInt()
            if (isObserverAddedToLifecycle &&
                lifecycleOwnerWR?.get()?.lifecycle?.currentState?.isAtLeast(
                    Lifecycle.State.STARTED) == true) {
                newAbl.addOnOffsetChangedListener(this)
            }
        }
    }

    private fun updateTranslationViews() {
        translationViews.clear()
        host.getAppBarTranslationViews()?.let { translationViews.addAll(it) }
    }

    private fun updateLifecycleOwner(lifecycleOwner: LifecycleOwner) {
        val currentLifecycleOwner = lifecycleOwnerWR?.get()
        if (currentLifecycleOwner != lifecycleOwner) {
            // Remove observer from previous lifecycle owner
            currentLifecycleOwner?.lifecycle?.removeObserver(lifecycleObserver)
            isObserverAddedToLifecycle = false

            this.lifecycleOwnerWR = WeakReference(lifecycleOwner)
        }
        // Add observer only once to the lifecycle owner
        if (!isObserverAddedToLifecycle) {
            lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
            isObserverAddedToLifecycle = true
        }
    }

    private fun dispatchCurrentTranslation() {
        val appBar = appBarLayout ?: return
        if (translationViews.none { it.isVisible }) return
        val translation = ((lastVerticalOffset + appBar.totalScrollRange) * SENSITIVITY * -1f) -
            if (host.translateWithOcclusion()) toolbarLayoutHost.getLayout().getBottomOcclusion() else 0
        for (v in translationViews) {
            if (v.isVisible) {
                v.translationY = translation
            }
        }
    }

    private fun clearReferences() {
        appBarLayout?.removeOnOffsetChangedListener(this)
        appBarLayout = null
        translationViews.clear()
        lifecycleOwnerWR?.get()?.lifecycle?.removeObserver(lifecycleObserver)
        lifecycleOwnerWR = null
        isObserverAddedToLifecycle = false
        lastVerticalOffset = 0
    }

    private companion object{
        private const val SENSITIVITY = 0.5f
        private const val TAG = "AppBarAwareYTranslator"
    }
}

/**
 * Host contract for fragments or activities that provide views to be
 * Y-translated with the [AppBarLayout] via [AppBarAwareYTranslator].
 */
interface ViewYTranslatableHost {
    /**
     * Returns the views to be translated in the opposite scroll direction of
     * the [AppBarLayout] (e.g., "No items" views to keep them centered).
     *
     * The host is the single source of truth; the views are re-read on every
     * bind/rebind.
     *
     * @return the views to translate, or null if there is nothing to translate.
     */
    fun getAppBarTranslationViews(): Set<View>? = null

    /**
     * Whether to account the [bottom occlusion][dev.oneuiproject.oneui.layout.ToolbarLayout.getBottomOcclusion]
     * when translating the views.
     */
    fun translateWithOcclusion(): Boolean = true
}
