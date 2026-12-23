package pl.zse.bydgoszcz.elektron.data.repository

import pl.zse.bydgoszcz.elektron.data.remote.sources.SubstitutionsPage
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pl.zse.bydgoszcz.elektron.data.local.AppDatabase
import pl.zse.bydgoszcz.elektron.data.remote.dto.SubstitutionDto
import pl.zse.bydgoszcz.elektron.data.remote.sources.SubstitutionsSource
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import pl.zse.bydgoszcz.elektron.data.local.LessonEntity
import pl.zse.bydgoszcz.elektron.data.local.LessonGroupEntity
import pl.zse.bydgoszcz.elektron.data.local.SchoolClassEntity
import pl.zse.bydgoszcz.elektron.data.local.TeacherEntity
import pl.zse.bydgoszcz.elektron.data.remote.parser.ZastepstwaParser
import pl.zse.bydgoszcz.elektron.domain.model.IncompleteSchoolDataException
import java.nio.charset.Charset
import org.jsoup.Jsoup

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SubstitutionsRepositoryImplTest {

    private class FakeSource(var items: List<SubstitutionDto> = emptyList()) : SubstitutionsSource {
        override suspend fun fetchSubstitutions() = items
    }

    private val fmt = DateTimeFormatter.ofPattern("dd.MM.yyyy")
    private val today = LocalDate.now()
    private lateinit var db: AppDatabase
    private val source = FakeSource()
    private lateinit var repo: SubstitutionsRepositoryImpl

    private fun dto(date: LocalDate, lesson: Int) =
        SubstitutionDto(date.format(fmt), "Y.Nauczyciel", lesson, "2D", null, "316", "X.Zastępca", null)

    @Before fun setUp() {
        db = inMemoryDb()
        repo = SubstitutionsRepositoryImpl(source, db.substitutionDao(), db)
    }

    @After fun tearDown() = db.close()

    @Test
    fun cancelledSubstitutionDisappearsAfterSync() = runTest {
        // Bug audytu #6: zastępstwo skasowane na stronie szkoły zostawało w aplikacji.
        source.items = listOf(dto(today.plusDays(1), 1), dto(today.plusDays(1), 2))
        repo.syncAll()
        source.items = listOf(dto(today.plusDays(1), 2))
        repo.syncAll()
        assertEquals(listOf(2), repo.getAllFrom(today).map { it.lessonNumber })
    }

    @Test
    fun pastSubstitutionsSurviveSync() = runTest {
        source.items = listOf(dto(today.minusDays(1), 3), dto(today.plusDays(1), 1))
        repo.syncAll()
        source.items = listOf(dto(today.plusDays(1), 1))
        repo.syncAll()
        assertTrue(repo.getAllFrom(today.minusDays(1)).any { it.date == today.minusDays(1) })
    }

    @Test
    fun emptyFetchDoesNotWipeData() = runTest {
        // Pusta odpowiedź (np. awaria strony) nie może skasować znanych zastępstw.
        source.items = listOf(dto(today.plusDays(1), 1))
        repo.syncAll()
        source.items = emptyList()
        repo.syncAll()
        assertEquals(1, repo.getAllFrom(today).size)
    }

    @Test
    fun todaySurvivesWhenSchoolPublishesTomorrow() = runTest {
        // Szkoła publikuje jutrzejsze zastępstwa w trakcie dzisiejszych lekcji (strona pokazuje
        // już tylko jutro) - dzisiejsze muszą zostać w planie.
        source.items = listOf(dto(today, 5))
        repo.syncAll()
        source.items = listOf(dto(today.plusDays(1), 1))
        repo.syncAll()
        assertEquals(listOf(today, today.plusDays(1)), repo.getAllFrom(today).map { it.date })
    }

    @Test
    fun dayWithAllSubstitutionsCancelledIsCleared() = runTest {
        // Strona z nagłówkiem dnia, ale bez wpisów - szkoła odwołała wszystkie zastępstwa.
        source.items = listOf(dto(today.plusDays(1), 1))
        repo.syncAll()
        val emptyDay = object : SubstitutionsSource {
            override suspend fun fetchSubstitutions() = emptyList<SubstitutionDto>()
            override suspend fun fetchPage() = SubstitutionsPage(setOf(today.plusDays(1).format(fmt)), emptyList())
        }
        SubstitutionsRepositoryImpl(emptyDay, db.substitutionDao(), db).syncAll()
        assertTrue(repo.getAllFrom(today).isEmpty())
    }

    private fun realPage(html: String): SubstitutionsPage {
        val doc = Jsoup.parse(html, "https://zastepstwa.zse.bydgoszcz.pl/")
        val parsed = ZastepstwaParser.parseDetailed(doc)
        return SubstitutionsPage(ZastepstwaParser.pageDates(doc),
            parsed.items, parsed.incompleteDates)
    }

    @Test
    fun unreadableEntryKeepsPreviouslySavedDay() = runTest {
        // Zapisana strona z 01.10.2026, potem ta sama strona z celowo uszkodzonym wpisem 1D
        // (nietypowy zapis klasy). Dawniej dzień był czyszczony, a wpis 1D znikał z aplikacji.
        // Data strony przesunięta na dziś - starsze niż 60 dni wpisy repozytorium sprząta.
        val html = javaClass.getResourceAsStream("/zastepstwa/2026-10-01.html")!!.use { it.readBytes().toString(Charset.forName("ISO-8859-2")) }
            .replace("01.10.2026", today.format(fmt))
        var page = realPage(html)
        val pageSource = object : SubstitutionsSource {
            override suspend fun fetchSubstitutions() = page.items
            override suspend fun fetchPage() = page
        }
        val repo = SubstitutionsRepositoryImpl(pageSource, db.substitutionDao(), db)
        val day = today
        repo.syncAll()
        assertEquals(32, repo.getAllFrom(day).count { it.date == day })

        page = realPage(html.replace("1 D(2) - Zajęcia Świetlicowe", "1Dg2 - Zajęcia Świetlicowe"))
        assertTrue(repo.syncAll().exceptionOrNull() is IncompleteSchoolDataException)
        val after = repo.getAllFrom(day).filter { it.date == day }
        assertEquals(32, after.size)
        assertTrue(after.any { it.classShortName == "1D" && it.lessonNumber == 7 })
    }

    @Test
    fun completeDayIsStillReplaced() = runTest {
        // Kontrola: przy komplecie wpisów dzień nadal jest zastępowany (odwołane znikają).
        val d = today.plusDays(1)
        source.items = listOf(dto(d, 1), dto(d, 2))
        repo.syncAll()
        val pageSource = object : SubstitutionsSource {
            override suspend fun fetchSubstitutions() = listOf(dto(d, 2))
            override suspend fun fetchPage() = SubstitutionsPage(setOf(d.format(fmt)), listOf(dto(d, 2)), incompleteDates = setOf(d.format(fmt)))
        }
        // Niekompletny dzień: nic nie kasujemy.
        SubstitutionsRepositoryImpl(pageSource, db.substitutionDao(), db).syncAll()
        assertEquals(listOf(1, 2), repo.getAllFrom(d).map { it.lessonNumber })
        // Kompletny: zastąpiony.
        source.items = listOf(dto(d, 2))
        repo.syncAll()
        assertEquals(listOf(2), repo.getAllFrom(d).map { it.lessonNumber })
    }

    @Test
    fun correctedEntryReplacesThePreviousOneEvenOnAnIncompleteDay() = runTest {
        val d = today.plusDays(1)
        source.items = listOf(dto(d, 1), dto(d, 4))
        repo.syncAll()
        // Szkoła zmienia salę w lekcji 4, a inny wiersz dnia jest nieczytelny (dzień niekompletny).
        val moved = dto(d, 4).copy(roomOrInfo = "214")
        val pageSource = object : SubstitutionsSource {
            override suspend fun fetchSubstitutions() = listOf(moved)
            override suspend fun fetchPage() = SubstitutionsPage(setOf(d.format(fmt)), listOf(moved), incompleteDates = setOf(d.format(fmt)))
        }
        SubstitutionsRepositoryImpl(pageSource, db.substitutionDao(), db).syncAll()
        val saved = repo.getAllFrom(d)
        assertEquals(listOf(1, 4), saved.map { it.lessonNumber })   // lekcja 1 (nieodczytana) zostaje
        assertEquals("214", saved.single { it.lessonNumber == 4 }.roomOrInfo)
    }

    @Test
    fun onlyDaysShownOnThePageAreReplaced() = runTest {
        // Strona pokazała pojutrze, potem wróciła do jutra - zastępstwa z pojutrza zostają (bez dowodu odwołania).
        source.items = listOf(dto(today.plusDays(2), 1))
        repo.syncAll()
        source.items = listOf(dto(today.plusDays(1), 1))
        repo.syncAll()
        assertEquals(listOf(today.plusDays(1), today.plusDays(2)), repo.getAllFrom(today).map { it.date })
        // Strona przechodzi na kolejny dzień - wcześniejsze zostają.
        source.items = listOf(dto(today.plusDays(3), 2))
        repo.syncAll()
        assertEquals(listOf(today.plusDays(1), today.plusDays(2), today.plusDays(3)), repo.getAllFrom(today).map { it.date })
        // Szkoła wraca do dzisiejszej strony (nagłe zastępstwo) - przyszłe dni zostają.
        source.items = listOf(dto(today, 5))
        repo.syncAll()
        assertEquals(listOf(today, today.plusDays(1), today.plusDays(2), today.plusDays(3)), repo.getAllFrom(today).map { it.date })
        // Nieodświeżona strona z minionym dniem też niczego nie usuwa.
        source.items = listOf(dto(today.minusDays(1), 4))
        repo.syncAll()
        assertEquals(listOf(today.minusDays(1), today, today.plusDays(1), today.plusDays(2), today.plusDays(3)), repo.getAllFrom(today.minusDays(1)).map { it.date })
    }

    @Test
    fun joinedLessonWithoutClassIsAssignedToTheTeachersGroupInTheStoredPlan() = runTest {
        // 9.10.2026: "Wychowanie fizyczne - Zajęcia Świetlicowe" - zajęcia łączone, bez klasy na stronie.
        val d = today.plusDays(1)
        val lessonId = "o3|${d.toEpochDay()}|3"
        db.teacherDao().upsertAll(listOf(
            TeacherEntity("Cz", "D.Czyżewski", "https://plan.zse.bydgoszcz.pl/plany/n9.html"),
            TeacherEntity("Ch", "M.Chabowski", "https://plan.zse.bydgoszcz.pl/plany/n1.html")))
        db.lessonDao().upsertAll(listOf(LessonEntity(
            lessonId, "o3", "1D 1D PBŚ", d.toEpochDay(), d.dayOfWeek.value, 3, "09:50", "10:35", null)))
        db.lessonGroupDao().upsertAll(listOf(
            LessonGroupEntity(lessonId, 0, "wf-1/2", "Ch", null, null, "sg", null, null, null),
            LessonGroupEntity(lessonId, 1, "wf-2/2", "Cz", null, null, "sg", null, null, null)))
        val joined = SubstitutionDto(d.format(fmt), "Dariusz Czyżewski", 3, "", null, "Zajęcia Świetlicowe", null, null, subject = "Wychowanie fizyczne")
        val pageSource = object : SubstitutionsSource {
            override suspend fun fetchSubstitutions() = emptyList<SubstitutionDto>()
            override suspend fun fetchPage() = SubstitutionsPage(setOf(d.format(fmt)), emptyList(), classless = listOf(joined))
        }
        assertTrue(SubstitutionsRepositoryImpl(pageSource, db.substitutionDao(), db).syncAll().isSuccess)
        val saved = repo.getAllFrom(d).single()
        assertEquals("1D", saved.classShortName)
        assertEquals(2, saved.groupNumber)
        assertEquals(3, saved.lessonNumber)
        assertEquals("Zajęcia Świetlicowe", saved.roomOrInfo)
        assertEquals("Dariusz Czyżewski", saved.originalTeacher)
    }

    @Test
    fun joinedLessonIsKeptWhenThePlanIsMissing() = runTest {
        // Plan wyczyszczony (np. reset danych, plan jeszcze się nie pobrał): zapisany wcześniej wpis
        // zajęć łączonych zostaje, zamiast zniknąć i wrócić później jako "nowe" zastępstwo.
        val d = today.plusDays(1)
        val saved = SubstitutionDto(d.format(fmt), "Dariusz Czyżewski", 3, "1D", 2, "Zajęcia Świetlicowe", null, null)
        source.items = listOf(saved)
        assertTrue(repo.syncAll().isSuccess)
        val joined = saved.copy(classShortName = "", groupNumber = null, subject = "Wychowanie fizyczne")
        val pageSource = object : SubstitutionsSource {
            override suspend fun fetchSubstitutions() = emptyList<SubstitutionDto>()
            override suspend fun fetchPage() = SubstitutionsPage(setOf(d.format(fmt)), emptyList(), classless = listOf(joined))
        }
        assertTrue(SubstitutionsRepositoryImpl(pageSource, db.substitutionDao(), db).syncAll().isSuccess)
        assertEquals(listOf("1D"), repo.getAllFrom(d).map { it.classShortName })
    }

    /** Plan klasy 2D z jedną lekcją w każdym z [days]. */
    private suspend fun savePlan(vararg days: LocalDate) {
        db.teacherDao().upsertAll(listOf(TeacherEntity("SN", "S.Nowak", "https://plan.zse.bydgoszcz.pl/plany/n999.html")))
        db.lessonDao().upsertAll(days.map { LessonEntity("o3|${it.toEpochDay()}|1", "o3", "2D", it.toEpochDay(), it.dayOfWeek.value,
            1, "08:00", "08:45", null) })
    }

    /** Zapisane zastępstwo 2D, a potem strona szkoły już bez niego - z samym wpisem bez klasy w tym dniu. */
    private suspend fun classesAfterCancellation(d: LocalDate): List<String> {
        source.items = listOf(dto(d, 3))
        repo.syncAll().getOrThrow()
        val joined = SubstitutionDto(d.format(fmt), "Sławomira Nowak", 4, "", null, "Zajęcia Świetlicowe", null, null)
        val page = object : SubstitutionsSource {
            override suspend fun fetchSubstitutions() = emptyList<SubstitutionDto>()
            override suspend fun fetchPage() = SubstitutionsPage(setOf(d.format(fmt)), emptyList(), classless = listOf(joined))
        }
        SubstitutionsRepositoryImpl(page, db.substitutionDao(), db).syncAll().getOrThrow()
        return repo.getAllFrom(d).map { it.classShortName }.sorted()
    }

    @Test fun cancelledSubstitutionDisappearsAlsoFromADayWithoutLessons() = runTest {
        // Klasa nie ma lekcji w piątek: dzień wyglądał jak dzień bez zapisanego planu i odwołane zastępstwo zostawało na stałe.
        val friday = today.plusWeeks(1).with(DayOfWeek.FRIDAY)
        savePlan(friday.minusDays(4), friday.minusDays(1))
        assertEquals(listOf(""), classesAfterCancellation(friday))
        // Wolny poniedziałek przy planie zapisanym także tydzień wcześniej.
        val monday = friday.plusDays(3)
        savePlan(monday.plusDays(1))
        assertEquals(listOf(""), classesAfterCancellation(monday))
    }

    @Test fun dayWithoutSavedPlanKeepsKnownSubstitutions() = runTest {
        val monday = today.plusWeeks(2).with(DayOfWeek.MONDAY)
        // Plan tylko na poprzedni tydzień.
        savePlan(monday.minusDays(7), monday.minusDays(3))
        assertEquals(listOf("", "2D"), classesAfterCancellation(monday))
        // Nowy plan obowiązuje dopiero od środy, a wcześniejszych tygodni nie ma w telefonie.
        val later = monday.plusWeeks(3)
        savePlan(later.plusDays(2), later.plusDays(3))
        assertEquals(listOf("", "2D"), classesAfterCancellation(later))
    }

    @Test
    fun unassignedJoinedLessonIsStoredWithoutClass() = runTest {
        // Zajęcia łączone, których nie da się przypisać żadnej klasie: zapisane bez klasy (zakładka
        // Zastępstwa pokazuje je osobno), z przedmiotem podanym przez szkołę.
        val d = today.plusDays(1)
        val joined = SubstitutionDto(d.format(fmt), "Sławomira Nowak", 4, "", null, "Zajęcia Świetlicowe", null, null,
            subject = "Wychowanie fizyczne")
        val pageSource = object : SubstitutionsSource {
            override suspend fun fetchSubstitutions() = emptyList<SubstitutionDto>()
            override suspend fun fetchPage() = SubstitutionsPage(setOf(d.format(fmt)), emptyList(), classless = listOf(joined))
        }
        assertTrue(SubstitutionsRepositoryImpl(pageSource, db.substitutionDao(), db).syncAll().isSuccess)
        val stored = repo.getAllFrom(d).single()
        assertEquals("", stored.classShortName)
        assertEquals("Wychowanie fizyczne", stored.originalSubject)
    }

    @Test
    fun classNamedInTheNotesGetsItsOwnMarkedCopy() = runTest {
        // "4A- uczniowe przychodzą do szkoły na 10.45" (strona szkoły, 9.10.2026): wpis bez klasy, klasa w uwagach.
        val d = today.plusDays(1)
        db.schoolClassDao().upsertAll(listOf(
            SchoolClassEntity("o17", "4A 4A Ivy", "4A", "https://plan.zse.bydgoszcz.pl/plany/o17.html"),
            SchoolClassEntity("o3", "1D 1D PBŚ", "1D", "https://plan.zse.bydgoszcz.pl/plany/o3.html")))
        // Zapisany plan 1D nie ma tego dnia lekcji 2 - uwagi o 1D nie mogą jej dotyczyć; planu 4A na telefonie nie ma.
        db.lessonDao().upsertAll(listOf(LessonEntity(
            "o3|${d.toEpochDay()}|5", "o3", "1D 1D PBŚ", d.toEpochDay(), d.dayOfWeek.value, 5, "11:40", "12:25", null)))
        val joined = SubstitutionDto(d.format(fmt), "Anna Nowak", 2, "", null, "Zajęcia Świetlicowe", null,
            "4A- uczniowie przychodzą do szkoły na 10.45; 1D bez zmian", subject = "Wychowanie fizyczne")
        val pageSource = object : SubstitutionsSource {
            override suspend fun fetchSubstitutions() = emptyList<SubstitutionDto>()
            override suspend fun fetchPage() = SubstitutionsPage(setOf(d.format(fmt)), emptyList(), classless = listOf(joined))
        }
        assertTrue(SubstitutionsRepositoryImpl(pageSource, db.substitutionDao(), db).syncAll().isSuccess)
        val stored = repo.getAllFrom(d)
        assertEquals(setOf("", "4A"), stored.map { it.classShortName }.toSet())
        val copy = stored.single { it.classShortName == "4A" }
        assertTrue(copy.fromNotes)
        assertNull(copy.groupNumber)
        assertEquals("Wychowanie fizyczne", copy.originalSubject)
        assertFalse(stored.single { it.classShortName == "" }.fromNotes)
    }

    private fun watchWrites(table: String) {
        val sql = db.openHelper.writableDatabase
        sql.execSQL("CREATE TABLE IF NOT EXISTS audit_writes (value INTEGER)")
        for (operation in listOf("INSERT", "UPDATE", "DELETE")) {
            sql.execSQL("CREATE TRIGGER audit_${table}_$operation AFTER $operation ON $table BEGIN INSERT INTO audit_writes VALUES (1); END")
        }
    }

    @Test fun identicalSyncDoesNotRewriteTables() = runTest {
        source.items = listOf(dto(today, 1))
        assertTrue(repo.syncAll().isSuccess)
        watchWrites("substitutions")
        assertTrue(repo.syncAll().isSuccess)
        db.openHelper.writableDatabase.query("SELECT COUNT(*) FROM audit_writes").use {
            assertTrue(it.moveToFirst())
            assertEquals(0, it.getInt(0))
        }
    }

    @Test fun failedTeacherDownloadKeepsPreviouslyAssignedGroup() = runTest {
        val d = today.plusDays(1)
        val saved = dto(d, 3).copy(originalTeacher = "Jan Kowalski", groupNumber = 2)
        source.items = listOf(saved, saved.copy(lessonNumber = 4))
        repo.syncAll().getOrThrow()
        db.teacherDao().upsertAll(listOf(TeacherEntity("JK", "J.Kowalski", "https://plan.zse.bydgoszcz.pl/plany/n999.html")))
        db.lessonDao().upsertAll(listOf(LessonEntity("lesson", "o3", "2D", d.toEpochDay(),
            d.dayOfWeek.value, 3, "09:50", "10:35", null)))
        val joined = saved.copy(classShortName = "", groupNumber = null, subject = "Wychowanie fizyczne")
        val page = object : SubstitutionsSource {
            override suspend fun fetchSubstitutions() = emptyList<SubstitutionDto>()
            override suspend fun fetchPage() = SubstitutionsPage(setOf(d.format(fmt)), emptyList(), classless = listOf(joined))
        }
        val attempted = java.util.concurrent.atomic.AtomicBoolean()
        val client = okhttp3.OkHttpClient.Builder().addInterceptor {
            attempted.set(true)
            throw java.io.IOException("Brak sieci")
        }.build()
        val schedules = SchoolSchedulesRepository(androidx.test.core.app.ApplicationProvider.getApplicationContext(), client)
        SubstitutionsRepositoryImpl(page, db.substitutionDao(), db, schedules).syncAll().getOrThrow()
        assertTrue(attempted.get())
        assertEquals(listOf("2D" to 2), repo.getAllFrom(d).map { it.classShortName to it.groupNumber })
    }

    @Test fun withdrawalsOnlyFromFullyReplacedDaysAndOnlyOnce() = runTest {
        val d = today.plusDays(1)
        source.items = listOf(dto(today, 1), dto(d, 1), dto(d.plusDays(1), 1))
        repo.syncAll().getOrThrow()
        val page = object : SubstitutionsSource {
            override suspend fun fetchSubstitutions() = emptyList<SubstitutionDto>()
            override suspend fun fetchPage() = SubstitutionsPage(setOf(today.format(fmt), d.format(fmt)),
                emptyList(), incompleteDates = setOf(today.format(fmt)))
        }
        val sync = SubstitutionsRepositoryImpl(page, db.substitutionDao(), db)
        val previous = mutableListOf<LocalDate>()
        repeat(2) {
            val result = sync.syncAll()
            previous += sync.pendingWithdrawals().map { it.date }
            sync.acknowledgeWithdrawals()
            assertTrue(result.exceptionOrNull() is IncompleteSchoolDataException)
        }
        assertEquals(listOf(d), previous)
        assertEquals(listOf(today, d.plusDays(1)), repo.getAllFrom(today).map { it.date })
    }
}
