package pl.zse.bydgoszcz.elektron.data.repository

import pl.zse.bydgoszcz.elektron.domain.model.NoteRetention
import pl.zse.bydgoszcz.elektron.domain.util.AppClock
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import java.io.IOException
import org.json.JSONException
import org.json.JSONArray
import org.json.JSONObject
import pl.zse.bydgoszcz.elektron.domain.model.NoteReminderSettings
import pl.zse.bydgoszcz.elektron.domain.model.LessonNote
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import android.util.Log
import java.time.LocalTime

private val Context.lessonNotesStore by preferencesDataStore(name = "lesson_notes")

/** Dane użytkownika poza bazą podręczną; zapis zgłasza błędy zamiast udawać sukces. */
@Singleton
class LessonNotesRepository internal constructor(private val store: DataStore<Preferences>) {
    @Inject constructor(@ApplicationContext context: Context) : this(context.lessonNotesStore)
    private val entries = stringPreferencesKey("notes")
    private val retentionDays = intPreferencesKey("note_retention_days")
    private val reminders = booleanPreferencesKey("reminders_enabled")
    private val previousDay = booleanPreferencesKey("reminder_previous_day")
    private val reminderTime = intPreferencesKey("reminder_time_minutes")
    private val minutesBefore = intPreferencesKey("reminder_minutes_before")
    val reminderTiming: Flow<NoteReminderSettings> = store.data.map {
        NoteReminderSettings(previousDay = it[previousDay] ?: true,
            time = LocalTime.ofSecondOfDay(((it[reminderTime] ?: 1080).coerceIn(0, 1439) * 60).toLong()),
            minutesBefore = (it[minutesBefore] ?: 60).takeIf { n -> n in NoteReminderSettings.MINUTE_OPTIONS } ?: 60)
    }.distinctUntilChanged()
    suspend fun setReminderTiming(value: NoteReminderSettings) = withContext(Dispatchers.IO) {
        store.edit { it[previousDay] = value.previousDay; it[reminderTime] = value.time.hour * 60 + value.time.minute; it[minutesBefore] = value.minutesBefore }; Unit
    }
    val notes: Flow<List<LessonNote>> = store.data.map { it[entries] }.distinctUntilChanged().map(::decode).flowOn(Dispatchers.Default)
    val retention: Flow<NoteRetention> = store.data.map { NoteRetention.fromDays(it[retentionDays]) }.distinctUntilChanged()

    // Zapis wyboru i pierwsze usuwanie w jednej transakcji.
    suspend fun setRetention(value: NoteRetention) = withContext(Dispatchers.IO) {
        store.edit { prefs ->
            val days = value.days
            if (days == null) prefs.remove(retentionDays)
            else {
                prefs[retentionDays] = days
                removePast(prefs, days)
            }
        }
        Unit
    }

    suspend fun prunePastNotes() = withContext(Dispatchers.IO) {
        if (retention.first() == NoteRetention.FOREVER) return@withContext
        store.edit { prefs ->
            // Użytkownik mógł już wydłużyć okres lub wyłączyć usuwanie.
            NoteRetention.fromDays(prefs[retentionDays]).days?.let { removePast(prefs, it) }
        }
        Unit
    }

    private fun removePast(prefs: MutablePreferences, days: Int) {
        // Zegar deweloperski nie może usuwać danych. Zachowujemy również dzień graniczny.
        val cutoff = LocalDate.now(AppClock.schoolZone).minusDays(days.toLong())
        val rows = prefs[entries]?.let(::parseRows) ?: return
        val kept = JSONArray()
        for (i in 0 until rows.length()) {
            val note = read(rows, i)
            // Usuwamy wszystkie wersje minionej notatki. Pozostałe wpisy zachowują też nieznane pola.
            if (note == null || note.date >= cutoff) kept.put(rows.opt(i) ?: JSONObject.NULL)
        }
        if (kept.length() < rows.length()) prefs[entries] = kept.toString()
    }

    val remindersEnabled: Flow<Boolean> = store.data.map { it[reminders] ?: false }.distinctUntilChanged()
    suspend fun setReminders(enabled: Boolean) = withContext(Dispatchers.IO) { store.edit { it[reminders] = enabled }; Unit }
    class NoteChangedException : IllegalStateException("Zmieniono notatkę")

