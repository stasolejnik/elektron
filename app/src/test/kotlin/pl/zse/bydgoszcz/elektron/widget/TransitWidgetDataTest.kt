package pl.zse.bydgoszcz.elektron.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import pl.zse.bydgoszcz.elektron.data.repository.TransitJourneyRepository
import pl.zse.bydgoszcz.elektron.domain.model.DayOfWeek
import pl.zse.bydgoszcz.elektron.domain.model.Lesson
import pl.zse.bydgoszcz.elektron.domain.model.TransitDestination
import pl.zse.bydgoszcz.elektron.domain.model.TransitDirection
import pl.zse.bydgoszcz.elektron.domain.model.TransitJourney
import pl.zse.bydgoszcz.elektron.domain.model.TransitPreferences
import pl.zse.bydgoszcz.elektron.domain.model.TransitRide
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** Widżet Przejazdy: kierunek według pory, tylko pasujący wynik, od najbliższego kursu albo z zapasem przed lekcją. */
class TransitWidgetDataTest {
    private val zone = ZoneId.of("Europe/Warsaw")
    private val day = LocalDate.of(2026, 11, 3)
    private val home = TransitDestination("Dworzec Główny", listOf("100", "101"), 53.13, 18.0)
    private val prefs = TransitPreferences(destination = home, enabled = true)
    private val lessons = listOf(lesson(1, "08:00", "08:45"), lesson(7, "13:40", "14:25"))

    private fun lesson(n: Int, from: String, to: String) = Lesson("$day-$n", "o3", "1D", day, DayOfWeek.WTOREK, n,
        LocalTime.parse(from), LocalTime.parse(to), emptyList(), null, null)
    private fun at(time: String) = LocalDateTime.of(day, LocalTime.parse(time))
    private fun ms(time: String) = at(time).atZone(zone).toInstant().toEpochMilli()
    private fun trip(line: String, dep: String, atSchool: String? = null, from: String = "Rycerska", to: String = "Dworzec Główny",
        walk: Int = 0, arrival: String? = null) = TransitJourney(
        listOf(TransitRide(line, "Kierunek", "41", from, "100", to, ms(dep), arrival?.let(::ms) ?: (ms(dep) + 10 * 60_000L))), walk, 0.0,
        schoolArrivalMs = atSchool?.let(::ms))
    private fun result(direction: TransitDirection, journeys: List<TransitJourney>, fetched: String) =
        TransitJourneyRepository.Result(home.key, journeys, ms(fetched), direction = direction)
    private fun ready(state: TransitWidgetData.State) = state as TransitWidgetData.State.Ready

    @Test fun withoutYourStopTheWidgetExplainsWhatToDo() {
        val state = TransitWidgetData.build(TransitPreferences(enabled = true), lessons, null, at("07:00"), zone)
        assertEquals(TransitWidgetData.State.Message("Wybierz swój przystanek w Ustawieniach → Przejazdy.", "transit"), state)
        val off = TransitWidgetData.build(TransitPreferences(destination = home), lessons, null, at("07:00"), zone)
        assertEquals(TransitWidgetData.State.Message("Włącz Przejazdy w Ustawieniach → Przejazdy.", "dashboard"), off)
    }

