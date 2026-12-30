package dev.oneuiproject.oneui.qr.app.internal

/** Keep recovery prompt after failure; reduce repeated focus sweeps after successful focus. */
internal class FocusRetryPolicy {
    private var delay = INITIAL_DELAY_MS
    fun reset() { delay = INITIAL_DELAY_MS }
    fun afterFocus(successful: Boolean): Long {
        delay = if (successful) (delay * 2).coerceAtMost(MAX_DELAY_MS) else INITIAL_DELAY_MS
        return delay
    }
    companion object {
        const val INITIAL_DELAY_MS = 2_500L
        const val MAX_DELAY_MS = 10_000L
    }
}
