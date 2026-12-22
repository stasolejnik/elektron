package pl.zse.bydgoszcz.elektron.data.repository

import android.content.Context
import android.os.SystemClock
import android.util.AtomicFile
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import pl.zse.bydgoszcz.elektron.data.remote.http.readCancellable
import pl.zse.bydgoszcz.elektron.data.remote.parser.OptivumScheduleParser
import pl.zse.bydgoszcz.elektron.data.remote.sources.zse.SchoolEndpoints
import pl.zse.bydgoszcz.elektron.domain.model.SchoolPageChangedException
import pl.zse.bydgoszcz.elektron.domain.model.SchoolSchedule
import pl.zse.bydgoszcz.elektron.domain.util.runCatchingCancellable
import java.io.File
import java.io.IOException
import java.net.UnknownHostException
import java.net.SocketTimeoutException
import java.net.NoRouteToHostException
import java.net.ConnectException
import java.io.EOFException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.delay

/**
 * Plany nauczycieli i sal ze strony planu szkoły, pobierane na żądanie (podgląd i wolne sale).
 *
 * Strona HTML zapisana w cache/schedules jest używana przez [MAX_AGE_MS]; starsza - pobierana na nowo,
 * a bez internetu wraca zapisana wersja z datą pobrania. Plany zmieniają się kilka razy w roku, więc dzień
 * wystarcza, a wolne sale (72 strony) nie pobierają wszystkiego przy każdym otwarciu.
 */