    @Test fun directionFollowsTheTimeOfDayAndOnlyAMatchingResultIsShown() {
        val fromSchool = result(TransitDirection.FROM_SCHOOL, listOf(trip("5", "15:00", walk = 4)), "14:30")
        // Rano dojazd do szkoły - wynik powrotu z wczoraj się nie liczy.
        val morning = ready(TransitWidgetData.build(prefs, lessons, fromSchool, at("07:00"), zone))
        assertTrue(morning.toSchool)
        assertEquals("Do szkoły", morning.title)
        assertEquals("Z: Dworzec Główny", morning.subtitle)
        // W ciągu dnia widżet sam sprawdza połączenia - bez prośby o dotknięcie; nocą (bez automatycznego sprawdzania) - prośba.
        assertEquals("Sprawdzam połączenia…", morning.empty)
        assertEquals("Dotknij, aby sprawdzić połączenia.", ready(TransitWidgetData.build(prefs, lessons, fromSchool, at("05:30"), zone)).empty)
        // Po połowie dnia lekcji - powrót: przystanek, na którym wsiadasz, i kiedy będziesz na miejscu (bez "wyjdź o…").
        val afternoon = ready(TransitWidgetData.build(prefs, lessons, fromSchool, at("14:40"), zone))
        assertEquals("Ze szkoły", afternoon.title)
        assertEquals("Do: Dworzec Główny · sprawdzono 14:30", afternoon.subtitle)
        val row = afternoon.rows.single()
        assertEquals(listOf("5", "Rycerska", "za 20 min", "15:00", "przyjazd 15:10"),
            listOf(row.line, row.stop, row.until, row.time, row.detail))
        // Przy jednym wybranym przystanku przy szkole - kierunek pojazdu (nazwa przystanku powtarzałaby się w każdym wierszu).
        val rycerska = TransitDestination("Rycerska", listOf("41"), 53.12, 18.0)
        val strict = ready(TransitWidgetData.build(prefs.copy(preferredOrigin = rycerska), lessons,
            fromSchool.copy(originKey = prefs.copy(preferredOrigin = rycerska).originKey), at("14:40"), zone)).rows.single()
        assertEquals("Kierunek", strict.stop)
        assertTrue(strict.arrow)
    }

    @Test fun toSchoolStartsWithTheNearestRideOrTheOneWithTheChosenMargin() {
        val trips = listOf(trip("8", "07:00", "07:23", to = "Jagiellońska - Łużycka", arrival = "07:20"), trip("8", "07:15", "07:38"),
            trip("5", "07:30", "07:48"), trip("5", "07:40", "07:58"))
        val saved = result(TransitDirection.TO_SCHOOL, trips, "06:50")
        val nearest = ready(TransitWidgetData.build(prefs, lessons, saved, at("06:55"), zone))
        assertEquals(listOf("za 5 min", "za 20 min", "za 35 min", "za 45 min"), nearest.rows.map { it.until })
        // Przystanek przy szkole, godzina wysiadki i zapas do lekcji o 8:00 (z dojściem) - jak w zakładce.
        assertEquals("Jagiellońska - Łużycka", nearest.rows.first().stop)
        assertEquals("przyjazd 07:20 · zapas 37 min", nearest.rows.first().detail)
        // "Kursy na czas przed lekcją" 10 min: od kursu, który jest na miejscu o 07:48.
        val margin = ready(TransitWidgetData.build(prefs.copy(arrivalMarginMinutes = 10), lessons, saved, at("06:55"), zone))
        assertEquals(listOf("07:30", "07:40"), margin.rows.map { it.time })
    }

    /** Ze szkoły wynik jest według przyjazdu do celu - widżet pokazuje od najbliższego odjazdu. */
    @Test fun slackIsNeverCountedToTomorrowsLesson() {
        // Jedna lekcja dziś i jedna jutro: po rozpoczęciu dzisiejszej widżet do połowy lekcji nadal pokazuje dojazd.
        val today = lesson(1, "08:00", "08:45")
        val lessons = listOf(today, today.copy(id = "jutro", date = day.plusDays(1)))
        val rides = result(TransitDirection.TO_SCHOOL, listOf(trip("5", "07:20", atSchool = "07:35"), trip("5", "08:15", atSchool = "08:35")), "07:09")
        val before = ready(TransitWidgetData.build(prefs, lessons, rides, at("07:10"), zone))
        assertEquals("przyjazd 07:30 · zapas 25 min", before.rows.first().detail)
        val during = ready(TransitWidgetData.build(prefs, lessons, rides, at("08:10"), zone))
        assertTrue(during.toSchool)
        assertEquals("przyjazd 08:25", during.rows.single().detail)
    }

    @Test fun ridesFromSchoolAreOrderedByDeparture() {
        val later = trip("77", "15:16", arrival = "15:24")
        val sooner = trip("8", "15:13", arrival = "15:30")
        val saved = result(TransitDirection.FROM_SCHOOL, listOf(later, sooner), "15:02")
        assertEquals(listOf("8", "77"), ready(TransitWidgetData.build(prefs, lessons, saved, at("15:02"), zone)).rows.map { it.line })
    }

