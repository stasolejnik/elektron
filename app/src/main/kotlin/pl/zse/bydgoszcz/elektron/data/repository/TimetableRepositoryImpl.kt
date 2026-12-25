package pl.zse.bydgoszcz.elektron.data.repository

import pl.zse.bydgoszcz.elektron.domain.model.MovedLessons
import pl.zse.bydgoszcz.elektron.data.local.TimetableRow
import kotlinx.coroutines.flow.flowOf
import pl.zse.bydgoszcz.elektron.domain.repository.SettingsRepository
import pl.zse.bydgoszcz.elektron.domain.util.AppClock
import pl.zse.bydgoszcz.elektron.domain.util.runCatchingCancellable
import pl.zse.bydgoszcz.elektron.domain.model.SchoolPageChangedException
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import androidx.room.withTransaction
import pl.zse.bydgoszcz.elektron.data.local.AppDatabase
import pl.zse.bydgoszcz.elektron.data.local.LessonDao
import pl.zse.bydgoszcz.elektron.data.local.LessonGroupDao
import pl.zse.bydgoszcz.elektron.data.local.RoomDao
import pl.zse.bydgoszcz.elektron.data.local.SchoolClassDao
import pl.zse.bydgoszcz.elektron.data.local.SubstitutionDao
import pl.zse.bydgoszcz.elektron.data.local.TeacherDao
import pl.zse.bydgoszcz.elektron.data.mapper.SidebarMapper
import pl.zse.bydgoszcz.elektron.data.mapper.SubstitutionMapper
import pl.zse.bydgoszcz.elektron.data.mapper.TimetableMapper
import pl.zse.bydgoszcz.elektron.data.remote.dto.ClassListItemDto
import pl.zse.bydgoszcz.elektron.data.remote.sources.TimetableSource
import pl.zse.bydgoszcz.elektron.domain.model.Lesson
import pl.zse.bydgoszcz.elektron.domain.model.LessonGroup
import pl.zse.bydgoszcz.elektron.domain.model.SchoolClass
import pl.zse.bydgoszcz.elektron.domain.model.SchoolRoom
import pl.zse.bydgoszcz.elektron.domain.model.Teacher
import pl.zse.bydgoszcz.elektron.domain.repository.TimetableRepository
import java.time.DayOfWeek as JavaDayOfWeek
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import pl.zse.bydgoszcz.elektron.data.local.LessonEntity
import pl.zse.bydgoszcz.elektron.data.local.LessonGroupEntity
import pl.zse.bydgoszcz.elektron.data.local.SubstitutionEntity
import pl.zse.bydgoszcz.elektron.domain.model.ClassMismatchException
import pl.zse.bydgoszcz.elektron.domain.model.ClassNames
import pl.zse.bydgoszcz.elektron.domain.model.ShortenedLessons
import pl.zse.bydgoszcz.elektron.domain.model.TeacherNames
import java.io.IOException
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import pl.zse.bydgoszcz.elektron.data.local.getForLessons
import pl.zse.bydgoszcz.elektron.domain.model.PossibleSubstitutions

