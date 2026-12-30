package dev.oneuiproject.oneui.qr.app.internal

import android.graphics.Bitmap
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

/** Application-owned, serialized writes; each scan session keeps only its latest request. */
internal class QrCropFileStore(
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val write: (Bitmap, Bitmap.CompressFormat, File) -> Unit = { bitmap, format, file ->
        file.outputStream().use { check(bitmap.compress(format, 100, it)) }
    }
) {
    private data class Request(val file: File, val job: Job?)
    private val requests = HashMap<String, Request>()
    private val writer = Mutex()

    @Synchronized
    fun save(session: String, bitmap: Bitmap, format: Bitmap.CompressFormat, file: File, replacedFile: File? = null) {
        val previous = requests.remove(session)
        previous?.job?.cancel()
        val previousFile = previous?.file ?: replacedFile
        val job = scope.launch(start = CoroutineStart.LAZY) {
            val temporary = File(file.parentFile, "${file.name}.tmp")
            var committed = false
            try {
                writer.withLock {
                    ensureActive()
                    previousFile?.takeUnless { it == file }?.delete()
                    prune(file.parentFile!!)
                    write(bitmap, format, temporary)
                    ensureActive()
                    check(temporary.renameTo(file))
                    committed = true
                }
            } catch (canceled: kotlinx.coroutines.CancellationException) {
                throw canceled
            } catch (error: Exception) {
                Log.w("QrCropFileStore", "Unable to persist QR crop", error)
            } finally {
                temporary.delete()
                if (!committed) file.delete()
                synchronized(this@QrCropFileStore) {
                    // Retain the latest file path until the session ends, without retaining its bitmap/job.
                    if (requests[session]?.file == file) requests[session] = Request(file, null)
                }
            }
        }
        requests[session] = Request(file, job)
        job.start()
    }

    @Synchronized
    fun release(session: String, restoredFile: File? = null) {
        val request = requests.remove(session)
        request?.job?.cancel()
        val file = request?.file ?: restoredFile ?: return
        scope.launch { writer.withLock { file.delete() } }
    }

    private fun prune(directory: File) {
        val protectedFiles = synchronized(this) { requests.values.map { it.file }.toSet() }
        val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
        directory.listFiles()?.forEach { candidate ->
            if (candidate.name.startsWith("cropped_qr_") && candidate !in protectedFiles &&
                candidate.lastModified() < cutoff) candidate.delete()
        }
    }

    companion object {
        val shared = QrCropFileStore()
    }
}
