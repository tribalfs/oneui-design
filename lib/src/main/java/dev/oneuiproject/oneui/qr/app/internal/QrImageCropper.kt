package dev.oneuiproject.oneui.qr.app.internal

import android.graphics.Bitmap
import android.graphics.Rect
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

/** Main-thread requests and callbacks; bitmap copies run on a worker. Source bitmaps stay caller-owned. */
internal class QrImageCropper(
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    private val workerContext: CoroutineContext = Dispatchers.Default,
    private val copyRegion: (Bitmap, Rect) -> Bitmap = { source, rect ->
        Bitmap.createBitmap(source, rect.left, rect.top, rect.width(), rect.height())
    }
) {
    private var job: Job? = null
    private var generation = 0L

    fun cancel() {
        generation++
        job?.cancel()
        job = null
    }

    fun crop(
        source: Bitmap,
        displayRegion: Rect,
        detectorRegion: Rect,
        onLoaded: (display: Bitmap, detector: Bitmap) -> Unit,
        onError: (Exception) -> Unit
    ) {
        cancel()
        val token = generation
        val displayRect = Rect(displayRegion)
        val detectorRect = Rect(detectorRegion)
        job = scope.launch {
            var display: Bitmap? = null
            var detector: Bitmap? = null
            var published = false
            try {
                withContext(workerContext) {
                    // Assign inside the worker so cancellation cannot lose an allocated bitmap.
                    display = copyRegion(source, displayRect)
                    ensureActive()
                    detector = if (displayRect == detectorRect) display else copyRegion(source, detectorRect)
                }
                ensureActive()
                if (token == generation) {
                    published = true
                    onLoaded(checkNotNull(display), checkNotNull(detector))
                }
            } catch (canceled: CancellationException) {
                throw canceled
            } catch (error: Exception) {
                if (token == generation) onError(error)
            } finally {
                if (!published) {
                    // createBitmap may return source itself for a full-image crop.
                    display?.takeUnless { it === source }?.recycle()
                    detector?.takeUnless { it === source || it === display }?.recycle()
                }
                if (token == generation) job = null
            }
        }
    }
}
