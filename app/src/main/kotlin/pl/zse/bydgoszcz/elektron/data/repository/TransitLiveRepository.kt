package pl.zse.bydgoszcz.elektron.data.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import pl.zse.bydgoszcz.elektron.domain.util.runCatchingCancellable
import pl.zse.bydgoszcz.elektron.domain.model.LiveDeparture
import pl.zse.bydgoszcz.elektron.domain.model.VehiclePosition
import pl.zse.bydgoszcz.elektron.domain.model.VehicleStop
import pl.zse.bydgoszcz.elektron.domain.model.VehicleTrack
import javax.inject.Inject
import javax.inject.Singleton
import java.io.IOException
import java.time.LocalTime
import kotlin.math.ceil

/**
 * Tablica odjazdów przystanku z BUSearch (te same dane co planer, bez nowego serwera): opóźnienia
 * śledzonych pojazdów. Tylko na widocznym ekranie Przejazdów i tylko dla kursów odjeżdżających
 * wkrótce - patrz TransitLive.
 */
@Singleton
class TransitLiveRepository @Inject constructor(private val client: OkHttpClient) {
    suspend fun departures(platformId: String, line: String): List<LiveDeparture> = withContext(Dispatchers.IO) {
        require(platformId.matches(Regex("[a-zA-Z0-9_-]{1,64}")))
        val url = "${BusearchProto.BASE}/stops/$platformId/departures".toHttpUrl().newBuilder()
            .addQueryParameter("line", line.take(32)).build().toString()
        parse(get(url, BusearchProto.DEPARTURES, 500_000, "Tablica odjazdów"))
    }

    /**
     * Pozycja pojazdu i jego przystanki (po dotknięciu kursu, co kilka sekund, dopóki okno jest otwarte).
     * Wysyłany jest tylko identyfikator pojazdu z tablicy odjazdów.
     */
    suspend fun vehicle(vehicleId: String): VehicleTrack = withContext(Dispatchers.IO) {
        require(vehicleId.matches(VEHICLE_ID))
        val base = "${BusearchProto.BASE}/vehicles/$vehicleId"
        val position = parseVehicle(get(base, BusearchProto.VEHICLE, 300_000, "Pozycja pojazdu"))
        val stops = runCatchingCancellable { parseEtas(get("$base/etas", BusearchProto.ETAS, 300_000, "Przystanki pojazdu")) }.getOrDefault(emptyList())
        VehicleTrack(position, stops, System.currentTimeMillis())
    }

    /**
     * Przebieg trasy po ulicach/torach (lat, lon), na której jest teraz pojazd (`/vehicles/{id}/route`).
     * Wysyłany jest tylko identyfikator pojazdu. null - BUSearch nie zna trasy (mapa łączy wtedy przystanki
     * prostymi odcinkami).
     */
    suspend fun route(vehicleId: String): List<Pair<Double, Double>>? = withContext(Dispatchers.IO) {
        require(vehicleId.matches(VEHICLE_ID))
        parseRoute(get("${BusearchProto.BASE}/vehicles/$vehicleId/route", BusearchProto.ROUTE, 1_000_000, "Trasa pojazdu"))
    }

