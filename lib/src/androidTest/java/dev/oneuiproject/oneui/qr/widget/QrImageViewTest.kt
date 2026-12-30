package dev.oneuiproject.oneui.qr.widget

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import dev.oneuiproject.oneui.qr.utils.QrEncoder
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class QrImageViewTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)
    private fun image(view: QrImageView) = (view.drawable as BitmapDrawable).bitmap
    private fun encoder(view: QrImageView) = QrImageView::class.java.getDeclaredField(if (view.isAsyncGenerationEnabled) "cachedEncoder" else "cachedSyncEncoder")
        .apply { isAccessible = true }.get(view) as QrEncoder
    private fun matrix(encoder: QrEncoder): Any = (QrEncoder::class.java.getDeclaredField("encodedMatrix\$delegate")
        .apply { isAccessible = true }.get(encoder) as Lazy<*>).value!!
    private fun view(content: String = "qr-image-regression") = QrImageView(instrumentation.targetContext).apply {
        isAsyncGenerationEnabled = false
        setContent(content)
        setSize(256)
        setForegroundColor(Color.BLACK)
        setBackgroundColor(Color.WHITE)
        setBorderWidth(8)
        setBorderRadius(32)
        invalidate()
    }

    @Test fun stylingReusesEncodedMatrixAndMatchesFreshEncoderPixels() {
        main {
            val view = view()
            val initial = image(view)
            val encoder = encoder(view)
            val matrix = matrix(encoder)
            var fresh: Bitmap? = null
            try {
                view.setForegroundColor(Color.BLUE)
                view.tintAnchor(true)
                view.tintFrame(true)
                view.setBorderWidth(16)
                view.setBorderRadius(12)
                assertSame(initial, image(view)) // Setters still defer rendering until invalidate().
                view.invalidate()
                assertSame(encoder, encoder(view))
                assertSame(matrix, matrix(encoder(view)))
                fresh = QrEncoder(instrumentation.targetContext, "qr-image-regression")
                    .setSize(256).setBackgroundColor(Color.WHITE)
                    .setForegroundColor(Color.BLUE, true, true)
                    .setBorderWidth(16).setBorderRadius(12).generate()!!
                assertTrue(image(view).sameAs(fresh))
                assertFalse(initial.isRecycled) // Previous drawables may be held by consumers.
            } finally {
                val rendered = image(view)
                view.setImageDrawable(null)
                rendered.recycle(); initial.recycle(); fresh?.recycle()
            }
        }
    }

    @Test fun changedContentReplacesCacheAndMatchesFreshEncoder() {
        main {
            val view = view("old-content")
            val oldEncoder = encoder(view)
            val old = image(view)
            var expected: Bitmap? = null
            try {
                view.setContent("new-content")
                view.invalidate()
                assertNotSame(oldEncoder, encoder(view))
                expected = QrEncoder(instrumentation.targetContext, "new-content")
                    .setSize(256).setBackgroundColor(Color.WHITE)
                    .setBorderWidth(8).setBorderRadius(32).generate()!!
                assertTrue(image(view).sameAs(expected))
                assertFalse(image(view).sameAs(old))
                assertFalse(old.isRecycled)
            } finally {
                val rendered = image(view)
                view.setImageDrawable(null)
                rendered.recycle(); old.recycle(); expected?.recycle()
            }
        }
    }

    @Test fun borderChangesRegenerateAndRepeatedValuesReuseDisplayedBitmap() {
        main {
            val view = view()
            val generated = mutableListOf(image(view))
            try {
                assertEquals(272, image(view).width)
                view.setBorderWidth(16)
                view.invalidate()
                generated.add(image(view))
                assertEquals(288, image(view).width)
                val rounded = image(view)
                view.setBorderRadius(0)
                view.invalidate()
                generated.add(image(view))
                assertEquals(rounded.width, image(view).width)
                assertNotEquals(rounded.getPixel(0, 0), image(view).getPixel(0, 0))
                val unchanged = image(view)
                view.setBorderWidth(16)
                view.setBorderRadius(0)
                view.invalidate()
                assertSame(unchanged, image(view))
                view.setBorderWidth(-1)
                view.setBorderRadius(-1)
                view.invalidate()
                generated.add(image(view))
                assertEquals(256, image(view).width)
            } finally {
                view.setImageDrawable(null)
                generated.forEach(Bitmap::recycle)
            }
        }
    }

    @Test fun unframedGeneratedBitmapRemainsOwnedByCallerAcrossRenders() {
        val encoder = QrEncoder(instrumentation.targetContext, "unframed-content").setSize(256).roundedFrame(false)
        val first = encoder.generate()!!
        val second = encoder.setBackgroundColor(Color.WHITE).generate()!!
        try {
            assertEquals(256, first.width)
            assertFalse(first.isRecycled)
            assertFalse(second.isRecycled)
            assertNotSame(first, second)
        } finally { first.recycle(); second.recycle() }
    }

    @Test fun regeneratedStyledImageStillDecodesQrContent() {
        lateinit var view: QrImageView
        lateinit var bitmap: Bitmap
        main {
            view = view()
            image(view).let { previous ->
                view.setSize(512)
                view.setBorderWidth(32)
                view.invalidate()
                previous.recycle()
            }
            bitmap = image(view)
        }
        val scanner = BarcodeScanning.getClient()
        try {
            val results = Tasks.await(scanner.process(InputImage.fromBitmap(bitmap, 0)), 20, TimeUnit.SECONDS)
            assertEquals("qr-image-regression", results.first().rawValue)
        } finally {
            scanner.close()
            main { view.setImageDrawable(null) }
            bitmap.recycle()
        }
    }
    @Test fun finderDrawableRemainsDecodableAcrossImageSizesAndDensities() {
        val scanner = BarcodeScanning.getClient()
        try {
            val base = instrumentation.targetContext
            for (density in listOf(160, 680)) {
                val context = base.createConfigurationContext(android.content.res.Configuration(base.resources.configuration).apply {
                    densityDpi = density
                })
                for (size in listOf(256, 512)) {
                    val bitmap = QrEncoder(context, "qr-finder-scaling").setSize(size)
                        .setBackgroundColor(Color.WHITE).setBorderWidth(64).setBorderRadius(0).generate()!!
                    try {
                        val results = Tasks.await(scanner.process(InputImage.fromBitmap(bitmap, 0)), 20, TimeUnit.SECONDS)
                        assertTrue("No QR decoded at ${density}dpi / ${size}px", results.isNotEmpty())
                        assertEquals("qr-finder-scaling", results.first().rawValue)
                    } finally { bitmap.recycle() }
                }
            }
        } finally { scanner.close() }
    }

    private fun awaitImage(view: QrImageView, expected: Bitmap) {
        val deadline = android.os.SystemClock.uptimeMillis() + 5_000
        var matches = false
        while (!matches && android.os.SystemClock.uptimeMillis() < deadline) {
            main { matches = (view.drawable as? BitmapDrawable)?.bitmap?.sameAs(expected) == true }
            if (!matches) android.os.SystemClock.sleep(10)
        }
        assertTrue("Latest asynchronous QR image was not published", matches)
    }

    @Test fun asynchronousUpdatesPublishOnlyLatestContentAndReuseMatrixForStyling() {
        lateinit var view: QrImageView
        main {
            view = view("initial")
            view.isAsyncGenerationEnabled = true
            view.setContent("superseded")
            view.invalidate()
            view.setContent("latest")
            view.invalidate()
        }
        val expected = QrEncoder(instrumentation.targetContext, "latest").setSize(256)
            .setBackgroundColor(Color.WHITE).setBorderWidth(8).setBorderRadius(32).generate()!!
        try {
            awaitImage(view, expected)
            lateinit var cached: QrEncoder
            lateinit var encoded: Any
            main {
                cached = encoder(view)
                encoded = matrix(cached)
                view.setForegroundColor(Color.BLUE)
                view.invalidate()
            }
            val styled = QrEncoder(instrumentation.targetContext, "latest").setSize(256)
                .setBackgroundColor(Color.WHITE).setForegroundColor(Color.BLUE, false, false)
                .setBorderWidth(8).setBorderRadius(32).generate()!!
            try {
                awaitImage(view, styled)
                main { assertSame(cached, encoder(view)); assertSame(encoded, matrix(encoder(view))) }
            } finally { styled.recycle() }
        } finally { expected.recycle(); main { view.setImageDrawable(null) } }
    }

    @Test fun detachedAsyncViewDiscardsPendingPublicationAndRetriesOnAttachment() {
        lateinit var view: QrImageView
        main {
            view = view("initial")
            view.isAsyncGenerationEnabled = true
            view.setContent("reattached")
            view.invalidate()
            QrImageView::class.java.getDeclaredMethod("onDetachedFromWindow").apply { isAccessible = true }.invoke(view)
        }
        instrumentation.waitForIdleSync()
        main {
            val original = QrEncoder(instrumentation.targetContext, "initial").setSize(256)
                .setBackgroundColor(Color.WHITE).setBorderWidth(8).setBorderRadius(32).generate()!!
            try { assertTrue(image(view).sameAs(original)) } finally { original.recycle() }
            QrImageView::class.java.getDeclaredMethod("onAttachedToWindow").apply { isAccessible = true }.invoke(view)
        }
        val expected = QrEncoder(instrumentation.targetContext, "reattached").setSize(256)
            .setBackgroundColor(Color.WHITE).setBorderWidth(8).setBorderRadius(32).generate()!!
        try { awaitImage(view, expected) }
        finally { expected.recycle(); main { view.setImageDrawable(null) } }
    }

    @Test fun nullContentClearsImageAndCannotPublishCanceledRender() {
        lateinit var view: QrImageView
        main {
            view = view()
            view.isAsyncGenerationEnabled = true
            view.setContent("superseded")
            view.invalidate()
            view.setContent(null)
            view.invalidate()
            assertNull(view.drawable)
        }
        instrumentation.waitForIdleSync()
        main { assertNull(view.drawable) }
    }

    @Test fun defaultGenerationIsAsynchronousAndPublishesExpectedImage() {
        lateinit var view: QrImageView
        main {
            view = QrImageView(instrumentation.targetContext)
            assertTrue(view.isAsyncGenerationEnabled)
            view.setContent("async-default")
            view.setSize(256)
            view.setBackgroundColor(Color.WHITE)
            view.setForegroundColor(Color.BLACK)
            view.setBorderWidth(8)
            view.setBorderRadius(32)
            view.invalidate()
            assertNull("Initial generation must not block main", view.drawable)
        }
        val expected = QrEncoder(instrumentation.targetContext, "async-default").setSize(256)
            .setBackgroundColor(Color.WHITE).setBorderWidth(8).setBorderRadius(32).generate()!!
        try { awaitImage(view, expected) }
        finally { expected.recycle(); main { view.setImageDrawable(null) } }
    }

    @Test fun switchingToSynchronousRenderingDoesNotWaitForAsyncMutex() {
        lateinit var view: QrImageView
        lateinit var mutex: kotlinx.coroutines.sync.Mutex
        main {
            view = view("initial")
            mutex = QrImageView::class.java.getDeclaredField("renderMutex")
                .apply { isAccessible = true }.get(view) as kotlinx.coroutines.sync.Mutex
        }
        kotlinx.coroutines.runBlocking { mutex.lock() }
        try {
            main {
                view.isAsyncGenerationEnabled = true
                view.setContent("queued")
                view.invalidate()
                assertFalse(view.isQrImageReady)
                view.isAsyncGenerationEnabled = false
                view.setContent("synchronous")
                view.invalidate()
                assertTrue(view.isQrImageReady)
            }
        } finally { mutex.unlock() }
        instrumentation.waitForIdleSync()
        val expected = QrEncoder(instrumentation.targetContext, "synchronous").setSize(256)
            .setBackgroundColor(Color.WHITE).setBorderWidth(8).setBorderRadius(32).generate()!!
        try { main { assertTrue(image(view).sameAs(expected)); view.setImageDrawable(null) } }
        finally { expected.recycle() }
    }

    @Test fun readinessIsFalseUntilLatestAsyncImageIsInstalled() {
        lateinit var view: QrImageView
        val events = mutableListOf<Boolean>()
        main {
            view = view()
            view.onQrImageReadyChanged = {
                assertEquals(android.os.Looper.getMainLooper(), android.os.Looper.myLooper())
                assertEquals(it, view.isQrImageReady)
                events.add(it)
            }
            view.isAsyncGenerationEnabled = true
            view.setContent("ready-latest")
            view.invalidate()
            assertFalse(view.isQrImageReady)
        }
        val expected = QrEncoder(instrumentation.targetContext, "ready-latest").setSize(256)
            .setBackgroundColor(Color.WHITE).setBorderWidth(8).setBorderRadius(32).generate()!!
        try {
            awaitImage(view, expected)
            main {
                assertEquals(listOf(false, true), events)
                view.setContent(null); view.invalidate()
                assertFalse(view.isQrImageReady)
                assertEquals(false, events.last())
            }
        } finally { expected.recycle() }
    }

    @Test fun frameMatchesCompositingAnUnframedImage() {
        val context = instrumentation.targetContext
        for (border in listOf(0, 8, 24)) {
            val encoder = QrEncoder(context, "frame-composition").setSize(257)
                .setBackgroundColor(Color.WHITE).setForegroundColor(Color.BLUE, true, true)
                .setBorderWidth(border).setBorderRadius(32)
            val body = encoder.roundedFrame(false).generate()!!
            val framed = encoder.roundedFrame(true).generate()!!
            val expected = Bitmap.createBitmap(framed.width, framed.height, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(expected)
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            val size = framed.width.toFloat()
            canvas.drawRoundRect(android.graphics.RectF(0f, 0f, size, size), 32f, 32f, paint)
            canvas.drawBitmap(body, border.toFloat(), border.toFloat(), null)
            paint.color = Color.BLUE; paint.style = android.graphics.Paint.Style.STROKE; paint.strokeWidth = 2f
            canvas.drawRoundRect(android.graphics.RectF(1f, 1f, size - 1f, size - 1f), 32f, 32f, paint)
            try { assertTrue("Border $border changed frame composition", framed.sameAs(expected)) }
            finally { body.recycle(); framed.recycle(); expected.recycle() }
        }
    }

}
