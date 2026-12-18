package pl.zse.bydgoszcz.elektron.data.repository

import pl.zse.bydgoszcz.elektron.domain.util.AppClock
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

/**
 * Tryb "Szkoła" w Przejazdach: które stanowiska przy szkole (do 1 km, ok. 50) warto pytać o kursy do danego celu.
 *
 * Pełne sprawdzenie pyta wszystkie stanowiska. Potem - przez [FULL_CHECK_DAYS] dni o podobnej porze dnia
 * (±[TIME_WINDOW_MINUTES] min) - tylko stanowiska do [NEAR_METERS] od szkoły i te, z których w ostatnich
 * [USEFUL_DAYS] dniach był kurs do tego celu. Gdy takie skrócone sprawdzenie nic nie znajdzie, od razu dochodzą
 * pozostałe stanowiska (i liczy się to jako pełne sprawdzenie). Kursy zależą od pory dnia, stąd osobne pełne
 * sprawdzenie np. rano i po lekcjach.
 */
internal object TransitPlatformSelection {
    const val NEAR_METERS = 500.0
    const val USEFUL_DAYS = 14L
    const val FULL_CHECK_DAYS = 7L
    const val TIME_WINDOW_MINUTES = 180
    private const val DAY_MS = 24 * 60 * 60_000L

    /** [first] - pytane od razu; [rest] - tylko gdy [first] nic nie znajdzie (puste przy pełnym sprawdzeniu). */
    data class Selection(val first: List<String>, val rest: List<String>) {
        val full: Boolean get() = rest.isEmpty()
    }

    /**
     * [candidates] - id stanowisk z odległością od szkoły (m). Kolejność: z kursem do celu, potem od najbliższego.
     * Stanowisko z kursem, którego wszystkie linie do celu są już na bliższym pytanym stanowisku, idzie do [Selection.rest]:
     * ten sam pojazd przejeżdża przez bliższy przystanek (np. 33N z trzech kolejnych przystanków).
     */
    fun select(candidates: List<Pair<String, Double>>, entry: TransitPlatformMemory.Entry?, nowMs: Long, zone: ZoneId = AppClock.schoolZone): Selection {
        val sorted = candidates.sortedBy { it.second }
        val useful = entry?.useful.orEmpty().filterValues { nowMs - it in 0 until USEFUL_DAYS * DAY_MS }.keys
        val ordered = sorted.sortedBy { if (it.first in useful) 0 else 1 }.map { it.first }
        if (needsFullCheck(entry, nowMs, zone)) return Selection(ordered, emptyList())
        val near = sorted.filter { it.second <= NEAR_METERS }.map { it.first }.toSet()
        val lines = entry?.lines.orEmpty()
        val covered = near.flatMapTo(HashSet()) { lines[it].orEmpty() }
        val chosen = HashSet(near)
        sorted.forEach { (id, _) ->
            if (id !in useful || id in near) return@forEach
            val own = lines[id]
            // Bez zapamiętanych linii (starszy zapis) - pytamy jak dotąd.
            if (own.isNullOrEmpty() || !covered.containsAll(own)) { chosen += id; own?.let(covered::addAll) }
        }
        val (first, rest) = ordered.partition { it in chosen }
        return Selection(first, rest)
    }

    fun needsFullCheck(entry: TransitPlatformMemory.Entry?, nowMs: Long, zone: ZoneId = AppClock.schoolZone): Boolean {
        val checks = entry?.fullChecks.orEmpty()
        val minute = minuteOfDay(nowMs, zone)
        return checks.none { at ->
            nowMs - at in 0 until FULL_CHECK_DAYS * DAY_MS && circularDistance(minute, minuteOfDay(at, zone)) <= TIME_WINDOW_MINUTES
        }
    }

    private fun minuteOfDay(ms: Long, zone: ZoneId): Int = Instant.ofEpochMilli(ms).atZone(zone).toLocalTime().let { it.hour * 60 + it.minute }

