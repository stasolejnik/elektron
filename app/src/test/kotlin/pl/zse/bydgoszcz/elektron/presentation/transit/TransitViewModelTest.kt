package pl.zse.bydgoszcz.elektron.presentation.transit

import pl.zse.bydgoszcz.elektron.testutil.clearAndAwait
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.mutableStateOf
import android.content.Context
import android.content.ContextWrapper
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.test.*
import okhttp3.OkHttpClient
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pl.zse.bydgoszcz.elektron.data.repository.*
import pl.zse.bydgoszcz.elektron.domain.model.*
import java.io.File
import pl.zse.bydgoszcz.elektron.data.repository.BusearchProtoEncoder
import pl.zse.bydgoszcz.elektron.data.repository.TransitJourneyRepository
import pl.zse.bydgoszcz.elektron.domain.model.SchoolTransit
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import java.io.IOException
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.Protocol
import okhttp3.Response
import okio.Buffer
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.flow

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@OptIn(ExperimentalCoroutinesApi::class)
class TransitViewModelTest {
    /**
     * Przebieg zapytań w teście paginacji - w komunikacie błędu. Dawniej rzadko 4 zapytania zamiast 3: zapis
     * dojść (osobny odczyt i zapis listy) nadpisywał dociągniętą w międzyczasie stronę - teraz atomowo (update).
     */
    private val DEBUG = Collections.synchronizedList(mutableListOf<String>())
    /**
     * Wstawia gotowy wynik do ViewModelu. Obserwator ustawień biegnie na wątku IO (Main to Unconfined)
     * i po zmianie celu zeruje wynik, więc mógłby nadpisać ten wstawiony już po powrocie z
     * settings.first { ... }. Wstawiamy ponownie, aż wynik przetrwa chwilę.
     */
    private suspend fun preset(vm: TransitViewModel, result: TransitJourneyRepository.Result) {
        repeat(50) {
            vm.journeys.value = result
            withContext(Dispatchers.IO) { Thread.sleep(50) }
            if (vm.journeys.value === result) return
        }
        fail("obserwator ustawień wciąż zeruje wynik")
    }
    @Test fun settingsReadFailureDoesNotCrashTheObserverOrStartNetworkWork() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = object : DataStore<Preferences> {
            override val data = flow<Preferences> { throw IOException("Dysk") }
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences = throw IOException("Dysk")
        }
        val client = OkHttpClient.Builder().addInterceptor(BusearchProtoEncoder.FromJson).addInterceptor { throw AssertionError("No request without readable settings") }.build()
        val catalog = TransitStopCatalog(context, client)
        val vm = TransitViewModel(TransitPreferencesRepository(store), catalog, TransitJourneyRepository(client, catalog))
        val owner = ViewModelStore().apply { put("transit", vm) }
        try {
            val state = vm.settings.first { it.ready }
            assertTrue(state.failed)
            assertFalse(state.preferences.visible)
            var orderSaved: Boolean? = null
            vm.setNavigationOrder(NavigationOrder.DEFAULT.reversed()) { orderSaved = it }
            assertEquals(false, orderSaved)
            assertNotNull(vm.navigationError.value)
            vm.loadJourneys()
            assertFalse(vm.journeyLoading.value)
        } finally {
            owner.clearAndAwait(vm); client.dispatcher.executorService.shutdown(); Dispatchers.resetMain()
        }
    }
    @Test fun changingGoalClearsOldResultsAndErrorsAndMapSearchIsNotTruncated() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val app = ApplicationProvider.getApplicationContext<Context>()
        val directory = File(app.cacheDir, "transit-vm-${System.nanoTime()}").apply { mkdirs() }
        val context = object : ContextWrapper(app) { override fun getCacheDir() = directory }
        val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val prefs = TransitPreferencesRepository(PreferenceDataStoreFactory.create(scope = ioScope, produceFile = { File(directory, "settings.preferences_pb") }))
        val client = OkHttpClient.Builder().addInterceptor(BusearchProtoEncoder.FromJson).addInterceptor { throw AssertionError("Fresh cached results must not call the network") }.build()
        val catalog = TransitStopCatalog(context, client)
        val vm = TransitViewModel(prefs, catalog, TransitJourneyRepository(client, catalog))
        val owner = ViewModelStore().apply { put("transit", vm) }
        try {
            val goal = TransitDestination("Cel", listOf("26"), 53.1236, 18.007)
            prefs.select(goal); prefs.setEnabled(true)
            vm.settings.first { it.ready && it.preferences.visible }
            val now = System.currentTimeMillis()
            vm.journeys.value = TransitJourneyRepository.Result(goal.key, listOf(TransitJourney(listOf(
                TransitRide("6", "Bielawy", "24", "Start", "26", "Cel", now + 600_000L, now + 900_000L)), 3, 150.0)), now)
            prefs.setShowOnDashboard(true)
            prefs.setEnabled(false)
            vm.settings.first { !it.preferences.visible && it.preferences.showOnDashboard }
            assertNotNull(vm.journeys.value) // hiding the tab preserves the dashboard session/cache
            vm.journeyError.value = "Poprzedni błąd"
            vm.loadJourneys()
            assertNull(vm.journeyError.value)
            assertFalse(vm.journeyLoading.value)
            val origin = goal.copy(name = "Start", stopIds = listOf("24"))
            prefs.selectOrigin(origin)
            vm.settings.first { it.preferences.preferredOrigin?.key == origin.key }
            // Obserwator ustawień łączy je z kierunkiem (combine) - czyści wynik chwilę po zmianie ustawień.
            withContext(Dispatchers.IO) { withTimeout(10_000) { vm.journeys.first { it == null } } }
            assertNull(vm.journeyError.value)
            val next = goal.copy(name = "Nowy cel", stopIds = listOf("27"))
            prefs.select(next)
            vm.settings.first { it.preferences.destination?.key == next.key }
            withContext(Dispatchers.IO) { withTimeout(10_000) { vm.journeys.first { it == null } } }
            assertNull(vm.journeyError.value)
            vm.stops.value = List(150) { goal.copy(name = "Przystanek Łąkowa $it", stopIds = listOf("$it")) }
            vm.query.value = "lakowa"
            assertEquals(150, vm.matchingStops.first { it.size == 150 }.size)
            assertEquals(80, vm.results.first { it.size == 80 }.size)
            val school = SchoolTransit
            val near = goal.copy(name = "Near", stopIds = listOf("1"), latitude = school.LATITUDE + 0.0001, longitude = school.LONGITUDE)
            val middle = near.copy(name = "Middle", stopIds = listOf("2"), latitude = school.LATITUDE + 0.001)
            val far = near.copy(name = "Far", stopIds = listOf("3"), latitude = school.LATITUDE + 0.002)
            vm.query.value = ""
            vm.stops.value = listOf(far, near, middle)
            assertEquals(listOf("1", "2", "3"), vm.originStops.first { it.size == 3 }.map { it.key })
            vm.query.value = "far"
            assertEquals("3", vm.originStops.first { it.size == 1 }.single().key)
            prefs.setAllowTransfers(true)
            vm.settings.first { it.preferences.allowTransfers }
            assertNull(vm.journeys.value)
            prefs.setEnabled(false)
            vm.settings.first { !it.preferences.visible }
            assertFalse(vm.journeyLoading.value)
        } finally {
            owner.clearAndAwait(vm); ioScope.cancel(); ioScope.coroutineContext[Job]!!.join()
            client.dispatcher.executorService.shutdown(); client.connectionPool.evictAll()
            Dispatchers.resetMain(); directory.deleteRecursively()
        }
    }
    @Test fun loadingMoreKeepsEarlierResultsAndDropsDuplicateVariants() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val app = ApplicationProvider.getApplicationContext<Context>()
        val directory = File(app.cacheDir, "transit-more-${System.nanoTime()}").apply { mkdirs() }
        val context = object : ContextWrapper(app) { override fun getCacheDir() = directory }
        val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val prefs = TransitPreferencesRepository(PreferenceDataStoreFactory.create(scope = ioScope, produceFile = { File(directory, "settings.preferences_pb") }))
        val now = System.currentTimeMillis()
        val cursor = now + 900_000L
        val goal = TransitDestination("Cel", listOf("26"), 53.1236, 18.007)
        val client = OkHttpClient.Builder().addInterceptor(BusearchProtoEncoder.FromJson).addInterceptor { chain ->
            val request = chain.request()
            val json = when {
                request.url.encodedPath.endsWith("/stops") -> """{"stops":[{"id":24,"name":"Start","lat":53.12194,"lon":18.02764}]}"""
                request.url.host == "routing.openstreetmap.de" -> """{"code":"Ok","sources":[{"distance":0}],"destinations":[{"distance":0}],"durations":[[192]],"distances":[[240.2]]}"""
                else -> {
                    val buffer = Buffer(); request.body!!.writeTo(buffer)
                    assertEquals(cursor, org.json.JSONObject(buffer.readUtf8()).getLong("whenMs"))
                    fun leg(depart: Long) = """{"legs":[{"mode":"transit","line":"6","destination":"Bielawy","fromStop":{"id":24,"name":"Start"},"toStop":{"id":26,"name":"Cel"},"departureMs":$depart,"arrivalMs":${depart + 300_000L}}]}"""
                    """{"journeys":[${leg(now + 600_000L)},${leg(cursor + 60_000L)},${leg(cursor + 60_000L)}]}"""
                }
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(json.toResponseBody()).build()
        }.build()
        val catalog = TransitStopCatalog(context, client)
        val vm = TransitViewModel(prefs, catalog, TransitJourneyRepository(client, catalog))
        val owner = ViewModelStore().apply { put("transit", vm) }
        try {
            prefs.select(goal); prefs.setEnabled(true)
            vm.settings.first { it.preferences.visible }
            val first = TransitJourney(listOf(TransitRide("6", "Bielawy", "24", "Start", "26", "Cel", now + 600_000L, now + 900_000L)), 4, 240.2)
            preset(vm, TransitJourneyRepository.Result(goal.key, listOf(first), now, nextWhenMs = cursor))
            vm.loadJourneys(more = true)
            val merged = vm.journeys.first { it?.journeys?.size == 2 }!!
            assertTrue(merged.journeys.any { it.key == first.key })
            assertEquals(2, merged.journeys.map { it.key }.distinct().size)
            vm.moreLoading.first { !it }
            assertNull(vm.journeyError.value)
        } finally {
            owner.clearAndAwait(vm); ioScope.cancel(); ioScope.coroutineContext[Job]!!.join()
            client.dispatcher.executorService.shutdown(); client.connectionPool.evictAll()
            Dispatchers.resetMain(); directory.deleteRecursively()
        }
    }
    @Test fun settingsObserverDoesNotCancelWorkAlreadyStartedForTheNewSelection() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val app = ApplicationProvider.getApplicationContext<Context>()
        val directory = File(app.cacheDir, "transit-settings-race-${System.nanoTime()}").apply { mkdirs() }
        val context = object : ContextWrapper(app) { override fun getCacheDir() = directory }
        val data = MutableStateFlow(emptyPreferences())
        val store = object : DataStore<Preferences> {
            override val data = data
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
                val updated = transform(data.value)
                data.value = updated
                return updated
            }
        }
        val prefs = TransitPreferencesRepository(store)
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val requests = AtomicInteger()
        val client = OkHttpClient.Builder().addInterceptor(BusearchProtoEncoder.FromJson).addInterceptor { chain ->
            val body = if (chain.request().url.encodedPath.endsWith("/stops")) """{"stops":[{"id":24,"name":"Start","lat":53.12194,"lon":18.02764}]}""" else {
                requests.incrementAndGet(); started.countDown()
                check(release.await(5, TimeUnit.SECONDS))
                """{"journeys":[]}"""
            }
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK").body(body.toResponseBody()).build()
        }.build()
        val catalog = TransitStopCatalog(context, client)
        val vm = TransitViewModel(prefs, catalog, TransitJourneyRepository(client, catalog))
        val owner = ViewModelStore().apply { put("transit", vm) }
        // Simulate the screen observing settings before the queued ViewModel observer.
        val screen = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.settings.collect { if (it.preferences.visible) vm.loadJourneys() }
        }
        try {
            runCurrent()
            val goal = TransitDestination("Cel", listOf("26"), 53.1236, 18.007)
            prefs.select(goal); prefs.setEnabled(true)
            runCurrent()
            withContext(Dispatchers.IO) { assertTrue(started.await(5, TimeUnit.SECONDS)) }
            assertTrue(vm.journeyLoading.value)
            release.countDown()
            assertEquals(goal.key, vm.journeys.first { it != null }!!.destinationKey)
            assertEquals(1, requests.get())
        } finally {
            release.countDown(); screen.cancel(); owner.clearAndAwait(vm)
            client.dispatcher.executorService.shutdown(); client.connectionPool.evictAll()
            Dispatchers.resetMain(); directory.deleteRecursively()
        }
    }

    @Test fun oneRideServerPagesFillThreeInitiallyAndThreeMorePerClick() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val app = ApplicationProvider.getApplicationContext<Context>()
        val directory = File(app.cacheDir, "transit-batches-${System.nanoTime()}").apply { mkdirs() }
        val context = object : ContextWrapper(app) { override fun getCacheDir() = directory }
        val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val prefs = TransitPreferencesRepository(PreferenceDataStoreFactory.create(scope = ioScope, produceFile = { File(directory, "settings.preferences_pb") }))
        val goal = TransitDestination("Cel", listOf("26"), 53.1236, 18.007)
        val plans = AtomicInteger()
        val firstStarted = CountDownLatch(1)
        val releaseFirst = CountDownLatch(1)
        val nextPageStarted = CountDownLatch(1)
        val releaseNextPage = CountDownLatch(1)
        val client = OkHttpClient.Builder().addInterceptor(BusearchProtoEncoder.FromJson).addInterceptor { chain ->
            val request = chain.request()
            val json = when {
                request.url.encodedPath.endsWith("/stops") -> """{"stops":[{"id":24,"name":"Start","lat":53.12194,"lon":18.02764}]}"""
                request.url.host == "routing.openstreetmap.de" -> """{"code":"Ok","sources":[{"distance":0}],"destinations":[{"distance":0}],"durations":[[480]],"distances":[[600]]}"""
                else -> {
                    val n = plans.incrementAndGet()
                    DEBUG += "req$n @${System.nanoTime() / 1_000_000 % 100000} whenMs=${run { val b = okio.Buffer(); request.body!!.writeTo(b); org.json.JSONObject(b.readUtf8()).optLong("whenMs") }}"
                    if (n == 1) {
                        firstStarted.countDown()
                        check(releaseFirst.await(10, TimeUnit.SECONDS))
                        DEBUG += "req1 released canceled=${chain.call().isCanceled()}"
                    }
                    if (n == 7) {
                        nextPageStarted.countDown()
                        check(releaseNextPage.await(10, TimeUnit.SECONDS))
                    }
                    val buffer = Buffer(); request.body!!.writeTo(buffer)
                    val body = org.json.JSONObject(buffer.readUtf8())
                    // Stop ID queries also retain imminent rides that school-coordinate
                    // walking queries would hide before the student can reach the platform.
                    assertEquals(24, body.getJSONObject("from").getInt("stopId"))
                    val whenMs = body.getLong("whenMs")
                    """{"nextWhenMs":${whenMs + 300_000L},"journeys":[{"legs":[{"mode":"transit","line":"6","destination":"Cel","fromStop":{"id":24,"name":"Start"},"toStop":{"id":26,"name":"Cel"},"departureMs":${whenMs + 1_800_000L},"arrivalMs":${whenMs + 1_980_000L}}]}]}"""
                }
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK").body(json.toResponseBody()).build()
        }.build()
        val catalog = TransitStopCatalog(context, client)
        val vm = TransitViewModel(prefs, catalog, TransitJourneyRepository(client, catalog))
        val owner = ViewModelStore().apply { put("transit", vm) }
        try {
            prefs.select(goal); prefs.setEnabled(true)
            vm.settings.first { it.ready && it.preferences.visible && it.preferences.destination?.key == goal.key }
            // The home card can begin a one-ride request immediately before the full tab
            // asks for three; the same active batch must expand instead of ignoring it.
            vm.loadJourneys(minimumCount = 1)
            withContext(Dispatchers.IO) { assertTrue(firstStarted.await(10, TimeUnit.SECONDS)) }
            vm.loadJourneys(minimumCount = 3)
            releaseFirst.countDown()
            vm.journeyLoading.first { !it }
            assertEquals(DEBUG.toString(), 3, vm.journeys.value!!.journeys.size)
            assertEquals(DEBUG.toString(), 3, plans.get())
            // Dojście szacowane od razu (bez planera tras pieszych) - wynik kompletny.
            vm.journeys.first { result -> result != null && result.complete && result.journeys.none { it.walkPending } }
            val consumer = Any()
            vm.startJourneySession(consumer, 3)
            repeat(5) { vm.refreshJourneys(3) }
            assertEquals(3, plans.get())
            // preset: dociąganie dojścia mogło nadpisać wstawiony wynik świeżym fetchedAt (wyścig w teście).
            preset(vm, vm.journeys.value!!.copy(fetchedAt = System.currentTimeMillis() - TransitJourneyRepository.Result.REUSE_MS - 1_000L))
            vm.refreshJourneys(3)
            vm.journeyLoading.first { !it }
            assertEquals(3, vm.journeys.value!!.journeys.size)
            assertEquals(6, plans.get())
            // Żądanie od razu po odświeżeniu nie może zniknąć w kończącym się zadaniu.
            vm.loadJourneys(more = true, minimumCount = 6)
            withContext(Dispatchers.IO) { assertTrue(DEBUG.toString(), nextPageStarted.await(10, TimeUnit.SECONDS)) }
            assertTrue("Kolejna strona wciąż czeka na odpowiedź", vm.moreLoading.value)
            releaseNextPage.countDown()
            vm.moreLoading.first { !it }
            assertEquals(DEBUG.toString(), 6, vm.journeys.value!!.journeys.size)
            vm.stopJourneySession(consumer)
            assertEquals(9, plans.get())
            assertEquals(6, vm.journeys.value!!.journeys.map { it.key }.distinct().size)
        } finally {
            releaseFirst.countDown(); releaseNextPage.countDown()
            owner.clearAndAwait(vm); ioScope.cancel(); ioScope.coroutineContext[Job]!!.join()
            client.dispatcher.executorService.shutdown(); client.connectionPool.evictAll()
            Dispatchers.resetMain(); directory.deleteRecursively()
        }
    }

    @Test fun automaticRefreshNeedsVisibleConsumerAndBacksOffAfterFailureButManualRetryIsImmediate() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val app = ApplicationProvider.getApplicationContext<Context>()
        val directory = File(app.cacheDir, "transit-auto-${System.nanoTime()}").apply { mkdirs() }
        val context = object : ContextWrapper(app) { override fun getCacheDir() = directory }
        val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val prefs = TransitPreferencesRepository(PreferenceDataStoreFactory.create(scope = ioScope, produceFile = { File(directory, "settings.preferences_pb") }))
        val plans = AtomicInteger()
        val client = OkHttpClient.Builder().addInterceptor(BusearchProtoEncoder.FromJson).addInterceptor { chain ->
            val request = chain.request()
            if (!request.url.encodedPath.endsWith("/stops")) { plans.incrementAndGet(); throw IOException("Offline") }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body("""{"stops":[{"id":24,"name":"Start","lat":53.12194,"lon":18.02764}]}""".toResponseBody()).build()
        }.build()
        val catalog = TransitStopCatalog(context, client)
        val vm = TransitViewModel(prefs, catalog, TransitJourneyRepository(client, catalog))
        val owner = ViewModelStore().apply { put("transit", vm) }
        val consumer = Any()
        try {
            prefs.select(TransitDestination("Cel", listOf("26"), 53.1236, 18.007)); prefs.setEnabled(true)
            vm.settings.first { it.preferences.visible }
            vm.refreshJourneys(3)
            assertEquals(0, plans.get())
            vm.startJourneySession(consumer, 3)
            vm.journeyLoading.first { !it }
            assertEquals(1, plans.get()); assertNotNull(vm.journeyError.value)
            repeat(5) { vm.refreshJourneys(3) }
            assertEquals(1, plans.get())
            vm.loadJourneys(force = true, minimumCount = 3)
            vm.journeyLoading.first { !it }
            assertEquals(2, plans.get())
            prefs.select(TransitDestination("Nowy cel", listOf("27"), 53.1236, 18.007))
            vm.settings.first { it.preferences.destination?.key == "27" }
            vm.refreshJourneys(3)
            vm.journeyLoading.first { !it }
            assertEquals(3, plans.get())
            vm.stopJourneySession(consumer)
            vm.refreshJourneys(3)
            assertEquals(3, plans.get())
        } finally {
            owner.clearAndAwait(vm); ioScope.cancel(); ioScope.coroutineContext[Job]!!.join()
            client.dispatcher.executorService.shutdown(); client.connectionPool.evictAll()
            Dispatchers.resetMain(); directory.deleteRecursively()
        }
    }

    /**
     * Okno pojazdu: otwarte, zanim BUSearch zaczął śledzić kurs, samo pokazuje pozycję, gdy śledzenie ruszy. Po utracie
     * sieci zostaje ostatnia pozycja, ale z informacją (dawniej wyglądała na bieżącą), a po powrocie sieci informacja znika.
     */
    @Test fun vehicleWindowWaitsForTrackingAndTellsWhenThePositionIsOld() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val app = ApplicationProvider.getApplicationContext<Context>()
        val directory = File(app.cacheDir, "transit-vehicle-${System.nanoTime()}").apply { mkdirs() }
        val context = object : ContextWrapper(app) { override fun getCacheDir() = directory }
        val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val prefs = TransitPreferencesRepository(PreferenceDataStoreFactory.create(scope = ioScope, produceFile = { File(directory, "settings.preferences_pb") }))
        val departure = System.currentTimeMillis() + 10 * 60_000L
        val tracked = java.util.concurrent.atomic.AtomicBoolean(false)
        val online = java.util.concurrent.atomic.AtomicBoolean(true)
        val client = OkHttpClient.Builder().addInterceptor(BusearchProtoEncoder.FromJson).addInterceptor { chain ->
            val path = chain.request().url.encodedPath
            val body = when {
                !online.get() -> throw IOException("Offline")
                path.endsWith("/departures") -> if (tracked.get()) """{"departures":[{"line":"6","atMs":$departure,"source":"live","delayMinutes":0,"vehicleId":"ISKA1"}]}""" else """{"departures":[]}"""
                path.endsWith("/vehicles/ISKA1") -> """{"vehicle":{"vehicleId":"ISKA1","line":"6","type":"TRAM","lat":53.12,"lon":18.02,"positionSource":"board"}}"""
                else -> throw IOException("Brak w teście: $path")
            }
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK").body(body.toResponseBody()).build()
        }.build()
        val catalog = TransitStopCatalog(context, client)
        val vm = TransitViewModel(prefs, catalog, TransitJourneyRepository(client, catalog), liveRepository = TransitLiveRepository(client))
        val owner = ViewModelStore().apply { put("transit", vm) }
        val consumer = Any()
        /** Zapytania idą na wątkach IO, odświeżanie na zegarze testu: popychamy oba, aż stan się zgodzi. */
        suspend fun until(what: String, stepMs: Long, check: (TransitViewModel.VehicleView?) -> Boolean) {
            repeat(200) {
                if (check(vm.vehicle.value)) return
                advanceTimeBy(stepMs); runCurrent()
                withContext(Dispatchers.IO) { Thread.sleep(10) }
            }
            fail("$what: ${vm.vehicle.value}")
        }
        try {
            prefs.select(TransitDestination("Cel", listOf("26"), 53.1236, 18.007)); prefs.setEnabled(true)
            vm.settings.first { it.preferences.visible }
            val trip = TransitJourney(listOf(TransitRide("6", "Bielawy", "24", "Start", "26", "Cel", departure, departure + 300_000)), 2, 100.0)
            val result = TransitJourneyRepository.Result("26", listOf(trip), System.currentTimeMillis())
            preset(vm, result)
            vm.startJourneySession(consumer, 1)
            vm.openVehicle(trip)
            assertNull(vm.vehicle.value!!.vehicleId)
            tracked.set(true)
            until("pozycja po rozpoczęciu śledzenia", 5_000) { vm.journeys.value = vm.journeys.value ?: result; it?.track != null }
            assertEquals("ISKA1", vm.vehicle.value!!.vehicleId); assertFalse(vm.vehicle.value!!.failed)
            online.set(false)
            until("informacja o starej pozycji", 1_000) { it?.failed == true }
            assertNotNull(vm.vehicle.value!!.track)
            online.set(true)
            until("nowa pozycja", 1_000) { it?.failed == false }
        } finally {
            vm.stopJourneySession(consumer); vm.closeVehicle()
            owner.clearAndAwait(vm); ioScope.cancel(); ioScope.coroutineContext[Job]!!.join()
            client.dispatcher.executorService.shutdown(); client.connectionPool.evictAll()
            Dispatchers.resetMain(); directory.deleteRecursively()
        }
    }

    @Test fun transferWriteDoesNotDisableOtherControlsAndFastChangesAreNotDropped() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val context = ApplicationProvider.getApplicationContext<Context>()
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        val data = MutableStateFlow<Preferences>(emptyPreferences())
        var writes = 0
        val store = object : DataStore<Preferences> {
            override val data = data
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
                writes++; started.complete(Unit); gate.await()
                return transform(data.value).also { data.value = it }
            }
        }
        val client = OkHttpClient.Builder().addInterceptor(BusearchProtoEncoder.FromJson).addInterceptor { throw AssertionError("Preferences must not request journeys") }.build()
        val catalog = TransitStopCatalog(context, client)
        val vm = TransitViewModel(TransitPreferencesRepository(store), catalog, TransitJourneyRepository(client, catalog))
        val owner = ViewModelStore().apply { put("transit", vm) }
        try {
            vm.settings.first { it.ready }
            vm.setAllowTransfers(true); started.await()
            assertFalse(vm.saving.value)
            vm.setAllowTransfers(false); vm.setShowOnDashboard(true)
            gate.complete(Unit)
            val saved = vm.settings.first { it.preferences.showOnDashboard }
            assertFalse(saved.preferences.allowTransfers)
            assertFalse(saved.preferences.visible)
            assertFalse(vm.saving.value)
            assertEquals(3, writes)
        } finally { gate.complete(Unit); owner.clearAndAwait(vm); client.dispatcher.executorService.shutdown(); Dispatchers.resetMain() }
    }


    @Test fun liveUpdatesWaitForScrollToStopAndSkipIntermediateResults() = runTest {
        val scrolling = mutableStateOf(false)
        val departures = mutableStateOf(listOf(1, 2, 3))
        val displayed = mutableListOf<List<Int>>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            idleListUpdates({ scrolling.value }) { departures.value }.collect { displayed.add(it) }
        }
        scrolling.value = true
        Snapshot.sendApplyNotifications()
        departures.value = listOf(2, 1, 3)
        Snapshot.sendApplyNotifications()
        departures.value = listOf(2, 3, 4)
        Snapshot.sendApplyNotifications()
        runCurrent()
        assertEquals(listOf(listOf(1, 2, 3)), displayed)
        scrolling.value = false
        Snapshot.sendApplyNotifications()
        runCurrent()
        assertEquals(listOf(listOf(1, 2, 3), listOf(2, 3, 4)), displayed)
    }

    @Test fun stoppingTheLastLiveSessionCancelsItsHttpRequest() = runBlocking {
        val started = CompletableDeferred<okhttp3.Call>()
        val gate = CountDownLatch(1)
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            started.complete(chain.call())
            gate.await(10, TimeUnit.SECONDS)
            throw IOException("offline")
        }.build()
        val now = System.currentTimeMillis()
        val ride = TransitRide("1", "Cel", "24", "Start", "26", "Cel", now + 600_000, now + 900_000)
        val trip = TransitJourney(listOf(ride), 2, 100.0)
        val result = TransitJourneyRepository.Result("26", listOf(trip), now)
        val tracker = TransitLiveTracker(TransitLiveRepository(client), this,
            { result to TransitPreferences() }, MutableStateFlow(listOf(trip.key)))
        try {
            tracker.start()
            val call = withTimeout(5_000) { started.await() }
            tracker.stop()
            assertTrue(call.isCanceled())
        } finally {
            tracker.stop()
            gate.countDown()
        }
    }
}
