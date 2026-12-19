package pl.zse.bydgoszcz.elektron.work

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Test

class AppDataResetTest {
    @Test fun restoresJobsOnRefusalAndExceptionOnly() = runTest {
        var restores = 0
        assertTrue(resetWithRecovery({ restores++ }) { true })
        assertEquals(0, restores)
        assertFalse(resetWithRecovery({ restores++ }) { false })
        assertEquals(1, restores)
        val failed = runCatching { resetWithRecovery({ restores++ }) { throw SecurityException() } }
        assertTrue(failed.exceptionOrNull() is SecurityException)
        assertEquals(2, restores)
    }

    @Test fun cancellationStillAllowsSuspendingRecovery() = runTest {
        var restored = false
        val job = launch {
            resetWithRecovery({ yield(); restored = true }) { awaitCancellation() }
        }
        yield()
        job.cancelAndJoin()
        assertTrue(restored)
    }
}