    /** Edytor pamięta wersję z chwili otwarcia. Zero oznacza nową notatkę. */
    suspend fun save(note: LessonNote, expectedRevision: Long? = null) {
        require(note.text.length <= LessonNote.MAX_LENGTH)
        val text = note.text.trim()
        change(note.key) { old ->
            if (old?.text == text && old.subject == note.subject) return@change old
            if (expectedRevision != null && (old?.revision ?: 0L) != expectedRevision) throw NoteChangedException()
            if (text.isBlank()) null else note.copy(text = text,
                revision = maxOf(System.currentTimeMillis(), (old?.revision ?: 0L) + 1), reminded = false)
        }
    }

    suspend fun delete(key: String, expectedRevision: Long? = null) {
        change(key) { old ->
            if (old != null && expectedRevision != null && old.revision != expectedRevision) throw NoteChangedException()
            null
        }
    }

    /** Atomowo blokuje podwójne powiadomienie i nie zmienia nowszej edycji notatki. */
    suspend fun claimReminder(key: String, revision: Long): Boolean = change(key) { note ->
        if (note?.revision == revision && !note.reminded) note.copy(reminded = true) else note
    }

    suspend fun releaseReminder(key: String, revision: Long) {
        change(key) { note ->
            if (note?.revision == revision && note.reminded) note.copy(reminded = false) else note
        }
    }

    // Modyfikujemy tylko wskazany wpis. Nieczytelnych wierszy nie wolno tracić
    // przy edycji innej notatki ani przy automatycznym dostarczeniu przypomnienia.
    private suspend fun change(key: String, transform: (LessonNote?) -> LessonNote?): Boolean = withContext(Dispatchers.IO) {
        var changed = false
        store.edit { prefs ->
            val rows = prefs[entries]?.let(::parseRows) ?: JSONArray()
            val matches = (0 until rows.length()).mapNotNull { i ->
                read(rows, i)?.takeIf { it.key == key }?.let { i to it }
            }
            val current = matches.maxByOrNull { it.second.revision }
            val index = current?.first
            val old = current?.second
            val next = transform(old)
            if (old == next) return@edit
            if (next != null) {
                val row = index?.let { rows.getJSONObject(it) } ?: JSONObject()
                row.put("class", next.classId).put("date", next.date.toString()).put("number", next.number)
                    .put("subject", next.subject).put("text", next.text)
                    .put("revision", next.revision).put("reminded", next.reminded)
                if (index == null) rows.put(row)
            }
            // Starsza kopia z tym samym kluczem nie powinna wrócić po usunięciu.
            matches.asReversed().forEach { (i, _) ->
                if (next == null || i != index) rows.remove(i)
            }
            prefs[entries] = rows.toString()
            changed = true
        }
        changed
    }

    private fun read(rows: JSONArray, index: Int): LessonNote? = runCatching {
        val row = rows.getJSONObject(index)
        LessonNote(row.getString("class"), LocalDate.parse(row.getString("date")), row.getInt("number"),
            row.getString("subject"), row.getString("text"), row.getLong("revision"), row.optBoolean("reminded"))
    }.getOrNull()

    // Android dołącza wejściowy JSON do treści JSONException. Wyjątki trafiają
    // także do logów przypomnień, więc nie przekazujemy dalej ani tekstu, ani przyczyny.
    private fun parseRows(value: String): JSONArray = try {
        JSONArray(value)
    } catch (_: JSONException) {
        throw IOException("Nieczytelny zapis notatek")
    }

    private fun decode(value: String?): List<LessonNote> {
        if (value == null) return emptyList()
        val rows = parseRows(value)
        // Lista w bibliotece i widżety używają klucza lekcji jako identyfikatora.
        val notes = linkedMapOf<String, LessonNote>()
        for (i in 0 until rows.length()) {
            val note = read(rows, i)
            if (note == null) Log.w("LessonNotes", "Pomijam nieczytelną notatkę nr $i")
            else if (note.revision > (notes[note.key]?.revision ?: Long.MIN_VALUE)) notes[note.key] = note
        }
        return notes.values.toList()
    }
}
