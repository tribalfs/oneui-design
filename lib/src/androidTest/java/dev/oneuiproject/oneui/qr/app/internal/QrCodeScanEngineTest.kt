package dev.oneuiproject.oneui.qr.app.internal

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.ImageFormat
import android.media.ImageReader
import android.media.ImageWriter
import android.os.Looper
import android.os.SystemClock
import androidx.camera.core.ImageInfo
import androidx.camera.core.ImageProxy
import androidx.camera.core.internal.utils.ImageUtil
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.lang.reflect.Proxy
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@RunWith(AndroidJUnit4::class)
class QrCodeScanEngineTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)
    private fun await(condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (!condition() && SystemClock.uptimeMillis() < deadline) SystemClock.sleep(10)
        assertTrue("Timed out waiting for engine state", condition())
    }

    private class Listener : QrCodeScanEngine.Listener {
        val detections = AtomicInteger()
        val errors = AtomicInteger()
        var bitmap: Bitmap? = null
        override fun isAnalysisPaused(): Boolean {
            assertEquals(Looper.getMainLooper(), Looper.myLooper())
            return false
        }
        override fun onQrDetected(qrContent: String, frameBitmap: Bitmap, barcode: Barcode, isCameraInput: Boolean) {
            assertEquals(Looper.getMainLooper(), Looper.myLooper())
            assertEquals("engine-regression", qrContent)
            bitmap = frameBitmap
            detections.incrementAndGet()
        }
        override fun onInputImageError(cause: Exception?) { errors.incrementAndGet() }
    }

    /** Real YUV media image, with a proxy that counts frame ownership transfers. */
    @SuppressLint("RestrictedApi")
    private class Frame(
        width: Int = 32,
        height: Int = 32,
        rotation: Int = 0,
        luminance: (Int, Int) -> Int = { _, _ -> 255 }
    ) : AutoCloseable {
        val reader = ImageReader.newInstance(width, height, ImageFormat.YUV_420_888, 2)
        val writer = ImageWriter.newInstance(reader.surface, 2)
        val closes = AtomicInteger()
        val image = run {
            val input = writer.dequeueInputImage()
            input.planes.forEachIndexed { index, plane ->
                val planeWidth = if (index == 0) width else width / 2
                val planeHeight = if (index == 0) height else height / 2
                for (y in 0 until planeHeight) for (x in 0 until planeWidth) {
                    plane.buffer.put(y * plane.rowStride + x * plane.pixelStride,
                        (if (index == 0) luminance(x, y) else 128).toByte())
                }
            }
            writer.queueInputImage(input)
            var result = reader.acquireNextImage()
            val deadline = SystemClock.uptimeMillis() + 5_000
            while (result == null && SystemClock.uptimeMillis() < deadline) {
                SystemClock.sleep(10)
                result = reader.acquireNextImage()
            }
            checkNotNull(result)
        }
        private val info = Proxy.newProxyInstance(ImageInfo::class.java.classLoader, arrayOf(ImageInfo::class.java)) { _, method, _ ->
            when (method.name) { "getRotationDegrees" -> rotation; "getTimestamp" -> 0L; else -> null }
        } as ImageInfo
        val proxy = Proxy.newProxyInstance(ImageProxy::class.java.classLoader, arrayOf(ImageProxy::class.java)) { receiver, method, _ ->
            when (method.name) {
                "toBitmap" -> ImageUtil.createBitmapFromImageProxy(receiver as ImageProxy)
                "getImage" -> image
                "getImageInfo" -> info
                "getWidth" -> image.width
                "getHeight" -> image.height
                "getFormat" -> image.format
                "getPlanes" -> image.planes.map { plane ->
                    Proxy.newProxyInstance(ImageProxy.PlaneProxy::class.java.classLoader,
                        arrayOf(ImageProxy.PlaneProxy::class.java)) { _, planeMethod, _ ->
                        when (planeMethod.name) {
                            "getBuffer" -> plane.buffer
                            "getRowStride" -> plane.rowStride
                            "getPixelStride" -> plane.pixelStride
                            else -> null
                        }
                    } as ImageProxy.PlaneProxy
                }.toTypedArray()
                "close" -> { closes.incrementAndGet(); image.close(); null }
                else -> error("Unexpected proxy call: ${method.name}")
            }
        } as ImageProxy
        override fun close() { image.close(); writer.close(); reader.close() }
    }

    private fun scanner(process: () -> com.google.android.gms.tasks.Task<List<Barcode>>): BarcodeScanner =
        Proxy.newProxyInstance(BarcodeScanner::class.java.classLoader, arrayOf(BarcodeScanner::class.java)) { _, method, _ ->
            when (method.name) { "process" -> process(); "close" -> null; else -> null }
        } as BarcodeScanner

    private fun barcode(): Barcode {
        val pixels = MultiFormatWriter().encode("engine-regression", BarcodeFormat.QR_CODE, 256, 256)
        val bitmap = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        bitmap.setPixels(IntArray(256 * 256) { if (pixels[it % 256, it / 256]) -0x1000000 else -1 }, 0, 256, 0, 0, 256, 256)
        val client = BarcodeScanning.getClient()
        try { return Tasks.await(client.process(InputImage.fromBitmap(bitmap, 0)), 20, TimeUnit.SECONDS).first() }
        finally { client.close(); bitmap.recycle() }
    }

    @Test fun realYuvQrFrameDecodesAndRotatesWithoutChangingResolution() {
        val pixels = MultiFormatWriter().encode("engine-regression", BarcodeFormat.QR_CODE, 256, 256)
        val listener = Listener()
        val engine = QrCodeScanEngine(listener)
        try {
            Frame(256, 288, 90) { x, y ->
                if (y in 16 until 272 && pixels[x, y - 16]) 0 else 255
            }.use { frame ->
                engine.analyze(frame.proxy)
                await { frame.closes.get() == 1 }
                assertEquals(1, listener.detections.get())
                assertEquals(288, listener.bitmap!!.width)
                assertEquals(256, listener.bitmap!!.height)
                listener.bitmap!!.recycle()
            }
        } finally { main { engine.release() } }
    }

    @Test fun canceledSingleImageReportsErrorWithoutRecyclingCallerBitmap() {
        val cancellation = CancellationTokenSource()
        val pending = TaskCompletionSource<List<Barcode>>(cancellation.token)
        val listener = Listener()
        val engine = QrCodeScanEngine(listener, { scanner { pending.task } })
        val bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        try {
            main { engine.processSingleImage(InputImage.fromBitmap(bitmap, 0), bitmap) }
            cancellation.cancel()
            await { listener.errors.get() == 1 }
            assertFalse(bitmap.isRecycled)
        } finally { main { engine.release() }; bitmap.recycle() }
    }

    @Test fun pausedFramesNeverReachScanner() {
        val submissions = AtomicInteger()
        val engine = QrCodeScanEngine(Listener(), { scanner { submissions.incrementAndGet(); Tasks.forResult(emptyList()) } })
        Frame().use { frame ->
            engine.pauseAnalysis()
            engine.analyze(frame.proxy)
            assertEquals(1, frame.closes.get())
            assertEquals(0, submissions.get())
        }
        main { engine.release() }
    }

    @Test fun uiPausedFramesNeverReachScannerAndResumeDoesNotOverrideUiPause() {
        val submissions = AtomicInteger()
        val engine = QrCodeScanEngine(Listener(), { scanner { submissions.incrementAndGet(); Tasks.forResult(emptyList()) } })
        main { engine.setUiAnalysisPaused(true); engine.resumeAnalysis() }
        Frame().use { frame ->
            engine.analyze(frame.proxy)
            assertEquals(1, frame.closes.get())
            assertEquals(0, submissions.get())
        }
        main { engine.setUiAnalysisPaused(false) }
        Frame().use { frame ->
            engine.analyze(frame.proxy)
            await { frame.closes.get() == 1 }
            assertEquals(1, submissions.get())
        }
        main { engine.release() }
    }

    @Test fun canceledTaskClosesFrameAndAllowsNextFrame() {
        val cancellation = CancellationTokenSource()
        val pending = TaskCompletionSource<List<Barcode>>(cancellation.token)
        val submissions = AtomicInteger()
        val engine = QrCodeScanEngine(Listener(), { scanner {
            if (submissions.incrementAndGet() == 1) pending.task else Tasks.forResult(emptyList())
        } })
        Frame().use { first -> Frame().use { dropped -> Frame().use { next ->
            engine.analyze(first.proxy)
            engine.analyze(dropped.proxy)
            assertEquals(1, dropped.closes.get())
            assertEquals(1, submissions.get())
            cancellation.cancel()
            await { first.closes.get() == 1 }
            engine.analyze(next.proxy)
            await { next.closes.get() == 1 }
            assertEquals(2, submissions.get())
        } } }
        main { engine.release() }
    }

    @Test fun synchronousSubmissionFailureClosesFrameAndAllowsRetry() {
        val submissions = AtomicInteger()
        val engine = QrCodeScanEngine(Listener(), { scanner {
            if (submissions.incrementAndGet() == 1) error("submission failed") else Tasks.forResult(emptyList())
        } })
        Frame().use { first -> Frame().use { next ->
            engine.analyze(first.proxy)
            assertEquals(1, first.closes.get())
            engine.analyze(next.proxy)
            await { next.closes.get() == 1 }
            assertEquals(2, submissions.get())
        } }
        main { engine.release() }
    }

    @Test fun conversionRunsOffMainAndKeepsFrameUntilUiDelivery() {
        val detected = barcode()
        val listener = Listener()
        val engine = QrCodeScanEngine(listener, { scanner { Tasks.forResult(listOf(detected)) } }, { proxy ->
            assertNotEquals(Looper.getMainLooper(), Looper.myLooper())
            assertNotNull(proxy.image)
            Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        })
        Frame().use { frame ->
            engine.analyze(frame.proxy)
            await { frame.closes.get() == 1 }
            assertEquals(1, listener.detections.get())
            assertFalse(listener.bitmap!!.isRecycled)
            listener.bitmap!!.recycle()
        }
        main { engine.release() }
    }

    @Test fun releaseDuringConversionDiscardsBitmapAndRecreatesScanner() {
        val detected = barcode()
        val listener = Listener()
        val started = CountDownLatch(1)
        val unblock = CountDownLatch(1)
        val factories = AtomicInteger()
        var converted: Bitmap? = null
        val engine = QrCodeScanEngine(listener, {
            factories.incrementAndGet()
            scanner { Tasks.forResult(listOf(detected)) }
        }, {
            started.countDown()
            check(unblock.await(5, TimeUnit.SECONDS))
            Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).also { converted = it }
        })
        try {
            Frame().use { frame ->
                engine.analyze(frame.proxy)
                assertTrue(started.await(5, TimeUnit.SECONDS))
                assertEquals(0, frame.closes.get())
                main { engine.release() }
                unblock.countDown()
                await { frame.closes.get() == 1 }
                assertEquals(0, listener.detections.get())
                assertTrue(converted!!.isRecycled)
            }
            Frame().use { next ->
                engine.analyze(next.proxy)
                await { next.closes.get() == 1 }
                assertEquals(2, factories.get())
                assertEquals(1, listener.detections.get())
                listener.bitmap!!.recycle()
            }
        } finally { unblock.countDown(); main { engine.release() } }
    }
}
