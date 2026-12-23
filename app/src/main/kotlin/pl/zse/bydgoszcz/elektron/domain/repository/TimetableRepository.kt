package pl.zse.bydgoszcz.elektron.domain.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import pl.zse.bydgoszcz.elektron.domain.model.Lesson
import pl.zse.bydgoszcz.elektron.domain.model.SchoolClass
import pl.zse.bydgoszcz.elektron.domain.model.SchoolRoom
import pl.zse.bydgoszcz.elektron.domain.model.Teacher
import java.time.LocalDate

/**
 * Skrót wybranej klasy z listy klas. Gdy listy nie ma (wyczyszczone dane albo nowy telefon, a serwer planu nie odpowiada) - nazwa
 * zapamiętana w ustawieniach. Strona zastępstw jest na innym serwerze, więc zastępstwa klasy mogą już być pobrane.
 */
fun TimetableRepository.observeClassShort(classId: String, settings: SettingsRepository): Flow<String?> =
    combine(observeClasses(), settings.selectedClassName) { classes, saved ->
        if (classes.isEmpty()) saved?.takeIf { it.isNotBlank() } else classes.firstOrNull { it.id == classId }?.shortName
    }.distinctUntilChanged()

interface TimetableRepository {
    suspend fun syncSidebar(): Result<Unit>
    /** Klasy z ostatniej udanej synchronizacji listy (w tym procesie); null - jeszcze nie pobrano. */
    fun lastSidebarClasses(): List<SchoolClass>? = null
    /** Usuwa zapisany plan i wpis klasy, której nie ma już na stronie szkoły. */
    suspend fun forgetClass(classId: String) {}
    suspend fun syncTimetable(classId: String, anchorDate: LocalDate): Result<Unit>
    /** Jak wyżej, ale plan innej klasy niż [expectedClass] (skrót nazwy) nie jest zapisywany: [pl.zse.bydgoszcz.elektron.domain.model.ClassMismatchException]. */
    suspend fun syncTimetable(classId: String, anchorDate: LocalDate, expectedClass: String?): Result<Unit> =
        syncTimetable(classId, anchorDate)
    fun observeClasses(): Flow<List<SchoolClass>>
    fun observeTeachers(): Flow<List<Teacher>>
    fun observeRooms(): Flow<List<SchoolRoom>>
    fun observeLessons(classId: String, from: LocalDate, to: LocalDate): Flow<List<Lesson>>
    fun observeAllLessons(from: LocalDate, to: LocalDate): Flow<List<Lesson>>
    suspend fun getLessonsOnce(classId: String, from: LocalDate, to: LocalDate): List<Lesson>
    suspend fun enrichWithTeacherNames(lessons: List<Lesson>): List<Lesson>
    /** Lekkie sprawdzenie (COUNT), czy w bazie są lekcje klasy w zakresie dat. */
    suspend fun hasLessons(classId: String, from: LocalDate, to: LocalDate): Boolean
}
