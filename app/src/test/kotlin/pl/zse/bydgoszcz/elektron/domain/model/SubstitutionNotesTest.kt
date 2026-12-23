package pl.zse.bydgoszcz.elektron.domain.model

import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pl.zse.bydgoszcz.elektron.data.mapper.ClasslessSubstitutions
import pl.zse.bydgoszcz.elektron.data.mapper.SubstitutionMapper
import pl.zse.bydgoszcz.elektron.data.remote.parser.ZastepstwaParser
import java.time.LocalDate
import java.time.LocalTime

/**
 * Wpis bez zastępcy, którego uwagi mówią o lekcji albo o zwolnieniu tylko części uczniów.
 * Układ i brzmienie wpisów jak na zapisanych stronach szkoły, klasy i nazwiska zmienione.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SubstitutionNotesTest {
    private val day = LocalDate.of(2026, 12, 9)
    private val first = LessonGroup("mat-1/2", "Ko", null, "J.Kowalski", "105", null, null, null)
    private val second = LessonGroup("mat-2/2", "Te", null, "A.Testowa", "211", null, null, null)

    /** Wiersze strony szkoły -> parser -> zapis w bazie -> model aplikacji. */
    private fun page(teacher: String, vararg rows: String): List<Substitution> {
        val html = "<table><tr><td>Zastępstwa w dniu 09.12.2026 środa</td></tr><tr><td>$teacher</td></tr>" +
            "<tr><td>lekcja</td><td>opis</td><td>zastępca</td><td>uwagi</td></tr>${rows.joinToString("")}</table>"
        val parsed = ZastepstwaParser.parseDetailed(Jsoup.parse(html))
        assertTrue("strona odczytana w całości", parsed.incompleteDates.isEmpty())
        val fromNotes = ClasslessSubstitutions.fromNotes(parsed.classless, setOf("1A", "1B", "1C")) { _, _, _ -> true }
        return (parsed.items + fromNotes).map { SubstitutionMapper.toDomain(SubstitutionMapper.toEntity(it)!!) }
    }

    private fun row(lesson: Int, description: String, substitute: String, notes: String) =
        "<tr><td>$lesson</td><td>$description</td><td>$substitute</td><td>$notes</td></tr>"

    private fun lesson(number: Int, from: LocalTime, groups: List<LessonGroup>, subs: List<Substitution>, cls: String = "1A") =
        Lesson("l$number", "o1", cls, day, DayOfWeek.SRODA, number, from, from.plusMinutes(45), groups, null,
            LessonGroups.pickSubstitution(subs, groups), subs)

    /**
     * 1. lekcja, grupa 1: "Okienko dla uczniów", a w uwagach sala i "złączenie grup" (grupa 2 ma na tej lekcji zastępstwo w tej
     * samej sali). Oczekiwane: grupa 1 ma lekcję o 8:00 i przypomnienie przed nią, a nie przed 2. lekcją.
     */
    @Test fun joinedGroupsOnTheFirstLessonAreNotAFreePeriod() {
        val subs = page("Jan Kowalski", row(1, "1 A(1) - Okienko dla uczniów", "", "s. 211, za nieobecny oddział, złączenie grup, p. Testowa"))
        val one = lesson(1, LocalTime.of(8, 0), listOf(first), subs.filter { it.lessonNumber == 1 })
        val two = lesson(2, LocalTime.of(8, 55), listOf(first), emptyList())
        val reminder = LessonReminders.next(listOf(one, two), day.atTime(6, 0), ReminderSettings(ReminderMode.FIRST, 10))
        assertEquals("przypomnienie o pierwszej lekcji", 1, reminder?.lesson?.number)
        assertTrue("grupy złączone w sali 211 mają lekcję", SubstitutionDisplay.takesPlace(one))
    }

    /** "Okienko" po nieobecnym nauczycielu, ale na tę godzinę szkoła przeniosła inną lekcję - lekcja się odbywa (CHANGELOG 1.0.3: "lekcja przeniesiona na tę godzinę bez zmian"). */
    @Test fun lessonMovedIntoTheFreePeriodIsHeld() {
        val sub = page("Jan Kowalski", row(4, "1 A(1) - Okienko dla uczniów", "", "sys.baz.dan. z p. Testowa - przeniesione z 0h lek.")).single()
        assertFalse("lekcja przeniesiona na tę godzinę liczy się jako okienko", SubstitutionDisplay.freesLesson(sub))
        // Nagłówkiem jest uwaga o lekcji: "Za 10 min: Okienko dla uczniów" przeczyłoby temu, że lekcja jest.
        assertEquals("sys.baz.dan. z p. Testowa - przeniesione z 0h lek.", SubstitutionDisplay.headline(sub))
        assertEquals("Okienko dla uczniów", SubstitutionDisplay.notes(sub))
    }

    /** Uwaga o innej godzinie nie znaczy, że w okienku jest lekcja. O tej samej - znaczy. */
    @Test fun lessonAtAnotherHourKeepsTheFreePeriod() {
        fun frees(notes: String) = SubstitutionDisplay.freesLesson(page("Jan Kowalski", row(2, "1 A - Okienko dla uczniów", "", notes)).single())
        assertTrue(frees("Na 1 godz. lekcyjnej-matematyka z p. Testowa za 8.lek."))
        assertFalse(frees("matematyka z p. Testowa z 8 h na 2 h lek."))
        assertTrue(frees("matematyka z p. Testowa odwołana"))
    }

    /** Hala, aula albo sala to nowe miejsce, a termin to przeniesienie na inny dzień. */
    @Test fun lessonMovedToAnotherPlaceIsHeld() {
        fun frees(info: String) = SubstitutionDisplay.freesLesson(page("Jan Kowalski", row(2, "1 A - $info", "", "")).single())
        for (place in listOf("przeniesione na halę", "przeniesione na s. 215", "przeniesiona na salę 215")) assertFalse(place, frees(place))
        assertTrue(frees("przeniesiona na 22.10.2026 (0)"))
    }

    /**
     * Wpis bez klasy, uwagi mówią, jaką lekcję ma każda z klas. Grupa 1 klasy 1B ma też własny wpis z zastępcą i dopiskiem "cała klasa".
     * Uczeń grupy 2 widzi kopię z uwag. Oczekiwane: lekcja się odbywa.
     */
    @Test fun lessonsListedInTheNotesOfAClasslessEntryAreHeld() {
        val subs = page("Jan Kowalski",
            row(2, "Wychowanie fizyczne - Okienko dla uczniów", "", "1B - j. angielski z p. Testowa; 1c historia z p. Wzorowa"),
            row(2, "1 B(1) - 214", "A.Testowa", "cała klasa j.angielski, za nieobecny oddział"))
        val copies = subs.filter { it.fromNotes }
        assertEquals(listOf("1B", "1C"), copies.map { it.classShortName })
        val group2 = lesson(2, LocalTime.of(8, 55), listOf(second), subs.filter { it.classShortName == "1B" }, "1B")
        assertTrue("1B gr. 2 ma język angielski", SubstitutionDisplay.takesPlace(group2))
    }

    /** Wpis z numerem grupy, ale zwolniona jest tylko jej część. Bez numeru grupy ta sama uwaga nie odwołuje lekcji. */
    @Test fun partOfTheGroupSentHomeDoesNotReleaseTheWholeGroup() {
        val notes = listOf(
            "osoby z grupy 3/3 świetlica; pozostałe osoby zwolnione do domu",
            "osoby należące do grupy wf2 - świetlica; pozostałe osoby z grupy 2/2 zwolnione do domu",
            "Osoby uczęszczające na religię - świetlica; pozostałe osoby zwolnione do domu")
        val released = notes.filter { note ->
            SubstitutionDisplay.freesLesson(page("Jan Kowalski", row(8, "1 A(2) - Zajęcia Świetlicowe", "", note)).single())
        }
        assertEquals("uwagi, po których aplikacja odwołuje lekcję całej grupy", emptyList<String>(), released)
    }

    /**
     * To samo we wpisie całej klasy. "Dot. uczęszczających na religię, reszta zwolniona do domu" nie odwołuje lekcji już teraz,
     * a "uczniowie uczestniczący w religii - świetlica" odwołuje ją wszystkim. Oczekiwane: lekcja zostaje z informacją szkoły.
     */
    @Test fun partOfTheClassKeptAtSchoolDoesNotReleaseTheWholeClass() {
        fun frees(description: String, notes: String) =
            SubstitutionDisplay.freesLesson(page("Jan Kowalski", row(1, description, "", notes)).single())
        assertFalse("uczęszczający na religię", frees("1 A - Zajęcia Świetlicowe", "dot. uczęszczających na religię, reszta zwolniona do domu"))
        assertFalse("uczestniczący w religii mają świetlicę, a aplikacja odwołuje lekcję całej klasie",
            frees("1 A - Uczniowie przychodzą później", "uczniowie uczestniczący w religii - świetlica"))
    }

    /** Kontrola: zwykłe okienko i zwolnienie całej grupy nadal odwołują lekcję. */
    @Test fun plainFreePeriodAndGroupReleaseStillFreeTheLesson() {
        fun frees(description: String, notes: String) =
            SubstitutionDisplay.freesLesson(page("Jan Kowalski", row(3, description, "", notes)).single())
        assertTrue(frees("1 A(1) - Okienko dla uczniów", ""))
        assertTrue(frees("1 A - Okienko dla uczniów", ""))
        assertTrue(frees("1 A(1) - Uczniowie zwolnieni do domu", "I gr. - do domu"))
        assertTrue(frees("1 A(2) - Zajęcia Świetlicowe", "wszystkie osoby zwolnione do domu"))
        assertTrue(frees("1 A(2) - Uczniowie przychodzą później", ""))
        assertFalse(frees("1 A - Okienko dla uczniów", "okienko dla grupy 2/2"))
    }
}
