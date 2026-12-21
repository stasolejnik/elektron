package pl.zse.bydgoszcz.elektron.data.repository

import android.content.Context
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONObject
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pl.zse.bydgoszcz.elektron.domain.model.*
import pl.zse.bydgoszcz.elektron.domain.util.AppClock
import java.io.File
import java.time.LocalDateTime

/** Przejazdy do szkoły: prawdziwa odpowiedź planera (z Szarych Szeregów pod szkołę, 26.10.2026 od 7:00). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TransitToSchoolTest {
    private fun resource(name: String) = javaClass.classLoader!!.getResource("transit/$name")!!.readText()
    private val searchedAt = 1792994400000L
    private val platforms by lazy { TransitStopParser.platforms(resource("stops_to_school.json")).associateBy { it.stopIds.single() } }
    private val home by lazy { TransitStopParser.group(platforms.values.toList()).single { it.name == "Szarych Szeregów" } }

    @Test fun parsesRidesFromTheHomeStopWithArrivalAtSchool() {
        val trips = TransitJourneyParser.parseToSchool(JSONObject(resource("planner_to_school.json")), home, platforms, searchedAt, allowTransfers = true)
        // Kurs z innego przystanku (Wojska Polskiego) odrzucony; pozostałe z Szarych Szeregów.
        assertEquals(4, trips.size)
        assertTrue(trips.all { it.rides.first().fromId in home.stopIds })
        trips.forEach { trip ->
            val atSchool = trip.schoolArrivalMs!!
            assertTrue(atSchool >= trip.arrivalMs)
            assertEquals(((atSchool - trip.arrivalMs + 59_999) / 60_000).toInt(), trip.walkMinutes)
            assertTrue(SchoolTransit.distance(platforms[trip.rides.last().toId]!!.latitude, platforms[trip.rides.last().toId]!!.longitude) <= 1200)
        }
        val direct = TransitJourneyParser.parseToSchool(JSONObject(resource("planner_to_school.json")), home, platforms, searchedAt, allowTransfers = false)
        assertTrue(direct.isNotEmpty() && direct.all { it.transfers == 0 })
        val ranked = TransitJourneys.rankToSchool(trips, searchedAt)
        assertEquals(ranked.sortedBy { it.departureMs }, ranked)
        assertEquals(ranked.map { it.key }.distinct(), ranked.map { it.key })
    }

    @Test fun lessonDaysAheadKeepsRidesFoundForThatDay() {
        // Piątek wieczorem, dojazd na poniedziałek: szukanie od poniedziałku, a "teraz" to piątek (ponad 36 h wcześniej).
        val friday = searchedAt - 60 * 60 * 60_000L
        val parsed = TransitJourneyParser.parseToSchool(JSONObject(resource("planner_to_school.json")), home, platforms, friday,
            allowTransfers = true, searchFromMs = searchedAt)
        assertEquals(4, parsed.size)
        assertTrue(TransitJourneyParser.parseToSchool(JSONObject(resource("planner_to_school.json")), home, platforms, friday,
            allowTransfers = true).isEmpty())
    }

    @Test fun chosenSchoolStopEndsTheRideThereAndAddsTheWalk() {
        val stop = TransitDestination("Rondo Fordońskie", listOf("23"), 53.1213, 18.0322)
        val trips = TransitJourneyParser.parseToSchool(JSONObject(resource("planner_to_school.json")), home, platforms, searchedAt,
            allowTransfers = true, target = stop, targetWalkMinutes = 7)
        // Oba kursy linii 8 jadą przez Rondo Fordońskie - wysiadka tam, nie na końcu przejazdu.
        assertEquals(2, trips.size)
        trips.forEach { trip ->
            val ride = trip.rides.single()
            assertEquals("8", ride.line)
            assertEquals("23", ride.toId)
            assertEquals("Rondo Fordońskie", ride.toName)
            assertEquals(ride.arrivalMs + 7 * 60_000L, trip.schoolArrivalMs)
            assertEquals(7, trip.walkMinutes)
        }
    }

    @Test fun rideEndingNextToTheChosenStopCountsWithTheExtraWalk() {
        val end = platforms.getValue("24")
        // Wybrany przystanek ok. 100 m od stanowiska, na którym planer kończy przejazd.
        val stop = TransitDestination("Obok", listOf("9999"), end.latitude + 0.0009, end.longitude)
        val trips = TransitJourneyParser.parseToSchool(JSONObject(resource("planner_to_school.json")), home, platforms, searchedAt,
            allowTransfers = false, target = stop, targetWalkMinutes = 5)
        assertTrue(trips.isNotEmpty())
        trips.forEach { assertEquals(5 + SchoolTransit.walkMinutes(SchoolTransit.distanceBetween(end.latitude, end.longitude, stop.latitude, stop.longitude)), it.walkMinutes) }
        // Daleko od wybranego przystanku - odrzucone.
        val far = TransitDestination("Daleko", listOf("9998"), end.latitude + 0.02, end.longitude)
        assertTrue(TransitJourneyParser.parseToSchool(JSONObject(resource("planner_to_school.json")), home, platforms, searchedAt,
            allowTransfers = false, target = far).isEmpty())
    }

    @Test fun combinesBoardingAtTheSelectedStopAndNearbyWithoutDuplicateRides() = runBlocking {
        val now = LocalDateTime.of(2026, 12, 22, 6, 30)
        val start = now.atZone(AppClock.schoolZone).toInstant().toEpochMilli()
        fun stop(id: String, name: String, lat: Double, lon: Double) = JSONObject().put("id", id).put("name", name).put("lat", lat).put("lon", lon)
        val stops = JSONArray().put(stop("1", "Wybrany", 53.1300, 18.1200)).put(stop("2", "Sąsiedni", 53.1308, 18.1200))
            .put(stop("3", "Przy szkole", SchoolTransit.LATITUDE + 0.001, SchoolTransit.LONGITUDE))
        fun ride(id: String, name: String, line: String, departure: Long): JSONObject {
            val from = JSONObject().put("id", id).put("name", name)
            val to = JSONObject().put("id", "3").put("name", "Przy szkole")
            val leg = JSONObject().put("mode", "transit").put("line", line).put("destination", "Centrum").put("fromStop", from).put("toStop", to)
                .put("departureMs", departure).put("arrivalMs", departure + 25 * 60_000L)
                .put("intermediateStops", JSONArray().put(JSONObject().put("id", id).put("name", name).put("atMs", departure)))
            return JSONObject().put("departureMs", departure).put("arrivalMs", departure + 28 * 60_000L).put("legs", JSONArray().put(leg))
        }
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val catalog = request.url.encodedPath.endsWith("/stops")
            val json = if (catalog) JSONObject().put("stops", stops) else {
                val from = JSONObject(Buffer().also { request.body!!.writeTo(it) }.readUtf8()).getJSONObject("from")
                val option = ride("1", "Wybrany", "69", start + 17 * 60_000L)
                val options = JSONArray()
                val nearby = ride("2", "Sąsiedni", "5", start + 9 * 60_000L)
                if (from.has("lat")) options.put(nearby)
                else {
                    assertEquals("1", from.getString("stopId"))
                    options.put(option).put(nearby)
                }
                JSONObject().put("journeys", options)
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(BusearchProtoEncoder.encode(json, if (catalog) BusearchProto.STOPS else BusearchProto.JOURNEYS)
                    .toResponseBody(BusearchProto.CONTENT_TYPE.toMediaType())).build()
        }.build()
        AppClock.simulate(now)
        try {
            val context = object : ContextWrapper(ApplicationProvider.getApplicationContext<Context>()) {
                private val folder = File(baseContext.cacheDir, "nearby-${System.nanoTime()}").apply { mkdirs() }
                override fun getCacheDir() = folder
            }
            val result = TransitJourneyRepository(client, TransitStopCatalog(context, client))
                .findToSchool(TransitDestination("Wybrany", listOf("1"), 53.1300, 18.1200), start)
            assertEquals(listOf("5", "69"), result.journeys.map { it.rides.first().line })
            assertFalse(result.partialFailure)
        } finally { AppClock.reset() }
    }

    @Test fun findToSchoolAsksOncePerPageFromTheHomeStopToTheSchool() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Context>()
        val directory = File(app.cacheDir, "to-school-${System.nanoTime()}").apply { mkdirs() }
        val context = object : ContextWrapper(app) { override fun getCacheDir() = directory }
        var plans = 0
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            // Wersja binarna API (/v2/app) - nagrania w JSON zamienione na Protobuf.
            assertTrue(request.url.encodedPath.startsWith("/v2/app/cities/bydgoszcz/"))
            val json = if (request.url.encodedPath.endsWith("/stops")) resource("stops_to_school.json") else {
                plans++
                val buffer = Buffer(); request.body!!.writeTo(buffer)
                val body = JSONObject(buffer.readUtf8())
                assertTrue(body.getJSONObject("from").getString("stopId") in home.stopIds)
                assertEquals(SchoolTransit.LATITUDE, body.getJSONObject("to").getDouble("lat"), 1e-9)
                assertEquals(searchedAt, body.getLong("whenMs"))
                assertEquals(0, body.getInt("maxTransfers"))
                resource("planner_to_school.json")
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(BusearchProtoEncoder.encode(JSONObject(json), if (request.url.encodedPath.endsWith("/stops")) BusearchProto.STOPS else BusearchProto.JOURNEYS)
                    .toResponseBody(BusearchProto.CONTENT_TYPE.toMediaType())).build()
        }.build()
        AppClock.simulate(LocalDateTime.of(2026, 10, 26, 6, 50))
        try {
            val repository = TransitJourneyRepository(client, TransitStopCatalog(context, client))
            val result = repository.findToSchool(home, searchedAt)
            assertEquals(1, plans)
            assertEquals(TransitDirection.TO_SCHOOL, result.direction)
            assertEquals(home.key, result.destinationKey)
            assertNull(result.originKey)
            // Minutę po najwcześniejszym odjeździe z odpowiedzi (nie nextWhenMs planera, który przeskakuje kursy).
            assertEquals(1792994520000L, result.nextWhenMs)
            assertTrue(result.journeys.isNotEmpty() && result.journeys.all { it.transfers == 0 && it.schoolArrivalMs != null && !it.walkPending })
            // Zapis i odczyt z kierunkiem.
            val decoded = TransitResultCodec.decode(TransitResultCodec.encode(result))!!
            assertEquals(result, decoded)
            assertTrue(result.canReuse(home.key, result.fetchedAt + 60_000L, null, false, TransitDirection.TO_SCHOOL, searchedAt))
            assertFalse(result.canReuse(home.key, result.fetchedAt + 60_000L, null, false, TransitDirection.FROM_SCHOOL, null))
            assertFalse(result.canReuse(home.key, result.fetchedAt + 60_000L, null, false, TransitDirection.TO_SCHOOL, searchedAt + 12 * 60 * 60_000L))
        } finally { AppClock.reset() }
    }

    @Test fun liveBoardParsesDelaysAndSkipsBrokenEntries() {
        val board = TransitLiveRepository.parse("""{"departures":[
            {"line":"10","destination":"Zajezdnia","atMs":1792789529124,"delayMinutes":-1,"source":"live"},
            {"line":"10","destination":"Zajezdnia","atMs":1792791060000,"source":"timetable"},
            {"line":"","atMs":1},
            {"line":"5","destination":"Rycerska","atMs":1792789000000,"delayMinutes":2,"source":"live","arrivalOnly":true},
            {"line":"4","atMs":1792789410659,"source":"live"}]}""")
        assertEquals(listOf(LiveDeparture("10", 1792789529124, -1, true), LiveDeparture("10", 1792791060000, null, false),
            LiveDeparture("4", 1792789410659, null, true)), board)
    }
}
