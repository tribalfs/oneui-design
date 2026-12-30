package dev.oneuiproject.oneui.utils

import android.content.Intent
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.material.appbar.AppBarLayout
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.qr.app.internal.QrImageLoaderTestActivity
import dev.oneuiproject.oneui.widget.AutoHideIndexScrollView
import org.junit.Assert.*
import org.junit.Test

class IndexScrollCleanupTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)
    private fun field(instance: Any, owner: Class<*>, name: String): Any? =
        owner.getDeclaredField(name).apply { isAccessible = true }.get(instance)

    @Test fun detachAndReattachReleaseHostListenersWithAutoHideDisabled() {
        val locales = AppCompatDelegate.getApplicationLocales()
        main { if (locales.isEmpty) AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("en")) }
        val activity = instrumentation.startActivitySync(Intent(instrumentation.targetContext,
            QrImageLoaderTestActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as QrImageLoaderTestActivity
        try {
            main {
                val root = FrameLayout(activity)
                val appBar = AppBarLayout(activity).apply { id = R.id.toolbarlayout_app_bar }
                val recycler = RecyclerView(activity).apply { layoutManager = LinearLayoutManager(activity) }
                root.addView(appBar)
                root.addView(recycler)
                val index = AutoHideIndexScrollView(activity)
                index.setAutoHide(false)
                index.attachToRecyclerView(recycler)
                activity.setContentView(root)
                val scrollListener = field(index, AutoHideIndexScrollView::class.java, "rvScrollListener")
                fun scrollListeners() = field(recycler, RecyclerView::class.java, "mScrollListeners") as? List<*>
                fun appBarListeners() = field(appBar, AppBarLayout::class.java, "listeners") as? List<*>
                repeat(3) {
                    root.addView(index, FrameLayout.LayoutParams(60, 100))
                    val appBarListener = field(index, AutoHideIndexScrollView::class.java, "hideWhenExpandedListener")
                    assertNotNull(appBarListener)
                    assertTrue(appBarListeners()?.contains(appBarListener) == true)
                    assertFalse(scrollListeners()?.contains(scrollListener) == true)
                    index.setAutoHide(true)
                    assertEquals(1, scrollListeners()?.count { it === scrollListener })
                    index.setAutoHide(false)
                    root.removeView(index)
                    assertFalse(appBarListeners()?.contains(appBarListener) == true)
                    assertFalse(scrollListeners()?.contains(scrollListener) == true)
                }
            }
        } finally {
            main {
                activity.finish()
                if (locales.isEmpty) AppCompatDelegate.setApplicationLocales(locales)
            }
        }
    }
}