    /**
     * Ostatnie odpowiedzi z ETagiem. Odjazdy (co minutę) i pozycja pojazdu (co 10 s) często się nie zmieniają -
     * wtedy BUSearch odpowiada 304 bez treści, a aplikacja używa zapamiętanej odpowiedzi.
     */
    private val recent = object : LinkedHashMap<String, Pair<String, JSONObject>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<String, JSONObject>>) = size > MAX_REMEMBERED
    }

    private suspend fun get(url: String, message: BusearchProto.Message, maxBytes: Long, what: String): JSONObject {
        val cached = synchronized(recent) { recent[url] }
        val request = Request.Builder().url(url).get().apply { cached?.let { header("If-None-Match", it.first) } }.build()
        var etag: String? = null
        val fresh = BusearchProto.fetch(client, request, message, maxBytes, what) { response -> etag = response.header("ETag") }
            ?: return cached?.second ?: throw IOException("$what: 304 bez zapamiętanej odpowiedzi")
        synchronized(recent) { etag?.takeIf { it.length <= 200 }?.let { recent[url] = it to fresh } ?: recent.remove(url) }
        return fresh
    }

    internal companion object {
        val VEHICLE_ID = Regex("[A-Za-z0-9_-]{1,32}")
        const val MAX_REMEMBERED = 24

        /**
         * API v2: {"vehicle": {...}}. Pozycja jest zawsze wyliczana przez BUSearch: z przejazdów przez przystanki
         * na żywo ("board") albo z rozkładu i opóźnienia ("timetable") - ta druga (i "positionImprecise") to [VehiclePosition.estimated].
         */
        fun parseVehicle(text: String): VehiclePosition = parseVehicle(JSONObject(text))
        fun parseVehicle(response: JSONObject): VehiclePosition {
            val o = response.getJSONObject("vehicle")
            val lat = o.getDouble("lat"); val lon = o.getDouble("lon")
            require(lat in -90.0..90.0 && lon in -180.0..180.0)
            return VehiclePosition(o.getString("vehicleId"), o.optString("line"), o.optString("type").equals("TRAM", ignoreCase = true),
                lat, lon, o.optDouble("bearing").takeIf { it.isFinite() }, o.optString("destination").takeIf { it.isNotBlank() },
                estimated = o.optString("positionSource") != "board" || o.optBoolean("positionImprecise"),
                stale = o.optBoolean("positionStale"), updatedAtMs = o.optLong("positionUpdatedAtMs").takeIf { it > 0 },
                routeVariantId = o.optString("routeVariantId").takeIf { it.isNotBlank() && it.length <= 64 })
        }

        /** API v2: {"points": [[lat, lon], ...], "stops": [...]}; za mało punktów - null. */
        fun parseRoute(text: String): List<Pair<Double, Double>>? = parseRoute(JSONObject(text))
        fun parseRoute(response: JSONObject): List<Pair<Double, Double>>? {
            val array = response.optJSONArray("points") ?: return null
            val points = (0 until minOf(array.length(), 5_000)).mapNotNull { j ->
                array.optJSONArray(j)?.let { p -> (p.optDouble(0) to p.optDouble(1)).takeIf { it.first in -90.0..90.0 && it.second in -180.0..180.0 } }
            }
            return points.takeIf { it.size >= 2 }
        }

        /** API v2: {"stops": [{id, name, lat, lon, passed, etaMinutes, plannedTime}]}. */
        fun parseEtas(text: String): List<VehicleStop> = parseEtas(JSONObject(text))
        fun parseEtas(response: JSONObject): List<VehicleStop> {
            val array = response.getJSONArray("stops")
            require(array.length() <= 200)
            return (0 until array.length()).mapNotNull { i -> runCatching {
                val o = array.getJSONObject(i)
                VehicleStop(o.getString("id"), o.optString("baseName").ifBlank { o.getString("name") }, o.getDouble("lat"), o.getDouble("lon"),
                    o.optBoolean("passed"), o.optDouble("etaMinutes").takeIf { it.isFinite() && it >= 0 }?.let { ceil(it).toInt() },
                    runCatching { LocalTime.parse(o.getString("plannedTime")) }.getOrNull())
            }.getOrNull() }
        }

        /** API v2: {"departures": [...]}; brak delayMinutes to opóźnienie nieznane, a nie "na czas". */
        fun parse(text: String): List<LiveDeparture> = parse(JSONObject(text))
        fun parse(response: JSONObject): List<LiveDeparture> {
            val array = response.getJSONArray("departures")
            require(array.length() <= 500)
            return (0 until array.length()).mapNotNull { i -> runCatching {
                val o = array.getJSONObject(i)
                // Kurs kończy się na tym przystanku - nie da się nim odjechać.
                if (o.optBoolean("arrivalOnly")) return@runCatching null
                val delay = if (o.has("delayMinutes") && !o.isNull("delayMinutes")) o.getInt("delayMinutes").also { require(it in -60..240) } else null
                LiveDeparture(o.getString("line").also { require(it.isNotBlank() && it.length <= 32) }, o.getLong("atMs"), delay,
                    live = o.optString("source") == "live",
                    vehicleId = o.optString("vehicleId").takeIf { it.matches(VEHICLE_ID) })
            }.getOrNull() }
        }
    }
}
