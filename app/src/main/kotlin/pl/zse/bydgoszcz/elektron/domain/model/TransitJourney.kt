package pl.zse.bydgoszcz.elektron.domain.model

import kotlin.math.*

/** Fixed school location from the map linked by the school's contact page. */
object SchoolTransit {
    const val LATITUDE = 53.1233851
    const val LONGITUDE = 18.0266431
    const val BUFFER_MINUTES = 2
    fun distance(latitude: Double, longitude: Double): Double {
        return distanceBetween(LATITUDE, LONGITUDE, latitude, longitude)
    }
    fun distanceBetween(fromLatitude: Double, fromLongitude: Double, latitude: Double, longitude: Double): Double {
        val a = Math.toRadians(latitude - fromLatitude)
        val b = Math.toRadians(longitude - fromLongitude)
        val h = sin(a / 2).pow(2) + cos(Math.toRadians(fromLatitude)) * cos(Math.toRadians(latitude)) * sin(b / 2).pow(2)
        return 6371000 * 2 * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }
    /** Zapas na przebieg ulic i spokojny marsz, wspólny dla obu kierunków. */
    const val DETOUR = 1.3
    fun walkMinutes(distanceMeters: Double): Int = ceil(distanceMeters * DETOUR / 75.0).toInt().coerceAtLeast(1)
}

data class TransitRide(val line: String, val direction: String, val fromId: String, val fromName: String,
    val toId: String, val toName: String, val departureMs: Long, val arrivalMs: Long)

/**
 * Połączenie. Ze szkoły: [walkMinutes] to dojście ze szkoły do pierwszego przystanku.
 * Do szkoły: dojście z ostatniego przystanku do szkoły, a [schoolArrivalMs] - kiedy będziesz w szkole.
 */
data class TransitJourney(val rides: List<TransitRide>, val walkMinutes: Int, val distanceMeters: Double, val walkAvailable: Boolean = true, val walkPending: Boolean = false,
    val schoolArrivalMs: Long? = null) {
    val departureMs get() = rides.first().departureMs
    val arrivalMs get() = rides.last().arrivalMs
    val transfers get() = rides.size - 1
    // One departure can appear in several direct/transfer variants from the planner.
    val key = rides.first().let { "${it.line}:${it.fromId}:${it.departureMs}" }
    fun reachable(nowMs: Long) = departureMs >= nowMs + (walkMinutes + SchoolTransit.BUFFER_MINUTES) * 60_000L
    /** Ze szkoły: kiedy najpóźniej wyjść, żeby spokojnie zdążyć (dojście i zapas); [departure] - odjazd z opóźnieniem. */
    fun leaveSchoolMs(departure: Long = departureMs) = departure - (walkMinutes + SchoolTransit.BUFFER_MINUTES) * 60_000L
}

object TransitJourneys {
    // For already ranked repository results: filtering preserves arrival order without sorting again.
    // [live] - opóźnienia: spóźniony kurs zostaje na liście do faktycznego odjazdu.
    fun upcoming(ranked: List<TransitJourney>, nowMs: Long, preferredOrigin: TransitDestination? = null, allowTransfers: Boolean = true,
        live: Map<String, LiveStatus> = emptyMap()): List<TransitJourney> =
        ranked.filter { TransitLive.expected(it, live) > nowMs && (allowTransfers || it.transfers == 0) &&
            (preferredOrigin == null || it.rides.first().fromId in preferredOrigin.stopIds) }

    /**
     * Ze szkoły przy "Szkoła" (najbliższe przystanki, bez wybranego): tylko kursy, na które da się
     * dojść przed odjazdem (z opóźnieniem na żywo). Dawniej lista zaczynała się od "za 1 min" z dojściem
     * 17 min na dalszy przystanek. Przy wybranym przystanku kurs zostaje do odjazdu ("Pospiesz się").
     */
    fun walkable(journeys: List<TransitJourney>, nowMs: Long, live: Map<String, LiveStatus> = emptyMap()): List<TransitJourney> =
        journeys.filter { it.schoolArrivalMs != null || TransitLive.expected(it, live) - it.walkMinutes * 60_000L >= nowMs }

    /**
     * Jak długo po godzinie z rozkładu kurs zostaje w wyniku (scalanie stron, zapis, nowe sprawdzenie). Spóźniony
     * kurs widać na ekranie do faktycznego odjazdu ([upcoming] z opóźnieniem na żywo); dawniej przy dociąganiu
     * kolejnych kursów znikał w chwili odjazdu z rozkładu, choć miał jeszcze "za 2 min".
     */
    const val LATE_KEEP_MS = 15 * 60_000L

