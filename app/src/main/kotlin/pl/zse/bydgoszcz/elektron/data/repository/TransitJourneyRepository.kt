package pl.zse.bydgoszcz.elektron.data.repository

import pl.zse.bydgoszcz.elektron.domain.util.AppClock

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import pl.zse.bydgoszcz.elektron.domain.model.*
import java.io.IOException
import pl.zse.bydgoszcz.elektron.domain.util.runCatchingCancellable
import javax.inject.Inject
import javax.inject.Singleton
import android.content.Context
import android.util.AtomicFile
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlin.math.abs
import kotlinx.coroutines.coroutineScope

@Singleton
class TransitJourneyRepository internal constructor(private val client: OkHttpClient, private val catalog: TransitStopCatalog,
    private val walking: TransitWalkingRepository, private val cacheFile: File?) {
    @Inject constructor(client: OkHttpClient, catalog: TransitStopCatalog, walking: TransitWalkingRepository,
        @ApplicationContext context: Context) :
        this(client, catalog, walking, File(context.cacheDir, "transit_last_result.json"))
    internal constructor(client: OkHttpClient, catalog: TransitStopCatalog) : this(client, catalog, TransitWalkingRepository(client), null)
    data class Result(val destinationKey: String, val journeys: List<TransitJourney>, val fetchedAt: Long, val originKey: String? = null, val nextWhenMs: Long? = null, val allowTransfers: Boolean = false, val boardingStops: List<TransitDestination> = emptyList(), val platformCursors: Map<String, Long>? = null, val partialFailure: Boolean = false,
        /** false - wynik cząstkowy (część stanowisk jeszcze się sprawdza); pokazywany, ale nie do ponownego użycia. */
        val complete: Boolean = true,
        /** Do szkoły: [destinationKey] to Twój przystanek (start), [originKey] zawsze null. */
        val direction: TransitDirection = TransitDirection.FROM_SCHOOL,
        /** Do szkoły: od kiedy szukano (teraz albo [TransitCommute.LEAD_MINUTES] przed odległą lekcją). */
        val searchFromMs: Long? = null) {
        // Godziny są rozkładowe, a minione kursy UI odfiltrowuje lokalnie - dawniej wynik wygasał
        // po minucie i widoczna karta/zakładka pytała planer o każde stanowisko co minutę.
        // Niepełny wynik (część stanowisk bez odpowiedzi) ponawiamy po minucie.
        fun canReuse(key: String, nowMs: Long, origin: String? = null, transfers: Boolean = false,
            direction: TransitDirection = TransitDirection.FROM_SCHOOL, fromMs: Long? = null): Boolean = complete &&
            destinationKey == key && originKey == origin && allowTransfers == transfers && this.direction == direction &&
            nowMs - fetchedAt in 0 until (if (partialFailure) RETRY_PARTIAL_MS else REUSE_MS) &&
            // Dojazd szukany od innej pory (np. wieczorem na jutro, a teraz na najbliższą lekcję) - od nowa.
            (fromMs == null || searchFromMs == null || abs(fromMs - searchFromMs) <= REUSE_MS + 5 * 60_000L) &&
            (journeys.isEmpty() || journeys.any { it.departureMs > nowMs })
        companion object {
            const val REUSE_MS = 10 * 60_000L
            const val RETRY_PARTIAL_MS = 60_000L
        }
    }
    private data class Batch(val platform: String, val journeys: List<TransitJourney>, val cursor: Long?, val failed: Boolean = false)

    /**
     * Co wiadomo po ostatnim pełnym sprawdzeniu danego celu: stanowiska z kursem i wszystkie sprawdzone.
     * Ważne [knowledgeTtlMs] - kursy zależą od pory dnia (wieczorem bez kursu, rano z kursem), a skrócone
     * zapytanie nie znalazłoby kursu dopiero w drugim oknie; potem znów pełne sprawdzenie.
     */
    private data class Knowledge(val useful: Set<String>, val queried: Set<String>, val at: Long)
    private val knowledge = mutableMapOf<Triple<String, String?, Boolean>, Knowledge>()
    internal var knowledgeTtlMs = KNOWLEDGE_TTL_MS
    /** Które stanowiska przy szkole pytać (tryb "Szkoła") - [TransitPlatformSelection], zapis obok ostatniego wyniku. */
    private val platformMemory = TransitPlatformMemory(cacheFile?.resolveSibling("transit_platforms.json"))

    /**
     * [onPartial] - wynik cząstkowy po każdym stanowisku z kursami (pierwsze odjazdy widać, zanim
     * odpowiedzą wszystkie stanowiska). Stanowiska, z których ostatnio był kurs do celu, są pytane
     * najpierw; te, z których przy ostatnim pełnym sprawdzeniu nie było żadnego, dostają jedno
     * zapytanie zamiast dwóch (bez drugiego okna czasowego).
     */
    suspend fun find(destination: TransitDestination, origin: TransitDestination? = null, afterMs: Long? = null, allowTransfers: Boolean = false, platformCursors: Map<String, Long>? = null,
        onPartial: (suspend (Result) -> Unit)? = null,
        /** Przy wybranym przystanku [origin] także stanowiska do 1 km od szkoły (najpierw wybrany przystanek). */
        includeNearby: Boolean = false): Result = withContext(Dispatchers.IO) {
        val now = AppClock.millis()
        val platforms = catalog.load().platforms.associateBy { it.stopIds.single() }
        val originKey = origin?.let { TransitStops.originKey(it, includeNearby) }
        // Filtr kursów: tylko z wybranego przystanku (bez pobliskich).
        val strictOrigin = origin?.takeUnless { includeNearby }
        val knowledgeKey = Triple(destination.key, originKey, allowTransfers)
        val known = synchronized(knowledge) { knowledge[knowledgeKey] }?.takeIf { now - it.at in 0 until knowledgeTtlMs }
        // A selected stop is a constraint, not just a coordinate near other stops.
        // Query each platform of the selected stop using the API's documented stopId.
        // Query boarding platforms, not a walking journey starting at school. Otherwise
        // the server itself hides rides that depart before the student can walk there.
        val aroundSchool = platforms.values.map { it.stopIds.single() to SchoolTransit.distance(it.latitude, it.longitude) }
            .filter { it.second <= 1000 }.sortedBy { it.second }
        val memoryKey = "${destination.key}|${originKey.orEmpty()}|$allowTransfers"
        // Stanowiska przy szkole: najpierw te z kursem do celu i najbliższe; reszta tylko, gdy one nic nie znajdą.
        val selection = TransitPlatformSelection.select(aroundSchool, platformMemory.get(memoryKey), now)
        val (nearby, later) = when {
            origin == null -> selection.first to selection.rest
            includeNearby -> (origin.stopIds + selection.first.filterNot { it in origin.stopIds }) to selection.rest.filterNot { it in origin.stopIds }
            else -> origin.stopIds to emptyList()
        }
        // Stabilne sortowanie: w obrębie grupy zostaje kolejność od najbliższego szkoły.
        fun ordered(ids: List<String>) = if (known == null) ids else ids.sortedBy { if (it in known.useful) 0 else 1 }
        // Dociąganie kolejnych kursów: stanowiska z obu tur (filtr niżej - tylko te z kursorem).
        val startingPoints = ordered(if (afterMs != null) nearby + later else nearby).map { JSONObject().put("stopId", it) }
        suspend fun assemble(batches: List<Batch>, complete: Boolean): Result {
            val journeys = batches.flatMap { it.journeys }
            val nextCursors = batches.mapNotNull { batch -> batch.cursor?.let { batch.platform to it } }.toMap()
            val boardingStops = journeys.mapNotNull { platforms[it.rides.first().fromId] }.distinctBy { it.key }
            val paths = walking.cachedFromSchool(boardingStops)
            val withPaths = journeys.map { trip ->
                val path = paths[trip.rides.first().fromId]
                if (path != null) trip.copy(walkMinutes = path.minutes, distanceMeters = path.distanceMeters, walkAvailable = true)
                else trip.copy(walkAvailable = false, walkPending = true)
            }
            val at = AppClock.millis()
            return Result(destination.key, TransitJourneys.rank(withPaths, at, strictOrigin, allowTransfers), at, originKey,
                nextCursors.values.minOrNull(), allowTransfers, boardingStops, nextCursors,
                partialFailure = batches.any { it.failed }, complete = complete)
        }
        val published = mutableListOf<Batch>()
        val publishLock = Mutex()
        // Brak sieci (nazwa serwera nie do znalezienia): pozostałe stanowiska bez zapytań. Dawniej bez internetu
        // każde z kilkudziesięciu stanowisk czekało ~1,5 s na ten sam błąd i komunikat pojawiał się po ok. 20 s.
        val unreachable = AtomicBoolean(false)
        suspend fun query(points: List<JSONObject>): List<Batch> = coroutineScope {
            val permits = Semaphore(PARALLEL_REQUESTS)
            // Each platform has its own search window. Finished platforms must not be
            // fetched again, and later windows must not restart at another platform's cursor.
            points.filter { afterMs == null || platformCursors == null || it.optString("stopId") in platformCursors }.map { from -> async {
                val platform = from.optString("stopId")
                val windows = if (known != null && platform in known.queried && platform !in known.useful) 1 else 2
                val batch = permits.withPermit {
                    if (unreachable.get()) return@withPermit Batch(platform, emptyList(), null, failed = true)
                    runCatchingCancellable {
                        var whenMs = if (afterMs != null) platformCursors?.get(platform) ?: afterMs else now
                        var cursor: Long? = null
                        val trips = mutableListOf<TransitJourney>()
                        repeat(windows) {
                            val body = JSONObject().put("from", from)
                                .put("to", JSONObject().put("stopId", destination.stopIds.first()))
                                .put("maxTransfers", if (allowTransfers) 1 else 0).put("shape", false).put("whenMs", whenMs).put("limit", 8)
                            val request = Request.Builder().url(JOURNEYS_URL).post(body.toString().toRequestBody("application/json".toMediaType())).build()
                            val response = BusearchProto.fetch(client, request, BusearchProto.JOURNEYS, 4_000_000, "Połączenia")!!
                            // Wybrany przystanek: wybór oferuje go według środka zespołu stanowisk (do 1 km),
                            // więc jego dalsze stanowisko może leżeć tuż za 1 km - jego kursy znikały bez śladu.
                            trips += TransitJourneyParser.parse(response, destination, platforms, now, allowTransfers,
                                if (origin != null) TransitJourneyParser.MAX_CHOSEN_ORIGIN_METERS else TransitJourneyParser.MAX_BOARDING_METERS)
                                .filter { strictOrigin == null || it.rides.first().fromId in strictOrigin.stopIds }
                            cursor = TransitJourneyParser.nextCursor(response, whenMs, matched = trips.isNotEmpty())?.takeIf { it <= now + 24 * 60 * 60_000L }
                            if (trips.isNotEmpty() || cursor == null) return@runCatchingCancellable Batch(platform, trips.toList(), cursor)
                            whenMs = cursor
                        }
                        Batch(platform, trips.toList(), cursor)
                    }.getOrElse { error ->
                        if (error is UnknownHostException) unreachable.set(true)
                        Batch(platform, emptyList(), null, failed = true)
                    }
                }
                if (onPartial != null && batch.journeys.isNotEmpty()) publishLock.withLock {
                    published += batch
                    onPartial(assemble(published.toList(), complete = false))
                }
                batch
            } }.map { it.await() }
        }
        val firstRound = query(startingPoints)
        // Skrócone sprawdzenie bez żadnego kursu (np. inna pora dnia niż ostatnio) - od razu pozostałe stanowiska.
        val fallback = afterMs == null && later.isNotEmpty() && firstRound.none { it.journeys.isNotEmpty() } &&
            firstRound.none { it.failed } && !unreachable.get()
        val batches = if (fallback) firstRound + query(ordered(later).map { JSONObject().put("stopId", it) }) else firstRound
        if (batches.isNotEmpty() && batches.all { it.failed }) throw IOException("Nie udało się sprawdzić żadnego stanowiska")
        val result = assemble(batches, complete = true)
        if (afterMs == null && !result.partialFailure) {
            synchronized(knowledge) {
                knowledge[knowledgeKey] = Knowledge(batches.filter { it.journeys.isNotEmpty() }.mapTo(HashSet()) { it.platform }, batches.mapTo(HashSet()) { it.platform }, now)
            }
            if (origin == null || includeNearby) platformMemory.record(memoryKey,
                batches.filter { it.journeys.isNotEmpty() }.map { it.platform }, full = later.isEmpty() || fallback, nowMs = now,
                linesNow = batches.filter { it.journeys.isNotEmpty() }.associate { b -> b.platform to b.journeys.mapTo(HashSet()) { it.rides.first().line } })
        }
        result
    }

    /**
     * Do szkoły: połączenia z Twojego przystanku pod szkołę (planer liczy też dojście z ostatniego
     * przystanku) albo do wybranego przystanku przy szkole [schoolStop] (wtedy dojście do szkoły
     * z tras pieszych, a bez nich szacunek). Jedno zapytanie na stronę wyników - ze środka przystanku,
     * planer sam wybiera stanowisko; zostają kursy ze stanowisk tego przystanku.
     */
    suspend fun findToSchool(home: TransitDestination, fromMs: Long, afterMs: Long? = null, allowTransfers: Boolean = false,
        schoolStop: TransitDestination? = null,
        /** Przy wybranym [schoolStop] także kursy na inne przystanki pod szkołą (z dojściem liczonym przez planer). */
        includeNearby: Boolean = false): Result = withContext(Dispatchers.IO) {
        val now = AppClock.millis()
        val platforms = catalog.load().platforms.associateBy { it.stopIds.single() }
        val whenMs = afterMs ?: fromMs
        // Dojście z wybranego przystanku do szkoły równolegle z zapytaniem do planera (dawniej najpierw
        // trasa piesza - pierwsze wyszukiwanie czekało na nią przed planerem).
        coroutineScope {
        val targetWalkAsync = async {
            schoolStop?.let { stop ->
                val path = walking.cachedFromSchool(listOf(stop))[stop.stopIds.first()]
                    ?: runCatchingCancellable { walking.fromSchool(listOf(stop)) }.getOrNull()?.get(stop.stopIds.first())
                path?.minutes ?: SchoolTransit.walkMinutes(SchoolTransit.distance(stop.latitude, stop.longitude))
            } ?: 0
        }
        // Z pobliskimi przystankami - planer szuka do szkoły (dojście z każdego przystanku), a kursy
        // przez wybrany przystanek i tak kończą się na nim.
        val target = schoolStop?.takeUnless { includeNearby }?.let { JSONObject().put("lat", it.latitude).put("lon", it.longitude) }
            ?: JSONObject().put("lat", SchoolTransit.LATITUDE).put("lon", SchoolTransit.LONGITUDE)
        // Zapytanie o punkt może zwrócić tylko dojście do odległej linii. Zawsze pytamy o sam
        // przystanek, a gdy obok jest też inny, zachowujemy kursy dostępne w promieniu 250 m.
        val starts = buildList {
            add(JSONObject().put("stopId", home.stopIds.first()))
            if (platforms.any { (id, stop) -> id !in home.stopIds && SchoolTransit.distanceBetween(
                    stop.latitude, stop.longitude, home.latitude, home.longitude) <= TransitJourneyParser.NEAR_HOME_METERS }) {
                add(JSONObject().put("lat", home.latitude).put("lon", home.longitude))
            }
        }
        val responses = starts.map { from -> async {
            runCatchingCancellable {
                val body = JSONObject().put("from", from).put("to", target)
                    .put("maxTransfers", if (allowTransfers) 1 else 0).put("shape", false).put("whenMs", whenMs).put("limit", 8)
                val request = Request.Builder().url(JOURNEYS_URL).post(body.toString().toRequestBody("application/json".toMediaType())).build()
                val response = BusearchProto.fetch(client, request, BusearchProto.JOURNEYS, 4_000_000, "Połączenia")!!
                val trips = TransitJourneyParser.parseToSchool(response, home, platforms, minOf(now, whenMs), allowTransfers, schoolStop,
                    targetWalkAsync.await(), searchFromMs = whenMs, otherSchoolStops = includeNearby)
                val next = TransitJourneyParser.nextCursor(response, whenMs, matched = trips.isNotEmpty())
                    ?.takeIf { it <= whenMs + 24 * 60 * 60_000L }
                trips to next
            }
        } }.map { it.await() }
        val batches = responses.mapNotNull { it.getOrNull() }
        val journeys = batches.flatMap { it.first }
        val failure = responses.firstNotNullOfOrNull { it.exceptionOrNull() }
        if (journeys.isEmpty() && failure != null) throw failure
        val cursor = batches.mapNotNull { it.second }.minOrNull()
        val at = AppClock.millis()
        Result(home.key, TransitJourneys.rankToSchool(journeys, at, allowTransfers), at, schoolStop?.let { TransitStops.originKey(it, includeNearby) }, cursor, allowTransfers,
            direction = TransitDirection.TO_SCHOOL, searchFromMs = fromMs, partialFailure = failure != null)
        }
    }

    private val cacheLock = Mutex()

    /** Zapisano nowy wynik (czas zapisu) - widżet Przejazdy przerysowuje się bez osobnego zapytania. */
    private val _saved = MutableSharedFlow<Long>(extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val saved: SharedFlow<Long> = _saved

    /**
     * Ostatni pełny wynik (rozkład się nie zmienia z minuty na minutę) - po ponownym uruchomieniu
     * aplikacji karta i zakładka pokazują go od razu, a nowe sprawdzenie idzie w tle.
     */
    suspend fun saveLast(result: Result) {
        val file = cacheFile ?: return
        if (!result.complete) return
        withContext(Dispatchers.IO) { cacheLock.withLock {
            runCatching {
                val atomic = AtomicFile(file)
                val output = atomic.startWrite()
                try { output.write(TransitResultCodec.encode(result).toByteArray(Charsets.UTF_8)); atomic.finishWrite(output) }
                catch (e: Exception) { atomic.failWrite(output); throw e }
                _saved.tryEmit(result.fetchedAt)
            }.onFailure { Log.w("TransitJourneys", "Nie udało się zapisać ostatnich połączeń", it) }
        } }
    }

    /** Zapisany wynik z nadchodzącymi odjazdami, najwyżej [CACHE_MAX_AGE_MS] wstecz; null, gdy brak. */
    suspend fun loadLast(nowMs: Long = AppClock.millis()): Result? {
        // Bez pliku (testy) - bez przełączania wątku, pierwsze zapytanie startuje od razu.
        val file = cacheFile ?: return null
        return withContext(Dispatchers.IO) { cacheLock.withLock {
            runCatching {
                if (!file.exists()) return@runCatching null
                val text = AtomicFile(file).openRead().use { input ->
                    val bytes = input.readBytes()
                    require(bytes.size <= 1_000_000)
                    String(bytes, Charsets.UTF_8)
                }
                TransitResultCodec.decode(text)?.let { restored(it, nowMs) }
            }.getOrNull()
        }?.also { result ->
            // Kolejność stanowisk po ponownym uruchomieniu: najpierw te, z których był kurs.
            if (result.direction == TransitDirection.FROM_SCHOOL) synchronized(knowledge) {
                knowledge.putIfAbsent(Triple(result.destinationKey, result.originKey, result.allowTransfers),
                    Knowledge(result.boardingStops.flatMapTo(HashSet()) { it.stopIds }, emptySet(), nowMs))
            }
        } }
    }

    companion object {
        /** BUSearch API v2, wersja binarna (BusearchProto); zapytanie nadal w JSON. */
        const val JOURNEYS_URL = "${BusearchProto.BASE}/journeys"
        const val PARALLEL_REQUESTS = 3
        const val KNOWLEDGE_TTL_MS = 60 * 60_000L
        const val CACHE_MAX_AGE_MS = 12 * 60 * 60_000L

        /** Tylko nadchodzące odjazdy ze świeżego zapisu; czas sprawdzenia zostaje (napis "Ostatnio sprawdzono"). */
        internal fun restored(result: Result, nowMs: Long): Result? {
            if (nowMs - result.fetchedAt !in 0..CACHE_MAX_AGE_MS) return null
            // Z kursami tuż po godzinie z rozkładu (spóźnione widać do faktycznego odjazdu); pusty, gdy nic nie nadjedzie.
            if (result.journeys.none { it.departureMs > nowMs }) return null
            val upcoming = result.journeys.filter { it.departureMs > nowMs - TransitJourneys.LATE_KEEP_MS }
            return if (upcoming.isEmpty()) null else result.copy(journeys = upcoming)
        }
    }
    /** Dojście nie było dostępne przez brak sieci, a można już ponowić. */
    fun walkingRetryDue(): Boolean = walking.retryDue()

    /** Walking requests do not block displaying or paging departures. */
    suspend fun enrichWalking(result: Result): Result = withContext(Dispatchers.IO) {
        val now = AppClock.millis()
        val pendingStops = result.journeys.filter { it.walkPending && it.departureMs > now }.map { it.rides.first().fromId }.toSet()
        val paths = walking.fromSchool(result.boardingStops.filter { stop -> stop.stopIds.any { it in pendingStops } })
        result.copy(journeys = result.journeys.map { trip ->
            if (!trip.walkPending) return@map trip
            val path = paths[trip.rides.first().fromId]
            if (path != null) trip.copy(walkMinutes = path.minutes, distanceMeters = path.distanceMeters, walkAvailable = true, walkPending = false)
            else trip.copy(walkAvailable = false, walkPending = false)
        })
    }

}

internal object TransitJourneyParser {
    /**
     * Od kiedy szukać dalej: minutę po najwcześniejszym odjeździe z odpowiedzi. Planer zwraca tylko kilka
     * najbliższych połączeń, a jego nextWhenMs przeskakuje o 15-20 min (albo stoi w miejscu) - idąc za nim,
     * lista gubiła kursy pomiędzy (np. linię 5 co 10 min). Strona bez żadnego pasującego kursu ([matched]
     * false, np. same kursy z innych przystanków) - dalej o nextWhenMs, inaczej szukanie szłoby minuta po minucie.
     * Bez nextWhenMs planer nie ma dalszych połączeń - koniec (null).
     */
    fun nextCursor(response: JSONObject, whenMs: Long, matched: Boolean = true): Long? {
        val options = response.optJSONArray("journeys")
        val earliest = (0 until (options?.length() ?: 0)).mapNotNull { i ->
            val legs = options!!.getJSONObject(i).optJSONArray("legs") ?: return@mapNotNull null
            (0 until legs.length()).map { legs.getJSONObject(it) }.firstOrNull { it.optString("mode") == "transit" }
                ?.optLong("departureMs", 0)?.takeIf { it > 0 }
        }.minOrNull()
        val planner = response.optLong("nextWhenMs", 0).takeIf { it > 0 } ?: return null
        val next = when {
            earliest == null -> planner
            matched -> earliest + 60_000L
            else -> maxOf(earliest + 60_000L, planner)
        }
        return next.takeIf { it > whenMs }
    }

    /** Limit odległości stanowiska od szkoły (sanity); przy wybranym przystanku początkowym luźniejszy. */
    const val MAX_BOARDING_METERS = 1000.0
    /** Wybrany przystanek przy szkole może być dowolnie daleko (np. pętla, z której jest więcej kursów). */
    const val MAX_CHOSEN_ORIGIN_METERS = 50_000.0

    /** Odjazd do szkoły najdalej tyle od środka Twojego przystanku. */
    const val NEAR_HOME_METERS = 250.0

    /** Wysiadka najdalej tyle od wybranego przystanku przy szkole (sąsiednie stanowisko, przejście). */
    const val NEAR_TARGET_METERS = 400.0

    /** Ostatni przystanek dojazdu najdalej tyle od szkoły (planer dochodzi pieszo do 900 m). */
    const val MAX_SCHOOL_STOP_METERS = 1200.0

    /**
     * Do szkoły: przejazdy zaczynające się na stanowisku Twojego przystanku, z ostatnim przystankiem
     * pod szkołą. Dotarcie do szkoły - koniec ostatniego (pieszego) odcinka, liczony przez planer.
     */
    fun parseToSchool(response: JSONObject, home: TransitDestination, platforms: Map<String, TransitDestination>, nowMs: Long,
        allowTransfers: Boolean = true, target: TransitDestination? = null, targetWalkMinutes: Int = 0,
        /** Od kiedy szukano - przy lekcji za kilka dni (piątek wieczorem -> poniedziałek) dawniej limit 36 h od teraz odrzucał wszystko. */
        searchFromMs: Long = nowMs,
        /** Kurs, który nie dojeżdża do [target], liczy się jak przy "Szkoła" (do 1200 m od szkoły, dojście z planera). */
        otherSchoolStops: Boolean = false): List<TransitJourney> {
        val horizon = maxOf(nowMs, searchFromMs) + 36 * 60 * 60_000L
        require(response.has("journeys")) { "Planer nie zwrócił poprawnych danych" }
        val options = response.getJSONArray("journeys")
        require(options.length() <= 200)
        return (0 until options.length()).mapNotNull { index -> runCatching {
            val option = options.getJSONObject(index)
            val segments = option.getJSONArray("legs")
            val rides = mutableListOf<TransitRide>()
            var end = 0L
            var reached = false
            for (i in 0 until segments.length()) {
                val leg = segments.getJSONObject(i)
                end = maxOf(end, leg.getLong("arrivalMs"))
                if (leg.optString("mode") != "transit") continue
                val from = leg.getJSONObject("fromStop")
                val to = leg.getJSONObject("toStop")
                val fromId = from.getString("id")
                if (target != null && fromId in target.stopIds) break // już na wybranym przystanku
                val departure = leg.getLong("departureMs")
                var arrival = leg.getLong("arrivalMs")
                var toId = to.getString("id")
                var toName = to.getString("name")
                // Wybrany przystanek po drodze - wysiadka na nim, nie na końcu przejazdu.
                if (target != null) {
                    val calls = leg.optJSONArray("intermediateStops")
                    if (calls != null) {
                        val fromIndex = (0 until calls.length()).firstOrNull { calls.getJSONObject(it).optString("id") == fromId }
                        val targetIndex = fromIndex?.let { start -> (start + 1 until calls.length()).firstOrNull {
                            calls.getJSONObject(it).optString("id") in target.stopIds
                        } }
                        if (targetIndex != null) {
                            val call = calls.getJSONObject(targetIndex)
                            toId = call.getString("id"); arrival = call.getLong("atMs")
                        }
                    }
                    if (toId in target.stopIds) { reached = true; toName = target.name }
                }
                require(departure >= nowMs && arrival >= departure && arrival <= horizon)
                val line = leg.getString("line"); val direction = leg.getString("destination")
                require(line.isNotBlank() && line.length <= 32 && direction.isNotBlank() && direction.length <= 200)
                rides.lastOrNull()?.let { require(departure >= it.arrivalMs + 60_000L) }
                rides += TransitRide(line, direction, fromId, from.getString("name"), toId, toName, departure, arrival)
                if (reached) break
            }
            require(rides.size in 1..(if (allowTransfers) 2 else 1))
            // Twój przystanek albo przystanek tuż obok (planer startuje ze środka przystanku i bywa, że wybiera
            // sąsiednie stanowisko po drugiej stronie ulicy) - karta i tak pokazuje, skąd odjeżdża kurs.
            require(rides.first().fromId in home.stopIds || platforms[rides.first().fromId]?.let {
                SchoolTransit.distanceBetween(it.latitude, it.longitude, home.latitude, home.longitude) <= NEAR_HOME_METERS } == true)
            val targetGap = if (target != null && !reached) platforms[rides.last().toId]?.let {
                SchoolTransit.distanceBetween(it.latitude, it.longitude, target.latitude, target.longitude) } else null
            if (target != null && (reached || !otherSchoolStops || (targetGap != null && targetGap <= NEAR_TARGET_METERS))) {
                // Planer bywa, że kończy na sąsiednim stanowisku i dochodzi pieszo - też się liczy (z dojściem).
                val extraWalk = if (reached) 0 else {
                    val gap = targetGap ?: return@runCatching null
                    require(gap <= NEAR_TARGET_METERS)
                    SchoolTransit.walkMinutes(gap)
                }
                val walk = targetWalkMinutes + extraWalk
                return@runCatching TransitJourney(rides, walk, SchoolTransit.distance(target.latitude, target.longitude),
                    walkAvailable = true, walkPending = false, schoolArrivalMs = rides.last().arrivalMs + walk * 60_000L)
            }
            val last = platforms[rides.last().toId] ?: return@runCatching null
            val distance = SchoolTransit.distance(last.latitude, last.longitude)
            require(distance <= MAX_SCHOOL_STOP_METERS)
            val atSchool = option.optLong("arrivalMs", end).takeIf { it > 0 } ?: end
            require(atSchool >= rides.last().arrivalMs && atSchool <= rides.last().arrivalMs + 30 * 60_000L)
            val walk = ((atSchool - rides.last().arrivalMs + 59_999L) / 60_000L).toInt()
            TransitJourney(rides, walk, distance, walkAvailable = true, walkPending = false, schoolArrivalMs = atSchool)
        }.getOrNull() }
    }

    fun parse(response: JSONObject, destination: TransitDestination, platforms: Map<String, TransitDestination>, nowMs: Long, allowTransfers: Boolean = true,
        maxBoardingMeters: Double = MAX_BOARDING_METERS): List<TransitJourney> {
        require(response.has("journeys")) { "Planer nie zwrócił poprawnych danych" }
        val options = response.getJSONArray("journeys")
        require(options.length() <= 200)
        return (0 until options.length()).mapNotNull { index -> runCatching {
            val segments = options.getJSONObject(index).getJSONArray("legs")
            val rides = mutableListOf<TransitRide>()
            var reached = false
            for (i in 0 until segments.length()) {
                val leg = segments.getJSONObject(i)
                if (leg.optString("mode") != "transit") continue
                val from = leg.getJSONObject("fromStop")
                val to = leg.getJSONObject("toStop")
                val fromId = from.getString("id")
                val departure = leg.getLong("departureMs")
                var toId = to.getString("id")
                var arrival = leg.getLong("arrivalMs")
                var toName = to.getString("name")
                if (fromId in destination.stopIds) break // already at the chosen stop
                val calls = leg.optJSONArray("intermediateStops")
                if (calls != null) {
                    val fromIndex = (0 until calls.length()).firstOrNull { calls.getJSONObject(it).optString("id") == fromId }
                    val targetIndex = fromIndex?.let { start -> (start + 1 until calls.length()).firstOrNull {
                        calls.getJSONObject(it).optString("id") in destination.stopIds
                    } }
                    if (targetIndex != null) {
                        val target = calls.getJSONObject(targetIndex)
                        toId = target.getString("id"); arrival = target.getLong("atMs"); toName = destination.name; reached = true
                    }
                }
                if (toId in destination.stopIds) reached = true
                require(departure >= nowMs && arrival >= departure && arrival <= nowMs + 24 * 60 * 60_000L)
                val line = leg.getString("line"); val direction = leg.getString("destination")
                require(line.isNotBlank() && line.length <= 32 && direction.isNotBlank() && direction.length <= 200)
                if (rides.isNotEmpty()) {
                    val previous = rides.last()
                    val walkMs = if (previous.toId == fromId) 0L else {
                        val exit = platforms[previous.toId] ?: return@runCatching null
                        val boarding = platforms[fromId] ?: return@runCatching null
                        val distance = SchoolTransit.distanceBetween(exit.latitude, exit.longitude, boarding.latitude, boarding.longitude)
                        require(distance <= 500) // reject distant, disconnected transfers
                        SchoolTransit.walkMinutes(distance) * 60_000L
                    }
                    require(departure >= previous.arrivalMs + walkMs + 60_000L)
                }
                rides += TransitRide(line, direction, fromId, from.getString("name"), toId, toName, departure, arrival)
                if (reached) break
            }
            require(reached && rides.size in 1..(if (allowTransfers) 2 else 1))
            val start = platforms[rides.first().fromId] ?: return@runCatching null
            val distance = SchoolTransit.distance(start.latitude, start.longitude)
            require(distance <= maxBoardingMeters)
            TransitJourney(rides, SchoolTransit.walkMinutes(distance), distance)
        }.getOrNull() }
    }
}
