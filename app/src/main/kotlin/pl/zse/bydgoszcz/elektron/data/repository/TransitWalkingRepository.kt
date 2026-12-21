package pl.zse.bydgoszcz.elektron.data.repository

import okhttp3.OkHttpClient
import pl.zse.bydgoszcz.elektron.domain.model.SchoolTransit
import pl.zse.bydgoszcz.elektron.domain.model.TransitDestination
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Dojście ze szkoły do przystanku - szacowane na telefonie z odległości w linii prostej (z zapasem na ulice),
 * bez zewnętrznego planera tras pieszych. Dawniej trasy liczył serwer FOSSGIS (routing.openstreetmap.de);
 * odkąd karta nie pokazuje "Wyjdź o…", dojście służy tylko do pominięcia kursów, na które z dalszych
 * przystanków przy "Szkoła" nie da się zdążyć - do tego wystarcza oszacowanie, a żadne dane nie wychodzą z telefonu.
 */
@Singleton
class TransitWalkingRepository @Inject constructor() {
    /** Zgodność z testami i dawnym konstruktorem (klient sieci nie jest już używany). */
    @Suppress("UNUSED_PARAMETER")
    internal constructor(client: OkHttpClient?, cacheFile: File? = null, elapsedMs: () -> Long = { 0L }) : this()

    data class Path(val minutes: Int, val distanceMeters: Double, val savedAt: Long)

    /** Oszacowanie dla przystanków (klucz - identyfikator stanowiska). */
    fun cachedFromSchool(stops: List<TransitDestination>): Map<String, Path> = buildMap {
        val now = System.currentTimeMillis()
        stops.forEach { stop ->
            val path = estimate(stop, now)
            stop.stopIds.forEach { put(it, path) }
        }
    }

    @Suppress("RedundantSuspendModifier")
    suspend fun fromSchool(stops: List<TransitDestination>): Map<String, Path> = cachedFromSchool(stops)

    /** Bez sieci nie ma czego ponawiać. */
    fun retryDue(): Boolean = false

    companion object {
        internal fun estimate(stop: TransitDestination, now: Long = 0L): Path {
            val direct = SchoolTransit.distance(stop.latitude, stop.longitude)
            return Path(SchoolTransit.walkMinutes(direct), direct * SchoolTransit.DETOUR, now)
        }
    }
}
