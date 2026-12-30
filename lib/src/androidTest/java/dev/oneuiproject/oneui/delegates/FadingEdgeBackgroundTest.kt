@file:Suppress("DEPRECATION", "RestrictedApi")

package dev.oneuiproject.oneui.delegates

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Build
import android.os.Looper
import android.os.SystemClock
import android.view.PixelCopy
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.core.util.SeslFadingEdgeHelper
import androidx.core.util.SeslFadingEdgeLegacyHelperImpl
import androidx.core.widget.NestedScrollView
import androidx.core.widget.SeslScrollable
import androidx.lifecycle.Lifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.platform.app.InstrumentationRegistry
import dev.oneuiproject.oneui.ktx.dpToPx
import dev.oneuiproject.oneui.layout.ToolbarLayout
import dev.oneuiproject.oneui.layout.ToolbarLayoutTestActivity
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs

@RunWith(Parameterized::class)
class FadingEdgeBackgroundTest(private val recycler: Boolean) {
    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "RecyclerView={0}")
        fun kinds() = listOf(arrayOf(true), arrayOf(false))
    }

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)

    private class Stripes(context: Context) : View(context) {
        private val paint = Paint().apply { color = Color.WHITE }
        override fun onDraw(canvas: Canvas) {
            canvas.drawRect(0f, 0f, width / 3f, height.toFloat(), paint)
            canvas.drawRect(width * 2 / 3f, 0f, width.toFloat(), height.toFloat(), paint)
        }
    }

    private class Host(val activity: ToolbarLayoutTestActivity, val view: View) :
        FloatingScrollDelegate.FloatingScrollHost, FloatingScrollDelegate.ToolbarLayoutHost {
        var color: Int? = null
        override val lifecycle: Lifecycle get() = activity.lifecycle
        override fun getScrollingView() = view as SeslScrollable
        override fun getLayout(): ToolbarLayout = activity.toolbarLayout
        override fun getFadingEdgeColor() = color
    }

    private fun await(message: String, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (SystemClock.uptimeMillis() < deadline) {
            var ready = false
            main { ready = condition() }
            if (ready) return
            SystemClock.sleep(16)
        }
        fail(message)
    }

    private fun frames(view: View) {
        val latch = CountDownLatch(1)
        main { view.postOnAnimation { view.postOnAnimation { latch.countDown() } } }
        assertTrue("Frames did not arrive", latch.await(5, TimeUnit.SECONDS))
    }

    private fun screenshot(activity: ToolbarLayoutTestActivity, view: View): Bitmap {
        frames(view)
        if (Build.VERSION.SDK_INT < 26) {
            val bounds = Rect()
            main { assertTrue(view.getGlobalVisibleRect(bounds)) }
            val screen = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
            try {
                return Bitmap.createBitmap(screen, bounds.left, bounds.top, bounds.width(), bounds.height())
            } finally { screen.recycle() }
        }
        val latch = CountDownLatch(1)
        var result = -1
        lateinit var bitmap: Bitmap
        main {
            val location = IntArray(2).also(view::getLocationInWindow)
            bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            PixelCopy.request(activity.window,
                Rect(location[0], location[1], location[0] + view.width, location[1] + view.height),
                bitmap, { result = it; latch.countDown() }, Handler(Looper.getMainLooper()))
        }
        assertTrue("PixelCopy timed out", latch.await(5, TimeUnit.SECONDS))
        assertEquals("PixelCopy", PixelCopy.SUCCESS, result)
        return bitmap
    }

    private fun withScroll(block: (Host, FloatingScrollDelegate, FrameLayout) -> Unit) {
        val activity = instrumentation.startActivitySync(
            Intent(instrumentation.context, ToolbarLayoutTestActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ) as ToolbarLayoutTestActivity
        lateinit var host: Host
        var delegate: FloatingScrollDelegate? = null
        lateinit var backdrop: FrameLayout
        try {
            main {
                val scroll: View = if (recycler) RecyclerView(activity).apply {
                    layoutManager = LinearLayoutManager(activity)
                    adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
                        override fun getItemCount() = 100
                        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
                            object : RecyclerView.ViewHolder(Stripes(parent.context).apply {
                                layoutParams = RecyclerView.LayoutParams(-1, 80.dpToPx(resources))
                            }) {}
                        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) = Unit
                    }
                } else NestedScrollView(activity).apply {
                    addView(Stripes(activity).apply { minimumHeight = 12_000 }, FrameLayout.LayoutParams(-1, -2))
                }
                backdrop = FrameLayout(activity).apply {
                    addView(scroll, FrameLayout.LayoutParams(-1, -1))
                }
                activity.toolbarLayout.addView(backdrop, FrameLayout.LayoutParams(-1, 400.dpToPx(activity.resources)))
                activity.toolbarLayout.setExpanded(false, false)
                activity.toolbarLayout.floatingToolbarLayout.visibility = View.GONE
                host = Host(activity, scroll)
                delegate = FloatingScrollDelegate(host, host).also { it.bind() }
            }
            await("Scrollable did not lay out") { host.view.isLaidOut && host.view.height > 0 }
            main {
                // Fix fade geometry independently of window bars and scroll position. Color
                // selection still comes exclusively from the production delegate.
                val height = 80.dpToPx(activity.resources)
                when (val scroll = host.view) {
                    is RecyclerView -> {
                        scroll.seslSetFadingEdgeEnabled(true, height, height)
                        scroll.seslSetAllowTopFadingEdgeWithoutEdgeToEdge(true)
                        scroll.seslSetFadingEdgeWindowBottomAlignment(false)
                        scroll.seslForceTopFadingEdgeClamped(height)
                        scroll.seslForceBottomFadingEdgeClamped(height)
                    }
                    is NestedScrollView -> {
                        scroll.seslSetFadingEdgeEnabled(true, height, height)
                        scroll.seslSetAllowTopFadingEdgeWithoutEdgeToEdge(true)
                        scroll.seslSetFadingEdgeWindowBottomAlignment(false)
                        scroll.seslForceTopFadingEdgeClamped(height)
                        scroll.seslForceBottomFadingEdgeClamped(height)
                    }
                }
            }
            block(host, requireNotNull(delegate), backdrop)
        } finally {
            main { delegate?.unbind(); activity.finish() }
            instrumentation.waitForIdleSync()
        }
    }

    private fun difference(a: Int, b: Int) = maxOf(abs(Color.red(a) - Color.red(b)),
        abs(Color.green(a) - Color.green(b)), abs(Color.blue(a) - Color.blue(b)))

    @Test fun defaultFadeRevealsChangingMulticolorBackgroundWithoutTintingGaps() = withScroll { host, _, backdrop ->
        for (colors in listOf(intArrayOf(Color.RED, Color.BLUE), intArrayOf(Color.GREEN, Color.CYAN))) {
            main {
                backdrop.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, colors)
                host.view.alpha = 0f
            }
            val background = screenshot(host.activity, backdrop)
            main { host.view.alpha = 1f }
            val faded = screenshot(host.activity, backdrop)
            try {
                val inset = 3.dpToPx(backdrop.resources)
                for (y in listOf(inset, faded.height - inset - 1)) {
                    val gap = faded.width / 2
                    assertTrue("Fade painted over a transparent gap at y=$y", difference(
                        background.getPixel(gap, y), faded.getPixel(gap, y)) <= 3)
                    val stripe = faded.width / 6
                    assertTrue("Content did not fade into the actual background at y=$y: " +
                        "background=${Integer.toHexString(background.getPixel(stripe, y))}, " +
                        "actual=${Integer.toHexString(faded.getPixel(stripe, y))}",
                        difference(background.getPixel(stripe, y), faded.getPixel(stripe, y)) < 48)
                }
                assertEquals("Content outside the fades must stay opaque", Color.WHITE,
                    faded.getPixel(faded.width / 6, faded.height / 2))
            } finally { background.recycle(); faded.recycle() }
        }
    }

    @Test fun explicitOverlayCanBeResetToBackgroundRevealingDefault() = withScroll { host, delegate, backdrop ->
        main {
            backdrop.setBackgroundColor(Color.RED)
            host.color = Color.BLUE
            delegate.refreshFadingEdges()
        }
        val tinted = screenshot(host.activity, backdrop)
        try {
            val color = tinted.getPixel(tinted.width / 2, 3.dpToPx(backdrop.resources))
            assertTrue("Explicit overlay color was ignored", Color.blue(color) > Color.red(color))
        } finally { tinted.recycle() }
        main { host.color = null; delegate.refreshFadingEdges() }
        val transparent = screenshot(host.activity, backdrop)
        try {
            assertEquals("Clearing the override must remove its tint", Color.RED,
                transparent.getPixel(transparent.width / 2, 3.dpToPx(backdrop.resources)))
        } finally { transparent.recycle() }
    }

    @Test fun legacyRendererMasksOnlyContentAndRestoresCanvas() {
        main {
            val context = instrumentation.targetContext
            val helper = SeslFadingEdgeLegacyHelperImpl(context)
            helper.setTargetView(View(context))
            helper.setWindowBottomAlignment(false)
            helper.setAllowTopFadingEdgeWithoutEdgeToEdge(true)
            helper.setFadingEdgeEnabled(true, 40, 40)
            helper.forceTopFadingEdgeClamped(40)
            helper.forceBottomFadingEdgeClamped(40)
            val info = object : SeslFadingEdgeHelper.ScrollInfoProvider {
                override fun computeVerticalScrollExtent() = 200
                override fun computeVerticalScrollOffset() = 100
                override fun computeVerticalScrollRange() = 1000
                override fun shouldNormalizeFadingEdge() = false
            }
            val bitmap = Bitmap.createBitmap(100, 200, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val paint = Paint().apply { color = Color.WHITE }
            try {
                for (color in listOf(Color.TRANSPARENT, Color.BLACK, Color.BLUE, Color.TRANSPARENT)) {
                    canvas.drawColor(Color.RED)
                    helper.setFadingEdgeColor(color)
                    val saveCount = canvas.saveCount
                    helper.prepareFadingEffect(canvas, 0, 0, 100, 200)
                    canvas.drawRect(0f, 0f, 30f, 200f, paint)
                    helper.renderFadingEffect(canvas, info)
                    assertEquals(saveCount, canvas.saveCount)
                    assertEquals(Color.WHITE, bitmap.getPixel(15, 100))
                    for (y in listOf(1, 198)) {
                        if (color == Color.TRANSPARENT) {
                            assertEquals("Backdrop in a gap must survive", Color.RED, bitmap.getPixel(50, y))
                            assertTrue("Stripe must fade", difference(Color.RED, bitmap.getPixel(15, y)) < 40)
                        } else {
                            assertTrue("Explicit overlay, including opaque black", difference(color, bitmap.getPixel(50, y)) < 40)
                        }
                    }
                }
            } finally { bitmap.recycle() }
        }
    }
}