    @Test fun refreshingAndFailureAreShownInTheSubtitle() {
        val saved = result(TransitDirection.FROM_SCHOOL, listOf(trip("5", "15:00")), "14:30")
        assertEquals("Do: Dworzec Główny · sprawdzam…", ready(TransitWidgetData.build(prefs, lessons, saved, at("14:40"), zone,
            TransitWidgetData.Status(refreshing = true))).subtitle)
        val failed = ready(TransitWidgetData.build(prefs, lessons, null, at("14:40"), zone, TransitWidgetData.Status(failed = true)))
        assertEquals("Do: Dworzec Główny · nie udało się odświeżyć", failed.subtitle)
        assertEquals("Nie udało się sprawdzić połączeń. Dotknij, aby spróbować ponownie.", failed.empty)
        // W trakcie sprawdzania - informacja, bez wezwania do dotknięcia.
        assertEquals("Sprawdzam połączenia…", ready(TransitWidgetData.build(prefs, lessons, null, at("14:40"), zone, TransitWidgetData.Status(refreshing = true))).empty)
    }

    @Test fun matchingResultWithoutRidesSaysNoRidesInsteadOfChecking() {
        // Wszystkie kursy odjechały, a do kolejnego sprawdzenia jeszcze trochę - nic nie jest pobierane.
        val saved = result(TransitDirection.FROM_SCHOOL, listOf(trip("5", "15:00")), "14:30")
        assertEquals("Brak nadchodzących połączeń. Dotknij, aby sprawdzić.",
            ready(TransitWidgetData.build(prefs, lessons, saved, at("15:05"), zone)).empty)
        assertEquals("Sprawdzam połączenia…", ready(TransitWidgetData.build(prefs, lessons, saved, at("15:05"), zone,
            TransitWidgetData.Status(refreshing = true))).empty)
    }

    @Test fun departedRidesDisappearAndTheWidgetRedrawsEveryMinuteWhileItShowsRides() {
        val saved = result(TransitDirection.FROM_SCHOOL, listOf(trip("5", "15:00"), trip("67", "16:30"), trip("33N", "23:07")), "14:30")
        val state = ready(TransitWidgetData.build(prefs, lessons, saved, at("15:05"), zone))
        // Odjechane znikają, nocny kurs za ponad 3 godziny też się nie pokazuje.
        assertEquals(listOf("67"), state.rows.map { it.line })
        assertEquals("za 1 h 25 min", state.rows.single().until)
        assertEquals(at("15:06"), TransitWidgetData.nextTick(state, at("15:05:30")))
        val empty = ready(TransitWidgetData.build(prefs, lessons, saved, at("16:40"), zone))
        assertTrue(empty.rows.isEmpty())
        // Bez kursów - za 5 min (widżet sam poprosi o odświeżenie, z limitem w odświeżaczu).
        assertEquals(at("16:45"), TransitWidgetData.nextTick(empty, at("16:40")))
    }

    @Test fun onlyTodaysActiveLessonsTriggerAutomaticQueries() {
        val now = at("10:00")
        assertTrue(TransitWidgetData.autoRefresh(lessons, now))
        assertFalse(TransitWidgetData.autoRefresh(lessons.map { it.copy(date = day.plusDays(1)) }, now))
        assertFalse(TransitWidgetData.autoRefresh(lessons.map { it.copy(hidden = true) }, now))
        assertFalse(TransitWidgetData.autoRefresh(lessons.map { it.copy(personalDayOff = true) }, now))
        val rest = ready(TransitWidgetData.build(prefs, emptyList(), null, now, zone))
        assertTrue(rest.empty.orEmpty().contains("Dziś bez lekcji"))
        assertEquals(day.plusDays(1).atTime(6, 0), TransitWidgetData.nextTick(rest, now))
        val night = ready(TransitWidgetData.build(prefs, lessons, null, at("23:30"), zone))
        assertEquals(day.plusDays(1).atTime(6, 0), TransitWidgetData.nextTick(night, at("23:30")))
    }
}
