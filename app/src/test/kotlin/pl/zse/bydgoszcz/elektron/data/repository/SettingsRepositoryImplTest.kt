package pl.zse.bydgoszcz.elektron.data.repository

import pl.zse.bydgoszcz.elektron.domain.model.SubjectStyle
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import java.io.IOException
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pl.zse.bydgoszcz.elektron.domain.model.GlassSetting
import pl.zse.bydgoszcz.elektron.domain.repository.ThemeMode
import java.io.File
import java.util.Collections

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsRepositoryImplTest {

    @Test fun temporaryReadFailureDoesNotForgetTheClass() = runTest {
        var attempts = 0
        val store = object : DataStore<Preferences> {
            override val data = flow {
                if (++attempts == 1) throw IOException("Błąd odczytu")
                emit(preferencesOf(stringPreferencesKey("selected_class_id") to "o1"))
            }
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
                error("Nie powinno być zapisu")
        }
        assertEquals("o1", SettingsRepositoryImpl(store).selectedClassId.first())
        assertEquals(2, attempts)
    }

    private val context: Context = ApplicationProvider.getApplicationContext()

    /**
     * Jeden test (DataStore to singleton na proces - drugi test w tej samej piaskownicy
     * dostałby plik z pierwszego).
     */
    @Test
    fun corruptedFileFallsBackToDefaultsAndClassIdEmitsOnlyOnChange() = runBlocking {
        // 1. Uszkodzony plik ustawień: dawniej CorruptionException w każdym kolektorze.
        File(context.filesDir, "datastore").mkdirs()
        File(context.filesDir, "datastore/elektron_settings.preferences_pb").writeBytes(byteArrayOf(0x7F, 0x01, 0x02, 0x03))
        val repo = SettingsRepositoryImpl(context)
        assertNull(withTimeout(5_000) { repo.selectedClassId.first() })
        assertEquals(ThemeMode.SYSTEM, repo.themeMode.first())

        // 2. Zapis innego ustawienia nie może "zmieniać" klasy (restart flatMapLatest).
        repo.setSelectedClassId("o3")
        val seen = Collections.synchronizedList(mutableListOf<String?>())
        val job = launch(Dispatchers.Default) { repo.selectedClassId.collect { seen += it } }
        withTimeout(5_000) { while (seen.isEmpty()) delay(10) }
        val widget = repo.widgetLook.first()
        assertEquals(false, widget.openLessonDetails)
        val withDetails = widget.copy(opacity = 70, openLessonDetails = true)
        repo.setWidgetLook(withDetails)
        assertEquals(withDetails, SettingsRepositoryImpl(context).widgetLook.first())
        repo.setWidgetLook(widget)
        assertEquals(false, repo.widgetLook.first().openLessonDetails)
        val day = java.time.LocalDate.now()
        val first = "o3|${day.toEpochDay()}|1"
        val second = "o3|${day.toEpochDay()}|2"
        repo.setLessonHidden(first, true)
        repo.setLessonHidden(second, true)
        repo.setLessonHidden(first, false)
        assertEquals(setOf(second), SettingsRepositoryImpl(context).hiddenLessonIds.first())
        repo.setLessonHidden(second, false)
        assertEquals(emptySet<String>(), repo.hiddenLessonIds.first())
        repo.setDayOff(day, true)
        repo.setDayOff(day.plusDays(1), true)
        repo.setDayOff(day, false)
        assertEquals(setOf(day.plusDays(1)), SettingsRepositoryImpl(context).daysOff.first())
        repo.setDayOff(day.plusDays(1), false)
        assertEquals(emptySet<java.time.LocalDate>(), repo.daysOff.first())
        // Starsze ustawienia przedmiotów i grup współistnieją z niezależnym słownikiem nauczycieli.
        val style = SubjectStyle("Matematyka", 0xFF009688)
        repo.setSubjectStyle("mat", style)
        repo.setGroupSelection("o3", "ang", "1/2")
        assertEquals(emptyMap<String, String>(), repo.teacherAliases.first().names)
        repo.setTeacherAlias("J. Kowalski", " Pan\tJan\n")
        repo.setTeacherAlias("A. Nowak", "Pani Anna")
        val reopened = SettingsRepositoryImpl(context)
        assertEquals("Pan Jan", reopened.teacherAliases.first().names["J. Kowalski"])
        repo.setTeacherAlias("J. Kowalski", "  ")
        assertEquals(mapOf("A. Nowak" to "Pani Anna"), reopened.teacherAliases.first().names)
        repo.setTeacherAlias("A. Nowak", null)
        assertEquals(emptyMap<String, String>(), reopened.teacherAliases.first().names)
        assertEquals(mapOf("mat" to style), reopened.subjectStyles.first())
        assertEquals(mapOf("ang" to "1/2"), reopened.groupSelections("o3").first())
        assertEquals(true, repo.showHints.first())
        repo.setShowHints(false)
        assertEquals(false, SettingsRepositoryImpl(context).showHints.first())
        repo.setShowHints(true)
        // Motyw "Szkło" włącza dopiero uczeń, a wybrana przezroczystość czeka także przy wyłączonym.
        assertEquals(GlassSetting(enabled = false, transparency = 50), repo.glass.first())
        repo.setGlassEnabled(true); repo.setGlassTransparency(85)
        assertEquals(GlassSetting(enabled = true, transparency = 85), SettingsRepositoryImpl(context).glass.first())
        repo.setGlassEnabled(false); repo.setGlassTransparency(140)
        assertEquals(GlassSetting(enabled = false, transparency = 100), repo.glass.first())
        repo.setThemeMode(ThemeMode.DARK)
        repo.setShowNextLesson(false)
        withTimeout(5_000) { while (repo.themeMode.first() != ThemeMode.DARK) delay(10) }
        delay(300)
        job.cancel()
        assertEquals(listOf<String?>("o3"), seen.toList())
    }
}