    /** Do szkoły: kolejne odjazdy z Twojego przystanku, przy tej samej godzinie najpierw szybszy. */
    fun rankToSchool(journeys: List<TransitJourney>, nowMs: Long, allowTransfers: Boolean = true): List<TransitJourney> =
        journeys.filter { it.departureMs > nowMs - LATE_KEEP_MS && (allowTransfers || it.transfers == 0) }
            .groupBy { it.key }.values.map { variants ->
                variants.minWith(compareBy<TransitJourney> { it.schoolArrivalMs ?: it.arrivalMs }.thenBy { it.transfers })
            }.sortedWith(compareBy<TransitJourney> { it.departureMs }.thenBy { it.schoolArrivalMs ?: it.arrivalMs }
                .thenBy { it.rides.first().line })

    /** Zapas, z jakim dojazd ma być w szkole przed lekcją - od tego kursu zaczyna się lista. */
    const val SCHOOL_MARGIN_MINUTES = 10L

    /**
     * Do szkoły: od którego kursu (indeks w liście po odjeździe) zacząć. [marginMinutes] null (domyślnie,
     * Ustawienia → Przejazdy) - od najbliższego. Inaczej ostatni, który dociera co najmniej tyle minut
     * przed lekcją; gdy żaden - ostatni na czas; gdy i takiego nie ma albo brak lekcji - pierwszy.
     * Wcześniejsze kursy są nad nim, po "Pokaż wcześniejsze".
     */
    fun anchorToSchool(journeys: List<TransitJourney>, lessonStartMs: Long?, live: Map<String, LiveStatus> = emptyMap(),
        marginMinutes: Int? = SCHOOL_MARGIN_MINUTES.toInt()): Int {
        lessonStartMs ?: return 0
        marginMinutes ?: return 0
        fun at(trip: TransitJourney) = (trip.schoolArrivalMs ?: trip.arrivalMs) + delayMs(trip, live)
        val margin = journeys.indexOfLast { at(it) <= lessonStartMs - marginMinutes * 60_000L }
        if (margin >= 0) return margin
        return journeys.indexOfLast { at(it) <= lessonStartMs }.coerceAtLeast(0)
    }

    /**
     * Nowe sprawdzenie pyta planer od teraz, więc nie zawiera kursów po godzinie z rozkładu. Spóźniony kurs,
     * który według danych na żywo jeszcze nie odjechał, przechodzi z poprzedniego wyniku.
     */
    fun stillComing(previous: List<TransitJourney>, fresh: List<TransitJourney>, nowMs: Long, live: Map<String, LiveStatus>): List<TransitJourney> {
        val known = fresh.mapTo(HashSet()) { it.key }
        return previous.filter { it.key !in known && it.departureMs <= nowMs && TransitLive.expected(it, live) > nowMs }
    }

    /** Przesunięcie dotarcia o opóźnienie pierwszego kursu (przybliżenie - autobus nadrabia rzadko). */
    fun delayMs(trip: TransitJourney, live: Map<String, LiveStatus>): Long =
        live[trip.key]?.let { it.expectedMs - trip.departureMs } ?: 0L

    /**
     * Keep a departure visible until it leaves, even after the walking deadline passes. Kursy po godzinie z rozkładu
     * zostają przez [LATE_KEEP_MS] - o tym, czy są na ekranie, decyduje [upcoming] z opóźnieniem na żywo.
     */
    fun rank(journeys: List<TransitJourney>, nowMs: Long, preferredOrigin: TransitDestination? = null, allowTransfers: Boolean = true): List<TransitJourney> {
        return journeys.filter { it.departureMs > nowMs - LATE_KEEP_MS && (allowTransfers || it.transfers == 0) &&
            (preferredOrigin == null || it.rides.first().fromId in preferredOrigin.stopIds)
        }.groupBy { it.key }.values.map { variants ->
            variants.minWith(compareBy<TransitJourney> { it.arrivalMs }.thenBy { it.transfers })
        }.sortedWith(compareBy<TransitJourney> { it.arrivalMs }.thenBy { it.departureMs }
            .thenBy { it.rides.first().line }.thenBy { it.rides.first().fromId })
    }
}
