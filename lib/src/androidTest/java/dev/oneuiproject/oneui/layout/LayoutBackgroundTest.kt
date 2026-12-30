package dev.oneuiproject.oneui.layout

import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.SystemClock
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.material.oneui.responsivepane.ResponsiveDrawerLayout
import com.google.android.material.oneui.responsivepane.ResponsivePaneLayout
import com.google.android.material.oneui.responsivepane.model.PaneState
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.ktx.dpToPx
import dev.oneuiproject.oneui.ktx.getThemeAttributeValue
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import dev.oneuiproject.oneui.design.test.R as TestR

class LayoutBackgroundTestActivity : AppCompatActivity() {
    lateinit var layout: ToolbarLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val context = ContextThemeWrapper(this, R.style.OneUITheme).apply {
            applyOverrideConfiguration(Configuration().apply {
                smallestScreenWidthDp = intent.getIntExtra("smallestWidth", 599)
                uiMode = intent.getIntExtra("nightMode", Configuration.UI_MODE_NIGHT_NO)
            })
        }
        val kind = intent.getStringExtra("kind")!!
        layout = if (intent.getBooleanExtra("backdrop", false)) {
            LayoutInflater.from(context).inflate(when (kind) {
                "ToolbarLayout" -> TestR.layout.test_toolbar_backdrop
                "DrawerLayout" -> TestR.layout.test_drawer_backdrop
                else -> TestR.layout.test_nav_drawer_backdrop
            }, null) as ToolbarLayout
        } else if (intent.getBooleanExtra("xml", false)) {
            LayoutInflater.from(context).inflate(when (kind) {
                "ToolbarLayout" -> TestR.layout.test_toolbar_background
                "DrawerLayout" -> TestR.layout.test_drawer_background
                else -> TestR.layout.test_nav_drawer_background
            }, null) as ToolbarLayout
        } else when (kind) {
            "ToolbarLayout" -> ToolbarLayout(context)
            "DrawerLayout" -> DrawerLayout(context, null)
            else -> NavDrawerLayout(context)
        }
        (layout as? DrawerLayout)?.setDrawerWidthStrategy { resources, _, _ -> 180.dpToPx(resources) }
        setContentView(layout, FrameLayout.LayoutParams(360.dpToPx(context.resources), 720.dpToPx(context.resources)))
    }
}

