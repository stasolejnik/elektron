package pl.zse.bydgoszcz.elektron.work

import pl.zse.bydgoszcz.elektron.domain.util.AppClock
import kotlinx.coroutines.flow.first
import pl.zse.bydgoszcz.elektron.domain.model.LessonGroups
import pl.zse.bydgoszcz.elektron.domain.model.Lesson
import pl.zse.bydgoszcz.elektron.domain.model.PossibleSubstitutions
import pl.zse.bydgoszcz.elektron.domain.model.Substitution
import pl.zse.bydgoszcz.elektron.domain.model.SubstitutionRelevance
import pl.zse.bydgoszcz.elektron.domain.repository.SettingsRepository
import pl.zse.bydgoszcz.elektron.domain.repository.TimetableRepository
import pl.zse.bydgoszcz.elektron.domain.repository.observeClassShort
import pl.zse.bydgoszcz.elektron.domain.util.runCatchingCancellable
import java.time.LocalDateTime
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Powiadomienia o zastępstwach - jedna implementacja dla synchronizacji i pushy FCM
 * (dawniej skopiowana w SyncWorker i ElektronFirebaseMessagingService).
 *
 * Powiadamiamy tylko o zastępstwach klasy użytkownika, dla jego grup (LessonGroups),
 * i nie o takich, których lekcja już minęła. Przedmiot w treści - z grupy, której dotyczy
 * zastępstwo. Treść i ID powiadomień tworzy NotificationSink.
 */
@Singleton
class SubstitutionNotifier @Inject constructor(
    private val settings: SettingsRepository,
    private val timetableRepo: TimetableRepository,
    private val sink: NotificationSink
) {

    private data class Change(val sub: Substitution, val subject: String?, val end: LocalTime?)

    private fun lessonEnd(lessons: List<Lesson>, sub: Substitution, fallback: Map<Int, LocalTime>): LocalTime? =
        lessons.asSequence().filter { it.date == sub.date && it.number == sub.lessonNumber }
            .maxOfOrNull { it.timeTo } ?: fallback[sub.lessonNumber]

    /** Ten sam wybór klasy, grup i godzin co dla nowego zastępstwa. */
    suspend fun notifyWithdrawn(removed: List<Substitution>) {
        if (removed.isEmpty() || !settings.notificationsSubstitutions.first()) return
        relevant(removed).forEach { sink.postWithdrawal(it.sub, it.end) }
    }

    /** Wołający trzyma NotificationsRepository.withNotifyLock i aktualizuje zbiór widzianych. */
    suspend fun notifyFresh(fresh: List<Substitution>, current: List<Substitution> = fresh) {
        if (fresh.isEmpty()) return
        if (settings.notificationsSubstitutions.first()) relevant(fresh).forEach { sink.postSubstitution(it.sub, it.subject, it.end) }
        // Bez przypisanej klasy (zajęcia łączone) - osobne ustawienie, domyślnie wyłączone.
        if (settings.notifyUnassigned.first()) unassigned(fresh, current).forEach { sink.postSubstitution(it.sub, it.subject, it.end) }
    }

    /**
     * Nowe zastępstwa bez klasy, których lekcja jeszcze się nie skończyła (dzwonki z planu klasy użytkownika). Bez
     * wpisów, które szkoła przypisała w uwagach klasom (te dostają powiadomienie jako zastępstwo klasy), chyba że
     * nauczyciel uczy użytkownika na tej lekcji - jak w zakładce Zastępstwa.
     */
    private suspend fun unassigned(subs: List<Substitution>, current: List<Substitution>): List<Change> {
        if (subs.none { it.classShortName.isBlank() }) return emptyList()
        val classId = settings.selectedClassId.first()
        val lessons = if (classId == null) emptyList() else runCatchingCancellable {
            timetableRepo.getLessonsOnce(classId, subs.minOf { it.date }, subs.maxOf { it.date })
        }.getOrDefault(emptyList())
        val short = classId?.let { timetableRepo.observeClassShort(it, settings).first() }
        val own = current.filter { short != null && SubstitutionRelevance.matchesClass(it, short) }
        val visible = if (classId == null) lessons else LessonGroups.filter(lessons, settings.groupSelections(classId).first())
        val possible = subs.filter { sub -> visible.any { l -> l.date == sub.date && l.number == sub.lessonNumber &&
            l.groups.any { PossibleSubstitutions.matches(sub, it) } } }.mapTo(HashSet()) { it.id }
        val freshIds = subs.mapTo(HashSet()) { it.id }
        val classless = SubstitutionRelevance.unassignedShown(current, own, possible).filter { it.id in freshIds }
        val now = LocalDateTime.now(AppClock.schoolZone)
        val ends = SubstitutionRelevance.lessonEnds(lessons, now.toLocalDate())
        return classless.filterNot { SubstitutionRelevance.isOver(it, now, ends) }
            .map { sub -> Change(sub, sub.originalSubject, lessonEnd(lessons, sub, ends)) }
    }

    /** Zastępstwa z [subs] dotyczące użytkownika (klasa, grupy, lekcja jeszcze trwa) + przedmiot. */
    private suspend fun relevant(subs: List<Substitution>): List<Change> {
        val classId = settings.selectedClassId.first() ?: return emptyList()
        val short = timetableRepo.observeClassShort(classId, settings).first() ?: return emptyList()
        val forClass = subs.filter { SubstitutionRelevance.matchesClass(it, short) }
        if (forClass.isEmpty()) return emptyList()
        // Grupy zajęciowe: pomijamy zastępstwa dla grupy, do której użytkownik nie należy.
        val groups = settings.groupSelections(classId).first()
        val lessons = runCatchingCancellable {
            timetableRepo.getLessonsOnce(classId, forClass.minOf { it.date }, forClass.maxOf { it.date })
        }.getOrDefault(emptyList())
        // Bez powiadomień o zastępstwach, których lekcja już minęła (np. poranne odczytane po południu).
        val now = LocalDateTime.now(AppClock.schoolZone)
        val ends = SubstitutionRelevance.lessonEnds(lessons, now.toLocalDate())
        val visibleLessons = LessonGroups.filter(lessons, groups)
        return forClass
            .filter { LessonGroups.substitutionRelevant(it, lessons, groups) }
            .filterNot { SubstitutionRelevance.isOver(it, now, ends) }
            .map { sub ->
                // Przedmiot grupy, której dotyczy zastępstwo.
                val subject = visibleLessons
                    .firstOrNull { it.date == sub.date && it.number == sub.lessonNumber }
                    ?.let { LessonGroups.subjectFor(sub, it.groups) }
                Change(sub, subject, lessonEnd(lessons, sub, ends))
            }
    }
}
