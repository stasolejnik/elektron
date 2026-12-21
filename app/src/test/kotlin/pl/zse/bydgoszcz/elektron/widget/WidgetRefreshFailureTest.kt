package pl.zse.bydgoszcz.elektron.widget

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class WidgetRefreshFailureTest {
    @Test fun tickOnlyReusesDataFromTheCurrentVersion() = runTest {
        val versions = MutableStateFlow(1L)
        val current = loadSnapshot({ "plan" }, versions)
        assertEquals("plan", current.current(versions))
        val changedDuringRead = loadSnapshot({ versions.value++; "stary plan" }, versions)
        assertNull(current.current(versions))
        assertNull(changedDuringRead.current(versions))
    }

    @Test fun failureOfFirstWidgetDoesNotBlockOtherWidgets() = runTest {
        val calls = mutableListOf<String>()
        val results = refreshWidgetTargets(
            { calls += "next"; throw IOException("Uszkodzona sesja") },
            { calls += "day" }, { calls += "subs" }, { calls += "transit" }
        )
        assertEquals(listOf("next", "day", "subs", "transit"), calls)
        assertTrue(results.first().isFailure)
        assertTrue(results.drop(1).all { it.isSuccess })
    }
    @Test fun cancellationStillStopsRefreshInsteadOfBeingHiddenAsFailure() = runTest {
        var laterCalled = false
        try {
            refreshWidgetTargets({ throw CancellationException("Zamknięcie") }, { laterCalled = true })
            fail("Anulowanie musi być propagowane")
        } catch (_: CancellationException) { }
        assertFalse(laterCalled)
    }
}
