package dev.oneuiproject.oneui.qr.app.internal

import android.graphics.Bitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Latest-request bitmap transforms. Call on main; caller-owned sources are never recycled. */
internal class QrBitmapProcessor {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null

    fun cancel() {
        job?.cancel()
        job = null
    }

    fun process(
        source: Bitmap,
        ownsSource: Boolean = false,
        transform: (Bitmap) -> Bitmap?,
        onLoaded: (Bitmap) -> Unit,
        onError: () -> Unit
    ) {
        cancel()
        // Start even if canceled before worker dispatch so owned sources always reach cleanup.
        job = scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
            var output: Bitmap? = null
            var published = false
            try {
                withContext(Dispatchers.Default) { output = transform(source) }
                ensureActive()
                val result = output
                if (result == null) onError() else {
                    onLoaded(result)
                    published = true
                }
            } catch (canceled: CancellationException) {
                throw canceled
            } catch (_: Exception) {
                ensureActive()
                onError()
            } finally {
                if (!published && output !== source) output?.recycle()
                if (ownsSource && (!published || output !== source)) source.recycle()
            }
        }
    }
}
