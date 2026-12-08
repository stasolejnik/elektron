package pl.zse.bydgoszcz.elektron.presentation.schoolplans

import android.content.Context
import android.content.ContextWrapper
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import java.net.UnknownHostException
import java.time.LocalDate
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Wolne sale: wynik od razu z zapisanych planów sal, a sprawdzenie zmian (zapytanie warunkowe) w tle. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FreeRoomsLoadingTest {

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

    private object NoSubstitutions : SubstitutionsRepository {
        override suspend fun syncAll(): Result<Unit> = Result.success(Unit)
        override fun observeForDay(day: LocalDate): Flow<List<Substitution>> = flowOf(emptyList())
        override fun observeFrom(day: LocalDate): Flow<List<Substitution>> = flowOf(emptyList())
        override suspend fun getForClassAndDay(classShortName: String, day: LocalDate): List<Substitution> = emptyList()
        override suspend fun getAllFrom(day: LocalDate): List<Substitution> = emptyList()
        override suspend fun upsertOne(sub: Substitution) {}
    }

    private val app = ApplicationProvider.getApplicationContext<Context>()
    private val directory = File(app.cacheDir, "free-rooms-${System.nanoTime()}").apply { mkdirs() }
    private val context = object : ContextWrapper(app) { override fun getCacheDir() = directory }
    private val pages = listOf("s9", "s65").associateWith { id ->
        javaClass.getResourceAsStream("/plany/$id.html")!!.use { String(it.readBytes(), Charsets.UTF_8) }
    }

    /** Nagłówki If-None-Match kolejnych zapytań. */
    private val conditional = CopyOnWriteArrayList<String?>()
    /** Wstrzymuje odpowiedzi serwera: sprawdzenie w tle jeszcze trwa. */
    @Volatile private var gate = CountDownLatch(0)
    @Volatile private var serverError = false

    /** Serwer szkoły: ETag "v1", zapytanie z tym ETag - 304 bez treści. */
    /** Lista planów: bez daty eksportu (null) albo brak sieci ([listUnreachable]). */
    @Volatile private var listUnreachable = false
    private val listRequests = AtomicInteger()

    private val client = OkHttpClient.Builder().addInterceptor { chain ->
        if (chain.request().url.encodedPath.endsWith("lista.html")) {
            listRequests.incrementAndGet()
            if (listUnreachable) throw UnknownHostException("plan.zse.bydgoszcz.pl")
            return@addInterceptor Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body("".toResponseBody(null)).build()
        }
        gate.await(10, TimeUnit.SECONDS)
        val tag = chain.request().header("If-None-Match")
        conditional += tag
        val id = chain.request().url.pathSegments.last().removeSuffix(".html")
        val builder = Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).header("ETag", "\"v1\"")
        when {
            serverError -> builder.code(503).message("Unavailable").body("".toResponseBody(null)).build()
            tag == "\"v1\"" -> builder.code(304).message("Not Modified").body("".toResponseBody(null)).build()
            else -> builder.code(200).message("OK").body(pages.getValue(id).toResponseBody("text/html; charset=utf-8".toMediaType())).build()
        }
    }.build()

    /** ViewModele czyszczone po teście, żeby ich korutyny nie wracały na Main w następnym. */
    private val store = ViewModelStore()

    @Before fun setUp() { Dispatchers.setMain(UnconfinedTestDispatcher()) }

    @After fun tearDown() {
        store.clear()
        Dispatchers.resetMain()
        directory.deleteRecursively()
    }

    /** Plany obu sal zapisane trzy dni temu (starsze niż doba, więc wolne sale je sprawdzą). */
    private fun storedPlans(): Long = runBlocking {
        val repository = SchoolSchedulesRepository(context, client)
        repository.get("s9"); repository.get("s65")
        val old = System.currentTimeMillis() - 3 * 24 * 60 * 60 * 1000L
        File(directory, "schedules").listFiles { f -> f.name.endsWith(".html") }!!.forEach { it.setLastModified(old) }
        conditional.clear()
        old
    }

    private fun viewModel() = SchoolPlansViewModel(Rooms, SchoolSchedulesRepository(context, client), NoSubstitutions)
        .also { store.put("vm", it) }

    @Test fun storedRoomPlansGiveTheResultAtOnceAndTheServerOnlyConfirmsThem() = runBlocking {
        val old = storedPlans()
        gate = CountDownLatch(1)
        val vm = viewModel()
        vm.loadFree()
        // Serwer jeszcze nie odpowiedział, a wynik już jest - z zapisanych planów, bez paska postępu.
        val shown = withTimeout(5_000) { vm.free.first { it.result != null } }
        assertTrue(shown.refreshing)
        assertNull(shown.progress)
        assertTrue(shown.fetchedAt!! < old + 60_000)
        gate.countDown()
        val checked = withTimeout(10_000) { vm.free.first { !it.refreshing } }
        // Oba plany potwierdzone odpowiedzią 304 (bez pobierania stron), data pobrania odświeżona.
        assertEquals(listOf("\"v1\"", "\"v1\""), conditional.toList())
        assertTrue(checked.fetchedAt!! > old + 60_000)
        assertFalse(checked.offline)
        assertEquals(shown.result, checked.result)
    }

    @Test fun whenTheCheckFailsTheStoredResultStaysAndIsMarkedOffline() = runBlocking {
        storedPlans()
        serverError = true
        val vm = viewModel()
        vm.loadFree()
        val state = withTimeout(10_000) { vm.free.first { it.result != null && !it.refreshing } }
        assertTrue(state.offline)
        assertNull(state.error)
        assertEquals(2, conditional.size)
    }

    @Test fun withoutStoredPlansTheProgressIsShownAndPlansAreDownloaded() = runBlocking {
        val vm = viewModel()
        vm.loadFree()
        val state = withTimeout(10_000) { vm.free.first { it.result != null } }
        assertFalse(state.refreshing)
        assertNull(state.progress)
        assertEquals(listOf<String?>(null, null), conditional.toList())
    }

    /** Brak sieci już przy zapytaniu o listę planów: zostaje wynik z zapisu, bez zapytań o sale. */
    @Test fun noNetworkAtTheListKeepsStoredPlansWithoutRoomRequests() = runBlocking {
        storedPlans()
        listUnreachable = true
        val vm = viewModel()
        vm.loadFree()
        val state = withTimeout(10_000) { vm.free.first { it.result != null && !it.refreshing } }
        assertTrue(state.offline)
        assertEquals(1, listRequests.get())
        assertTrue(conditional.isEmpty())
    }
}
