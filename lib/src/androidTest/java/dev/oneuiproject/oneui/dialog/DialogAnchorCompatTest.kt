package dev.oneuiproject.oneui.dialog

import android.content.Intent
import android.graphics.Color
import android.graphics.Point
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDialog
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.platform.app.InstrumentationRegistry
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.dialog.internal.DialogAnchorCompat
import dev.oneuiproject.oneui.ktx.AnchorType
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DialogAnchorTestActivity : AppCompatActivity() {
    lateinit var content: FrameLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
            WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        content = FrameLayout(this)
        setContentView(content)
    }
}

class DialogAnchorCompatTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private lateinit var activity: DialogAnchorTestActivity
    private val dialogs = mutableListOf<AppCompatDialog>()

    private fun <T> main(block: () -> T): T {
        var result: Result<T>? = null
        instrumentation.runOnMainSync { result = runCatching(block) }
        return result!!.getOrThrow()
    }

    private fun dp(value: Int) = (value * activity.resources.displayMetrics.density).toInt()

    @Before fun setUp() {
        DialogAnchorCompat.largeScreenOverride = true
        activity = instrumentation.startActivitySync(Intent(instrumentation.context,
            DialogAnchorTestActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as DialogAnchorTestActivity
        instrumentation.waitForIdleSync()
    }

    @After fun tearDown() {
        DialogAnchorCompat.largeScreenOverride = null
        main {
            dialogs.forEach { it.dismiss() }
            activity.finish()
        }
    }

    private fun addAnchor(width: Int, height: Int, gravity: Int, marginStart: Int, marginTop: Int,
                          rtl: Boolean = false): View = main {
        View(activity).apply {
            if (rtl) layoutDirection = View.LAYOUT_DIRECTION_RTL
            activity.content.addView(this, FrameLayout.LayoutParams(width, height, gravity).apply {
                this.marginStart = marginStart
                topMargin = marginTop
            })
        }
    }

    private fun createDialog(): AppCompatDialog = main {
        AppCompatDialog(activity).apply {
            setContentView(View(context).apply { setBackgroundColor(Color.MAGENTA) })
            window!!.setLayout(dp(DIALOG_WIDTH_DP), dp(DIALOG_HEIGHT_DP))
            dialogs += this
        }
    }

    private fun View.screenLocation() = IntArray(2).also { getLocationOnScreen(it) }

    /** Expected on-screen top-left of the dialog window, computed independently in screen space. */
    private fun expectedTopLeft(anchor: View, anchorType: AnchorType = AnchorType.REGULAR): Point {
        val root = activity.window.decorView
        val rootLocation = root.screenLocation()
        val insets = ViewCompat.getRootWindowInsets(root)!!
            .getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
        val containerLeft = rootLocation[0] + insets.left
        val containerRight = rootLocation[0] + root.width - insets.right
        val dialogWidth = dp(DIALOG_WIDTH_DP)
        val toolbarWidth = activity.resources.getDimensionPixelSize(R.dimen.oui_des_dialog_anchor_toolbar_width)
        val anchorLocation = anchor.screenLocation()
        var refLeft = anchorLocation[0]
        var refWidth = anchor.width
        if (anchorType == AnchorType.TOOLBAR) {
            if (anchor.layoutDirection != View.LAYOUT_DIRECTION_RTL) refLeft += anchor.width - toolbarWidth
            refWidth = toolbarWidth
        }
        val left = (refLeft - (dialogWidth - refWidth) / 2).coerceIn(containerLeft, containerRight - dialogWidth)
        val top = anchorLocation[1] + anchor.height +
            activity.resources.getDimensionPixelSize(R.dimen.oui_des_dialog_anchor_margin_top)
        return Point(left, top)
    }

    private fun AppCompatDialog.topLeft() = window!!.decorView.screenLocation().let { Point(it[0], it[1]) }

    private fun awaitPlacement(dialog: AppCompatDialog, anchor: View, anchorType: AnchorType = AnchorType.REGULAR) {
        val deadline = SystemClock.uptimeMillis() + 3000
        var placement: Pair<Point, Point>
        do {
            instrumentation.waitForIdleSync()
            placement = main { expectedTopLeft(anchor, anchorType) to dialog.topLeft() }
            if (placement.first == placement.second) return
            SystemClock.sleep(50)
        } while (SystemClock.uptimeMillis() < deadline)
        assertEquals(placement.first, placement.second)
    }

    private fun AppCompatDialog.anchorState() =
        window!!.decorView.getTag(R.id.tag_dialog_anchor) as DialogAnchorCompat.AnchorState?

    @Test fun regularAnchorPlacesDialogBelowAndCentered() {
        val anchor = addAnchor(dp(48), dp(48), Gravity.TOP or Gravity.START, dp(120), dp(100))
        val dialog = createDialog()
        instrumentation.waitForIdleSync()
        main {
            DialogAnchorCompat.setAnchor(dialog, anchor, AnchorType.REGULAR)
            assertEquals(Gravity.TOP or Gravity.LEFT, dialog.window!!.attributes.gravity)
            dialog.show()
        }
        awaitPlacement(dialog, anchor)
    }

    @Test fun toolbarAnchorCentersOnEndOverflowButton() {
        val anchor = addAnchor(dp(200), dp(56), Gravity.TOP or Gravity.START, dp(60), dp(40))
        val dialog = createDialog()
        instrumentation.waitForIdleSync()
        main { DialogAnchorCompat.setAnchor(dialog, anchor, AnchorType.TOOLBAR); dialog.show() }
        awaitPlacement(dialog, anchor, AnchorType.TOOLBAR)
    }

    @Test fun toolbarAnchorInRtlCentersOnStartOverflowButton() {
        val anchor = addAnchor(dp(200), dp(56), Gravity.TOP or Gravity.START, dp(60), dp(40), rtl = true)
        val dialog = createDialog()
        instrumentation.waitForIdleSync()
        main {
            assertEquals(View.LAYOUT_DIRECTION_RTL, anchor.layoutDirection)
            DialogAnchorCompat.setAnchor(dialog, anchor, AnchorType.TOOLBAR)
            dialog.show()
        }
        awaitPlacement(dialog, anchor, AnchorType.TOOLBAR)
    }

    @Test fun dialogIsClampedToTheContainerEnd() {
        val anchor = addAnchor(dp(48), dp(48), Gravity.TOP or Gravity.END, 0, dp(100))
        val dialog = createDialog()
        instrumentation.waitForIdleSync()
        main { DialogAnchorCompat.setAnchor(dialog, anchor, AnchorType.REGULAR); dialog.show() }
        awaitPlacement(dialog, anchor)
        main {
            val root = activity.window.decorView
            val insets = ViewCompat.getRootWindowInsets(root)!!
                .getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            assertEquals(root.screenLocation()[0] + root.width - insets.right,
                dialog.topLeft().x + dialog.window!!.decorView.width)
        }
    }

    @Test fun anchorNotLaidOutYetIsAppliedOnceLaidOut() {
        val dialog = createDialog()
        val anchor = main {
            View(activity).also {
                activity.content.addView(it, FrameLayout.LayoutParams(dp(48), dp(48),
                    Gravity.TOP or Gravity.START).apply { marginStart = dp(150); topMargin = dp(160) })
                assertFalse(it.isLaidOut)
                DialogAnchorCompat.setAnchor(dialog, it, AnchorType.REGULAR)
                dialog.show()
            }
        }
        awaitPlacement(dialog, anchor)
    }

    @Test fun repeatCallRealignsToTheNewAnchor() {
        val first = addAnchor(dp(48), dp(48), Gravity.TOP or Gravity.START, dp(40), dp(80))
        val second = addAnchor(dp(48), dp(48), Gravity.TOP or Gravity.START, dp(160), dp(200))
        val dialog = createDialog()
        instrumentation.waitForIdleSync()
        main { DialogAnchorCompat.setAnchor(dialog, first, AnchorType.REGULAR); dialog.show() }
        awaitPlacement(dialog, first)
        main { DialogAnchorCompat.setAnchor(dialog, second, AnchorType.REGULAR) }
        awaitPlacement(dialog, second)
    }

    @Test fun dismissStopsObservingAndReshowRealigns() {
        val anchor = addAnchor(dp(48), dp(48), Gravity.TOP or Gravity.START, dp(40), dp(80))
        val dialog = createDialog()
        instrumentation.waitForIdleSync()
        main { DialogAnchorCompat.setAnchor(dialog, anchor, AnchorType.REGULAR); dialog.show() }
        awaitPlacement(dialog, anchor)
        main {
            assertTrue(dialog.anchorState()!!.isObservingRoot)
            dialog.dismiss()
        }
        instrumentation.waitForIdleSync()
        main {
            assertFalse(dialog.anchorState()!!.isObservingRoot)
            (anchor.layoutParams as FrameLayout.LayoutParams).apply {
                marginStart = dp(170)
                topMargin = dp(220)
            }
            anchor.requestLayout()
        }
        instrumentation.waitForIdleSync()
        main { dialog.show() }
        awaitPlacement(dialog, anchor)
        main { assertTrue(dialog.anchorState()!!.isObservingRoot) }
    }

    @Test fun smallScreenLeavesTheWindowUntouched() {
        DialogAnchorCompat.largeScreenOverride = false
        val anchor = addAnchor(dp(48), dp(48), Gravity.TOP or Gravity.START, dp(120), dp(100))
        val dialog = createDialog()
        instrumentation.waitForIdleSync()
        main {
            val before = dialog.window!!.attributes.let { Triple(it.gravity, it.x, it.y) }
            DialogAnchorCompat.setAnchor(dialog, anchor, AnchorType.REGULAR)
            assertEquals(before, dialog.window!!.attributes.let { Triple(it.gravity, it.x, it.y) })
            assertNull(dialog.anchorState())
        }
    }

    private companion object {
        const val DIALOG_WIDTH_DP = 120
        const val DIALOG_HEIGHT_DP = 80
    }
}
