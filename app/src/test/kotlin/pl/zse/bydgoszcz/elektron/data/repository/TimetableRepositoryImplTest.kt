package pl.zse.bydgoszcz.elektron.data.repository

import pl.zse.bydgoszcz.elektron.data.local.LessonGroupEntity
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.test.core.app.ApplicationProvider
import pl.zse.bydgoszcz.elektron.data.local.TeacherEntity
import pl.zse.bydgoszcz.elektron.data.local.SubstitutionEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import pl.zse.bydgoszcz.elektron.domain.model.SchoolPageChangedException
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pl.zse.bydgoszcz.elektron.data.local.AppDatabase
import pl.zse.bydgoszcz.elektron.data.remote.dto.ClassListItemDto
import pl.zse.bydgoszcz.elektron.data.remote.dto.LessonCellDto
import pl.zse.bydgoszcz.elektron.data.remote.dto.LessonGroupDto
import pl.zse.bydgoszcz.elektron.data.remote.dto.TimetableDto
import pl.zse.bydgoszcz.elektron.data.remote.sources.TimetableSource
import pl.zse.bydgoszcz.elektron.domain.model.SubstitutionDisplay
import java.time.DayOfWeek
import java.time.LocalDate
import pl.zse.bydgoszcz.elektron.data.local.LessonEntity
import java.time.format.DateTimeFormatter

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TimetableRepositoryImplTest {

    private class FakeSource : TimetableSource {
        override suspend fun fetchSidebar() = emptyList<ClassListItemDto>()
        override suspend fun fetchTimetable(classId: String) = TimetableDto(
            classId = classId, className = "1D 1D PBŚ", generatedAt = null, validFrom = null,
            lessons = listOf(LessonCellDto(1, "08:00", "08:45", 1,
                listOf(LessonGroupDto("mat", "Ch", null, "105", null, null, null)), null))
        )
    }

    private lateinit var db: AppDatabase
    private lateinit var repo: TimetableRepositoryImpl
    private val monday = LocalDate.now().with(DayOfWeek.MONDAY)

    @Before fun setUp() {
        db = inMemoryDb()
        repo = TimetableRepositoryImpl(FakeSource(), db.schoolClassDao(), db.teacherDao(), db.roomDao(),
            db.lessonDao(), db.lessonGroupDao(), db.substitutionDao(), db)
    }

    @After fun tearDown() = db.close()

    @Test fun hiddenLessonSurvivesSyncOnlyForTheSelectedClassDateAndNumber() = runBlocking {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val settings = SettingsRepositoryImpl(context)
        val plan = TimetableRepositoryImpl(FakeSource(), db.schoolClassDao(), db.teacherDao(), db.roomDao(),
            db.lessonDao(), db.lessonGroupDao(), db.substitutionDao(), db, settings)
        val next = monday.plusWeeks(1)
        plan.syncTimetable("o3", monday).getOrThrow()
        plan.syncTimetable("o4", monday).getOrThrow()
        val week = plan.observeLessons("o3", monday, next)
        val id = week.first().first().id
        val seen = withTimeout(8_000) {
            week.onEach { if (!it.first().hidden) settings.setLessonHidden(id, true) }.take(2).toList()
        }
        assertEquals(listOf(true, false), seen.last().map { it.hidden })
        assertFalse(plan.getLessonsOnce("o4", monday, monday).single().hidden)
        plan.syncTimetable("o3", monday).getOrThrow()
        settings.setDayOff(monday, true)
        val both = plan.getLessonsOnce("o3", monday, monday).single()
        assertTrue(both.hidden && both.personalDayOff)
        settings.setDayOff(monday, false)
        assertTrue(week.first().first().hidden)
        settings.setLessonHidden(id, false)
        assertEquals(seen.first(), plan.getLessonsOnce("o3", monday, next))
    }

    @Test fun teacherChangeUpdatesTheOpenPlanWithoutRewritingLessons() = runBlocking {
        repo.syncTimetable("o3", monday)
        val seen = withTimeout(8_000) {
            repo.observeLessons("o3", monday, monday).onEach { lessons ->
                if (lessons.single().groups.single().teacherFullName == null) {
                    db.teacherDao().upsertAll(listOf(TeacherEntity("Ch", "J.Kowalski", "n1")))
                }
            }.take(2).toList()
        }
        assertEquals("J. Kowalski", seen.last().single().groups.single().teacherFullName)
        assertEquals(seen.last(), repo.getLessonsOnce("o3", monday, monday))
        assertEquals(seen.last(), repo.observeAllLessons(monday, monday).first())
    }

    @Test fun lessonWithoutGroupsIsStillVisible() = runTest {
        db.lessonDao().upsertAll(listOf(LessonEntity("empty", "o3", "1A", monday.toEpochDay(),
            1, 1, "08:00", "08:45", "Zajęcia w auli")))
        val lesson = repo.getLessonsOnce("o3", monday, monday).single()
        assertTrue(lesson.groups.isEmpty())
        assertEquals("Zajęcia w auli", lesson.note)
    }

    @Test
    fun templateIsStoredForFourWeeks() = runTest {
        // Plan (szablon tygodniowy) zapisywany na 4 tygodnie — w weekend Start nie może
        // pokazywać "Brak nadchodzących lekcji".
        repo.syncTimetable("o3", monday)
        assertTrue(repo.hasLessons("o3", monday.plusWeeks(3), monday.plusWeeks(3).plusDays(4)))
        assertFalse(repo.hasLessons("o3", monday.plusWeeks(4), monday.plusWeeks(4).plusDays(4)))
    }

    @Test
    fun oldWeeksArePruned() = runTest {
        // Dawniej stare tygodnie zostawały w bazie na zawsze.
        val farBack = monday.minusWeeks(10)
        db.lessonDao().upsertAll(listOf(LessonEntity(
            id = "o3|${farBack.toEpochDay()}|1", classId = "o3", className = "1D", dateEpochDay = farBack.toEpochDay(),
            dayOfWeekIso = 1, number = 1, timeFrom = "08:00", timeTo = "08:45", note = null
        )))
        repo.syncTimetable("o3", monday)
        assertFalse(repo.hasLessons("o3", farBack, farBack.plusDays(4)))
        assertTrue(repo.hasLessons("o3", monday, monday.plusDays(4)))
    }

    @Test
    fun pastAnchorNeverWritesCurrentPlanIntoPastWeeks() = runTest {
        // Strona szkoły publikuje tylko aktualny plan. Dawniej sync tygodnia przewiniętego
        // wstecz (albo odświeżenie na nim) zapisywał bieżący szablon jako plan sprzed tygodni.
        val pastWeek = monday.minusWeeks(3)
        repo.syncTimetable("o3", pastWeek)
        assertFalse(repo.hasLessons("o3", pastWeek, pastWeek.plusDays(4)))
        assertTrue(repo.hasLessons("o3", monday, monday.plusDays(4)))     // bieżący plan odświeżony
    }

    @Test
    fun refreshingFutureWeekAlsoUpdatesCurrentWeek() = runTest {
        // Koordynator po udanym pobraniu uznaje plan klasy za świeży. Dawniej odświeżenie
        // przyszłego tygodnia zapisywało plan od tamtego tygodnia, a bieżący zostawał stary.
        repoWithPlan("stary", null).syncTimetable("o3", monday)
        repoWithPlan("nowy", null).syncTimetable("o3", monday.plusWeeks(2))
        assertEquals("nowy", subjectOn(monday))
        assertEquals("nowy", subjectOn(monday.plusWeeks(2)))
    }

    @Test
    fun farFutureAnchorIsCoveredTogetherWithCurrentWeeks() = runTest {
        val far = monday.plusWeeks(6)
        repo.syncTimetable("o3", far)
        assertTrue(repo.hasLessons("o3", monday, monday.plusDays(4)))
        assertTrue(repo.hasLessons("o3", far, far.plusDays(4)))
    }

    @Test
    fun viewingFarWeeksKeepsOtherFarWeeksOfTheSamePlan() = runTest {
        // Tydzień +4, potem +5: dawniej zapis +5 kasował +4 (powrót = ponowne pobranie i skasowanie +5).
        val week4 = monday.plusWeeks(4)
        val week5 = monday.plusWeeks(5)
        repo.syncTimetable("o3", week4)
        repo.syncTimetable("o3", week5)
        assertTrue(repo.hasLessons("o3", week4, week4.plusDays(4)))
        assertTrue(repo.hasLessons("o3", week5, week5.plusDays(4)))
        assertEquals("mat", repo.getLessonsOnce("o3", week5, week5).single().groups.single().subject)
    }

    @Test
    fun changedPlanStillDropsStoredFarWeeks() = runTest {
        // Nowy szablon: daleki tydzień ze starym planem znika (pobierze się przy obejrzeniu).
        val week5 = monday.plusWeeks(5)
        repoWithPlan("stary", null).syncTimetable("o3", week5)
        repoWithPlan("nowy", null).syncTimetable("o3", monday)
        assertFalse(repo.hasLessons("o3", week5, week5.plusDays(4)))
        assertEquals("nowy", subjectOn(monday))
    }

    @Test
    fun refreshOnPastWeekKeepsItsSavedPlan() = runTest {
        // Zapisany wcześniej plan minionego tygodnia (z tamtego czasu) zostaje nietknięty.
        repoWithPlan("stary", null).syncTimetable("o3", monday)
        val lastWeek = monday.minusWeeks(1)
        db.lessonDao().upsertAll(listOf(LessonEntity(
            id = "o3|${lastWeek.toEpochDay()}|1", classId = "o3", className = "1D", dateEpochDay = lastWeek.toEpochDay(),
            dayOfWeekIso = 1, number = 1, timeFrom = "08:00", timeTo = "08:45", note = null
        )))
        repoWithPlan("nowy", null).syncTimetable("o3", lastWeek)
        assertTrue(repo.getLessonsOnce("o3", lastWeek, lastWeek).single().groups.isEmpty())   // bez nadpisania
        assertEquals("nowy", subjectOn(monday))
    }

    @Test
    fun classNameHasNoDuplicates() = runTest {
        repo.syncTimetable("o3", monday)
        assertEquals("1D PBŚ", repo.getLessonsOnce("o3", monday, monday).single().className)
    }

    @Test
    fun changedPageLayoutKeepsSavedPlanAndFails() = runTest {
        repo.syncTimetable("o3", monday)
        val broken = TimetableRepositoryImpl(object : TimetableSource {
            override suspend fun fetchSidebar() = emptyList<ClassListItemDto>()
            override suspend fun fetchTimetable(classId: String) =
                TimetableDto(classId, classId, null, null, emptyList(), layoutOk = false)
        }, db.schoolClassDao(), db.teacherDao(), db.roomDao(),
            db.lessonDao(), db.lessonGroupDao(), db.substitutionDao(), db)

        val result = broken.syncTimetable("o3", monday)
        assertTrue(result.exceptionOrNull() is SchoolPageChangedException)
        assertTrue(repo.hasLessons("o3", monday, monday.plusDays(4)))   // stary plan nietknięty
    }

    private fun repoWithPlan(subject: String, validFrom: LocalDate?) = TimetableRepositoryImpl(object : TimetableSource {
        override suspend fun fetchSidebar() = emptyList<ClassListItemDto>()
        // Lekcja w poniedziałek i w piątek.
        override suspend fun fetchTimetable(classId: String) = TimetableDto(
            classId = classId, className = "1D 1D PBŚ", generatedAt = null,
            validFrom = validFrom?.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")),
            lessons = listOf(1, 5).map { day ->
                LessonCellDto(1, "08:00", "08:45", day, listOf(LessonGroupDto(subject, "Ch", null, "105", null, null, null)), null)
            })
    }, db.schoolClassDao(), db.teacherDao(), db.roomDao(), db.lessonDao(), db.lessonGroupDao(), db.substitutionDao(), db)

    private suspend fun subjectOn(day: LocalDate) =
        repo.getLessonsOnce("o3", day, day).single().groups.single().subject

    @Test
    fun futurePlanDoesNotReplaceCurrentDays() = runTest {
        // Nowy plan opublikowany z wyprzedzeniem, obowiązuje od piątku tego tygodnia:
        // poniedziałek zostaje ze starego planu, od piątku - nowy.
        repoWithPlan("stary", null).syncTimetable("o3", monday)
        repoWithPlan("nowy", monday.plusDays(4)).syncTimetable("o3", monday)
        assertEquals("stary", subjectOn(monday))
        assertEquals("nowy", subjectOn(monday.plusDays(4)))
        assertEquals("nowy", subjectOn(monday.plusWeeks(1)))
    }

    @Test
    fun futurePlanIsNotShownBeforeItsDateEvenWithEmptyDatabase() = runTest {
        // Pierwsze uruchomienie: brak starego planu - dni przed "Obowiązuje od" zostają bez planu
        // (nie z przyszłymi salami i godzinami), od tej daty - nowy plan.
        repoWithPlan("nowy", monday.plusDays(4)).syncTimetable("o3", monday)
        assertTrue(repo.getLessonsOnce("o3", monday, monday).isEmpty())
        assertEquals("nowy", subjectOn(monday.plusDays(4)))
    }

    @Test
    fun unreadableTimesKeepSavedPlanAndFail() = runTest {
        // Wszystkie lekcje bez czytelnej godziny = zmieniony układ strony. Mapper je pomija,
        // więc bez tej ochrony zapisany plan zostałby skasowany i zastąpiony pustym.
        repo.syncTimetable("o3", monday)
        val broken = TimetableRepositoryImpl(object : TimetableSource {
            override suspend fun fetchSidebar() = emptyList<ClassListItemDto>()
            override suspend fun fetchTimetable(classId: String) = TimetableDto(
                classId = classId, className = "1D 1D PBŚ", generatedAt = null, validFrom = null,
                lessons = listOf(LessonCellDto(1, "", "", 1, listOf(LessonGroupDto("mat", "Ch", null, "105", null, null, null)), null))
            )
        }, db.schoolClassDao(), db.teacherDao(), db.roomDao(), db.lessonDao(), db.lessonGroupDao(), db.substitutionDao(), db)

        val result = broken.syncTimetable("o3", monday)
        assertTrue(result.exceptionOrNull() is SchoolPageChangedException)
        assertTrue(repo.hasLessons("o3", monday, monday.plusDays(4)))
    }

    @Test
    fun storedLessonWithUnreadableTimeIsSkipped() = runTest {
        // Lekcja zapisana dawniej z pustą godziną (pokazywana jako 00:00) - pomijana przy odczycie.
        fun lesson(number: Int, from: String, to: String) = LessonEntity(
            id = "o3|${monday.toEpochDay()}|$number", classId = "o3", className = "1D", dateEpochDay = monday.toEpochDay(),
            dayOfWeekIso = 1, number = number, timeFrom = from, timeTo = to, note = null
        )
        db.lessonDao().upsertAll(listOf(lesson(1, "08:00", "08:45"), lesson(2, "", ""), lesson(3, "10:00", "xx")))
        assertEquals(listOf(1), repo.getLessonsOnce("o3", monday, monday).map { it.number })
    }

    private fun watchWrites(table: String) {
        val sql = db.openHelper.writableDatabase
        sql.execSQL("CREATE TABLE IF NOT EXISTS audit_writes (value INTEGER)")
        for (operation in listOf("INSERT", "UPDATE", "DELETE")) {
            sql.execSQL("CREATE TRIGGER audit_${table}_$operation AFTER $operation ON $table BEGIN INSERT INTO audit_writes VALUES (1); END")
        }
    }

    @Test fun classesAndTeachersRemovedFromTheSchoolListDisappearExceptTheStoredClass() = runTest {
        fun cls(id: String, short: String) = ClassListItemDto(id, ClassListItemDto.Kind.CLASS, "$short $short", short, "https://plan.zse.bydgoszcz.pl/plany/$id.html")
        fun teacher(code: String) = ClassListItemDto("n$code", ClassListItemDto.Kind.TEACHER, "Nauczyciel ($code)", code, "https://plan.zse.bydgoszcz.pl/plany/n$code.html")
        val room = ClassListItemDto("s1", ClassListItemDto.Kind.ROOM, "105 Pracownia", "105", "https://plan.zse.bydgoszcz.pl/plany/s1.html")
        var sidebar = listOf(cls("o3", "1D"), cls("o4", "2A"), cls("o45", "4Z"), teacher("Ch"), teacher("Ab"), room)
        val source = object : TimetableSource by FakeSource() {
            override suspend fun fetchSidebar() = sidebar
        }
        val repo = TimetableRepositoryImpl(source, db.schoolClassDao(), db.teacherDao(), db.roomDao(),
            db.lessonDao(), db.lessonGroupDao(), db.substitutionDao(), db)
        assertTrue(repo.syncSidebar().isSuccess)
        assertTrue(repo.syncTimetable("o4", monday).isSuccess)   // wybrana klasa z zapisanym planem
        // Nowy rok szkolny: bez 4Z, 2A (wybrana) chwilowo poza listą, jeden nauczyciel odszedł.
        sidebar = listOf(cls("o3", "1D"), cls("o50", "1A"), teacher("Ch"), room)
        assertTrue(repo.syncSidebar().isSuccess)
        assertEquals(listOf("o3", "o4", "o50"), db.schoolClassDao().getAll().map { it.id })
        assertEquals(listOf("Ch"), db.teacherDao().getAll().map { it.code })
        // Lista bez nauczycieli i sal (plik ucięty w trakcie eksportu) nikogo nie usuwa i nie liczy się jako pobrana.
        sidebar = listOf(cls("o3", "1D"))
        assertTrue(repo.syncSidebar().isFailure)
        assertEquals(listOf("Ch"), db.teacherDao().getAll().map { it.code })
        assertEquals(listOf("o3", "o4", "o50"), db.schoolClassDao().getAll().map { it.id })
        assertEquals("1A", repo.lastSidebarClasses()?.firstOrNull { it.id == "o50" }?.shortName)
    }

    @Test fun listCutInTheMiddleOfTeachersOrRoomsKeepsThem() = runTest {
        fun cls(id: String, short: String) = ClassListItemDto(id, ClassListItemDto.Kind.CLASS, "$short $short", short, "https://plan.zse.bydgoszcz.pl/plany/$id.html")
        fun teacher(code: String) = ClassListItemDto("n$code", ClassListItemDto.Kind.TEACHER, "Nauczyciel ($code)", code, "https://plan.zse.bydgoszcz.pl/plany/n$code.html")
        fun room(id: String) = ClassListItemDto("s$id", ClassListItemDto.Kind.ROOM, "$id Sala", id, "https://plan.zse.bydgoszcz.pl/plany/s$id.html")
        val teachers = listOf("Ab", "Bc", "Cd", "De", "Ef").map(::teacher)
        val rooms = listOf("101", "102", "103", "104", "105").map(::room)
        var sidebar = listOf(cls("o3", "1D")) + teachers + rooms
        val source = object : TimetableSource by FakeSource() {
            override suspend fun fetchSidebar() = sidebar
        }
        val repo = TimetableRepositoryImpl(source, db.schoolClassDao(), db.teacherDao(), db.roomDao(),
            db.lessonDao(), db.lessonGroupDao(), db.substitutionDao(), db)
        assertTrue(repo.syncSidebar().isSuccess)
        // Urwany w połowie nauczycieli (bez sal) - błąd i nikt nie znika.
        sidebar = listOf(cls("o3", "1D")) + teachers.take(2)
        assertTrue(repo.syncSidebar().isFailure)
        assertEquals(5, db.teacherDao().getAll().size)
        // Urwany w połowie sal - lista wygląda na pełną, ale sal ubyło o ponad połowę: zostają.
        sidebar = listOf(cls("o3", "1D")) + teachers + rooms.take(2)
        assertTrue(repo.syncSidebar().isSuccess)
        assertEquals(5, db.roomDao().getAll().size)
        // Jedna sala mniej (zwykła zmiana na stronie) - znika.
        sidebar = listOf(cls("o3", "1D")) + teachers + rooms.take(4)
        assertTrue(repo.syncSidebar().isSuccess)
        assertEquals(4, db.roomDao().getAll().size)
    }

    @Test fun identicalSyncDoesNotRewriteTables() = runTest {
        assertTrue(repo.syncTimetable("o3", monday).isSuccess)
        watchWrites("lessons")
        watchWrites("lesson_groups")
        assertTrue(repo.syncTimetable("o3", monday).isSuccess)
        db.openHelper.writableDatabase.query("SELECT COUNT(*) FROM audit_writes").use {
            assertTrue(it.moveToFirst())
            assertEquals(0, it.getInt(0))
        }
    }
    @Test fun invalidTimeInOneLessonDoesNotDeleteSavedTemplate() = runTest {
        repo.syncTimetable("o3", monday)
        val before = repo.getLessonsOnce("o3", monday, monday.plusWeeks(4))
        val source = object : TimetableSource {
            override suspend fun fetchSidebar() = emptyList<ClassListItemDto>()
            override suspend fun fetchTimetable(classId: String) = TimetableDto(classId, "1D", null, null,
                listOf(LessonCellDto(1, "08:00", "08:45", 1, listOf(LessonGroupDto("mat", null, null, null, null, null, null)), null),
                    LessonCellDto(2, "25:00", "25:45", 1, listOf(LessonGroupDto("fiz", null, null, null, null, null, null)), null)))
        }
        val broken = TimetableRepositoryImpl(source, db.schoolClassDao(), db.teacherDao(), db.roomDao(),
            db.lessonDao(), db.lessonGroupDao(), db.substitutionDao(), db)
        assertTrue(broken.syncTimetable("o3", monday).exceptionOrNull() is SchoolPageChangedException)
        assertEquals(before, repo.getLessonsOnce("o3", monday, monday.plusWeeks(4)))
    }


    @Test fun hiddenDateSurvivesRefreshWithoutChangingTheWeeklyTemplate() = runTest {
        val days = kotlinx.coroutines.flow.MutableStateFlow(setOf(monday))
        val settings = object : pl.zse.bydgoszcz.elektron.domain.repository.SettingsRepository by
            pl.zse.bydgoszcz.elektron.testutil.FakeSettings() {
            override val daysOff = days
        }
        val plan = TimetableRepositoryImpl(FakeSource(), db.schoolClassDao(), db.teacherDao(), db.roomDao(),
            db.lessonDao(), db.lessonGroupDao(), db.substitutionDao(), db, settings)
        plan.syncTimetable("o3", monday).getOrThrow()
        val week = plan.observeLessons("o3", monday, monday.plusWeeks(1))
        assertEquals(listOf(true, false), week.first().map { it.personalDayOff })
        plan.syncTimetable("o3", monday).getOrThrow()
        assertTrue(plan.getLessonsOnce("o3", monday, monday).single().personalDayOff)
        days.value = emptySet()
        assertFalse(week.first().first().personalDayOff)
    }

    @Test fun largeTimetableMatchesOnlyTheCorrectSlotAndClass() = runTest {
        val lessons = List(1200) { i ->
            val date = monday.plusDays(i / 12L)
            LessonEntity("l$i", "o1", "1A", date.toEpochDay(), date.dayOfWeek.value,
                i % 12 + 1, "08:00", "08:45", null)
        }
        db.lessonDao().upsertAll(lessons)
        db.substitutionDao().upsertAll(lessons.flatMap { lesson ->
            listOf("1A", "1B", "1C").map { name ->
                SubstitutionEntity("${lesson.id}-$name", lesson.dateEpochDay, lesson.number,
                    name, null, "105", "X", null, "Y")
            }
        })
        val result = repo.getLessonsOnce("o1", monday, monday.plusDays(99))
        assertEquals(1200, result.size)
        result.forEach { assertEquals("${it.id}-1A", it.substitutions.single().id) }
    }

    /**
     * Lekcja przeniesiona z poniedziałku na wtorek, gdy oglądany jest sam wtorek (przypomnienie i ekran startowy czytają jeden dzień):
     * wpis szkoły jest pod poniedziałkiem, więc bierzemy go spoza zakresu. Znika razem z wpisem.
     */
    @Test fun lessonMovedFromADayOutsideTheRangeFollowsItsEntry() = runBlocking {
        val tuesday = monday.plusDays(1)
        suspend fun lesson(classId: String, name: String, date: LocalDate, number: Int, from: String, to: String, subject: String) {
            val id = "$classId|${date.toEpochDay()}|$number"
            db.lessonDao().upsertAll(listOf(LessonEntity(id, classId, name, date.toEpochDay(), date.dayOfWeek.value, number, from, to, null)))
            db.lessonGroupDao().upsertAll(listOf(LessonGroupEntity(id, 0, subject, "Ko", null, null, "105", null, null, null)))
        }
        for ((id, name) in listOf("o3" to "1D 1D PBŚ", "o4" to "1B")) {
            lesson(id, name, monday, 8, "14:45", "15:30", "fizyka")
            lesson(id, name, tuesday, 1, "08:00", "08:45", "chemia")
        }
        val entry = SubstitutionEntity("m", monday.toEpochDay(), 8, "1D", null, "przeniesiona na ${tuesday.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))} (7)",
            null, "Zajęcia przeniesione na wtorek na 7 h lek. do sali 215", "Jan Kowalski")
        val settings = SettingsRepositoryImpl(ApplicationProvider.getApplicationContext<android.content.Context>())
        val plan = TimetableRepositoryImpl(FakeSource(), db.schoolClassDao(), db.teacherDao(), db.roomDao(),
            db.lessonDao(), db.lessonGroupDao(), db.substitutionDao(), db, settings)
        val seen = mutableListOf<List<Int>>()
        withTimeout(8_000) {
            plan.observeLessons("o3", tuesday, tuesday).map { day -> day.map { it.number } }.distinctUntilChanged().onEach {
                seen += it
                if (seen.size == 1) db.substitutionDao().upsertAll(listOf(entry))
                if (seen.size == 2) {
                    // Ten sam wynik w jednorazowym odczycie (przypomnienia, widżety); inna klasa i dzień źródłowy bez zmian.
                    val moved = plan.getLessonsOnce("o3", tuesday, tuesday).last()
                    assertEquals(listOf<Any?>(7, "fizyka", "215", "13:40"), listOf(moved.number, moved.groups.single().subject, moved.groups.single().room, "${moved.timeFrom}"))
                    assertEquals(listOf(1), plan.getLessonsOnce("o4", tuesday, tuesday).map { it.number })
                    assertEquals(listOf(8), plan.getLessonsOnce("o3", monday, monday).map { it.number })
                    settings.setLessonHidden(moved.id, true)
                    settings.setDayOff(tuesday, true)
                    val own = plan.getLessonsOnce("o3", tuesday, tuesday).last()
                    assertTrue(own.hidden && own.personalDayOff)
                    settings.setLessonHidden(moved.id, false)
                    // Ukryta była lekcja, która miała tu być, a nie ta przeniesiona w jej miejsce.
                    settings.setLessonHidden("o3|${tuesday.toEpochDay()}|7", true)
                    assertFalse(plan.getLessonsOnce("o3", tuesday, tuesday).last().hidden)
                    settings.setLessonHidden("o3|${tuesday.toEpochDay()}|7", false)
                    settings.setDayOff(tuesday, false)
                    db.substitutionDao().deleteForDay(monday.toEpochDay())
                }
            }.take(3).toList()
        }
        assertEquals(listOf(listOf(1), listOf(1, 7), listOf(1)), seen)
    }

    /** "Za ostatnią lekcję": nauczyciel z listy szkoły ("J.Kowalski") i z zastępstwa ("Jan Kowalski") to ta sama osoba. */
    @Test fun lastLessonHeldEarlierIsNotHeldAgain() = runBlocking {
        db.teacherDao().upsertAll(listOf(TeacherEntity("Ko", "J.Kowalski", "https://plan.zse.bydgoszcz.pl/plany/n1.html"),
            TeacherEntity("Li", "A.Lis", "https://plan.zse.bydgoszcz.pl/plany/n2.html")))
        for ((number, code) in listOf(3 to "Li", 7 to "Li", 8 to "Ko")) {
            val id = "o3|${monday.toEpochDay()}|$number"
            db.lessonDao().upsertAll(listOf(LessonEntity(id, "o3", "1D", monday.toEpochDay(), 1, number, "%02d:00".format(7 + number), "%02d:45".format(7 + number), null)))
            db.lessonGroupDao().upsertAll(listOf(LessonGroupEntity(id, 0, "fizyka", code, null, null, "105", null, null, null)))
        }
        db.substitutionDao().upsertAll(listOf(SubstitutionEntity("e", monday.toEpochDay(), 3, "1D", null, "106", "Jan Kowalski", "za ostatnią lekcję", "Anna Lis")))
        val day = repo.observeLessons("o3", monday, monday).first()
        assertEquals(listOf(3, 7), day.filter(SubstitutionDisplay::takesPlace).map { it.number })
        assertEquals("Przeniesiona na 3. lekcję", day.last().substitution!!.roomOrInfo)
        assertEquals("dopisku nie ma w bazie (zakładka Zastępstwa, powiadomienia)", listOf("e"), db.substitutionDao().getForRange(monday.toEpochDay(), monday.toEpochDay()).map { it.id })
    }
}
