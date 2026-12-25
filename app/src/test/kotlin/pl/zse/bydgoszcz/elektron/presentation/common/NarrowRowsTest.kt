package pl.zse.bydgoszcz.elektron.presentation.common

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import pl.zse.bydgoszcz.elektron.domain.model.DayOfWeek
import pl.zse.bydgoszcz.elektron.domain.model.Lesson
import pl.zse.bydgoszcz.elektron.domain.model.LessonGroup
import pl.zse.bydgoszcz.elektron.domain.model.LiveStatus
import pl.zse.bydgoszcz.elektron.domain.model.Substitution
import pl.zse.bydgoszcz.elektron.domain.model.TransitJourney
import pl.zse.bydgoszcz.elektron.domain.model.TransitRide
import pl.zse.bydgoszcz.elektron.presentation.common.theme.ElektronTheme
import pl.zse.bydgoszcz.elektron.presentation.schoolplans.PlanItemCard
import pl.zse.bydgoszcz.elektron.presentation.timetable.LessonRow
import pl.zse.bydgoszcz.elektron.presentation.timetable.TimetableViewModel
import pl.zse.bydgoszcz.elektron.presentation.timetable.WeekGrid
import pl.zse.bydgoszcz.elektron.presentation.timetable.breakableName
import pl.zse.bydgoszcz.elektron.presentation.transit.JourneyCard
import pl.zse.bydgoszcz.elektron.testutil.ComposeHost

