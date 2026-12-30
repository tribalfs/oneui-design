package dev.oneuiproject.oneui.qr.widget

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import android.os.Looper
import android.os.SystemClock
import android.widget.FrameLayout
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import dev.oneuiproject.oneui.qr.app.internal.QrImageCropper
import dev.oneuiproject.oneui.qr.app.internal.QrImageLoaderTestActivity
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
class QrCodeScannerCropTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)
    private fun await(condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (!condition() && SystemClock.uptimeMillis() < deadline) SystemClock.sleep(10)
        assertTrue("Timed out waiting for scanner crop", condition())
    }
    private fun awaitMain(condition: () -> Boolean) = await {
        var ready = false
        main { ready = condition() }
        ready
    }
    private fun startActivity() = instrumentation.startActivitySync(
        Intent(instrumentation.context, QrImageLoaderTestActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    ) as QrImageLoaderTestActivity
    private fun installCropper(view: QrCodeScannerView, cropper: QrImageCropper) {
        QrCodeScannerView::class.java.getDeclaredField("imageCropper\$delegate")
            .apply { isAccessible = true }.set(view, lazyOf(cropper))
    }
    private fun input(view: QrCodeScannerView) = QrCodeScannerView::class.java.getDeclaredField("staticInputImage")
        .apply { isAccessible = true }.get(view) as InputImage

    @Test fun displayAndQuietZoneCropsPublishTogetherAndStillDecode() {
        val activity = startActivity()
        val source = Bitmap.createBitmap(640, 640, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        val matrix = MultiFormatWriter().encode("crop-regression", BarcodeFormat.QR_CODE, 256, 256)
        source.setPixels(IntArray(256 * 256) { if (matrix[it % 256, it / 256]) Color.BLACK else Color.WHITE }, 0, 256, 192, 192, 256, 256)
        lateinit var view: QrCodeScannerView
        var ready = false
        lateinit var display: Bitmap
        lateinit var detector: Bitmap
        try {
            main {
                // Crop preparation is independent of camera/listener initialization.
                view = QrCodeScannerView(activity)
                activity.setContentView(FrameLayout(activity).apply { addView(view, FrameLayout.LayoutParams(500, 500)) })
                view.showDecodedImage(source)
            }
            awaitMain { !view.getDecodedImageBounds().isEmpty }
            main {
                val bounds = view.getDecodedImageBounds()
                val crop = RectF(bounds).apply { inset(width() / 4, height() / 4) }
                val originalCrop = RectF(crop)
                view.cropAndDecode(crop) {
                    assertEquals(Looper.getMainLooper(), Looper.myLooper())
                    display = view.getDecodedImage()!!
                    detector = input(view).bitmapInternal!!
                    assertTrue(display.width in 319..320)
                    assertTrue(display.height in 319..320)
                    assertTrue(detector.width > display.width)
                    assertTrue(detector.height > display.height)
                    ready = true
                }
                assertFalse(ready)
                assertSame(source, view.getDecodedImage())
                assertEquals(originalCrop, crop)
            }
            awaitMain { ready }
            val scanner = BarcodeScanning.getClient()
            try {
                val decoded = Tasks.await(scanner.process(InputImage.fromBitmap(detector, 0)), 20, TimeUnit.SECONDS)
                assertEquals("crop-regression", decoded.first().rawValue)
            } finally { scanner.close() }
            assertFalse(source.isRecycled)
        } finally {
            main { view.resetDecodedImage(); activity.finish() }
            awaitMain { activity.isDestroyed }
            if (ready) { display.recycle(); if (detector !== display) detector.recycle() }
            source.recycle()
        }
    }

    @Test fun resettingDetectionDropsHiddenDrawableWithoutRecyclingCallerBitmap() {
        val activity = startActivity()
        val bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        try {
            main {
                val view = QrCodeScannerView(activity)
                val image = QrCodeScannerView::class.java.getDeclaredField("qrDetectedImage")
                    .apply { isAccessible = true }.get(view) as android.widget.ImageView
                image.setImageBitmap(bitmap)
                QrCodeScannerView::class.java.getDeclaredMethod("resetQrImageGroup")
                    .apply { isAccessible = true }.invoke(view)
                assertNull(image.drawable)
                assertFalse(bitmap.isRecycled)
            }
        } finally { main { activity.finish() }; bitmap.recycle() }
    }

    @Test fun replacingImageDiscardsPendingCrop() = cancelPendingCrop(false)
    @Test fun detachingViewDiscardsPendingCrop() = cancelPendingCrop(true)

    private fun cancelPendingCrop(detach: Boolean) {
        val activity = startActivity()
        val source = Bitmap.createBitmap(640, 640, Bitmap.Config.ARGB_8888)
        val replacement = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val copied = AtomicReference<Bitmap>()
        val callbacks = AtomicInteger()
        val cropper = QrImageCropper(copyRegion = { bitmap, rect ->
            started.countDown(); check(release.await(5, TimeUnit.SECONDS))
            Bitmap.createBitmap(bitmap, rect.left, rect.top, rect.width(), rect.height()).also(copied::set)
        })
        lateinit var view: QrCodeScannerView
        lateinit var container: FrameLayout
        try {
            main {
                view = QrCodeScannerView(activity)
                installCropper(view, cropper)
                container = FrameLayout(activity).apply { addView(view, FrameLayout.LayoutParams(500, 500)) }
                activity.setContentView(container)
                view.showDecodedImage(source)
            }
            awaitMain { !view.getDecodedImageBounds().isEmpty }
            main {
                val bounds = view.getDecodedImageBounds()
                view.cropAndDecode(RectF(bounds).apply { inset(width() / 4, height() / 4) }) { callbacks.incrementAndGet() }
            }
            assertTrue(started.await(5, TimeUnit.SECONDS))
            main { if (detach) container.removeView(view) else view.showDecodedImage(replacement) }
            release.countDown()
            await { copied.get()?.isRecycled == true }
            main {
                assertEquals(0, callbacks.get())
                if (!detach) assertSame(replacement, view.getDecodedImage())
                assertFalse(source.isRecycled)
            }
        } finally {
            release.countDown()
            main { cropper.cancel(); activity.finish() }
            awaitMain { activity.isDestroyed }
            source.recycle(); replacement.recycle()
        }
    }
}