@Singleton
class TimetableRepositoryImpl @Inject constructor(
    private val source: TimetableSource,
    private val classDao: SchoolClassDao,
    private val teacherDao: TeacherDao,
    private val roomDao: RoomDao,
    private val lessonDao: LessonDao,
    private val lessonGroupDao: LessonGroupDao,
    private val substitutionDao: SubstitutionDao,
    private val db: AppDatabase,
    settings: SettingsRepository? = null
) : TimetableRepository {
    private val daysOff = settings?.daysOff ?: flowOf(emptySet<LocalDate>())
    private val hiddenLessonIds = settings?.hiddenLessonIds ?: flowOf(emptySet<String>())

    @Volatile private var lastSidebar: List<SchoolClass>? = null
    override fun lastSidebarClasses(): List<SchoolClass>? = lastSidebar

    override suspend fun forgetClass(classId: String) = withContext(Dispatchers.IO) {
        db.withTransaction {
            lessonDao.deleteForClass(classId)   // grupy lekcji - kaskadowo
            val fresh = lastSidebar?.map { it.id }.orEmpty()
            if (classId !in fresh) classDao.deleteExcept(classDao.getAll().map { it.id } - classId)
        }
    }

    override suspend fun syncSidebar(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatchingCancellable {
            val items = source.fetchSidebar()
            if (items.isEmpty()) return@runCatchingCancellable
            // Lista idzie w kolejności klasy, nauczyciele, sale. Bez nauczycieli albo sal to najpewniej plik
            // ucięty w trakcie eksportu: brakujące klasy nie znikają (dawniej wybrana klasa była odznaczana,
            // a plan kasowany), a przy zapisanych danych synchronizacja listy kończy się błędem.
            val complete = items.any { it.kind == ClassListItemDto.Kind.TEACHER } && items.any { it.kind == ClassListItemDto.Kind.ROOM }
            val firstList = !complete && classDao.getAll().isEmpty()
            db.withTransaction {
                val classes = classDao.getAll().associateBy { it.id }
                val teachers = teacherDao.getAll().associateBy { it.code }
                val rooms = roomDao.getAll().associateBy { it.id }
                val freshClasses = items.filter { it.kind == ClassListItemDto.Kind.CLASS }.map(SidebarMapper::toClassEntity)
                val freshTeachers = items.filter { it.kind == ClassListItemDto.Kind.TEACHER }.map(SidebarMapper::toTeacherEntity)
                val freshRooms = items.filter { it.kind == ClassListItemDto.Kind.ROOM }.map(SidebarMapper::toRoomEntity)
                if (complete || firstList) lastSidebar = freshClasses.map { SchoolClass(it.id, it.fullName, it.shortName, it.url) }
                classDao.upsertAll(freshClasses.filter { classes[it.id] != it })
                teacherDao.upsertAll(freshTeachers.filter { teachers[it.code] != it })
                roomDao.upsertAll(freshRooms.filter { rooms[it.id] != it })
                // Usunięte ze strony (nowy rok szkolny: absolwenci, odchodzący nauczyciele) znikają
                // z wyboru - dawniej zostawały na zawsze, a wybór takiej klasy kończył się HTTP 404.
                // Pusta grupa na liście to raczej zmiana strony niż brak klas - wtedy nic nie usuwamy.
                // Klasa z zapisanym planem (wybrana) zostaje, dopóki użytkownik nie wybierze innej.
                if (complete && freshClasses.isNotEmpty() && classes.keys.any { id -> freshClasses.none { it.id == id } })
                    classDao.deleteExcept(freshClasses.map { it.id } + lessonDao.classIds())
                // Nauczyciele i sale tylko z pełnej listy, która nie skurczyła się o ponad połowę: plik urwany
                // w połowie nauczycieli albo sal kasowałby nazwiska w planie (zostałyby same skróty).
                if (complete && plausible(freshTeachers.size, teachers.size) && teachers.keys.any { code -> freshTeachers.none { it.code == code } })
                    teacherDao.deleteExcept(freshTeachers.map { it.code })
                if (complete && plausible(freshRooms.size, rooms.size) && rooms.keys.any { id -> freshRooms.none { it.id == id } })
                    roomDao.deleteExcept(freshRooms.map { it.id })
            }
            if (!complete && !firstList) throw IOException("Lista klas niepełna (bez nauczycieli albo sal)")
        }
    }

    /** Nowa lista nie jest pusta ani o ponad połowę krótsza od zapisanej (wtedy to raczej ucięty plik). */
    private fun plausible(fresh: Int, stored: Int) = fresh > 0 && fresh * 2 >= stored

    override suspend fun syncTimetable(classId: String, anchorDate: LocalDate): Result<Unit> =
        syncTimetable(classId, anchorDate, null)

    override suspend fun syncTimetable(classId: String, anchorDate: LocalDate, expectedClass: String?): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatchingCancellable {
                // Strona szkoły publikuje tylko AKTUALNY plan - nigdy nie zapisujemy go w minionych
                // tygodniach. Dawniej sync tygodnia przewiniętego wstecz (albo odświeżenie na nim)
                // wpisywał bieżący szablon jako plan sprzed miesięcy. Najwcześniej bieżący tydzień.
                // Zawsze od bieżącego tygodnia, także przy odświeżeniu przyszłego: dawniej zapis
                // zaczynał się od oglądanego tygodnia, a koordynator i tak oznaczał plan jako świeży,
                // więc dzisiejszy dzień (widżety, przypomnienia) zostawał ze starą salą na kilka godzin.
                val monday = LocalDate.now(AppClock.schoolZone).with(JavaDayOfWeek.MONDAY)
                val anchorMonday = maxOf(anchorDate, LocalDate.now(AppClock.schoolZone)).with(JavaDayOfWeek.MONDAY)
                // Bieżące WEEKS_AHEAD tygodni + oglądany tydzień (bez tygodni pomiędzy - tydzień +40 nie
                // zapisuje 41 tygodni lekcji).
                val anchorOffset = ChronoUnit.WEEKS.between(monday, anchorMonday)
                val weekOffsets = (0L until WEEKS_AHEAD.toLong()) + listOf(anchorOffset).filter { it >= WEEKS_AHEAD }
                val weeks = weekOffsets.max() + 1
                val dto = source.fetchTimetable(classId)
                // Zmieniony układ strony: zapisany plan zostaje, ale sync kończy się błędem,
                // żeby użytkownik dostał komunikat zamiast cichego braku aktualizacji.
                if (!dto.layoutOk) throw SchoolPageChangedException("plan lekcji")
                // Przenumerowane klasy: pod tym identyfikatorem jest już plan innej klasy.
                val pageClass = ClassNames.shortName(dto.className)
                if (expectedClass != null && pageClass.isNotEmpty() && !pageClass.equals(expectedClass, ignoreCase = true))
                    throw ClassMismatchException(expectedClass, pageClass)
                if (dto.lessons.any { cell ->
                    (cell.groups.isNotEmpty() || cell.note != null) &&
                        (runCatching { LocalTime.parse(cell.timeFrom) }.getOrNull() == null ||
                         runCatching { LocalTime.parse(cell.timeTo) }.getOrNull() == null ||
                         cell.timeTo <= cell.timeFrom)
                }) throw SchoolPageChangedException("plan lekcji")
                if (dto.lessons.isEmpty()) return@runCatchingCancellable
                // Plan Optivum to szablon tygodniowy. Dawniej zapisywaliśmy go tylko dla
                // tygodnia anchorDate — w weekend cały zapisany tydzień był w przeszłości
                // i Start pokazywał "Brak nadchodzących lekcji". Teraz jeden fetch,
                // zapis na WEEKS_AHEAD tygodni (pokrywa 21-dniowy zakres Startu).
                val lessons = mutableListOf<LessonEntity>()
                val groups = mutableListOf<LessonGroupEntity>()
                for (w in weekOffsets) {
                    val (l, g) = TimetableMapper.toEntities(dto, monday.plusWeeks(w))
                    lessons += l
                    groups += g
                }
                // Są lekcje, ale żadna nie ma czytelnej godziny (mapper je pomija) - to zmiana
                // układu strony, nie pusty plan: zapisany plan zostaje, sync kończy się błędem.
                if (lessons.isEmpty() && dto.lessons.any { it.groups.isNotEmpty() || it.note != null }) {
                    throw SchoolPageChangedException("plan lekcji")
                }
                val toDay = monday.plusWeeks(weeks).minusDays(1).toEpochDay()
                // Nowy plan opublikowany z wyprzedzeniem ("Obowiązuje od: 06.10" w piątek):
                // dni przed tą datą zachowują dotychczasowy plan, a bez niego (pierwsze uruchomienie,
                // wyczyszczone dane) zostają bez planu. Dawniej wtedy wypełniał je nowy plan - uczeń
                // widział przyszłe sale i godziny jako obowiązujące już w tym tygodniu.
                val validFrom = dto.validFrom?.let { runCatching { LocalDate.parse(it, PL_DATE) }.getOrNull() }
                val writeFrom = if (validFrom != null && validFrom > monday) validFrom else monday
                val fromDay = writeFrom.toEpochDay()
                val keptLessons = lessons.filter { it.dateEpochDay >= fromDay }
                val keptIds = keptLessons.mapTo(HashSet()) { it.id }
                val keptGroups = groups.filter { it.lessonId in keptIds }
                // Transakcja: lekcje + grupy zapisywane atomowo, UI nigdy nie zobaczy
                // lekcji bez grup. Grupy kasują się kaskadowo (FK CASCADE).
                // Porównanie tylko na zapisywanych tygodniach: tydzień pominięty w tym zapisie (np. +4 przy
                // oglądaniu +5) nie jest "zmianą planu". Dawniej był wtedy kasowany, a powrót na niego
                // pobierał plan od nowa i kasował +5 - przy przewijaniu dalekich tygodni w kółko.
                val weekStarts = weekOffsets.map { monday.plusWeeks(it).toEpochDay() }
                fun written(day: Long) = day >= fromDay && weekStarts.any { day in it..it + 6 }
                fun inBaseWeeks(day: Long) = day < monday.plusWeeks(WEEKS_AHEAD.toLong()).toEpochDay()
                db.withTransaction {
                    val oldLessons = lessonDao.getForRange(classId, fromDay, toDay).filter { written(it.dateEpochDay) }
                    val oldGroups = if (oldLessons.isEmpty()) emptyList() else
                        lessonGroupDao.getForLessons(oldLessons.map { it.id })
                    val keptDays = keptLessons.associate { it.id to it.dateEpochDay }
                    val oldDays = oldLessons.associate { it.id to it.dateEpochDay }
                    fun <T> base(items: Collection<T>, day: (T) -> Long?) = items.filterTo(HashSet()) { day(it)?.let(::inBaseWeeks) == true }
                    val templateChanged = base(oldLessons) { it.dateEpochDay } != base(keptLessons) { it.dateEpochDay } ||
                        base(oldGroups) { oldDays[it.lessonId] } != base(keptGroups) { keptDays[it.lessonId] }
                    if (templateChanged) {
                        // Także tygodnie dalej niż zapisywany zakres (np. obejrzany tydzień +5 przy starym
                        // planie): inaczej zostawały ze starym planem, a obecność lekcji blokowała pobranie.
                        lessonDao.deleteForRange(classId, fromDay, Long.MAX_VALUE)
                        lessonDao.upsertAll(keptLessons)
                        lessonGroupDao.upsertAll(keptGroups)
                    } else if (oldLessons.toSet() != keptLessons.toSet() || oldGroups.toSet() != keptGroups.toSet()) {
                        // Ten sam szablon, brakował tylko oglądany daleki tydzień - dopisujemy go.
                        val extra = keptLessons.filter { !inBaseWeeks(it.dateEpochDay) }
                        val extraIds = extra.mapTo(HashSet()) { it.id }
                        weekStarts.filter { !inBaseWeeks(it) }.forEach { lessonDao.deleteForRange(classId, maxOf(it, fromDay), it + 6) }
                        lessonDao.upsertAll(extra)
                        lessonGroupDao.upsertAll(keptGroups.filter { it.lessonId in extraIds })
                    }
                }
                // Dawniej stare tygodnie zostawały w bazie na zawsze (tysiące wierszy po roku).
                val cutoff = LocalDate.now(AppClock.schoolZone).minusWeeks(KEEP_PAST_WEEKS)
                lessonDao.deleteOlderThan(cutoff.toEpochDay())
            }
        }

    override fun observeClasses(): Flow<List<SchoolClass>> =
        classDao.observeAll().map { list -> sortedClasses(list.map(SidebarMapper::classToDomain)) }

    override fun observeTeachers(): Flow<List<Teacher>> =
        teacherDao.observeAll().map { list -> list.map(SidebarMapper::teacherToDomain) }

    override fun observeRooms(): Flow<List<SchoolRoom>> =
        roomDao.observeAll().map { list -> list.map(SidebarMapper::roomToDomain) }

    override fun observeLessons(classId: String, from: LocalDate, to: LocalDate): Flow<List<Lesson>> =
        observePlan(classId, lessonDao.observePlan(classId, from.toEpochDay(), to.toEpochDay()), from, to)

    override fun observeAllLessons(from: LocalDate, to: LocalDate): Flow<List<Lesson>> =
        observePlan(null, lessonDao.observeAllPlans(from.toEpochDay(), to.toEpochDay()), from, to)

    private fun observePlan(classId: String?, rows: Flow<List<TimetableRow>>, from: LocalDate, to: LocalDate): Flow<List<Lesson>> =
        combine(
            rows.distinctUntilChanged().map(::groupRows),
            substitutionDao.observeForPlan(from.toEpochDay(), to.toEpochDay()).distinctUntilChanged(),
            observeNoticeTexts(from.toEpochDay(), to.toEpochDay()), daysOff, hiddenLessonIds
        ) { plan, subs, notices, off, hidden ->
            assembleLessons(classId, from..to, plan, subs, notices, off, hidden)
        }.flowOn(Dispatchers.Default)

    /** Treści informacji szkoły w zakresie (skrócone lekcje, zawieszone zajęcia - [ShortenedLessons]). */
    private fun observeNoticeTexts(fromDay: Long, toDay: Long): Flow<Map<LocalDate, String>> =
        db.schoolNoticeDao().observeFrom(fromDay).map { list ->
            list.filter { it.dateEpochDay <= toDay && it.text.isNotBlank() }.associate { LocalDate.ofEpochDay(it.dateEpochDay) to it.text }
        }.distinctUntilChanged()

    // Zmiana zastępstwa lub dnia wolnego nie wymaga ponownego pobrania grup i nauczycieli.
    private fun groupRows(rows: List<TimetableRow>): Map<LessonEntity, List<LessonGroupEntity>> {
        val names = mutableMapOf<String, String>()
        val plan = linkedMapOf<LessonEntity, MutableList<LessonGroupEntity>>()
        for (row in rows) {
            val groups = plan.getOrPut(row.lesson) { mutableListOf() }
            val group = row.group ?: continue
            val name = row.currentName
            groups += if (name == null) group else group.copy(
                teacherFullName = names.getOrPut(name) { TeacherNames.display(name) }
            )
        }
        return plan
    }

    private suspend fun assembleLessons(
        classId: String?,
        days: ClosedRange<LocalDate>,
        plan: Map<LessonEntity, List<LessonGroupEntity>>,
        subEntities: List<SubstitutionEntity>,
        notices: Map<LocalDate, String>,
        off: Set<LocalDate>,
        hidden: Set<String>
    ): List<Lesson> {
        val subs = subEntities.map(SubstitutionMapper::toDomain)
        // Dni spoza zakresu, z których lekcja przenosi się na dzień z zakresu (np. z czwartku na piątek).
        val movedFrom = subs.filter { it.date !in days && MovedLessons.targetDate(it)?.let { date -> date in days } == true }
            .mapTo(LinkedHashSet()) { it.date.toEpochDay() }
        if (plan.isEmpty() && movedFrom.isEmpty()) return emptyList()
        // Tylko wpisy z tego samego dnia i dzwonka mogą pasować. Dobór klasy i grup zostaje w mapperze.
        val bySlot = subs.groupBy { it.date.toEpochDay() to it.lessonNumber }
        fun lessons(rows: Map<LessonEntity, List<LessonGroupEntity>>) = rows.mapNotNull { (le, groups) ->
            TimetableMapper.toDomain(le, groups, bySlot[le.dateEpochDay to le.number].orEmpty())
        }
        val outside = if (classId == null) emptyList() else movedFrom.flatMap { lessons(groupRows(lessonDao.getPlan(classId, it, it))) }
        val raw = MovedLessons.apply(lessons(plan), outside, subs, days).map {
            val dayOff = it.date in off
            val hideLesson = it.id in hidden
            if (dayOff || hideLesson) it.copy(personalDayOff = dayOff, hidden = hideLesson) else it
        }
        // Nauczyciele z nazwiskami przed dopasowaniem możliwych zastępstw (nauczyciel z zastępstwa to imię i nazwisko).
        return PossibleSubstitutions.attach(ShortenedLessons.apply(raw, notices), subs)
    }

    override suspend fun getLessonsOnce(classId: String, from: LocalDate, to: LocalDate): List<Lesson> =
        withContext(Dispatchers.IO) {
            val fromDay = from.toEpochDay()
            val toDay = to.toEpochDay()
            assembleLessons(
                classId, from..to, groupRows(lessonDao.getPlan(classId, fromDay, toDay)),
                substitutionDao.getForPlan(fromDay, toDay),
                observeNoticeTexts(fromDay, toDay).first(), daysOff.first(), hiddenLessonIds.first()
            )
        }

    override suspend fun hasLessons(classId: String, from: LocalDate, to: LocalDate): Boolean =
        withContext(Dispatchers.IO) {
            lessonDao.countForRange(classId, from.toEpochDay(), to.toEpochDay()) > 0
        }

    override suspend fun enrichWithTeacherNames(lessons: List<Lesson>): List<Lesson> =
        withContext(Dispatchers.IO) {
            val codes = lessons.flatMap { it.groups }.mapNotNull { it.teacherCode }.distinct()
            if (codes.isEmpty()) return@withContext lessons
            val byCode = teacherDao.getByCodes(codes).associateBy { it.code }
            lessons.map { l ->
                l.copy(groups = l.groups.map { g ->
                    // Inicjał ze spacją ("M. Kucharska") - jak nauczyciele na stronie zastępstw.
                    val full = g.teacherCode?.let { byCode[it]?.fullName }?.let(TeacherNames::display)
                    if (full == null) g else LessonGroup(
                        g.subject, g.teacherCode, g.teacherUrl, full,
                        g.room, g.roomUrl, g.groupLabel, g.classRef
                    )
                })
            }
        }

    companion object {
        private val PL_DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy")
        private const val TAG = "TimetableRepositoryImpl"
        /** Ile tygodni do przodu zapisujemy szablon planu (4 tyg. > 21-dniowy zakres Startu). */
        private const val WEEKS_AHEAD = 4
        /** Ile tygodni wstecz trzymamy plan (przeglądanie poprzednich tygodni w planie). */
        private const val KEEP_PAST_WEEKS = 8L

        /** 1A, 1B, 2A… Klucz każdej klasy liczony raz, a nie przy każdym porównaniu. */
        internal fun sortedClasses(classes: List<SchoolClass>): List<SchoolClass> =
            classes.map { it to classKey(it.fullName) }.sortedWith { (a, ka), (b, kb) ->
                when {
                    ka.first != kb.first -> ka.first.compareTo(kb.first)
                    ka.second != kb.second -> ka.second.compareTo(kb.second)
                    else -> ka.third.compareTo(kb.third, ignoreCase = true).takeIf { it != 0 }
                        ?: a.fullName.compareTo(b.fullName, ignoreCase = true)
                }
            }.map { it.first }

        private val CLASS_NAME = Regex("^(\\d+)\\s*([A-Za-z])?(?:\\s+(.+))?$")
        private fun classKey(name: String): Triple<Int, Char, String> {
            val m = CLASS_NAME.find(name) ?: return Triple(999, 'Z', name)
            val n = m.groupValues[1].toIntOrNull() ?: 999
            val l = m.groupValues[2].uppercase().firstOrNull() ?: 'Z'
            val r = m.groupValues[3]
            return Triple(n, l, r)
        }
    }
}
