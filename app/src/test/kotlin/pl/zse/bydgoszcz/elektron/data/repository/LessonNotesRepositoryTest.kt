package pl.zse.bydgoszcz.elektron.data.repository

import pl.zse.bydgoszcz.elektron.domain.model.NoteRetention
import pl.zse.bydgoszcz.elektron.domain.util.AppClock
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import java.io.File
import java.time.LocalDate
import pl.zse.bydgoszcz.elektron.domain.model.LessonNote
import pl.zse.bydgoszcz.elektron.domain.model.NoteReminderSettings
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import java.io.IOException
import java.time.LocalTime
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.flowOf

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LessonNotesRepositoryTest {
    @Test fun cleanupIsOptInAndUsesRealSchoolDatesAcrossClasses() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = File(context.cacheDir, "cleanup-${System.nanoTime()}.preferences_pb")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val store = PreferenceDataStoreFactory.create(scope = scope, produceFile = { file })
        val repo = LessonNotesRepository(store)
        val real = LocalDate.now(AppClock.schoolZone)
        val today = LessonNote("o3", real, 1, "mat", "Dziś", 0)
        val yesterday = today.copy(date = real.minusDays(1))
        val tomorrow = today.copy(date = real.plusDays(1))
        val offset = AppClock.offsetMs.value
        try {
            AppClock.restore(java.time.Duration.ofDays(30).toMillis())
            listOf(yesterday, yesterday.copy(classId = "o4"), today, tomorrow).forEach { repo.save(it) }
            assertEquals(NoteRetention.FOREVER, repo.retention.first())
            repo.prunePastNotes()
            assertEquals(4, repo.notes.first().size)
            val kept = repo.notes.first().filter { it.date >= real }
            repo.setRetention(NoteRetention.TODAY)
            assertEquals(NoteRetention.TODAY, LessonNotesRepository(store).retention.first())
            assertEquals(kept, repo.notes.first())
            // Następny przebieg, także gdy przypomnienia są wyłączone.
            repo.save(yesterday)
            repo.prunePastNotes()
            repo.prunePastNotes()
            assertEquals(kept, repo.notes.first())
            repo.setRetention(NoteRetention.FOREVER)
            repo.save(yesterday)
            repo.prunePastNotes()
            assertEquals(3, repo.notes.first().size)
        } finally {
            AppClock.restore(offset)
            scope.coroutineContext[Job]!!.cancelAndJoin()
            file.delete()
        }
        Unit
    }

    @Test fun retentionKeepsBoundaryDayForEveryPresetAndIgnoresUnknownValues() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = File(context.cacheDir, "retention-${System.nanoTime()}.preferences_pb")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val store = PreferenceDataStoreFactory.create(scope = scope, produceFile = { file })
        val repo = LessonNotesRepository(store)
        val today = LocalDate.now(AppClock.schoolZone)
        fun note(age: Int) = LessonNote("o3", today.minusDays(age.toLong()), 1, "mat", "Test", 0)
        try {
            repo.save(note(90))
            store.edit { it[androidx.datastore.preferences.core.intPreferencesKey("note_retention_days")] = -1 }
            repo.prunePastNotes()
            assertEquals(NoteRetention.FOREVER, repo.retention.first())
            assertEquals(1, repo.notes.first().size)
            for (days in listOf(30, 14, 7, 3, 1, 0)) {
                val preset = NoteRetention.fromDays(days)
                assertEquals(days, preset.days)
                repo.save(note(days))
                repo.save(note(days + 1))
                repo.setRetention(preset)
                assertEquals(preset, LessonNotesRepository(store).retention.first())
                assertEquals(note(days).date, repo.notes.first().single().date)
                repo.save(note(days + 2))
                repo.prunePastNotes()
                assertEquals(note(days).date, repo.notes.first().single().date)
            }
        } finally {
            scope.coroutineContext[Job]!!.cancelAndJoin()
            file.delete()
        }
        Unit
    }

    @Test fun autoDeleteKeepsUnreadableRowsAndRejectsUnreadableFileAtomically() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = File(context.cacheDir, "cleanup-bad-${System.nanoTime()}.preferences_pb")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val store = PreferenceDataStoreFactory.create(scope = scope, produceFile = { file })
        val repo = LessonNotesRepository(store)
        val key = stringPreferencesKey("notes")
        try {
            store.edit { it[key] = "uszkodzone" }
            assertTrue(runCatching { repo.setRetention(NoteRetention.TODAY) }.exceptionOrNull() is IOException)
            assertEquals(NoteRetention.FOREVER, repo.retention.first())
            assertEquals("uszkodzone", store.data.first()[key])
            store.edit { it[key] = """[{"date":"2001-01-01","unknown":42},
                {"class":"o1","date":"2001-01-01","number":1,"subject":"mat","text":"ok","revision":1}]""" }
            repo.setRetention(NoteRetention.TODAY)
            val rows = org.json.JSONArray(store.data.first()[key]!!)
            assertEquals(1, rows.length())
            assertEquals(42, rows.getJSONObject(0).getInt("unknown"))
        } finally {
            scope.coroutineContext[Job]!!.cancelAndJoin()
            file.delete()
        }
        Unit
    }

    @Test fun writeFailureIsReportedWithoutDiscardingStoredData() = runBlocking {
        val store = object : DataStore<Preferences> {
            override val data = flowOf(emptyPreferences())
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
                throw IOException("Brak miejsca")
            }
        }
        val repo = LessonNotesRepository(store)
        try {
            repo.save(LessonNote("o3", LocalDate.now().plusDays(1), 1, "mat", "Ważna treść", 0))
            fail("Błąd zapisu musi zostać zgłoszony")
        } catch (_: IOException) { }
        assertTrue(repo.notes.first().isEmpty())
    }
    /** Jeden nieczytelny wpis (np. zła data) nie ukrywa pozostałych notatek. */
    @Test fun oneUnreadableNoteDoesNotHideTheOthers() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = File(context.cacheDir, "note-bad.preferences_pb").apply { delete() }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val store = PreferenceDataStoreFactory.create(scope = scope, produceFile = { file })
        try {
            store.edit { it[stringPreferencesKey("notes")] =
                """[{"class":"o3","date":"2026-13-45","number":2,"subject":"mat","text":"zła","revision":1},
                    {"class":"o3","date":"2026-11-10","number":3,"subject":"fiz","text":"dobra","revision":2},
                    {"class":"o3","date":"2026-11-10","number":3,"subject":"fiz","text":"starsza","revision":1}]""" }
            val repo = LessonNotesRepository(store)
            val note = repo.notes.first().single()
            assertEquals("dobra", note.text)
            assertTrue(repo.claimReminder(note.key, note.revision))
            repo.releaseReminder(note.key, note.revision)
            repo.save(note.copy(text = "Edycja"))
            repo.delete(note.key)
            val rows = org.json.JSONArray(store.data.first()[stringPreferencesKey("notes")]!!)
            assertEquals(1, rows.length())
            assertEquals("zła", rows.getJSONObject(0).getString("text"))
        } finally { scope.cancel(); file.delete() }
    }

    @Test fun preservesTextAcrossRestartAndClassesAndClaimsOnlyCurrentRevisionOnce() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = File(context.cacheDir, "note-test.preferences_pb").apply { delete() }
        var scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        var repo = LessonNotesRepository(PreferenceDataStoreFactory.create(scope = scope, produceFile = { file }))
        try {
            assertFalse(repo.remindersEnabled.first())
            val first = LessonNote("o3", LocalDate.of(2026, 10, 6), 2, "mat", "Linia 1\n\"Tekst\" i zażółć", 0)
            repo.save(first); repo.save(first.copy(classId = "o4", text = "Druga klasa")); repo.setReminders(true)
            val timing = NoteReminderSettings(previousDay = false,
                time = LocalTime.of(21, 15), minutesBefore = 15)
            repo.setReminderTiming(timing)
            val saved = repo.notes.first().first { it.classId == "o3" }
            assertEquals(first.text, saved.text)
            assertTrue(repo.claimReminder(saved.key, saved.revision))
            repo.save(saved.copy(text = "  " + saved.text + "  ", revision = 0, reminded = false))
            val unchanged = repo.notes.first().first { it.key == saved.key }
            assertEquals(saved.revision, unchanged.revision)
            assertTrue(unchanged.reminded)
            assertEquals(saved.text, unchanged.text)
            assertFalse(repo.claimReminder(saved.key, saved.revision))
            repo.releaseReminder(saved.key, saved.revision)
            assertFalse(repo.notes.first().first { it.key == saved.key }.reminded)
            assertTrue(repo.claimReminder(saved.key, saved.revision))
            repo.save(saved.copy(text = "Edycja"))
            val newer = repo.notes.first().first { it.classId == "o3" }
            assertTrue(newer.revision > saved.revision)
            val stale = runCatching { repo.save(saved.copy(text = "Starszy szkic"), saved.revision) }
            assertTrue(stale.exceptionOrNull() is LessonNotesRepository.NoteChangedException)
            val deletion = runCatching { repo.delete(saved.key, saved.revision) }
            assertTrue(deletion.exceptionOrNull() is LessonNotesRepository.NoteChangedException)
            assertEquals(newer, repo.notes.first().first { it.key == saved.key })
            assertFalse(newer.reminded)
            assertFalse(repo.claimReminder(saved.key, saved.revision))
            assertTrue(repo.claimReminder(newer.key, newer.revision))
            repo.releaseReminder(saved.key, saved.revision)
            assertTrue(repo.notes.first().first { it.key == newer.key }.reminded)
            repo.releaseReminder(newer.key, newer.revision)
            scope.cancel(); scope.coroutineContext[Job]!!.join()
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            repo = LessonNotesRepository(PreferenceDataStoreFactory.create(scope = scope, produceFile = { file }))
            assertEquals(2, repo.notes.first().size)
            assertTrue(repo.remindersEnabled.first())
            assertEquals(timing, repo.reminderTiming.first())
            repo.delete(newer.key)
            assertEquals("o4", repo.notes.first().single().classId)
        } finally { scope.cancel(); scope.coroutineContext[Job]!!.join() }
    }

    @Test fun brokenArrayKeepsTheOriginalAndDoesNotExposeTextInExceptions() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = File(context.cacheDir, "note-cut.preferences_pb").apply { delete() }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val store = PreferenceDataStoreFactory.create(scope = scope, produceFile = { file })
        try {
            val key = stringPreferencesKey("notes")
            val broken = """[{"text":"prywatny szkic"""
            store.edit { it[key] = broken }
            val repo = LessonNotesRepository(store)
            val read = runCatching { repo.notes.first() }.exceptionOrNull()
            val write = runCatching { repo.delete("id") }.exceptionOrNull()
            for (error in listOf(read, write)) {
                assertTrue(error is IOException)
                assertFalse(error!!.stackTraceToString().contains("prywatny szkic"))
            }
            assertEquals(broken, store.data.first()[key])
        } finally { scope.cancel(); file.delete() }
    }
}
