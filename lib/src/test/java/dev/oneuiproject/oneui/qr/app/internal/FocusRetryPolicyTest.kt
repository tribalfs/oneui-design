package dev.oneuiproject.oneui.qr.app.internal

import org.junit.Assert.assertEquals
import org.junit.Test

class FocusRetryPolicyTest {
    @Test fun successfulFocusBacksOffAndFailureRestoresFastRecovery() {
        val policy = FocusRetryPolicy()
        assertEquals(5_000L, policy.afterFocus(true))
        assertEquals(10_000L, policy.afterFocus(true))
        assertEquals(10_000L, policy.afterFocus(true))
        assertEquals(2_500L, policy.afterFocus(false))
        assertEquals(5_000L, policy.afterFocus(true))
    }
    @Test fun restartingLiveScanningResetsBackoff() {
        val policy = FocusRetryPolicy()
        repeat(4) { policy.afterFocus(true) }
        policy.reset()
        assertEquals(5_000L, policy.afterFocus(true))
    }
}