/**
 * Wiersze z dopiskiem z prawej strony na małym ekranie i przy dużych literach: nazwy mają się zmieścić w całości i bez
 * łamania słów. Dawniej o układzie decydowała sama wielkość liter, więc na ekranie 320 dp zostawało "informat|yka".
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w360dp-h740dp-mdpi")
class NarrowRowsTest {
    /** Szerokość ekranu w dp i wielkość liter; przy ostatnich dwóch jest dość miejsca na dopisek z boku. */
    private val narrow = listOf(320 to 1f, 360 to 1.15f, 360 to 1.3f, 320 to 1.3f, 411 to 1.3f)
    private val wide = listOf(360 to 1f, 411 to 1.15f, 740 to 1.3f)

    private fun show(screen: Pair<Int, Float>, content: @Composable () -> Unit, check: (ComposeHost) -> Unit) {
        RuntimeEnvironment.setQualifiers("+w${screen.first}dp")
        RuntimeEnvironment.setFontScale(screen.second)
        ComposeHost { ElektronTheme(darkTheme = false) { Column(Modifier.padding(horizontal = 16.dp)) { content() } } }.use(check)
    }

    private fun ComposeHost.assertWhole(screen: Pair<Int, Float>, vararg texts: String) = texts.forEach { text ->
        val layout = written(text)
        assertEquals("$screen $text", emptyList<String>(), broken(text))
        val last = layout.lineCount - 1
        assertTrue("$screen $text: ucięte", !layout.multiParagraph.didExceedMaxLines && !layout.isLineEllipsized(last) &&
            (0..last).all { layout.getLineRight(it) <= layout.size.width + 1 })
    }

    /** [side] po prawej stronie [name] albo pod spodem. */
    private fun ComposeHost.assertPlace(screen: Pair<Int, Float>, name: String, side: String) {
        val (first, second) = listOf(name, side).map(::place)
        if (screen in wide) assertTrue("$screen $first $second", second.left >= first.right - 1)
        else assertTrue("$screen $first $second", second.top >= first.bottom - 1)
    }

    @Test fun lessonKeepsItsSubjectAndTeacher() = (narrow + wide).forEach { screen ->
        val group = LessonGroup("informatyka-1/2", "Ko", null, "J. Kowalski", "113", null, null, null)
        val lesson = Lesson("x", "o1", "1A", LocalDate.of(2027, 1, 12), DayOfWeek.WTOREK, 3, LocalTime.of(9, 50), LocalTime.of(10, 35), listOf(group), null, null)
        show(screen, { LessonRow(lesson, "Za 5 min", now = LocalTime.of(10, 0)) }) { host ->
            host.assertWhole(screen, "informatyka", "09:50-10:35", "zostało 35 min")
            host.assertPlace(screen, "informatyka", "09:50-10:35")
        }
    }

    /** Kafelki planu tygodnia: przy zwykłych literach słowa są w całości, przy dużych najdłuższe dzielą się z łącznikiem. */
    @Test fun weekTileKeepsWholeWords() = listOf(360 to 1f, 393 to 1f, 393 to 1.15f, 411 to 1f, 411 to 1.15f).forEach { screen ->
        val names = listOf("matematyka", "informatyka", "r_matematyka", "e_zdrowotna", "e_obywatel.", "j.niemiecki", "zaj wojskowe", "PracTechKomp", "Zaj.Prakt_1", "wf")
        val monday = LocalDate.of(2027, 1, 11)
        val week = names.chunked(2).mapIndexed { index, pair ->
            val date = monday.plusDays(index.toLong())
            TimetableViewModel.DayColumn(date, date.dayOfWeek, pair.mapIndexed { row, name ->
                val group = LessonGroup(name, "Ko", null, "J. Kowalski", "113", null, null, null)
                val from = LocalTime.of(8 + row, 0)
                Lesson("$index-$row", "o1", "1A", date, DayOfWeek.entries[index], row + 1, from, from.plusMinutes(45), listOf(group), null, null)
            })
        }
        RuntimeEnvironment.setQualifiers("+pl-w${screen.first}dp")
        RuntimeEnvironment.setFontScale(screen.second)
        ComposeHost { ElektronTheme(darkTheme = false) { WeekGrid(week, notes = emptyMap(), onNote = {}, onLessonClick = {}, now = LocalDateTime.of(2027, 1, 20, 9, 0)) } }.use { host ->
            names.forEach { name ->
                // Długa nazwa z krótkim początkiem ("r_matematyka") bywa zapisana w dwóch liniach.
                val shown = listOf(breakableName(name), breakableName(name, afterShort = true)).first { text -> host.texts().any { it.endsWith(text) } }
                host.assertWhole(screen, shown)
            }
        }
    }

    /** Skrócona lekcja (30 min) ma niski kafelek - mieszczą się w nim dwie linie, więc widać też, kto ma zastępstwo. */
    @Test fun shortenedLessonTileHasTwoLines() = listOf(360 to 1f, 411 to 1f, 360 to 1.15f, 411 to 1.3f).forEach { screen ->
        val day = LocalDate.of(2027, 1, 12)
        val change = Substitution("s", day, 1, "1A", null, "s. 105", "Adam Nowak", null, "Jan Kowalski")
        val lesson = Lesson("x", "o1", "1A", day, DayOfWeek.WTOREK, 1, LocalTime.of(9, 0), LocalTime.of(9, 30),
            listOf(LessonGroup("fizyka", "Ko", null, "J. Kowalski", "113", null, null, null)), null, change)
        val week = (-1L..3L).map(day::plusDays).map { TimetableViewModel.DayColumn(it, it.dayOfWeek, if (it == day) listOf(lesson) else emptyList()) }
        RuntimeEnvironment.setQualifiers("+pl-w${screen.first}dp")
        RuntimeEnvironment.setFontScale(screen.second)
        ComposeHost { ElektronTheme(darkTheme = false) { WeekGrid(week, notes = emptyMap(), onNote = {}, onLessonClick = {}, now = LocalDateTime.of(2027, 1, 20, 9, 0)) } }.use { host ->
            val tile = host.written(host.node("fizyka").config[SemanticsProperties.Text].single().text)
            assertEquals("$screen ${tile.layoutInput.text}", 2, tile.lineCount)
        }
    }

    @Test fun freeRoomKeepsItsName() = (narrow + wide).forEach { screen ->
        show(screen, {
            PlanItemCard("113", "Język angielski", trailing = "do 5. lekcji", onClickLabel = "Otwórz") {}
            PlanItemCard("10", "Centrum Informacji Medialnej", trailing = "do końca dnia", onClickLabel = "Otwórz") {}
        }) { host ->
            host.assertWhole(screen, "Język angielski", "do 5. lekcji", "Centrum Informacji Medialnej", "do końca dnia")
            host.assertPlace(screen, "Język angielski", "do 5. lekcji")
        }
    }

    @Test fun journeyKeepsItsStops() = (narrow + wide + (360 to 2f)).forEach { screen ->
        val now = 1_800_000_000_000L
        val trip = TransitJourney(listOf(TransitRide("69", "", "1", "Dworzec Autobusowy", "2", "Rondo Wielkopolskie", now + 13 * 60_000L, now + 25 * 60_000L)), 5, 400.0)
        show(screen, { JourneyCard(trip, now) }) { host ->
            host.assertWhole(screen, "Rondo Wielkopolskie", "Odjazd: Dworzec Autobusowy", "za 13 min")
            host.assertPlace(screen, "Rondo Wielkopolskie", "za 13 min")
        }
    }

    /** Między przystankiem a opóźnieniem na żywo zawsze jest odstęp - dawniej "Dworzec Autobusowy" stykał się ze znaczkiem. */
    @Test fun journeyLeavesSpaceBeforeLiveStatus() = (380..430 step 2).forEach { width ->
        val now = 1_800_000_000_000L
        val stop = "Odjazd: Dworzec Autobusowy"
        val trip = TransitJourney(listOf(TransitRide("5", "", "1", "Dworzec Autobusowy", "2", "Dworzec Główny", now + 16 * 60_000L, now + 25 * 60_000L)), 5, 400.0)
        show(width to 1f, { JourneyCard(trip, now, live = LiveStatus(-1, now + 15 * 60_000L)) }) { host ->
            val layout = host.written(stop)
            val end = host.place(stop).left + (0 until layout.lineCount).maxOf { layout.getLineRight(it) }
            val chip = host.place("1 min wcześniej").left - 16   // kropka, odstęp i margines znaczka
            assertTrue("$width: napis do $end, znaczek od $chip", chip - end >= 7)
        }
    }
}
