package pl.zse.bydgoszcz.elektron.data.remote.parser

import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.zse.bydgoszcz.elektron.domain.model.SchoolSchedule

/**
 * Regresja na prawdziwych planach nauczycieli i sal ZSE (plan.zse.bydgoszcz.pl, 01.12.2026) z test/resources/plany:
 * n12 - WF, kilka oddziałów naraz ("1A-j2,1F-j2"), n20 - lekcje zapisane tekstem ("5H 108 jp"),
 * s9 - sala 108, s65 - hala z grupami łączonymi. Gdy szkoła zmieni eksport, ten test pokaże to pierwszy.
 */
class RealSchedulesTest {

    private fun html(id: String): String =
        javaClass.getResourceAsStream("/plany/$id.html")?.use { String(it.readBytes(), Charsets.UTF_8) } ?: error("brak /plany/$id.html")

    private fun parse(id: String, text: String = html(id)): SchoolSchedule? =
        OptivumScheduleParser.parse(Jsoup.parse(text, "https://plan.zse.bydgoszcz.pl/plany/"), id)

    private fun slots(s: SchoolSchedule) = s.lessons.map { it.day to it.number }.distinct().size

    @Test fun teacherWithJointClasses() {
        val s = parse("n12")!!
        assertEquals(SchoolSchedule.Kind.TEACHER, s.kind)
        assertEquals("R.Borowczyk (Bo)", s.title)
        assertEquals("16.11.2026", s.validFrom)
        assertEquals(10, s.bells.size)
        assertEquals(25, slots(s))
        assertEquals("lekcje z kilkoma oddziałami", 3, s.lessons.filter { it.classes.size > 1 }.map { it.day to it.number }.distinct().size)
        assertTrue(s.lessons.all { !it.subject.isNullOrBlank() && it.roomId != null && it.classes.isNotEmpty() })
        assertTrue("oddział, przy WF z grupą", s.lessons.all { l -> l.classes.all { Regex("^\\d\\p{L}( gr\\. \\d)?$").matches(it) } })
        assertTrue(s.lessons.filter { it.subject == "wf" }.all { l -> l.classes.all { " gr. " in it } })
        assertEquals("zajęcia z wychowawcą - cała klasa", listOf("2B"), s.lessons.single { it.subject == "zaj.z wych." }.classes)
    }

    @Test fun teacherWithLessonsWrittenAsText() {
        val s = parse("n20")!!
        assertEquals(11, slots(s))
        val text = s.lessons.filter { it.roomId == null }
        assertEquals(8, text.size)
        assertTrue(text.all { it.room == "108" && it.classes.size == 1 && it.subject == "jp" })
    }

    @Test fun roomsHaveTeachersWithPlans() {
        for ((id, cells) in listOf("s9" to 38, "s65" to 35)) {
            val s = parse(id)!!
            assertEquals(SchoolSchedule.Kind.ROOM, s.kind)
            assertEquals(id, cells, slots(s))
            assertTrue(id, s.lessons.all { it.teacherId != null && it.classes.isNotEmpty() && !it.subject.isNullOrBlank() })
        }
        assertEquals("108 polski - Gi, Dm", parse("s9")!!.title)
        assertEquals(6, parse("s65")!!.lessons.filter { it.classes.size > 1 }.map { it.day to it.number }.distinct().size)
    }

    @Test fun cutOffOrChangedPagesAreRejected() {
        val page = html("s9")
        // Zerwane połączenie w połowie tabeli: bez stopki "wygenerowano".
        val rows = Regex("<tr").findAll(page).map { it.range.first }.toList()
        assertNull(parse("s9", page.substring(0, rows[rows.size / 2])))
        // Nowy układ: 6 kolumn dni (np. sobota) albo brak godzin - nie zgadujemy, który dzień jest który.
        assertNull(parse("s9", page.replaceFirst("<td class=\"l\">", "<td class=\"l\">&nbsp;</td><td class=\"l\">")))
        assertNull(parse("s9", page.replace(Regex("<td class=\"g\">[^<]*</td>"), "<td class=\"g\"></td>")))
    }
}
