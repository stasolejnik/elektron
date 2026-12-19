package pl.zse.bydgoszcz.elektron.data.remote.parser

import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.zse.bydgoszcz.elektron.domain.model.SchoolSchedule
import java.time.LocalTime

class OptivumScheduleParserTest {

    private fun page(title: String, kind: String, rows: String, footer: Boolean = true) = Jsoup.parse("""
        <html><head><title>Plan lekcji $kind - $title</title></head><body>
        <table border="0" cellpadding="0" cellspacing="0" width="100%" class="tabtytul"><tr><td class="tytul"><span class="tytulnapis">$title</span></td></tr></table>
        <table><tr><td>Obowiązuje od: 16.11.2026</td></tr></table>
        <table border="1" cellspacing="0" cellpadding="4" class="tabela">
        <tr><th>Nr</th><th>Godz</th><th>Poniedziałek</th><th>Wtorek</th><th>Środa</th><th>Czwartek</th><th>Piątek</th></tr>
        $rows
        </table>
        ${if (footer) "<table><tr><td>wygenerowano 16.11.2026 za pomocą programu Plan lekcji Optivum</td></tr></table>" else ""}
        </body></html>""".trimIndent())

    private fun row(nr: Int, time: String, vararg cells: String) =
        "<tr><td class=\"nr\">$nr</td><td class=\"g\">$time</td>" + cells.joinToString("") { "<td class=\"l\">$it</td>" } + "</tr>"

    @Test fun teacherPlanKeepsClassGroupsSeveralClassesAndRooms() {
        val doc = page("A.Nowak (Nw)", "nauczyciela", listOf(
            row(1, " 8:00- 8:45",
                "<span style=\"font-size:85%\"><a href=\"o27.html\" class=\"o\">5D</a>-1/2 <span class=\"p\">A RSK</span> <a href=\"s1.html\" class=\"s\">1 TELE</a><br></span>" +
                    "<span style=\"font-size:85%\"><a href=\"o27.html\" class=\"o\">5D</a>-1/2 <span class=\"p\">A RSK</span> <a href=\"s1.html\" class=\"s\">1 TELE</a><br></span>",
                "<a href=\"o3.html\" class=\"o\">1A</a>-j2,<a href=\"o8.html\" class=\"o\">1F</a>-j2 <span class=\"p\">wf</span> <a href=\"s65.html\" class=\"s\">Hala2</a>",
                "&nbsp;", "N", "5H 108 jp"),
            row(2, " 8:55- 9:40", "<a href=\"o12.html\" class=\"o\">2I</a> <span class=\"p\">matematyka</span> <a href=\"s9.html\" class=\"s\">108</a>",
                "3A_2 221 INF", "&nbsp;", "&nbsp;", "&nbsp;")
        ).joinToString("\n"))

        val s = OptivumScheduleParser.parse(doc, "n12")!!
        assertEquals(SchoolSchedule.Kind.TEACHER, s.kind)
        assertEquals("A.Nowak (Nw)", s.title)
        assertEquals("16.11.2026", s.validFrom)
        assertEquals(LocalTime.of(8, 0) to LocalTime.of(8, 45), s.bells[1])
        val monday = s.day(1)
        assertEquals("identyczne linie raz", 2, monday.size)
        assertEquals(listOf("5D gr. 1"), monday[0].classes)
        assertEquals("A RSK", monday[0].subject)
        assertEquals("1 TELE" to "s1", monday[0].room to monday[0].roomId)
        assertEquals(listOf("1A gr. 2", "1F gr. 2"), s.day(2).first().classes)
        assertEquals("s65", s.day(2).first().roomId)
        assertTrue("N (nieobecność) pomijane", s.day(4).isEmpty())
        val text = s.day(5).single()
        assertEquals(Triple(listOf("5H"), "108", "jp"), Triple(text.classes, text.room, text.subject))
        assertNull(text.roomId)
        assertTrue(s.busy(1, 2) && !s.busy(3, 1))
        assertEquals(Triple(listOf("3A gr. 2"), "221", "INF"), s.day(2).last().let { Triple(it.classes, it.room, it.subject) })
    }

    @Test fun roomPlanHasTeachersWithIds() {
        val doc = page("104 niemiecki - Ab, Cd", "sali", row(3, " 9:50-10:35",
            "<a href=\"n99.html\" class=\"n\">Wj</a> <a href=\"o12.html\" class=\"o\">2I</a>-2/2 <span class=\"p\">j.niemiecki</span><br>" +
                "<a href=\"n47.html\" class=\"n\">Ab</a> <a href=\"o5.html\" class=\"o\">1H</a>-1/2 <span class=\"p\">j.niemiecki</span><br>",
            "&nbsp;", "&nbsp;", "&nbsp;", "&nbsp;"))
        val s = OptivumScheduleParser.parse(doc, "s5")!!
        assertEquals(SchoolSchedule.Kind.ROOM, s.kind)
        val lessons = s.day(1)
        assertEquals(listOf("Wj" to "n99", "Ab" to "n47"), lessons.map { it.teacher to it.teacherId })
        assertEquals(listOf(listOf("2I gr. 2"), listOf("1H gr. 1")), lessons.map { it.classes })
    }

    @Test fun cutOffOrUnknownPagesAreRejected() {
        assertNull("bez stopki - ucięta odpowiedź", OptivumScheduleParser.parse(page("X", "sali", row(1, "8:00-8:45", "", "", "", "", ""), footer = false), "s1"))
        assertNull("plan oddziału to nie ten parser", OptivumScheduleParser.parse(page("1A", "oddziału", ""), "o3"))
        assertNull(OptivumScheduleParser.parse(Jsoup.parse("<html><body>wygenerowano</body></html>"), "n1"))
    }

    @Test fun brokenSecondRowCannotReplaceAValidSchedule() {
        fun lesson(n: Int, time: String) = row(n, time, "mat", "", "", "", "")
        val first = lesson(1, "8:00-8:45")
        val second = lesson(2, "8:55-9:40")
        fun doc(extra: String) = page("Sala", "sali", first + extra)
        assertTrue(OptivumTimetableParser.parse(doc(second), "o1").layoutOk)
        assertEquals(2, OptivumScheduleParser.parse(doc(second), "s1")?.bells?.size)
        for (invalid in listOf(first, second.replace("nr", "other"), second.replace(">2<", ">x<"),
            lesson(2, "8:60-9:40"), lesson(2, "8:55-24:40"), lesson(2, "9:40-8:55"), lesson(2, "8:55-8:55"))) {
            assertNull(OptivumScheduleParser.parse(doc(invalid), "s1"))
            assertTrue(!OptivumTimetableParser.parse(doc(invalid), "o1").layoutOk)
        }
    }
}
