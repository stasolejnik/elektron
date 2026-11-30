package pl.zse.bydgoszcz.elektron.data.repository

import android.content.Context
import android.util.AtomicFile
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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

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
    data class Loaded(val schedule: SchoolSchedule, val fetchedAt: Long, val offline: Boolean)

    private val dir = File(context.cacheDir, "schedules")
    private val memory = ConcurrentHashMap<String, Loaded>()
    private val locks = ConcurrentHashMap<String, Mutex>()

    /**
     * Plan [id] ("n12", "s65"). [force] - pobierz mimo świeżej kopii (przycisk odświeżania).
     * Wyjątek tylko wtedy, gdy nie ma ani strony z sieci, ani zapisanej.
     */
    suspend fun get(id: String, force: Boolean = false, now: Long = System.currentTimeMillis()): Loaded {
        require(ID.matches(id)) { "Nieznany plan: $id" }
        return locks.getOrPut(id) { Mutex() }.withLock {
            memory[id]?.takeIf { !force && !it.offline && now - it.fetchedAt < MAX_AGE_MS }?.let { return@withLock it }
            val stored = withContext(Dispatchers.IO) { readStored(id) }
            if (!force && stored != null && now - stored.fetchedAt < MAX_AGE_MS) return@withLock stored.also { memory[id] = it }
            // Jedna ponowna próba: serwer szkoły zrywa czasem ponownie użyte połączenie ("unexpected end of stream"),
            // zwłaszcza po serii pobrań planów sal.
            val fresh = runCatchingCancellable { download(id, now) }.recoverCatching { e ->
                if (e !is IOException || e.message?.startsWith("Plan $id: HTTP") == true) throw e
                kotlinx.coroutines.delay(RETRY_DELAY_MS)
                download(id, now)
            }
            fresh.getOrNull()?.let { return@withLock it.also { memory[id] = it } }
            stored?.copy(offline = true)?.also { memory[id] = it } ?: throw fresh.exceptionOrNull()!!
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
            val results = ids.distinct().map { id ->
                async {
                    gate.withPermit { runCatchingCancellable { get(id, force) }.getOrNull() }
                        .also { onProgress(done.incrementAndGet(), ids.size) }
                }
            }.awaitAll()
            val loaded = results.filterNotNull()
            Batch(loaded.associateBy { it.schedule.id }, ids.distinct().size - loaded.size)
        }

    data class Batch(val schedules: Map<String, Loaded>, val failed: Int) {
        /** Najstarsze pobranie w zestawie (do podpisu "plany z dnia ..."). */
        val oldest: Long? get() = schedules.values.minOfOrNull { it.fetchedAt }
        val offline: Boolean get() = schedules.values.any { it.offline }
    }

    private suspend fun download(id: String, now: Long): Loaded = withContext(Dispatchers.IO) {
        val url = if (id.startsWith("n")) SchoolEndpoints.Timetable.teacherPlan(id) else SchoolEndpoints.Timetable.roomPlan(id)
        val bytes = client.newCall(Request.Builder().url(url).get().build()).readCancellable { resp ->
            if (!resp.isSuccessful) throw IOException("Plan $id: HTTP ${resp.code}")
            val body = resp.body ?: throw IOException("Plan $id: pusta odpowiedź")
            if (body.contentLength() > MAX_BYTES) throw IOException("Plan $id: za duża strona")
            body.source().use { source ->
                source.request(MAX_BYTES + 1)
                if (source.buffer.size > MAX_BYTES) throw IOException("Plan $id: za duża strona")
                source.buffer.readByteArray()
            }
        }
        val schedule = parse(id, bytes) ?: throw SchoolPageChangedException("plan $id")
        dir.mkdirs()
        val file = AtomicFile(File(dir, "$id.html"))
        val out = file.startWrite()
        try { out.write(bytes); file.finishWrite(out) } catch (e: IOException) { file.failWrite(out); throw e }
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
        private val ID = Regex("^[ns]\\d{1,4}$")
        const val MAX_AGE_MS = 24 * 60 * 60 * 1000L
        private const val PARALLEL = 6
        private const val MAX_BYTES = 1_000_000L
        private const val RETRY_DELAY_MS = 400L
    }
}
