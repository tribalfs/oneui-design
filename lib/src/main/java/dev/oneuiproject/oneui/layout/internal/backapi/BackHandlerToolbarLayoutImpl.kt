package dev.oneuiproject.oneui.layout.internal.backapi

import androidx.activity.BackEventCompat
import androidx.annotation.CallSuper
import androidx.annotation.RestrictTo
import androidx.appcompat.widget.SemSearchView
import dev.oneuiproject.oneui.layout.ToolbarLayout
import dev.oneuiproject.oneui.layout.ToolbarLayout.SearchModeOnBackBehavior.CLEAR_CLOSE
import dev.oneuiproject.oneui.layout.ToolbarLayout.SearchModeOnBackBehavior.CLEAR_DISMISS
import dev.oneuiproject.oneui.layout.ToolbarLayout.SearchModeOnBackBehavior.DISMISS

@RestrictTo(RestrictTo.Scope.LIBRARY)
internal open class BackHandlerToolbarLayoutImpl(
    private val toolbarLayout: ToolbarLayout
) : BackHandler {

    var predictiveBackEnabled = true

    private val semSearchView get() = toolbarLayout.searchView as? SemSearchView

    @CallSuper
    override fun startBackProgress(backEvent: BackEventCompat) {
        if (!predictiveBackEnabled) return
        with(toolbarLayout) {
            if (isSearchMode && !isActionMode) {
                semSearchView?.startBackProgress(backEvent)
            }
        }
    }

    @CallSuper
    override fun updateBackProgress(backEvent: BackEventCompat) {
        semSearchView?.updateBackProgress(backEvent)
    }


    @CallSuper
    override fun cancelBackProgress() {
        semSearchView?.cancelBackProgress()
    }


    @CallSuper
    override fun handleBackInvoked() {
        if (toolbarLayout.isInEditMode) return

        with(toolbarLayout) {
            when {
                isActionMode -> endActionMode()

                isSearchMode -> {
                    val semSearchView = this@BackHandlerToolbarLayoutImpl.semSearchView!!

                    when (semSearchView.searchModeOBPBehavior) {
                        DISMISS -> {
                            semSearchView.handleBackInvoked()
                            endSearchMode()
                        }

                        CLEAR_CLOSE -> {
                            semSearchView.apply {
                                setQuery("", true)
                                handleBackInvoked()
                            }
                            updateOnBackCallbackState()
                        }

                        CLEAR_DISMISS -> {
                             if (semSearchView.query?.isNotEmpty() == true) {
                                 semSearchView.apply {
                                    setQuery("", true);
                                    handleBackInvoked()
                                }
                            } else {
                                 semSearchView.handleBackInvoked()
                                 endSearchMode()
                            }
                        }
                    }
                }

                else -> Unit
            }
        }
    }
}
