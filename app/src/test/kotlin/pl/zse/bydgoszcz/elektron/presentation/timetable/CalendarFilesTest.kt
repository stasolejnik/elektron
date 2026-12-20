package pl.zse.bydgoszcz.elektron.presentation.timetable

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CalendarFilesTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun exportSurvivesRecreationAndNextShareDoesNotOverwriteIt() {
        val files = CalendarFiles(folder.root)
        val first = files.prepare("pierwsza wersja")
        val second = files.prepare("druga wersja")
        assertNotEquals(first.name, second.name)
        assertEquals("pierwsza wersja", CalendarFiles(folder.root).pending(first.name).readText())
        assertEquals("druga wersja", second.readText())
        assertTrue(first.setLastModified(1L))
        files.prepare("trzecia wersja")
        assertFalse(first.exists())
        assertTrue(second.exists())
    }

    @Test(expected = IllegalArgumentException::class)
    fun onlyFilesInTheCalendarDirectoryAreAccepted() {
        CalendarFiles(folder.root).pending("plan-abc/../inny.ics")
    }
}
