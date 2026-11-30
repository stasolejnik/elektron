package pl.zse.bydgoszcz.elektron.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TransitPlatformSelectionTest {
    private val zone = ZoneId.of("Europe/Warsaw")
    private fun at(day: Int, hour: Int, minute: Int = 0) = LocalDateTime.of(2026, 12, day, hour, minute).atZone(zone).toInstant().toEpochMilli()
    private val candidates = listOf("far1" to 900.0, "near1" to 150.0, "mid" to 650.0, "near2" to 450.0, "far2" to 980.0)

    @Test fun firstTimeEverythingIsQueriedNearestFirst() {
        val s = TransitPlatformSelection.select(candidates, null, at(1, 15), zone)
        assertTrue(s.full)
        assertEquals(listOf("near1", "near2", "mid", "far1", "far2"), s.first)
    }

    @Test fun afterAFullCheckOnlyNearAndUsefulPlatformsAtASimilarTime() {
        val entry = TransitPlatformMemory.Entry(useful = mapOf("far1" to at(1, 15)), fullChecks = listOf(at(1, 15)))
        val s = TransitPlatformSelection.select(candidates, entry, at(3, 16, 30), zone)
        assertFalse(s.full)
        assertEquals("z kursem najpierw", listOf("far1", "near1", "near2"), s.first)
        assertEquals(listOf("mid", "far2"), s.rest)
        // Inna pora dnia (rano) albo po tygodniu - pełne sprawdzenie.
        assertTrue(TransitPlatformSelection.select(candidates, entry, at(3, 7, 30), zone).full)
        assertTrue(TransitPlatformSelection.select(candidates, entry, at(9, 15), zone).full)
        // Kurs sprzed ponad 2 tygodni się nie liczy.
        val old = entry.copy(useful = mapOf("far1" to at(1, 15) - 15L * 24 * 3_600_000), fullChecks = listOf(at(3, 15)))
        assertEquals(listOf("near1", "near2"), TransitPlatformSelection.select(candidates, old, at(4, 15), zone).first)
    }

    @Test fun fartherPlatformWithOnlyTheSameLinesIsLeftForLater() {
        val entry = TransitPlatformMemory.Entry(
            useful = mapOf("near2" to at(1, 15), "mid" to at(1, 15), "far1" to at(1, 15), "far2" to at(1, 15)),
            fullChecks = listOf(at(1, 15)),
            lines = mapOf("near2" to setOf("33N"), "mid" to setOf("33N", "5"), "far1" to setOf("5"), "far2" to setOf("33N", "2")))
        val s = TransitPlatformSelection.select(candidates, entry, at(2, 15), zone)
        // mid dokłada linię 5, far1 ma tylko 5 (już jest), far2 dokłada 2.
        assertEquals(listOf("near2", "mid", "far2", "near1"), s.first)
        assertEquals(listOf("far1"), s.rest)
    }

    @Test fun midnightIsCloseToLateEvening() {
        val entry = TransitPlatformMemory.Entry(emptyMap(), listOf(at(1, 23, 30)))
        assertFalse(TransitPlatformSelection.needsFullCheck(entry, at(2, 0, 45), zone))
    }

    @Test fun memorySurvivesRestartAndForgetsOldPlatforms() {
        val file = File.createTempFile("platforms", ".json").apply { delete() }
        try {
            val memory = TransitPlatformMemory(file)
            memory.record("cel", listOf("a", "b"), full = true, nowMs = at(1, 15))
            memory.record("cel", listOf("c"), full = false, nowMs = at(2, 15), linesNow = mapOf("c" to setOf("6")))
            val restored = TransitPlatformMemory(file).get("cel")!!
            assertEquals(setOf("a", "b", "c"), restored.useful.keys)
            assertEquals(mapOf("c" to setOf("6")), restored.lines)
            assertEquals(listOf(at(1, 15)), restored.fullChecks)
            TransitPlatformMemory(file).record("cel", emptyList(), full = true, nowMs = at(1, 15) + 20L * 24 * 3_600_000)
            assertTrue(TransitPlatformMemory(file).get("cel")!!.useful.isEmpty())
            file.writeText("{uszkodzony")
            assertEquals(null, TransitPlatformMemory(file).get("cel"))
        } finally { file.delete() }
    }
}
