package pl.zse.bydgoszcz.elektron.presentation.schoolplans

import android.content.Context
import android.content.ContextWrapper
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pl.zse.bydgoszcz.elektron.data.remote.sources.zse.SchoolEndpoints
import pl.zse.bydgoszcz.elektron.data.repository.SchoolSchedulesRepository
import pl.zse.bydgoszcz.elektron.domain.model.Lesson
import pl.zse.bydgoszcz.elektron.domain.model.SchoolClass
import pl.zse.bydgoszcz.elektron.domain.model.SchoolRoom
import pl.zse.bydgoszcz.elektron.domain.model.Substitution
import pl.zse.bydgoszcz.elektron.domain.model.Teacher
import pl.zse.bydgoszcz.elektron.domain.repository.SubstitutionsRepository
import pl.zse.bydgoszcz.elektron.domain.repository.TimetableRepository
import pl.zse.bydgoszcz.elektron.domain.util.AppClock
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.Executors

/** Wolne sale w ViewModelu: zastępstwo na późniejszej lekcji i wybór lekcji po północy (raport 02.12.2026, B4 i B5). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FreeRoomsChoiceTest {

    private object Rooms : TimetableRepository {
        override suspend fun syncSidebar(): Result<Unit> = Result.success(Unit)
        override suspend fun syncTimetable(classId: String, anchorDate: LocalDate): Result<Unit> = Result.success(Unit)
        override fun observeClasses(): Flow<List<SchoolClass>> = flowOf(emptyList())
        override fun observeTeachers(): Flow<List<Teacher>> = flowOf(emptyList())
        override fun observeRooms(): Flow<List<SchoolRoom>> = flowOf(
            listOf("s9" to "108", "s65" to "301").map { (id, name) -> SchoolRoom(id, name, SchoolEndpoints.Timetable.roomPlan(id)) })
        override fun observeLessons(classId: String, from: LocalDate, to: LocalDate): Flow<List<Lesson>> = flowOf(emptyList())
        override fun observeAllLessons(from: LocalDate, to: LocalDate): Flow<List<Lesson>> = flowOf(emptyList())
        override suspend fun getLessonsOnce(classId: String, from: LocalDate, to: LocalDate): List<Lesson> = emptyList()
        override suspend fun enrichWithTeacherNames(lessons: List<Lesson>): List<Lesson> = lessons
        override suspend fun hasLessons(classId: String, from: LocalDate, to: LocalDate): Boolean = false
    }

    private open class Subs(list: List<Substitution>) : SubstitutionsRepository {
        val saved = MutableStateFlow(list)
        override suspend fun syncAll(): Result<Unit> = Result.success(Unit)
        override fun observeForDay(day: LocalDate): Flow<List<Substitution>> = saved.map { list -> list.filter { it.date == day } }
        override fun observeFrom(day: LocalDate): Flow<List<Substitution>> = saved
        override suspend fun getForClassAndDay(classShortName: String, day: LocalDate): List<Substitution> = emptyList()
        override suspend fun getAllFrom(day: LocalDate): List<Substitution> = saved.value
        override suspend fun upsertOne(sub: Substitution) {}
    }

    /** [next] zapisuje się zaraz po pierwszym odczycie dnia [day]: ten odczyt jeszcze go nie widzi, następny już tak. */
    private class SavedMeanwhile(private val day: LocalDate, private val next: List<Substitution>) : Subs(emptyList()) {
        override fun observeForDay(day: LocalDate): Flow<List<Substitution>> = flow {
            val read = saved.value
            if (day == this@SavedMeanwhile.day) saved.value = next
            emit(read.filter { it.date == day })
            emitAll(super.observeForDay(day))
        }
    }

    private val app = ApplicationProvider.getApplicationContext<Context>()
    private val directory = File(app.cacheDir, "free-choice-${System.nanoTime()}").apply { mkdirs() }
    private val context = object : ContextWrapper(app) { override fun getCacheDir() = directory }
    private val pages = listOf("s9", "s65").associateWith { id ->
        javaClass.getResourceAsStream("/plany/$id.html")!!.use { String(it.readBytes(), Charsets.UTF_8) }
    }
    private val client = OkHttpClient.Builder().addInterceptor { chain ->
        val id = chain.request().url.pathSegments.last().removeSuffix(".html")
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
            .body(pages.getValue(id).toResponseBody("text/html; charset=utf-8".toMediaType())).build()
    }.build()
    private val store = ViewModelStore()

    /** Jeden wątek jak w aplikacji: zadania idą po kolei, także wznowione po odczycie planów. */
    private val main = Executors.newSingleThreadExecutor().asCoroutineDispatcher()

    @Before fun setUp() { Dispatchers.setMain(main) }
    @After fun tearDown() {
        runBlocking(main) { store.clear() }
        Dispatchers.resetMain(); main.close(); AppClock.reset(); directory.deleteRecursively()
    }

    private suspend fun open(repo: SchoolSchedulesRepository, subs: SubstitutionsRepository) = withContext(main) {
        SchoolPlansViewModel(Rooms, repo, subs).also { store.put("vm", it); it.loadFree() }
    }

    /**
     * Sala 108 wolna według planu na lekcjach n i n+1, ale zastępstwo przenosi zajęcia do 108 na lekcji n+1:
     * wolne sale dla lekcji n piszą "wolna do n. lekcji".
     */
    @Test fun substitutionOnALaterLessonEndsTheFreeRun() = runBlocking {
        val repo = SchoolSchedulesRepository(context, client)
        val plan = repo.get("s9").schedule
        val (day, n) = (1..5).flatMap { d -> (1..9).map { d to it } }
            .first { (d, k) -> !plan.busy(d, k) && !plan.busy(d, k + 1) && plan.bells.containsKey(k + 1) }
        // Najbliższy taki dzień tygodnia (wolne sale pokazują 5 najbliższych dni nauki).
        val date = generateSequence(LocalDate.now()) { it.plusDays(1) }.first { it.dayOfWeek.value == day }
        val sub = Substitution("x", date, n + 1, "2A", null, "108", "Nauczyciel A", null, "Nauczyciel B")
        val vm = open(repo, Subs(listOf(sub)))
        withTimeout(10_000) { vm.free.first { it.result != null && !it.refreshing } }
        withContext(main) { vm.selectDay(date); vm.selectNumber(n) }
        val result = withTimeout(10_000) { vm.free.first { it.date == date && it.number == n && it.result != null } }.result!!
        val room = result.free.first { it.label == "108" }
        assertEquals("sala 108 zajęta przez zastępstwo na lekcji ${n + 1}", n, room.freeThrough)
    }

    /** Zastępstwo pobrane przy otwartej liście: sala, do której przeniesiono zajęcia, przestaje być wolna bez ponownego wyboru. */
    @Test fun substitutionDownloadedMeanwhileTakesTheRoomOffTheList() = runBlocking {
        val repo = SchoolSchedulesRepository(context, client)
        val plan = repo.get("s9").schedule
        val (day, n) = (1..5).flatMap { d -> (1..9).map { d to it } }.first { (d, k) -> !plan.busy(d, k) && plan.bells.containsKey(k) }
        val date = generateSequence(LocalDate.now()) { it.plusDays(1) }.first { it.dayOfWeek.value == day }
        val subs = Subs(emptyList())
        val vm = open(repo, subs)
        withTimeout(10_000) { vm.free.first { it.result != null && !it.refreshing } }
        withContext(main) { vm.selectDay(date); vm.selectNumber(n) }
        withTimeout(10_000) { vm.free.first { s -> s.date == date && s.number == n && s.result?.free?.any { it.label == "108" } == true } }
        subs.saved.value = listOf(Substitution("x", date, n, "2A", null, "108", "Nauczyciel A", null, "Nauczyciel B"))
        val after = withTimeout(10_000) { vm.free.first { s -> s.result?.free?.none { it.label == "108" } == true } }
        assertEquals(n, after.number)
    }

    /** Zastępstwo zapisane w chwili wybierania dnia: lista nie może pozostać przy stanie sprzed zapisu. */
    @Test fun substitutionSavedWhileChoosingTheDayIsNotMissed() = runBlocking {
        val monday = LocalDate.of(2027, 1, 11)
        AppClock.simulate(LocalDateTime.of(monday, LocalTime.of(8, 20)))
        val repo = SchoolSchedulesRepository(context, client)
        // Po wybraniu dnia lista pokazuje pierwszą lekcję - sala wolna na niej w innym dniu niż dzisiejszy.
        val (room, day) = listOf("s9" to "108", "s65" to "301").flatMap { r -> (2..5).map { r to it } }
            .first { (r, d) -> !repo.get(r.first).schedule.busy(d, 1) }.let { (r, d) -> r.second to d }
        val date = monday.plusDays(day - 1L)
        val subs = SavedMeanwhile(date, listOf(Substitution("x", date, 1, "2A", null, room, "Nauczyciel A", null, "Nauczyciel B")))
        val vm = open(repo, subs)
        withTimeout(10_000) { vm.free.first { it.result != null && !it.refreshing } }
        withContext(main) { vm.selectDay(date) }
        val after = withTimeout(5_000) { vm.free.first { s -> s.date == date && s.result?.free?.none { it.label == room } == true } }
        assertEquals(1, after.number)
    }

    /** Aplikacja otwarta przez noc: rano wolne sale wybierają bieżącą lekcję, a nie wczorajszą. */
    @Test fun selectedLessonResetsAfterMidnight() = runBlocking {
        val wednesday = generateSequence(LocalDate.now()) { it.plusDays(1) }.first { it.dayOfWeek.value == 3 }
        AppClock.simulate(LocalDateTime.of(wednesday, LocalTime.of(18, 0)))
        val vm = open(SchoolSchedulesRepository(context, client), Subs(emptyList()))
        val evening = withTimeout(10_000) { vm.free.first { it.result != null && !it.refreshing } }
        val last = evening.bells.keys.max()
        withContext(main) { vm.selectNumber(last) }
        withTimeout(5_000) { vm.free.first { it.number == last && it.result != null } }
        // Następny dzień, 08:20 - trwa jedna z pierwszych lekcji.
        AppClock.simulate(LocalDateTime.of(wednesday.plusDays(1), LocalTime.of(8, 20)))
        withContext(main) { vm.loadFree() }
        val morning = withTimeout(10_000) { vm.free.first { it.date == wednesday.plusDays(1) && it.result != null && !it.refreshing } }
        assertEquals(SchoolPlansViewModel.defaultNumber(wednesday.plusDays(1), morning.bells), morning.number)
    }
}