    private fun circularDistance(a: Int, b: Int): Int = minOf(abs(a - b), 24 * 60 - abs(a - b))
}

/**
 * Pamięć stanowisk dla każdego celu (klucz jak wiedza w [TransitJourneyRepository]): z których był kurs (id -> kiedy)
 * i kiedy były pełne sprawdzenia. Zapis w pliku, żeby skrócone sprawdzanie działało też po ponownym uruchomieniu
 * aplikacji; bez pliku (testy) - tylko w pamięci.
 */
internal class TransitPlatformMemory(private val file: File?) {
    /** [lines] - linie do celu z danego stanowiska (z ostatniego kursu). */
    data class Entry(val useful: Map<String, Long>, val fullChecks: List<Long>, val lines: Map<String, Set<String>> = emptyMap())

    private val entries = mutableMapOf<String, Entry>()
    private var loaded = false

    @Synchronized fun get(key: String): Entry? { load(); return entries[key] }

    /** Wynik pełnego (albo skróconego) sprawdzenia: stanowiska z kursem dostają bieżący czas. */
    @Synchronized fun record(key: String, usefulNow: Collection<String>, full: Boolean, nowMs: Long, linesNow: Map<String, Set<String>> = emptyMap()) {
        load()
        val old = entries[key]
        val maxAge = TransitPlatformSelection.USEFUL_DAYS * 24 * 60 * 60_000L
        val useful = old?.useful.orEmpty().filterValues { nowMs - it in 0 until maxAge } + usefulNow.associateWith { nowMs }
        val checks = (old?.fullChecks.orEmpty() + listOfNotNull(nowMs.takeIf { full })).takeLast(MAX_CHECKS)
        // Linie sumowane (pora dnia zmienia linie, np. nocne), tylko dla stanowisk wciąż z kursem.
        val lines = useful.keys.associateWith { id -> old?.lines?.get(id).orEmpty() + linesNow[id].orEmpty() }.filterValues { it.isNotEmpty() }
        entries[key] = Entry(useful, checks, lines)
        // Najwyżej kilkanaście celów (dawne cele wypadają).
        while (entries.size > MAX_ENTRIES) entries.remove(entries.minByOrNull { (_, e) -> e.fullChecks.maxOrNull() ?: 0L }!!.key)
        save()
    }

    private fun load() {
        if (loaded) return
        loaded = true
        val f = file?.takeIf { it.isFile && it.length() < 500_000 } ?: return
        runCatching {
            val root = JSONObject(f.readText())
            if (root.optInt("v") != 1) return
            val map = root.getJSONObject("entries")
            map.keys().forEach { key ->
                val e = map.getJSONObject(key)
                val useful = e.getJSONObject("useful").let { u -> u.keys().asSequence().associateWith { u.getLong(it) } }
                val checks = e.getJSONArray("full").let { a -> (0 until a.length()).map { a.getLong(it) } }
                val lines = e.optJSONObject("lines")?.let { l -> l.keys().asSequence().associateWith { id ->
                    l.getJSONArray(id).let { a -> (0 until a.length()).mapTo(HashSet()) { a.getString(it) } } } }.orEmpty()
                entries[key] = Entry(useful, checks, lines)
            }
        }.onFailure { entries.clear() }
    }

    private fun save() {
        val f = file ?: return
        runCatching {
            val map = JSONObject()
            entries.forEach { (key, e) ->
                map.put(key, JSONObject().put("useful", JSONObject(e.useful as Map<*, *>)).put("full", JSONArray(e.fullChecks))
                    .put("lines", JSONObject().apply { e.lines.forEach { (id, l) -> put(id, JSONArray(l.sorted())) } }))
            }
            val atomic = AtomicFile(f)
            val out = atomic.startWrite()
            try { out.write(JSONObject().put("v", 1).put("entries", map).toString().toByteArray()); atomic.finishWrite(out) }
            catch (e: Exception) { atomic.failWrite(out); throw e }
        }
    }

    companion object {
        private const val MAX_CHECKS = 12
        private const val MAX_ENTRIES = 16
    }
}
