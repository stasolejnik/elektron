package pl.zse.bydgoszcz.elektron.work

import pl.zse.bydgoszcz.elektron.domain.util.AppClock
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.work.*
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import pl.zse.bydgoszcz.elektron.data.repository.LessonNotesRepository
import pl.zse.bydgoszcz.elektron.domain.model.*
import pl.zse.bydgoszcz.elektron.domain.repository.*
import pl.zse.bydgoszcz.elektron.domain.util.runCatchingCancellable
import java.io.IOException
import java.time.*
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Jeden lokalny termin: alarm (punktualnie także w trybie Doze) i zlecenie WorkManagera jako zapas,
 * bez cyklicznego odpytywania. Po restarcie telefonu oba ustawia ponownie SystemEventsReceiver.
 */
@Singleton
class NoteReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val notes: LessonNotesRepository,
    private val settings: SettingsRepository,
    private val timetable: TimetableRepository,
    private val notifications: LocalNotificationSink
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()
    @Volatile private var scheduled: String? = null
    private var cleared = false
    fun requestReschedule(force: Boolean = false) { scope.launch { reschedule(force = force) } }
    suspend fun reschedule(now: LocalDateTime = LocalDateTime.now(AppClock.schoolZone), force: Boolean = false) = mutex.withLock { rescheduleLocked(now, force) }
    private suspend fun rescheduleLocked(now: LocalDateTime, force: Boolean = false) {
        runCatchingCancellable {
            val reminder = next(now)
            val wm = WorkManager.getInstance(context)
            if (reminder == null) {
                if (!cleared) { cancelAlarm(); awaitOperation(wm.cancelUniqueWork(WORK_NAME)) }
                scheduled = null; cleared = true
            } else {
                val planned = reminder.plannedAt.atZone(AppClock.schoolZone).toInstant().toEpochMilli()
                val key = "${reminder.note.key}/${reminder.note.revision}/$planned"
                if (!force && key == scheduled) return@runCatchingCancellable
                val delay = Duration.between(now.atZone(AppClock.schoolZone).toInstant(),
                    reminder.at.atZone(AppClock.schoolZone).toInstant()).toMillis().coerceAtLeast(0)
                // Alarm: WorkManager w trybie Doze potrafi przesunąć pracę o długi czas ("15 min przed
                // lekcją" po dzwonku). Zlecenie WorkManagera zostaje jako zapas (np. gdy alarm przepadnie);
                // drugie powiadomienie nie powstanie - deliver() zajmuje notatkę (claimReminder).
                setAlarm(reminder.note.key, reminder.note.revision, reminder.at.atZone(AppClock.schoolZone).toInstant().toEpochMilli())
                awaitOperation(wm.enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE,
                    OneTimeWorkRequestBuilder<NoteReminderWorker>().setInitialDelay(delay, TimeUnit.MILLISECONDS)
                        .setInputData(workDataOf("key" to reminder.note.key, "revision" to reminder.note.revision)).build()))
                scheduled = key; cleared = false
            }
        }.onFailure { Log.w("NoteReminders", "Nie udało się ustawić przypomnienia notatki", it) }
    }
    private fun alarmIntent(key: String? = null, revision: Long = -1): PendingIntent? {
        val intent = Intent(context, NoteReminderReceiver::class.java)
        if (key == null) return PendingIntent.getBroadcast(context, ALARM_REQUEST_CODE, intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
        intent.putExtra(NoteReminderReceiver.EXTRA_KEY, key).putExtra(NoteReminderReceiver.EXTRA_REVISION, revision)
        return PendingIntent.getBroadcast(context, ALARM_REQUEST_CODE, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Dokładny alarm, gdy system pozwala; inaczej niedokładny, ale działający w trybie Doze. */
    private fun setAlarm(key: String, revision: Long, atMs: Long) = runCatching {
        val am = context.getSystemService(AlarmManager::class.java) ?: return@runCatching
        val pi = alarmIntent(key, revision) ?: return@runCatching
        try {
            if (LessonReminderScheduler.canUseExactAlarms(context)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi)
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi)
        }
    }.onFailure { Log.w("NoteReminders", "Nie udało się ustawić alarmu przypomnienia notatki", it) }

    private fun cancelAlarm() = runCatching {
        alarmIntent()?.let { context.getSystemService(AlarmManager::class.java)?.cancel(it); it.cancel() }
    }

    private suspend fun awaitOperation(operation: Operation) = suspendCancellableCoroutine<Unit> { continuation ->
        val future = operation.result
        future.addListener({
            if (continuation.isActive) continuation.resumeWith(runCatching { future.get(); Unit })
        }, Executor { it.run() })
    }
    private suspend fun eligibleLessons(now: LocalDateTime): Pair<List<LessonNote>, List<Lesson>> {
        val classId = settings.selectedClassId.first() ?: return emptyList<LessonNote>() to emptyList()
        val all = notes.notes.first().filter { it.classId == classId && it.date >= now.toLocalDate() }
        if (all.isEmpty()) return all to emptyList()
        val lessons = LessonGroups.filter(timetable.getLessonsOnce(classId, now.toLocalDate(), all.maxOf { it.date }),
            settings.groupSelections(classId).first())
        return all to lessons
    }
    private suspend fun next(now: LocalDateTime): NoteReminders.Reminder? {
        if (!notes.remindersEnabled.first() || !notifications.canPostNotes()) return null
        val (all, lessons) = eligibleLessons(now)
        return NoteReminders.next(all, lessons, now, notes.reminderTiming.first())
    }
    suspend fun deliver(key: String, revision: Long, now: LocalDateTime = LocalDateTime.now(AppClock.schoolZone)) = mutex.withLock {
        try { deliverLocked(key, revision, now) } catch (e: Throwable) {
            // Ponowi WorkManager. Bez tego klucz zostawał "zaplanowany": po ostatniej próbie
            // kolejne przeliczenia (synchronizacja, edycja notatek) nie ustawiały już niczego.
            scheduled = null
            throw e
        }
        // Nie zatrzymujemy się po pierwszej notatce: planujemy następny termin.
        scheduled = null
        rescheduleLocked(now)
    }
    private suspend fun deliverLocked(key: String, revision: Long, now: LocalDateTime) {
        // Nie korzystamy z tekstu zapisanego w zleceniu: edycja, usunięcie, zmiana klasy
        // i odwołanie lekcji muszą obowiązywać także tuż przed wysłaniem powiadomienia.
        if (notes.remindersEnabled.first() && notifications.canPostNotes()) {
            val (all, lessons) = eligibleLessons(now)
            if (all.any { it.key == key && it.revision == revision && !it.reminded }) {
                // Kilka notatek na jutro ma ten sam termin 18:00 — dostarczamy je w jednym przebiegu.
                val timing = notes.reminderTiming.first()
                val byKey = lessons.associateBy(LessonNote::key)
                for (note in all.filterNot { it.reminded }) {
                    val lesson = byKey[note.key] ?: continue
                    if (!LessonNote.canEdit(lesson, now) || !NoteReminders.matchesGroups(note, lesson) || NoteReminders.plannedAt(note, lesson, timing) > now ||
                        !SubstitutionDisplay.takesPlace(lesson)) continue
                    // Finish the atomic claim even if the worker is cancelled during the disk write.
                    // The delivery finally block can then reliably release that exact revision.
                    if (withContext(NonCancellable) { notes.claimReminder(note.key, note.revision) }) {
                        var delivered = false
                        try {
                            currentCoroutineContext().ensureActive()
                            val title = LessonReminders.describe(lesson, settings.subjectStyles.first()).first
                            delivered = notifications.postNote(note, title, note.subject != LessonNote.subject(lesson))
                            if (!delivered) throw IOException("Nie udało się wyświetlić przypomnienia notatki")
                        } finally {
                            if (!delivered) withContext(NonCancellable) { notes.releaseReminder(note.key, note.revision) }
                        }
                    }
                }
            }
        }
    }
    companion object {
        const val WORK_NAME = "lesson_note_reminder"
        private const val ALARM_REQUEST_CODE = 4102
    }
}
