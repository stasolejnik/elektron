package pl.zse.bydgoszcz.elektron.presentation.transit

import pl.zse.bydgoszcz.elektron.testutil.clearAndAwait
import android.content.Context
import android.content.ContextWrapper
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.*
import okhttp3.OkHttpClient
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pl.zse.bydgoszcz.elektron.data.local.LessonEntity
import pl.zse.bydgoszcz.elektron.data.remote.sources.TimetableSource
import pl.zse.bydgoszcz.elektron.data.repository.*
import pl.zse.bydgoszcz.elektron.domain.model.*
import pl.zse.bydgoszcz.elektron.domain.util.AppClock
import pl.zse.bydgoszcz.elektron.testutil.FakeSettings
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import pl.zse.bydgoszcz.elektron.data.repository.BusearchProtoEncoder
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import okhttp3.Protocol
import okhttp3.Response
import okio.Buffer

/** Przejazdy: rano dojazd na pierwszą lekcję, ręczna zmiana kierunku, opóźnienia z tablic przystanków. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@OptIn(ExperimentalCoroutinesApi::class)
class TransitDirectionTest {
    /**
     * Jeden wątek główny, jak w aplikacji. Z UnconfinedTestDispatcher obserwator ustawień działał na wątku, który podał
     * nową wartość, i na wolnym CI przerywał wyszukiwanie zaczęte w tej samej chwili przez test ("zapytań: 0").
     */
    private val main = Executors.newSingleThreadExecutor().asCoroutineDispatcher()

    @Before fun setUp() { Dispatchers.setMain(main) }
    @After fun tearDown() { Dispatchers.resetMain(); main.close() }

    @Test fun morningSearchesToSchoolAndManualSwitchGoesBack() = runTest {
        val app = ApplicationProvider.getApplicationContext<Context>()
        val directory = File(app.cacheDir, "transit-direction-${System.nanoTime()}").apply { mkdirs() }
        val context = object : ContextWrapper(app) { override fun getCacheDir() = directory }
        val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val prefs = TransitPreferencesRepository(PreferenceDataStoreFactory.create(scope = ioScope, produceFile = { File(directory, "s.preferences_pb") }))
        val day = LocalDate.of(2026, 10, 26)
        val db = inMemoryDb()
        db.lessonDao().upsertAll(listOf(
            LessonEntity("o3|${day.toEpochDay()}|1", "o3", "1D", day.toEpochDay(), 1, 1, "08:00", "08:45", null),
            LessonEntity("o3|${day.toEpochDay()}|7", "o3", "1D", day.toEpochDay(), 1, 7, "13:45", "14:30", null)))
        val timetable = TimetableRepositoryImpl(object : TimetableSource {
            override suspend fun fetchSidebar() = error("offline")
            override suspend fun fetchTimetable(classId: String) = error("offline")
        }, db.schoolClassDao(), db.teacherDao(), db.roomDao(), db.lessonDao(), db.lessonGroupDao(), db.substitutionDao(), db)
        val settings = FakeSettings().apply { classIdFlow.value = "o3" }
        val home = TransitDestination("Dom", listOf("41"), 53.108, 18.045)
        val bodies = CopyOnWriteArrayList<JSONObject>()
        val boards = AtomicInteger()
        val client = OkHttpClient.Builder().addInterceptor(BusearchProtoEncoder.FromJson).addInterceptor { chain ->
            val request = chain.request()
            val json = when {
                request.url.encodedPath.endsWith("/stops") && request.url.encodedPath.contains("/departures") -> {
                    boards.incrementAndGet()
                    assertEquals("8", request.url.queryParameter("line"))
                    val dep = bodies.first().getLong("whenMs") + 5 * 60_000L
                    """{"departures":[{"line":"8","atMs":${dep + 3 * 60_000L},"delayMinutes":3,"source":"live"}]}"""
                }
                request.url.encodedPath.endsWith("/stops") ->
                    """{"stops":[{"id":41,"name":"Dom","lat":53.108,"lon":18.045},{"id":11,"name":"Szkoła","lat":53.1225,"lon":18.0264},{"id":24,"name":"Przy szkole","lat":53.12194,"lon":18.02764}]}"""
                request.url.host == "routing.openstreetmap.de" -> """{"code":"Ok","sources":[{"distance":0}],"destinations":[{"distance":0}],"durations":[[180]],"distances":[[250]]}"""
                else -> {
                    val buffer = Buffer(); request.body!!.writeTo(buffer)
                    val body = JSONObject(buffer.readUtf8()); bodies += body
                    val w = body.getLong("whenMs")
                    if (body.getJSONObject("from").optString("stopId") == "41")
                        """{"journeys":[{"arrivalMs":${w + 20 * 60_000L},"legs":[{"mode":"transit","line":"8","destination":"Rycerska","fromStop":{"id":41,"name":"Dom"},"toStop":{"id":11,"name":"Szkoła"},"departureMs":${w + 5 * 60_000L},"arrivalMs":${w + 17 * 60_000L}},{"mode":"walk","fromStop":{"id":11,"name":"Szkoła"},"toStop":{"id":null,"name":"Miejsce docelowe"},"departureMs":${w + 17 * 60_000L},"arrivalMs":${w + 20 * 60_000L}}]}]}"""
                    else """{"journeys":[{"legs":[{"mode":"transit","line":"6","destination":"Dom","fromStop":{"id":24,"name":"Przy szkole"},"toStop":{"id":41,"name":"Dom"},"departureMs":${w + 60_000L},"arrivalMs":${w + 600_000L}}]}]}"""
                }
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK").body(json.toResponseBody()).build()
        }.build()
        val catalog = TransitStopCatalog(context, client)
        // 7:00 - przed połową dnia lekcji (8:00-14:30), lekcja o 8:00.
        AppClock.simulate(day.atTime(7, 0))
        // Ustawienia przed utworzeniem ViewModelu: na wolnym CI zapis po utworzeniu bywał długo niewidoczny w jego stanie.
        prefs.select(home); prefs.setEnabled(true)
        val vm = withContext(main) { TransitViewModel(prefs, catalog, TransitJourneyRepository(client, catalog), TransitSchoolDay(settings, timetable), TransitLiveRepository(client)) }
        val owner = ViewModelStore().apply { put("transit", vm) }
        try {
            withContext(Dispatchers.IO) { withTimeout(20_000) { vm.settings.first { it.ready && it.preferences.destination?.key == home.key } } }
            val commute = withContext(Dispatchers.IO) { withTimeout(20_000) { vm.commute.first { it.target != null } } }
            assertEquals(TransitDirection.TO_SCHOOL, commute.direction)
            assertEquals(1, commute.target!!.lesson.number)
            val consumer = Any()
            withContext(main) { vm.startJourneySession(consumer, 3) }
            val result = vm.journeys.first { it != null && it.direction == TransitDirection.TO_SCHOOL }!!
            val sent = bodies.single()
            assertEquals("41", sent.getJSONObject("from").getString("stopId"))
            assertEquals(SchoolTransit.LATITUDE, sent.getJSONObject("to").getDouble("lat"), 1e-9)
            val trip = result.journeys.single()
            assertEquals(sent.getLong("whenMs") + 20 * 60_000L, trip.schoolArrivalMs)
            // Symulowany czas nie pyta o pojazdy na ulicy; po powrocie do czasu telefonu - pyta.
            assertEquals(0, boards.get())
            assertTrue(vm.live.value.isEmpty())

            // Ręcznie "Ze szkoły": zapytanie ze stanowiska przy szkole do Twojego przystanku.
            val before = withContext(main) {
                vm.setDirection(TransitDirection.FROM_SCHOOL)
                assertEquals(TransitDirection.FROM_SCHOOL, vm.commute.value.direction)
                bodies.size.also { vm.refreshJourneys(3) }
            }
            vm.journeys.first { it != null && it.direction == TransitDirection.FROM_SCHOOL && it.complete }
            // Ze szkoły - każde stanowisko do 1 km od szkoły osobno (zapytania równoległe, dowolna kolejność).
            assertEquals(setOf(11, 24), bodies.drop(before).map { it.getJSONObject("from").getInt("stopId") }.toSet())
            withContext(main) {
                vm.setDirection(TransitDirection.TO_SCHOOL)
                assertNull("powrót do automatycznego", vm.commute.value.let { if (it.direction == it.auto) null else it })
                vm.stopJourneySession(consumer)
            }
        } finally {
            AppClock.reset()
            withContext(main) { owner.clearAndAwait(vm) }; ioScope.cancel(); ioScope.coroutineContext[Job]!!.join()
            client.dispatcher.executorService.shutdown(); client.connectionPool.evictAll()
            db.close(); directory.deleteRecursively()
        }
    }

    @Test fun simulatedTimeChangeUpdatesDirectionWithoutOpeningTheTab() = runTest {
        val app = ApplicationProvider.getApplicationContext<Context>()
        val directory = File(app.cacheDir, "transit-sim-${System.nanoTime()}").apply { mkdirs() }
        val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val prefs = TransitPreferencesRepository(PreferenceDataStoreFactory.create(scope = ioScope, produceFile = { File(directory, "s.preferences_pb") }))
        val day = LocalDate.of(2026, 10, 26)
        val db = inMemoryDb()
        db.lessonDao().upsertAll(listOf(
            LessonEntity("o3|${day.toEpochDay()}|2", "o3", "1D", day.toEpochDay(), 1, 2, "08:55", "09:40", null),
            LessonEntity("o3|${day.toEpochDay()}|6", "o3", "1D", day.toEpochDay(), 1, 6, "12:45", "13:30", null)))
        val timetable = TimetableRepositoryImpl(object : TimetableSource {
            override suspend fun fetchSidebar() = error("offline")
            override suspend fun fetchTimetable(classId: String) = error("offline")
        }, db.schoolClassDao(), db.teacherDao(), db.roomDao(), db.lessonDao(), db.lessonGroupDao(), db.substitutionDao(), db)
        val settings = FakeSettings().apply { classIdFlow.value = "o3" }
        val client = OkHttpClient.Builder().addInterceptor(BusearchProtoEncoder.FromJson).addInterceptor { error("bez sieci") }.build()
        val catalog = TransitStopCatalog(object : ContextWrapper(app) { override fun getCacheDir() = directory }, client)
        // Aplikacja działa w prawdziwym czasie (inny dzień), dopiero potem tryb dewelopera zmienia czas.
        val vm = withContext(main) { TransitViewModel(prefs, catalog, TransitJourneyRepository(client, catalog), TransitSchoolDay(settings, timetable), null) }
        val owner = ViewModelStore().apply { put("transit", vm) }
        try {
            AppClock.simulate(day.atTime(7, 30))
            val morning = withContext(Dispatchers.IO) { withTimeout(10_000) { vm.commute.first { it.target?.lesson?.date == day } } }
            assertEquals(TransitDirection.TO_SCHOOL, morning.direction)
            assertEquals(2, morning.target!!.lesson.number)
            // Połowa dnia: 8:55-13:30 -> 11:12:30.
            AppClock.simulate(day.atTime(11, 20))
            // Kierunek przelicza się w tle; czekamy na nowy stan zamiast czytać go od razu (na wolnym CI bywał stary).
            val noon = withContext(Dispatchers.IO) { withTimeout(10_000) { vm.commute.first { it.direction == TransitDirection.FROM_SCHOOL } } }
            assertEquals(TransitDirection.FROM_SCHOOL, noon.direction)
        } finally {
            AppClock.reset()
            withContext(main) { owner.clearAndAwait(vm) }; ioScope.cancel(); ioScope.coroutineContext[Job]!!.join()
            db.close(); directory.deleteRecursively()
        }
    }

    @Test fun pagesWithoutMatchingRidesStopShortlyAfterTheLesson() = runTest {
        val app = ApplicationProvider.getApplicationContext<Context>()
        val directory = File(app.cacheDir, "transit-pages-${System.nanoTime()}").apply { mkdirs() }
        val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val prefs = TransitPreferencesRepository(PreferenceDataStoreFactory.create(scope = ioScope, produceFile = { File(directory, "s.preferences_pb") }))
        val day = LocalDate.of(2026, 10, 26)
        val db = inMemoryDb()
        db.lessonDao().upsertAll(listOf(LessonEntity("o3|${day.toEpochDay()}|1", "o3", "1D", day.toEpochDay(), 1, 1, "08:00", "08:45", null)))
        val timetable = TimetableRepositoryImpl(object : TimetableSource {
            override suspend fun fetchSidebar() = error("offline")
            override suspend fun fetchTimetable(classId: String) = error("offline")
        }, db.schoolClassDao(), db.teacherDao(), db.roomDao(), db.lessonDao(), db.lessonGroupDao(), db.substitutionDao(), db)
        val settings = FakeSettings().apply { classIdFlow.value = "o3" }
        val home = TransitDestination("Dom", listOf("41"), 53.108, 18.045)
        val plans = AtomicInteger()
        val client = OkHttpClient.Builder().addInterceptor(BusearchProtoEncoder.FromJson).addInterceptor { chain ->
            val request = chain.request()
            val json = if (request.url.encodedPath.endsWith("/stops"))
                """{"stops":[{"id":41,"name":"Dom","lat":53.108,"lon":18.045},{"id":77,"name":"Daleko","lat":53.2,"lon":18.2},{"id":11,"name":"Szkoła","lat":53.1225,"lon":18.0264}]}"""
            else {
                plans.incrementAndGet()
                val buffer = Buffer(); request.body!!.writeTo(buffer)
                val w = JSONObject(buffer.readUtf8()).getLong("whenMs")
                // Każda strona: kurs z innego przystanku (odrzucany) i następne okno za 20 min.
                """{"nextWhenMs":${w + 20 * 60_000L},"journeys":[{"arrivalMs":${w + 20 * 60_000L},"legs":[{"mode":"transit","line":"8","destination":"X","fromStop":{"id":77,"name":"Daleko"},"toStop":{"id":11,"name":"Szkoła"},"departureMs":${w + 60_000L},"arrivalMs":${w + 15 * 60_000L}}]}]}"""
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK").body(json.toResponseBody()).build()
        }.build()
        val catalog = TransitStopCatalog(object : ContextWrapper(app) { override fun getCacheDir() = directory }, client)
        AppClock.simulate(day.minusDays(2).atTime(20, 0))   // sobota wieczorem, lekcja w poniedziałek o 8:00
        // Ustawienia przed utworzeniem ViewModelu: na wolnym CI zapis po utworzeniu bywał długo niewidoczny w jego stanie.
        prefs.select(home); prefs.setEnabled(true)
        val vm = withContext(main) { TransitViewModel(prefs, catalog, TransitJourneyRepository(client, catalog), TransitSchoolDay(settings, timetable), null) }
        val owner = ViewModelStore().apply { put("transit", vm) }
        try {
            withContext(Dispatchers.IO) { withTimeout(20_000) { vm.settings.first { it.ready && it.preferences.destination?.key == home.key } } }
            withContext(Dispatchers.IO) { withTimeout(10_000) { vm.commute.first { it.target != null } } }
            withContext(main) { vm.setDirection(TransitDirection.TO_SCHOOL); vm.startJourneySession(Any(), 3) }
            withContext(Dispatchers.IO) { withTimeout(20_000) { vm.journeyLoading.first { !it } } }
            // Od 6:30 co 20 min do 8:30 (pół godziny po lekcji) - a nie 12 stron, godzinami do przodu.
            assertTrue("zapytań: ${plans.get()}", plans.get() in 1..7)
            assertNull(vm.journeyError.value)
            assertTrue(vm.journeys.value!!.journeys.isEmpty())
        } finally {
            AppClock.reset()
            withContext(main) { owner.clearAndAwait(vm) }; ioScope.cancel(); ioScope.coroutineContext[Job]!!.join()
            client.dispatcher.executorService.shutdown()
            db.close(); directory.deleteRecursively()
        }
    }

    @Test fun liveDelaysComeFromTheStopBoardForSoonDepartures() = runTest {
        val app = ApplicationProvider.getApplicationContext<Context>()
        val directory = File(app.cacheDir, "transit-live-${System.nanoTime()}").apply { mkdirs() }
        val context = object : ContextWrapper(app) { override fun getCacheDir() = directory }
        val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val prefs = TransitPreferencesRepository(PreferenceDataStoreFactory.create(scope = ioScope, produceFile = { File(directory, "s.preferences_pb") }))
        val goal = TransitDestination("Dom", listOf("41"), 53.108, 18.045)
        val departure = (System.currentTimeMillis() / 60_000L + 6) * 60_000L
        val client = OkHttpClient.Builder().addInterceptor(BusearchProtoEncoder.FromJson).addInterceptor { chain ->
            val request = chain.request()
            val json = when {
                request.url.encodedPath.contains("/departures") -> {
                    assertEquals("/v2/app/cities/bydgoszcz/stops/24/departures", request.url.encodedPath)
                    """{"departures":[{"line":"6","atMs":${departure + 2 * 60_000L},"delayMinutes":2,"source":"live"}]}"""
                }
                request.url.encodedPath.endsWith("/stops") -> """{"stops":[{"id":24,"name":"Przy szkole","lat":53.12194,"lon":18.02764}]}"""
                request.url.host == "routing.openstreetmap.de" -> """{"code":"Ok","sources":[{"distance":0}],"destinations":[{"distance":0}],"durations":[[180]],"distances":[[250]]}"""
                else -> """{"journeys":[{"legs":[{"mode":"transit","line":"6","destination":"Dom","fromStop":{"id":24,"name":"Przy szkole"},"toStop":{"id":41,"name":"Dom"},"departureMs":$departure,"arrivalMs":${departure + 600_000L}}]}]}"""
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK").body(json.toResponseBody()).build()
        }.build()
        val catalog = TransitStopCatalog(context, client)
        // Ustawienia przed utworzeniem ViewModelu: na wolnym CI zapis po utworzeniu bywał długo niewidoczny w jego stanie.
        prefs.select(goal); prefs.setEnabled(true)
        val vm = withContext(main) { TransitViewModel(prefs, catalog, TransitJourneyRepository(client, catalog), null, TransitLiveRepository(client)) }
        val owner = ViewModelStore().apply { put("transit", vm) }
        try {
            withContext(Dispatchers.IO) { withTimeout(20_000) { vm.settings.first { it.ready && it.preferences.destination?.key == goal.key } } }
            val consumer = Any()
            withContext(main) { vm.startJourneySession(consumer, 1) }
            val trip = withContext(Dispatchers.IO) { withTimeout(20_000) { vm.journeys.first { it?.journeys?.isNotEmpty() == true } } }!!.journeys.single()
            val live = withContext(Dispatchers.IO) { withTimeout(10_000) { vm.live.first { it.isNotEmpty() } } }
            assertEquals(LiveStatus(2, departure + 2 * 60_000L), live[trip.key])
            withContext(main) { vm.stopJourneySession(consumer) }
        } finally {
            withContext(main) { owner.clearAndAwait(vm) }; ioScope.cancel(); ioScope.coroutineContext[Job]!!.join()
            client.dispatcher.executorService.shutdown(); client.connectionPool.evictAll()
            directory.deleteRecursively()
        }
    }
}
