package dev.oneuiproject.oneui.dialog

import android.content.Intent
import android.view.View
import androidx.test.platform.app.InstrumentationRegistry
import dev.oneuiproject.oneui.qr.app.internal.QrImageLoaderTestActivity
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class GridMenuDialogLifecycleTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)
    private fun field(dialog: GridMenuDialog, name: String) = GridMenuDialog::class.java
        .getDeclaredField(name).apply { isAccessible = true }.get(dialog)

    private fun checkCleanup(replaceAnchor: Boolean, detach: Boolean = false) {
        val activity = instrumentation.startActivitySync(Intent(instrumentation.context,
            QrImageLoaderTestActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as QrImageLoaderTestActivity
        lateinit var dialog: GridMenuDialog
        lateinit var anchor: View
        val passedDelay = CountDownLatch(1)
        try {
            instrumentation.waitForIdleSync()
            main {
                anchor = activity.imageView
                assertTrue(anchor.isAttachedToWindow)
                dialog = GridMenuDialog(activity).apply {
                    addItem(GridMenuDialog.GridItem(1, "Item", null))
                    setAnchor(anchor)
                    show()
                }
                val listener = field(dialog, "onLayoutChangeListener") as View.OnLayoutChangeListener
                listener.onLayoutChange(anchor, 0, 0, 20, 20, 0, 0, 10, 10)
                assertSame(anchor, field(dialog, "pendingAnchorUpdate"))
                when {
                    detach -> (anchor.parent as android.view.ViewGroup).removeView(anchor)
                    replaceAnchor -> dialog.setAnchor(null)
                    else -> dialog.dismiss()
                }
                assertNull(field(dialog, "pendingAnchorUpdate"))
                if (replaceAnchor) assertEquals(View.VISIBLE, dialog.window!!.decorView.visibility)
                (field(dialog, "updateDialogWidthAndPositionRunnable") as Runnable).run()
                assertNull(field(dialog, "currentAnchorView"))
                activity.window.decorView.postDelayed({ passedDelay.countDown() }, 650)
            }
            assertTrue(passedDelay.await(3, TimeUnit.SECONDS))
            main {
                if (!replaceAnchor) assertFalse(dialog.isShowing)
                assertNull(field(dialog, "pendingAnchorUpdate"))
            }
        } finally { main { dialog.dismiss(); activity.finish() } }
    }
    @Test fun validQueuedRepositionRestoresHiddenDialog() {
        val activity = instrumentation.startActivitySync(Intent(instrumentation.context,
            QrImageLoaderTestActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as QrImageLoaderTestActivity
        lateinit var dialog: GridMenuDialog
        try {
            instrumentation.waitForIdleSync()
            main {
                val anchor = activity.imageView
                dialog = GridMenuDialog(activity).apply {
                    addItem(GridMenuDialog.GridItem(1, "Item", null))
                    setAnchor(anchor); show()
                }
                (field(dialog, "onLayoutChangeListener") as View.OnLayoutChangeListener)
                    .onLayoutChange(anchor, 0, 0, 20, 20, 0, 0, 10, 10)
                assertEquals(View.GONE, dialog.window!!.decorView.visibility)
                (field(dialog, "updateDialogWidthAndPositionRunnable") as Runnable).run()
                assertTrue(dialog.isShowing)
                assertNull(field(dialog, "pendingAnchorUpdate"))
            }
        } finally { main { dialog.dismiss(); activity.finish() } }
    }

    @Test fun dismissalCancelsQueuedReopen() = checkCleanup(false)
    @Test fun removingAnchorCancelsQueuedReposition() = checkCleanup(true)
    @Test fun detachingAnchorDismissesAndCancelsQueuedReopen() = checkCleanup(false, true)
}
