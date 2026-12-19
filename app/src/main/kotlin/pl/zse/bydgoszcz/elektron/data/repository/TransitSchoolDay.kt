package pl.zse.bydgoszcz.elektron.data.repository

import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import pl.zse.bydgoszcz.elektron.domain.model.Lesson
import pl.zse.bydgoszcz.elektron.domain.model.LessonGroups
import pl.zse.bydgoszcz.elektron.domain.repository.SettingsRepository
import pl.zse.bydgoszcz.elektron.domain.repository.TimetableRepository
import pl.zse.bydgoszcz.elektron.domain.util.AppClock
import java.time.Duration
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.delay

/**
 * Lekcje Twojej klasy i grup na najbliższy tydzień (z zastępstwami) - Przejazdy wybierają z nich
 * kierunek (do szkoły / ze szkoły) i lekcję, na którą liczy się dojazd.
 */
@Singleton
class TransitSchoolDay @Inject constructor(
    private val settings: SettingsRepository,
    private val timetable: TimetableRepository
) {
    // Zmiana symulowanego czasu musi też anulować oczekiwanie na poprzednią północ.
    @OptIn(ExperimentalCoroutinesApi::class)
    private val schoolDate = AppClock.offsetMs.flatMapLatest {
        flow {
            while (true) {
                val now = Instant.ofEpochMilli(AppClock.millis())
                emit(now.atZone(AppClock.schoolZone).toLocalDate())
                delay(untilSchoolMidnight(now).toMillis() + 1L)
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val lessons: Flow<List<Lesson>> = combine(settings.selectedClassId, schoolDate) { classId, today -> classId to today }
        .distinctUntilChanged().flatMapLatest { (classId, today) ->
        if (classId == null) flowOf(emptyList())
        else {
            combine(timetable.observeLessons(classId, today, today.plusDays(7)), settings.groupSelections(classId)) { lessons, groups ->
                LessonGroups.filter(lessons, groups)
            }
        }
    }.catch { emit(emptyList()) }
}

// Doba w Polsce może trwać 23 lub 25 godzin. Liczymy od rzeczywistej chwili, również w powtórzonej godzinie.
internal fun untilSchoolMidnight(now: Instant): Duration {
    val tomorrow = now.atZone(AppClock.schoolZone).toLocalDate().plusDays(1)
    return Duration.between(now, tomorrow.atStartOfDay(AppClock.schoolZone).toInstant())
}
