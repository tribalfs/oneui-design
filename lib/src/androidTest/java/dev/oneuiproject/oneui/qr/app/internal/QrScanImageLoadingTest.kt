package dev.oneuiproject.oneui.qr.app.internal

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import dev.oneuiproject.oneui.qr.app.QrScanActivity
import dev.oneuiproject.oneui.qr.widget.QrCodeScannerView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Exercises the actual scanner activity's private picker/restoration entry points. */
@RunWith(AndroidJUnit4::class)
class QrScanImageLoadingTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.context

    private fun field(activity: QrScanActivity, name: String): Any? =
        QrScanActivity::class.java.getDeclaredField(name).apply { isAccessible = true }.get(activity)

    private fun invoke(activity: QrScanActivity, name: String, value: Any, type: Class<*>) {
        QrScanActivity::class.java.getDeclaredMethod(name, type).apply { isAccessible = true }
            .invoke(activity, value)
    }

    private fun awaitMain(condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (SystemClock.uptimeMillis() < deadline) {
            var done = false
            instrumentation.runOnMainSync { done = condition() }
            if (done) return
            SystemClock.sleep(10)
        }
        fail("Timed out waiting for scanner image state")
    }

    @Test fun delayedInitialPreviewDoesNotReplayReturnToCameraAnimation() {
        val activity = instrumentation.startActivitySync(
            Intent(context, QrScanActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ) as QrScanActivity
        try {
            instrumentation.runOnMainSync {
                val scanner = field(activity, "qrCodeScannerView") as QrCodeScannerView
                activity.onStaticImageModeChanged(true)
                assertEquals(false, field(activity, "initialLiveAnimationPending"))
                activity.onStaticImageModeChanged(false)
                scanner.pauseAnalysis(false)
                val animation = QrCodeScannerView::class.java.getDeclaredField("roiLottie")
                    .apply { isAccessible = true }.get(scanner) as com.airbnb.lottie.LottieAnimationView
                animation.pauseAnimation()
                animation.progress = 0.4f
                QrScanActivity::class.java.getDeclaredMethod("onCameraPreviewStreaming")
                    .apply { isAccessible = true }.invoke(activity)
                assertFalse("Late streaming callback restarted the ROI animation", animation.isAnimating)
                assertEquals(0.4f, animation.progress, 0.001f)
            }
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
            awaitMain { activity.isDestroyed }
        }
    }

    @Test fun pendingCropPreservesSourceAndSelectionForActivityRestoration() {
        val activity = instrumentation.startActivitySync(
            Intent(context, QrScanActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ) as QrScanActivity
        val file = File(context.cacheDir, "pending-crop-source.png")
        val bitmap = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        try { file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        finally { bitmap.recycle() }
        val uri = Uri.fromFile(file)
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val copied = AtomicReference<Bitmap>()
        val restored = AtomicReference<QrScanActivity>()
        val callbacks = object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(a: Activity, state: Bundle?) {
                if (a is QrScanActivity && a !== activity) restored.set(a)
            }
            override fun onActivityStarted(a: Activity) {}
            override fun onActivityResumed(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivityStopped(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, state: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        }
        activity.application.registerActivityLifecycleCallbacks(callbacks)
        val cropper = QrImageCropper(copyRegion = { _, rect ->
            started.countDown()
            check(release.await(5, TimeUnit.SECONDS))
            Bitmap.createBitmap(rect.width(), rect.height(), Bitmap.Config.ARGB_8888).also(copied::set)
        })
        try {
            instrumentation.runOnMainSync {
                QrScanActivity::class.java.getDeclaredField("currentImageUri").apply { isAccessible = true }.set(activity, uri)
                invoke(activity, "showPickedImage", uri, Uri::class.java)
            }
            awaitMain { (field(activity, "cropOverlayView") as CropOverlayView).getCropRectNormalized() != null }
            instrumentation.runOnMainSync {
                val scanner = field(activity, "qrCodeScannerView") as QrCodeScannerView
                QrCodeScannerView::class.java.getDeclaredField("imageCropper\$delegate")
                    .apply { isAccessible = true }.set(scanner, lazyOf(cropper))
                QrScanActivity::class.java.getDeclaredMethod("confirmCrop").apply { isAccessible = true }.invoke(activity)
            }
            assertTrue(started.await(5, TimeUnit.SECONDS))
            instrumentation.runOnMainSync {
                assertEquals(uri, field(activity, "currentImageUri"))
                assertEquals(false, field(activity, "isDecodePending"))
                val state = Bundle()
                invoke(activity, "onSaveInstanceState", state, Bundle::class.java)
                assertTrue(state.containsKey("qr_crop_image_uri"))
                assertNotNull(state.getFloatArray("qr_crop_norm"))
                assertFalse(state.getBoolean("qr_decode_pending"))
                assertTrue(state.getBoolean("qr_crop_confirmed"))
                activity.recreate()
            }
            awaitMain { activity.isDestroyed }
            release.countDown()
            awaitMain { copied.get()?.isRecycled == true }
            awaitMain { restored.get()?.let { field(it, "isDecodePending") == true } == true }
            instrumentation.runOnMainSync {
                val replacement = restored.get()!!
                assertEquals(uri, field(replacement, "currentImageUri"))
                assertEquals(true, field(replacement, "isCropConfirmed"))
                assertNotNull((field(replacement, "qrCodeScannerView") as QrCodeScannerView).getDecodedImage())
                val state = Bundle()
                invoke(replacement, "onSaveInstanceState", state, Bundle::class.java)
                assertNotNull(state.getFloatArray("qr_crop_norm"))
            }
        } finally {
            release.countDown()
            instrumentation.runOnMainSync { cropper.cancel(); if (!activity.isDestroyed) activity.finish() }
            awaitMain { activity.isDestroyed }
            activity.application.unregisterActivityLifecycleCallbacks(callbacks)
            instrumentation.runOnMainSync { restored.get()?.finish() }
            file.delete()
        }
    }

    @Test fun failedSavedImageRestoresLiveModeAndNextGallerySelectionWorks() {
        val activity = instrumentation.startActivitySync(
            Intent(context, QrScanActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ) as QrScanActivity
        val goodFile = File(context.cacheDir, "scanner-valid-image.png")
        val bitmap = Bitmap.createBitmap(80, 40, Bitmap.Config.ARGB_8888)
        try { goodFile.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        finally { bitmap.recycle() }
        try {
            instrumentation.runOnMainSync {
                invoke(activity, "showFinalCroppedImage", File(context.cacheDir, "does-not-exist.png"), File::class.java)
                assertEquals(true, field(activity, "isStaticImageMode"))
            }
            awaitMain { field(activity, "isStaticImageMode") == false }
            instrumentation.runOnMainSync {
                assertEquals(false, field(activity, "isCroppingActive"))
                assertEquals(View.GONE, (field(activity, "cropBottomMenu") as View).visibility)
                assertEquals(View.GONE, (field(activity, "cropOverlayView") as View).visibility)
                invoke(activity, "showPickedImage", Uri.fromFile(goodFile), Uri::class.java)
            }
            awaitMain {
                (field(activity, "qrCodeScannerView") as QrCodeScannerView).getDecodedImage() != null &&
                    (field(activity, "cropOverlayView") as View).visibility == View.VISIBLE
            }
            instrumentation.runOnMainSync {
                val loaded = (field(activity, "qrCodeScannerView") as QrCodeScannerView).getDecodedImage()!!
                assertEquals(80, loaded.width)
                assertEquals(40, loaded.height)
                assertEquals(true, field(activity, "isCroppingActive"))
                assertEquals(true, field(activity, "isStaticImageMode"))
            }
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
            awaitMain { activity.isDestroyed }
            goodFile.delete()
        }
    }
}