/** Check pixels from the whole view hierarchy: a correct root drawable can still be covered. */
@RunWith(Parameterized::class)
class LayoutBackgroundTest(
    private val kind: String,
    private val smallestWidth: Int,
    private val nightMode: Int,
) {
    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}, sw={1}, night={2}")
        fun configurations(): List<Array<Any>> = buildList {
            for (kind in listOf("ToolbarLayout", "DrawerLayout", "NavDrawerLayout")) {
                for (sw in listOf(599, 600)) {
                    for (night in listOf(Configuration.UI_MODE_NIGHT_NO, Configuration.UI_MODE_NIGHT_YES)) {
                        add(arrayOf(kind, sw, night))
                    }
                }
            }
        }
    }

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)

    private fun await(message: String, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        var ready = false
        while (!ready && SystemClock.uptimeMillis() < deadline) {
            main { ready = condition() }
            if (!ready) SystemClock.sleep(16)
        }
        assertTrue(message, ready)
    }

    private fun withLayout(xml: Boolean, backdrop: Boolean = false, block: (ToolbarLayout) -> Unit) {
        val activity = instrumentation.startActivitySync(
            Intent(instrumentation.context, LayoutBackgroundTestActivity::class.java)
                .putExtra("kind", kind).putExtra("smallestWidth", smallestWidth)
                .putExtra("nightMode", nightMode).putExtra("xml", xml)
                .putExtra("backdrop", backdrop)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ) as LayoutBackgroundTestActivity
        try {
            await("Layout did not attach") { activity.layout.isAttachedToWindow && activity.layout.isLaidOut }
            main {
                (activity.layout as? NavDrawerLayout)?.let {
                    assertEquals(smallestWidth >= 600, it.isLargeScreenMode)
                }
            }
            block(activity.layout)
        } finally {
            main { activity.finish() }
            instrumentation.waitForIdleSync()
        }
    }

    private fun setOpen(layout: ToolbarLayout, open: Boolean) {
        val drawer = layout as? DrawerLayout ?: return
        main { drawer.setDrawerOpen(open, false) }
        await("Drawer did not settle: open=$open, width=${layout.width}") {
            val nativeDrawer = drawer.findViewById<ResponsiveDrawerLayout>(
                com.google.android.material.R.id.responsive_pane_drawer)
            drawer.isOpen == open && drawer.drawerOffset == (if (open) 1f else 0f) &&
                !drawer.isLayoutRequested && (nativeDrawer == null || nativeDrawer.width ==
                (nativeDrawer.parent as ResponsivePaneLayout).getPaneConfig(
                    if (open) PaneState.OPENED else PaneState.CLOSED).width)
        }
    }

    private fun forEachPresentation(layout: ToolbarLayout, check: (String, Boolean) -> Unit) {
        // Cross both boundaries in each direction on the same instance, including a narrow
        // window on a tablet. Phone-vs-rail uses smallestWidth; inline-vs-floating uses width.
        for (direction in listOf(View.LAYOUT_DIRECTION_LTR, View.LAYOUT_DIRECTION_RTL)) {
            main { layout.layoutDirection = direction }
            for (widthDp in listOf(360, 599, 600, 959, 960, 1200, 959, 599)) {
                val width = widthDp.dpToPx(layout.resources)
                main {
                    layout.layoutParams = layout.layoutParams.apply {
                        this.width = width + layout.paddingLeft + layout.paddingRight
                    }
                }
                await("Resize to $widthDp dp did not settle") {
                    layout.width - layout.paddingLeft - layout.paddingRight == width && !layout.isLayoutRequested
                }
                main {
                    (layout as? NavDrawerLayout)?.takeIf { it.isLargeScreenMode }?.let {
                        assertEquals("Floating state at $widthDp dp", widthDp < 960, it.isFloatingDrawerActive())
                    }
                }
                for (expanded in listOf(false, true)) {
                    setOpen(layout, false)
                    main { layout.setExpanded(expanded, false) }
                    instrumentation.waitForIdleSync()
                    main { check("width=$widthDp, direction=$direction, expanded=$expanded, closed", false) }
                }
                if (layout is DrawerLayout) {
                    setOpen(layout, true)
                    main { check("width=$widthDp, direction=$direction, open", true) }
                    setOpen(layout, false)
                    main { check("width=$widthDp, direction=$direction, reclosed", false) }
                }
            }
        }
    }

    /** Sample away from the drawer card and toolbar, preserving normal scrim drawing. */
    private fun pixel(layout: ToolbarLayout): Int {
        val content = layout.findViewById<View>(R.id.tbl_main_content)
        val bounds = Rect(0, 0, content.width, content.height)
        layout.offsetDescendantRectToMyCoords(content, bounds)
        assertTrue("Main content must intersect the root", bounds.intersect(0, 0, layout.width, layout.height))
        val x = bounds.left + (bounds.width() *
            if (layout.layoutDirection == View.LAYOUT_DIRECTION_RTL) 0.1f else 0.9f).toInt()
        val y = bounds.top + (bounds.height() * 0.8f).toInt()
        return pixelAt(layout, x, y)
    }

    private fun pixelAt(layout: ToolbarLayout, x: Int, y: Int): Int {
        val bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            canvas.translate(-x.toFloat(), -y.toFloat())
            layout.draw(canvas)
            return bitmap.getPixel(0, 0)
        } finally {
            bitmap.recycle()
        }
    }

    @Test fun xmlBackdropsStayBehindContentAndDrawersAcrossPresentations() =
        withLayout(xml = true, backdrop = true) { layout ->
            val first = layout.findViewById<View>(TestR.id.backdrop_first)
            val second = layout.findViewById<View>(TestR.id.backdrop_second)
            val foreground = layout.findViewById<View>(TestR.id.backdrop_foreground)
            forEachPresentation(layout) { state, open ->
                val expectedBounds = Rect(layout.paddingLeft, layout.paddingTop,
                    layout.width - layout.paddingRight, layout.height - layout.paddingBottom)
                for (backdrop in listOf(first, second)) {
                    assertSame(state, layout, backdrop.parent)
                    assertEquals(state, expectedBounds,
                        Rect(backdrop.left, backdrop.top, backdrop.right, backdrop.bottom))
                    assertEquals(state, 0f, backdrop.translationX, 0f)
                    assertEquals(state, 0f, backdrop.translationY, 0f)
                }
                val actual = pixel(layout)
                if (!open) assertEquals("$state: last backdrop draws on top", Color.BLUE, actual)
                else {
                    assertTrue(state, Color.blue(actual) > 32)
                    assertEquals(state, 0, Color.red(actual))
                    assertEquals(state, 0, Color.green(actual))
                }
                if (!open) {
                    if (layout is NavDrawerLayout && layout.isLargeScreenMode) {
                        val rail = layout.findViewById<View>(com.google.android.material.R.id.responsive_pane_drawer)
                        val bounds = Rect(0, 0, rail.width, rail.height)
                        layout.offsetDescendantRectToMyCoords(rail, bounds)
                        if (bounds.intersect(0, 0, layout.width, layout.height)) {
                            assertEquals("$state: backdrop extends behind collapsed rail", Color.BLUE,
                                pixelAt(layout, bounds.centerX(), bounds.top + (bounds.height() * 0.8f).toInt()))
                        }
                    }
                    second.visibility = View.INVISIBLE
                    assertEquals("$state: first backdrop remains behind", Color.RED, pixel(layout))
                    second.visibility = View.VISIBLE
                    foreground.setBackgroundColor(Color.GREEN)
                    assertEquals("$state: foreground covers backdrops", Color.GREEN, pixel(layout))
                    foreground.background = null
                } else {
                    // Native blur surfaces are not rendered in this software Canvas capture.
                    // Use explicitly opaque drawer content to verify foreground occlusion.
                    val drawerContent = layout.findViewById<View>(R.id.drawer_items_container)
                    val background = drawerContent.background
                    drawerContent.setBackgroundColor(Color.GREEN)
                    val bounds = Rect(0, 0, drawerContent.width, drawerContent.height)
                    layout.offsetDescendantRectToMyCoords(drawerContent, bounds)
                    assertTrue(state, bounds.intersect(0, 0, layout.width, layout.height))
                    val x = bounds.centerX()
                    val y = bounds.top + (bounds.height() * 0.8f).toInt()
                    assertEquals("$state: opaque drawer content covers backdrops", Color.GREEN,
                        pixelAt(layout, x, y))
                    second.visibility = View.INVISIBLE
                    assertEquals("$state: opaque drawer content covers both backdrops", Color.GREEN,
                        pixelAt(layout, x, y))
                    second.visibility = View.VISIBLE
                    drawerContent.background = background
                }
            }
        }

    @Test fun runtimeBackdropPreservesFrameLayoutGravityMarginsAndPadding() = withLayout(xml = false) { layout ->
        lateinit var backdrop: View
        main {
            layout.setPadding(11, 22, 33, 44)
            backdrop = View(layout.context).apply { setBackgroundColor(Color.BLUE) }
            layout.addView(backdrop, ToolbarLayout.ToolbarLayoutParams(40, 50, Gravity.BOTTOM or Gravity.RIGHT).apply {
                layoutLocation = 8
                setMargins(5, 6, 7, 8)
            })
        }
        await("Runtime backdrop did not lay out") { backdrop.isLaidOut && !layout.isLayoutRequested }
        main {
            assertEquals(Rect(layout.width - layout.paddingRight - 7 - 40,
                layout.height - layout.paddingBottom - 8 - 50,
                layout.width - layout.paddingRight - 7,
                layout.height - layout.paddingBottom - 8),
                Rect(backdrop.left, backdrop.top, backdrop.right, backdrop.bottom))
            assertEquals(Color.BLUE, pixelAt(layout, backdrop.left + 20, backdrop.top + 25))
            layout.removeView(backdrop)
            assertNull(backdrop.parent)
        }
    }

    @Test fun xmlBackgroundIsVisibleAcrossWidthsAndDrawerStates() = withLayout(xml = true) { layout ->
        val expected = layout.context.getColor(android.R.color.holo_red_dark)
        forEachPresentation(layout) { state, open ->
            val actual = pixel(layout)
            if (!open) assertEquals(state, expected, actual)
            else {
                // A modal drawer can dim the background, but cannot replace it with a surface.
                assertTrue("$state: ${Integer.toHexString(actual)}", Color.red(actual) > 32)
                assertEquals(state, 0, Color.green(actual))
                assertEquals(state, 0, Color.blue(actual))
            }
        }
    }

    @Test fun defaultAndRuntimeBackgroundsAreVisibleAcrossWidthsAndDrawerStates() = withLayout(xml = false) { layout ->
        setOpen(layout, false)
        main {
            val expected = layout.context.getThemeAttributeValue(androidx.appcompat.R.attr.roundedCornerColor)!!.data
            assertEquals("Default theme background", expected, pixel(layout))
        }
        forEachPresentation(layout) { state, open ->
            for (color in listOf(Color.RED, Color.BLUE)) {
                layout.setBackgroundColor(color)
                val actual = pixel(layout)
                if (!open) assertEquals(state, color, actual)
                else {
                    assertEquals(state, 0, Color.green(actual))
                    if (color == Color.RED) {
                        assertTrue(state, Color.red(actual) > 32)
                        assertEquals(state, 0, Color.blue(actual))
                    } else {
                        assertTrue(state, Color.blue(actual) > 32)
                        assertEquals(state, 0, Color.red(actual))
                    }
                }
            }
            if (!open) {
                // Verify arbitrary drawables and transparency, not only setBackgroundColor.
                layout.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(Color.RED, Color.BLUE))
                val gradient = pixel(layout)
                assertTrue(state, Color.red(gradient) in 1..254 && Color.blue(gradient) in 1..254)
                assertEquals(state, 0, Color.green(gradient))
                layout.background = null
                assertEquals("$state: cleared background", Color.TRANSPARENT, pixel(layout))
            }
        }
        main {
            // Consumer content still owns its background; only the redundant internal
            // surface should be removed. This also guards against sampling a root gutter.
            layout.findViewById<View>(R.id.tbl_main_content).setBackgroundColor(Color.GREEN)
            layout.setBackgroundColor(Color.RED)
            assertEquals("An explicit content background must still draw", Color.GREEN, pixel(layout))
        }
    }
}
