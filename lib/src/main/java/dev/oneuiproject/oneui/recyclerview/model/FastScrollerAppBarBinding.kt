package dev.oneuiproject.oneui.recyclerview.model

import android.view.View
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.AppBarLayout
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.ktx.findAncestorOfType
import dev.oneuiproject.oneui.layout.ToolbarLayout
import java.lang.ref.WeakReference

internal class FastScrollerAppBarBinding(recycler: RecyclerView) :
    View.OnAttachStateChangeListener,
    AppBarLayout.AppBarStateChangedListener,
    DefaultLifecycleObserver {

    private val recyclerRef = WeakReference(recycler)
    private var appBarRef: WeakReference<AppBarLayout>? = null
    private var lifecycleRef: WeakReference<Lifecycle>? = null
    private var appliedEnabled: Boolean? = null

    fun start() {
        val recycler = recyclerRef.get() ?: return
        recycler.addOnAttachStateChangeListener(this)
        if (recycler.isAttachedToWindow) {
            onViewAttachedToWindow(recycler)
        }
    }

    override fun onViewAttachedToWindow(view: View) {
        val recycler = recyclerRef.get() ?: run {
            dispose()
            return
        }

        detachFromAppBar()
        detachFromLifecycle()

        val appBar = recycler.findAncestorOfType<ToolbarLayout>()?.appBarLayout
            ?: recycler.rootView.findViewById<AppBarLayout>(R.id.toolbarlayout_app_bar)

        if (appBar != null) {
            appBarRef = WeakReference(appBar)
            appBar.seslAddAppBarStateChangedListener(this)
        }

        val lifecycleOwner = recycler.findViewTreeLifecycleOwner()
        if (lifecycleOwner != null) {
            val lifecycle = lifecycleOwner.lifecycle
            if (lifecycle.currentState == Lifecycle.State.DESTROYED) {
                dispose()
                return
            }
            lifecycleRef = WeakReference(lifecycle)
            lifecycle.addObserver(this)
        }

        // Without an app bar there is nothing to wait for; behave as if it were hidden.
        update(appBar?.seslGetCurrentAppBarState() ?: AppBarLayout.SESL_STATE_HIDE)
    }

    override fun onStateChanged(oldState: Int, newState: Int) {
        update(newState)
    }

    private fun update(state: Int) {
        val recycler = recyclerRef.get() ?: run {
            dispose()
            return
        }
        val enabled = (state and AppBarLayout.SESL_STATE_HIDE) != 0
        if (appliedEnabled == enabled) return
        appliedEnabled = enabled
        recycler.seslSetFastScrollerEnabled(enabled)
        // SESL restores its native scrollbar when fast scrolling is disabled.
        // This binding temporarily hides the fast scroller without opting out of it.
        recycler.isVerticalScrollBarEnabled = false
    }

    override fun onViewDetachedFromWindow(view: View) {
        detachFromAppBar()
        detachFromLifecycle()
        appliedEnabled = null
    }

    override fun onDestroy(owner: LifecycleOwner) {
        dispose()
    }

    private fun detachFromAppBar() {
        val appBar = appBarRef?.get()
        appBar?.seslRemoveAppBarStateChangedListener(this)
        appBarRef = null
    }

    private fun detachFromLifecycle() {
        val lifecycle = lifecycleRef?.get()
        lifecycle?.removeObserver(this)
        lifecycleRef = null
    }

    fun dispose() {
        val recycler = recyclerRef.get()
        if (recycler != null) {
            recycler.removeOnAttachStateChangeListener(this)
            if (recycler.getTag(R.id.tag_rv_fast_scroller_app_bar) === this) {
                recycler.setTag(R.id.tag_rv_fast_scroller_app_bar, null)
            }
        }
        detachFromAppBar()
        detachFromLifecycle()
        appliedEnabled = null
    }
}