@Singleton
class SchoolSchedulesRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val client: OkHttpClient
) {
    /** Plan z chwilą pobrania strony; [offline] - zapisany starszy plan, bo pobranie się nie udało. */
    data class Loaded(
        val schedule: SchoolSchedule, val fetchedAt: Long, val offline: Boolean,
        /** Zapisany plan, bo nowa strona ma układ, którego parser nie zna ([offline] też true). */
        val pageChanged: Boolean = false
    )

    private val dir = File(context.cacheDir, "schedules")
    private val memory = ConcurrentHashMap<String, Loaded>()
    private val locks = ConcurrentHashMap<String, Mutex>()

    /**
     * Plan [id] ("n12", "s65"). [force] - pobierz mimo świeżej kopii (przycisk odświeżania).
     * Wyjątek tylko wtedy, gdy nie ma ani strony z sieci, ani zapisanej.
     */
    suspend fun get(id: String, force: Boolean = false, now: Long = System.currentTimeMillis()): Loaded = load(id, force, now, null)

    /** Zapisany plan [id] w dowolnym wieku, bez sieci (pokazywany od razu, zanim przyjdzie nowy); brak zapisu - null. */
    suspend fun cached(id: String): Loaded? {
        if (!ID.matches(id)) return null
        memory[id]?.let { return it }
        // AtomicFile nie synchronizuje czytania z zapisem odświeżonego planu.
        return locks.getOrPut(id) { Mutex() }.withLock {
            memory[id] ?: withContext(Dispatchers.IO) { readStored(id) }?.also { memory[id] = it }
        }
    }

    /** Wspólny stan sieci dla serii pobrań ([getAll]): po pierwszym braku połączenia pozostałe plany bez zapytań. */
    private class NetworkGate { @Volatile var failure: Throwable? = null }

    private suspend fun load(id: String, force: Boolean, now: Long, network: NetworkGate?): Loaded {
        require(ID.matches(id)) { "Nieznany plan: $id" }
        return locks.getOrPut(id) { Mutex() }.withLock {
            memory[id]?.takeIf { !force && !it.offline && now - it.fetchedAt in 0 until MAX_AGE_MS }?.let { return@withLock it }
            val stored = withContext(Dispatchers.IO) { readStored(id) }
            if (!force && stored != null && now - stored.fetchedAt in 0 until MAX_AGE_MS) return@withLock stored.also { memory[id] = it }
            // System może usunąć plik z cache, kiedy jego kopia nadal jest w pamięci.
            val fallback = stored ?: memory[id]
            network?.failure?.let { failure ->
                return@withLock fallback?.copy(offline = true)?.also { memory[id] = it }
                    ?: throw IOException("Plan $id: brak połączenia", failure)
            }
            // Jedna ponowna próba tylko po zerwanym ponownie użytym połączeniu ("unexpected end of stream") - serwer szkoły
            // robi to czasem po serii pobrań planów sal. Brak sieci i przekroczony czas nie są ponawiane: przy sieci, która
            // nie odpowiada, wolne sale czekały 2 x 15 s na każdą z 72 sal (ok. 6 min postępu).
            val fresh = runCatchingCancellable { download(id, now, stored) }.recoverCatching { e ->
                if (!brokenReusedConnection(e)) throw e
                delay(RETRY_DELAY_MS)
                download(id, now, stored)
            }
            fresh.getOrNull()?.let { return@withLock it.also { memory[id] = it } }
            val error = fresh.exceptionOrNull()!!
            if (network != null && networkDown(error)) network.failure = error
            fallback?.copy(offline = true, pageChanged = error is SchoolPageChangedException)?.also { memory[id] = it } ?: throw error
        }
    }

    /**
     * Plany wielu sal naraz (wolne sale): najwyżej [PARALLEL] pobrań jednocześnie, [onProgress] po każdym planie.
     * Plan, którego nie udało się wczytać, jest pomijany - [Batch.failed] mówi, ilu brakuje.
     */
    suspend fun getAll(ids: List<String>, force: Boolean = false, onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }): Batch =
        coroutineScope {
            val gate = Semaphore(PARALLEL)
            val done = AtomicInteger()
            val network = NetworkGate()
            val unique = ids.distinct()
            val results = unique.map { id ->
                async {
                    gate.withPermit { runCatchingCancellable { load(id, force, System.currentTimeMillis(), network) } }
                        .also { onProgress(done.incrementAndGet(), unique.size) }
                }
            }.awaitAll()
            val loaded = results.mapNotNull { it.getOrNull() }
            Batch(loaded.associateBy { it.schedule.id }, unique.size - loaded.size,
                pageChanged = loaded.any { it.pageChanged } || results.any { it.exceptionOrNull() is SchoolPageChangedException })
        }

    /**
     * Zapisane plany [ids] bez sieci, w dowolnym wieku (wolne sale od razu, odświeżenie w tle). Brak zapisu - pomijany.
     */
    suspend fun cachedAll(ids: List<String>): Batch = withContext(Dispatchers.IO) {
        val started = SystemClock.elapsedRealtime()
        // Ok. 70 sal: odczyt i parsowanie po kilka naraz, nie jeden za drugim.
        val gate = Semaphore(PARALLEL)
        val loaded = coroutineScope { ids.distinct().map { id -> async { gate.withPermit { cached(id) } } }.awaitAll() }.filterNotNull()
        Log.i(TAG, "Zapisane plany: ${loaded.size} z ${ids.size} w ${SystemClock.elapsedRealtime() - started} ms")
        Batch(loaded.associateBy { it.schedule.id }, ids.distinct().size - loaded.size, pageChanged = loaded.any { it.pageChanged })
    }

    /**
     * Chwila ostatniego eksportu planu szkoły: data zmiany strony listy planów (Last-Modified), jednym zapytaniem HEAD.
     * Eksport Optivum zapisuje listę razem ze wszystkimi planami (w tej samej minucie). null - nie wiadomo
     * (inna odpowiedź serwera); brak sieci - wyjątek ([networkDown]), żeby nie sprawdzać potem 72 sal.
     */
    suspend fun exportTime(): Long? = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(SchoolEndpoints.Timetable.SIDEBAR).head().build()
        runCatchingCancellable {
            client.newCall(request).readCancellable { resp -> if (resp.isSuccessful) resp.headers.getDate("Last-Modified")?.time else null }
        }.getOrElse { e -> if (networkDown(e)) throw e else null }
    }

    /**
     * Plany [ids] sprawdzone (pobrane albo potwierdzone 304) po ostatnim eksporcie [exportedAt] są aktualne: odnawia ich datę
     * bez zapytań. Wolne sale po dobie wysyłały 72 zapytania, choć plan zmienia się kilka razy w roku. Raz na
     * [FULL_CHECK_MS] plan i tak jest sprawdzany zapytaniem (gdyby szkoła wgrała plany bez nowej listy). Zwraca liczbę odnowionych.
     */
    suspend fun confirmCurrent(ids: List<String>, exportedAt: Long, now: Long = System.currentTimeMillis()): Int = withContext(Dispatchers.IO) {
        var confirmed = 0
        for (id in ids.distinct().filter { ID.matches(it) }) {
            val loaded = memory[id] ?: continue
            if (loaded.offline || loaded.pageChanged) continue
            val checkedAt = File(dir, "$id.html").lastModified()
            if (checkedAt <= exportedAt + EXPORT_MARGIN_MS || now - checkedAt !in 0..FULL_CHECK_MS) continue
            if (now - loaded.fetchedAt in 0 until MAX_AGE_MS) continue   // świeży i tak, bez zapytania
            memory[id] = loaded.copy(fetchedAt = now)
            confirmed++
        }
        if (confirmed > 0) Log.i(TAG, "Plany sal aktualne według listy planów: $confirmed bez zapytań")
        confirmed
    }

    data class Batch(val schedules: Map<String, Loaded>, val failed: Int, val pageChanged: Boolean = false) {
        /** Najstarsze pobranie w zestawie (do podpisu "plany z dnia ..."). */
        val oldest: Long? get() = schedules.values.minOfOrNull { it.fetchedAt }
        val offline: Boolean get() = schedules.values.any { it.offline }
        fun isFresh(now: Long = System.currentTimeMillis()) =
            schedules.values.all { now - it.fetchedAt in 0 until MAX_AGE_MS }
    }

    /**
     * Pobranie strony planu. Z zapisaną kopią [stored] - zapytanie warunkowe (ETag): niezmieniona strona przychodzi
     * jako 304 bez treści (plany zmieniają się kilka razy w roku, a wolne sale pytają o 72 strony).
     */
    private suspend fun download(id: String, now: Long, stored: Loaded? = null): Loaded = withContext(Dispatchers.IO) {
        val url = if (id.startsWith("n")) SchoolEndpoints.Timetable.teacherPlan(id) else SchoolEndpoints.Timetable.roomPlan(id)
        val etagFile = File(dir, "$id.etag")
        val etag = stored?.let { runCatching { etagFile.takeIf(File::isFile)?.readText()?.trim() }.getOrNull() }?.takeIf { it.isNotEmpty() && it.length < 200 }
        val request = Request.Builder().url(url).get().apply { etag?.let { header("If-None-Match", it) } }.build()
        var newEtag: String? = null
        val bytes = client.newCall(request).readCancellable { resp ->
            if (resp.code == 304 && stored != null) return@readCancellable null
            if (!resp.isSuccessful) throw IOException("Plan $id: HTTP ${resp.code}")
            newEtag = resp.header("ETag")
            val body = resp.body
            if (body.contentLength() > MAX_BYTES) throw IOException("Plan $id: za duża strona")
            body.source().use { source ->
                source.request(MAX_BYTES + 1)
                if (source.buffer.size > MAX_BYTES) throw IOException("Plan $id: za duża strona")
                source.buffer.readByteArray()
            }
        }
        if (bytes == null) {
            // 304 - strona bez zmian: zapisana kopia jest aktualna od teraz.
            File(dir, "$id.html").setLastModified(now)
            return@withContext stored!!.copy(fetchedAt = now, offline = false, pageChanged = false)
        }
        val schedule = parse(id, bytes) ?: throw SchoolPageChangedException("plan $id")
        dir.mkdirs()
        val file = AtomicFile(File(dir, "$id.html"))
        val out = file.startWrite()
        try { out.write(bytes); file.finishWrite(out) } catch (e: IOException) { file.failWrite(out); throw e }
        runCatching { newEtag?.let { etagFile.writeText(it) } ?: etagFile.delete() }
        Loaded(schedule, now, offline = false)
    }

    private fun readStored(id: String): Loaded? {
        val file = File(dir, "$id.html").takeIf { it.isFile } ?: return null
        val bytes = runCatching { AtomicFile(file).readFully() }.getOrNull() ?: return null
        return parse(id, bytes)?.let { Loaded(it, file.lastModified(), offline = false) }
    }

    private fun parse(id: String, bytes: ByteArray): SchoolSchedule? =
        OptivumScheduleParser.parse(Jsoup.parse(String(bytes, Charsets.UTF_8), SchoolEndpoints.Timetable.BASE + "plany/"), id)

    companion object {
        /** Zerwane ponownie użyte połączenie - warto spróbować jeszcze raz. */
        internal fun brokenReusedConnection(e: Throwable): Boolean =
            e is IOException && !(e.message?.startsWith("Plan ") ?: false) &&
                (e is EOFException || e.cause is EOFException || e.message?.contains("unexpected end of stream", ignoreCase = true) == true)

        /** Brak sieci albo sieć, która nie odpowiada: kolejne zapytania w tej serii skończyłyby się tak samo. */
        internal fun networkDown(e: Throwable): Boolean =
            generateSequence(e) { it.cause }.take(5).any {
                it is UnknownHostException || it is SocketTimeoutException || it is ConnectException || it is NoRouteToHostException
            }

        private const val TAG = "SchoolSchedules"
        private val ID = Regex("^[ns]\\d{1,4}$")
        const val MAX_AGE_MS = 24 * 60 * 60 * 1000L
        /** Eksport wgrywa pliki przez pewien czas; plan sprawdzony tuż po liście mógł być jeszcze stary. */
        private const val EXPORT_MARGIN_MS = 60 * 60 * 1000L
        /** Najdłużej bez sprawdzenia planu zapytaniem, nawet gdy lista planów się nie zmieniła. */
        private const val FULL_CHECK_MS = 7 * 24 * 60 * 60 * 1000L
        private const val PARALLEL = 6
        private const val MAX_BYTES = 1_000_000L
        private const val RETRY_DELAY_MS = 400L
    }
}
