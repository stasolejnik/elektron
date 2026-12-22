package pl.zse.bydgoszcz.elektron.data.remote.parser

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Informacje szkoły pod datą na stronie zastępstw (prawdziwy eksport z 15.10.2026, ISO-8859-2). */
class SchoolNoticesTest {

    private fun real(): Document = javaClass.getResourceAsStream("/zastepstwa/2026-10-15_192535.html")!!
        .use { Jsoup.parse(it, "ISO-8859-2", "https://zastepstwa.zse.bydgoszcz.pl/") }

    @Test fun realPageNoticeKeepsLinesWithoutEdgeBlanks() {
        val notices = ZastepstwaParser.notices(real())
        assertEquals(setOf("16.10.2026"), notices.keys)
        assertEquals(
            "W Piątek w sali nr 5 zaistnieje możliwość Honorowego oddania krwi.\n" +
                "Możliwość oddawania krwi będzie pomiędzy godziną 8:00, a godziną 13:30.\n" +
                "Osoby, które oddadzą krew, otrzymają podpisane osobiście przez Dyrektora usprawiedliwienie z zajęć.",
            notices.getValue("16.10.2026").text)
    }

    @Test fun realPageDateAndEntriesStillParse() {
        val doc = real()
        assertEquals(setOf("16.10.2026"), ZastepstwaParser.pageDates(doc))
        val result = ZastepstwaParser.parseDetailed(doc)
        assertTrue(result.items.isNotEmpty())
        assertTrue(result.items.all { it.dateRaw == "16.10.2026" })
        assertTrue(result.incompleteDates.isEmpty())
        assertEquals("Vakat EduZdr.", result.items.first().originalTeacher)
        assertTrue(ZastepstwaParser.hasFooter(doc))
    }

    @Test fun oldPageWithoutNoticeHasNone() {
        val doc = javaClass.getResourceAsStream("/zastepstwa/2026-10-01.html")!!
            .use { Jsoup.parse(it, "ISO-8859-2", "https://zastepstwa.zse.bydgoszcz.pl/") }
        assertTrue(ZastepstwaParser.notices(doc).isEmpty())
        assertEquals(32, ZastepstwaParser.parse(doc).size)
    }

    /** Obrazek pod datą z obu domen szkoły (jak w ogłoszeniach), zawsze https; obce adresy pomijane. */
    @Test fun noticeImagesComeFromBothSchoolDomainsOnly() {
        val doc = Jsoup.parse("""<table><tr><td class=st3 colspan=4>Zastępstwa w dniu 19.10.2026 poniedziałek<br><br>
            <img src="http://zse.bydgoszcz.pl/a.jpg"><img src="http://zse.edu.bydgoszcz.pl/b.jpg">
            <img src="https://example.org/c.jpg"><img src="https://zse.bydgoszcz.pl.example.org/d.jpg"></td></tr></table>""")
        assertEquals(listOf("https://zse.bydgoszcz.pl/a.jpg", "https://zse.edu.bydgoszcz.pl/b.jpg"),
            ZastepstwaParser.notices(doc).getValue("19.10.2026").images)
    }

    @Test fun severalDaysEachWithOwnNoticeOrNoneAndDayWithoutEntries() {
        val doc = Jsoup.parse("""
            <table>
            <tr><td class=st3 colspan=4><nobr>Zastępstwa w dniu 19.10.2026 poniedziałek<br><br>Apel o 8:00<br><br><br>W auli.<br><br></nobr></td></tr>
            <tr><td class=st1 colspan=4>Jan Kowalski</td></tr>
            <tr><td>1</td><td>1 D - 105</td><td>A. Nowak</td><td>&nbsp;</td></tr>
            <tr><td class=st9 colspan=4>Zastępstwa w dniu 20.10.2026 wtorek</td></tr>
            <tr><td class=st1 colspan=4>Jan Kowalski</td></tr>
            <tr><td>2</td><td>2 A - 7</td><td>A. Nowak</td><td>&nbsp;</td></tr>
            <tr><td class=st0 colspan=4>Zastępstwa w dniu 21.10.2026 środa<BR><BR>Dzień bez zajęć dydaktycznych:Egzaminzawodowydlaklastrzecichiczwartych</td></tr>
            </table>""")
        val notices = ZastepstwaParser.notices(doc)
        assertEquals("Apel o 8:00\n\nW auli.", notices["19.10.2026"]?.text)
        assertEquals(null, notices["20.10.2026"])
        assertEquals("Dzień bez zajęć dydaktycznych:Egzaminzawodowydlaklastrzecichiczwartych", notices["21.10.2026"]?.text)
        assertEquals(setOf("19.10.2026", "20.10.2026", "21.10.2026"), ZastepstwaParser.pageDates(doc))
        val entries = ZastepstwaParser.parseDetailed(doc)
        assertEquals(listOf("19.10.2026", "20.10.2026"), entries.items.map { it.dateRaw })
        assertEquals("Jan Kowalski", entries.items.first().originalTeacher)
    }

    private fun page(name: String): Document = javaClass.getResourceAsStream("/zastepstwa/$name.html")!!
        .use { Jsoup.parse(it, "ISO-8859-2", "https://zastepstwa.zse.bydgoszcz.pl/") }

    /** 10.11.2026: szkoła przestawiła litery ("Atkualizacja godz. 8:00") - to wciąż znacznik, nie treść informacji. */
    @Test fun publicationLineWithATypoIsNotTheNotice() {
        val n = ZastepstwaParser.notices(page("2026-11-10_171800")).getValue("10.11.2026")
        assertTrue(n.text.startsWith("O godz. 10:50 zapraszamy"))
        // Pokazywany podpis z poprawionym słowem.
        assertEquals("Aktualizacja godz. 8:00", n.updated)
        assertTrue(ZastepstwaParser.isPublicationLine("Publikacja poniedziałek godz. 17:15"))
        // Przecinek po słowie kluczowym i skrót dnia (strona szkoły 30.11.2026).
        assertTrue(ZastepstwaParser.isPublicationLine("Publikacja, pon. godz. 16:35"))
        assertTrue(ZastepstwaParser.isPublicationLine("Publikacja; środa 21.41"))
        // Krótkie słowo albo treść z godziną - to nie znacznik.
        assertFalse(ZastepstwaParser.isPublicationLine("Lekcje skrócone do godz. 12:00"))
        assertFalse(ZastepstwaParser.isPublicationLine("Aktualizacja planu: od 14:00 lekcje skrócone"))
        assertFalse(ZastepstwaParser.isPublicationLine("Odwołanie zajęć godz. 12:00"))
    }

    @Test fun publicationLinesAreNotNotices() {
        // 05.10: same linie "Publikacja / Aktualizacja" - bez treści informacji, ostatnia jako podpis.
        val n = ZastepstwaParser.notices(page("2026-10-05_112158")).getValue("05.10.2026")
        assertEquals("", n.text)
        assertFalse(n.hasContent)
        assertEquals("Aktualizacja: poniedziałek, godz. 11.23", n.updated)
        // 19.10: "Opublikowano: …</p>" (inny zapis eksportu).
        val p = ZastepstwaParser.notices(page("2026-10-18_125043")).getValue("19.10.2026")
        assertFalse(p.hasContent)
        assertEquals("Opublikowano: niedziela, godz. 12:50", p.updated)
    }

    @Test fun realNoticeKeepsTextWithoutPublicationLines() {
        // 22.10: ślubowanie klasy 1F i cztery linie publikacji pod spodem.
        val n = ZastepstwaParser.notices(page("2026-10-22_080536")).getValue("22.10.2026")
        assertEquals("Oddziały 1F, 2F, 3F, 4F oraz 5F - udział w uroczystości ślubowania klasy 1F o profilu wojskowym.", n.text)
        assertEquals("Aktualizacja: Czwartek, godz. 8:03", n.updated)
    }

    @Test fun schoolImageIsKept() {
        // 13.10: skrócony plan zajęć jako obrazek pod tekstem.
        val n = ZastepstwaParser.notices(page("2026-10-12_161546")).getValue("13.10.2026")
        assertTrue(n.text.startsWith("We wtorek obchodzimy Dzień Edukacji Narodowej."))
        assertTrue(n.text.endsWith("Skrócony plan zajęć:"))
        assertEquals(listOf("https://zastepstwa.zse.bydgoszcz.pl/plan_skrocone.jpg"), n.images)
        assertEquals("Publikacja godz. 16:10", n.updated)
    }

    @Test fun publicationPatternDoesNotEatRealContent() {
        for (line in listOf("Publikacja: niedziela, godz. 13:17", "Publikacja 16:51", "Publikacja godz. 16:10",
                "Aktualizacja: poniedziałek, godz. 08.53", "Aktualizacja 19:11", "Opublikowano: Środa, godz. 15:30",
                "Aktualizacja: 21.10.2026, godz. 7:48"))
            assertTrue(line, ZastepstwaParser.isPublicationLine(line))
        for (line in listOf("Aktualizacja planu: od 14:00 lekcje skrócone", "Zmiana planu od 10:00",
                "Możliwość oddawania krwi będzie pomiędzy godziną 8:00, a godziną 13:30."))
            assertFalse(line, ZastepstwaParser.isPublicationLine(line))
    }

    @Test fun entriesOnNewSamplesStillParse() {
        for (name in listOf("2026-10-05_112158", "2026-10-12_161546", "2026-10-18_125043", "2026-10-22_080536")) {
            val result = ZastepstwaParser.parseDetailed(page(name))
            assertTrue(name, result.items.isNotEmpty())
            assertTrue(name, result.incompleteDates.isEmpty())
        }
    }

    @Test fun signatureAfterPublicationTimeIsMetadataOnly() {
        val lines = "Publikacja: niedziela, 13:40 (Bm)<br>Aktualizacja: niedziela, 20:43 (Bm)"
        fun notice(text: String) = ZastepstwaParser.notices(Jsoup.parse(
            "<table><tr><td>Zastępstwa w dniu 21.12.2026<br>$text</td></tr></table>")).values.single()
        assertFalse(notice(lines).hasContent)
        val mixed = notice("Apel w auli<br>$lines")
        assertEquals("Apel w auli", mixed.text)
        assertEquals("Aktualizacja: niedziela, 20:43 (Bm)", mixed.updated)
        assertFalse(ZastepstwaParser.isPublicationLine("Aktualizacja planu o 13:40 (Bm)"))
        assertFalse(ZastepstwaParser.isPublicationLine("Publikacja: niedziela, 13:40 (apel)"))
    }

    @Test fun shortPublicationLineIsNotNoticeText() {
        // Prawdziwa linia z 3.11.2026 - dawniej powiadomienie "Informacja szkoły · jutro" z samą godziną publikacji.
        assertTrue(ZastepstwaParser.isPublicationLine("Publikacja dn. 03.11.26 godz. 17:22"))
        assertTrue(ZastepstwaParser.isPublicationLine("Publikacja: wtorek, 03.11.2026 godz. 17:22"))
        assertFalse(ZastepstwaParser.isPublicationLine("Publikacja wyników konkursu o 12:00 w auli"))
        val doc = Jsoup.parse("<table><tr><td>Zastępstwa w dniu 04.11.2026<br>Publikacja dn. 03.11.26 godz. 17:22</td></tr></table>")
        assertTrue(ZastepstwaParser.notices(doc).values.none { it.hasContent })
    }

    /** Wszystkie znaczniki publikacji z archiwum stron zastępstw (X-XII 2026; to samo w testach watchera). */
    @Test fun everyArchivedPublicationMarkerIsNotContent() {
        val archive = listOf(
            "Aktualizacja 18:53",
            "Aktualizacja 19:11",
            "Aktualizacja 24.11 godz. 19:06",
            "Aktualizacja 24.11 godz. 19:15",
            "Aktualizacja 25.11 godz. 8:33",
            "Aktualizacja czwartek, godz. 21:52",
            "Aktualizacja pon. godz. 18:05",
            "Aktualizacja wt. 7:45",
            "Aktualizacja wt. 8:48",
            "Aktualizacja wt. godz. 12:05",
            "Aktualizacja wt. godz. 8:03",
            "Aktualizacja wt. godz. 8:54",
            "Aktualizacja wt. godz. 9:30",
            "Aktualizacja wt. godz. 9:43",
            "Aktualizacja wtorek 18:53",
            "Aktualizacja wtorek, 17:54",
            "Aktualizacja środa 11:11",
            "Aktualizacja środa 14:42",
            "Aktualizacja, czwartek 7:09",
            "Aktualizacja, czwartek 7:42",
            "Aktualizacja, czwartek 9:01",
            "Aktualizacja, piątek, 8.55",
            "Aktualizacja, pon. godz. 17:37",
            "Aktualizacja, pon. godz. 19:03",
            "Aktualizacja, pon. godz. 22:00",
            "Aktualizacja, wto. godz. 10:15",
            "Aktualizacja: Czwartek, godz. 7:48",
            "Aktualizacja: Czwartek, godz. 8:03",
            "Aktualizacja: Wtorek, godz. 06:25",
            "Aktualizacja: czwartek 7:48",
            "Aktualizacja: poniedziałek, g.10:05",
            "Aktualizacja: poniedziałek, godz. 07:30",
            "Aktualizacja: poniedziałek, godz. 08.53",
            "Aktualizacja: poniedziałek, godz. 09.41",
            "Aktualizacja: poniedziałek, godz. 10:14",
            "Aktualizacja: poniedziałek, godz. 11.23",
            "Aktualizacja: poniedziałek, godz. 12:39",
            "Aktualizacja: poniedziałek, godz. 7:30",
            "Aktualizacja: poniedziałek, godz. 8:26",
            "Aktualizacja: poniedziałek, godz. 8:42",
            "Aktualizacja: poniedziałek, godz. 8:44",
            "Aktualizacja: poniedziałek, godz. 8:45",
            "Aktualizacja: poniedziałek, godz. 9:56",
            "Aktualizacja: wtorek, godz. 21:54",
            "Aktualizacja: Środa, godz. 18:44",
            "Aktualizacja: Środa, godz. 20:49",
            "Aktualizacja: środa, 09.36",
            "Atkualizacja godz. 8:00",
            "Opublikowano: niedziela, godz. 12:50",
            "Opublikowano: Środa, godz. 15:30",
            "Opublikowano: Środa, godz. 16:45",
            "Opublikowano: środa 17:05",
            "Opublikowano: środa, godz. 17:05",
            "Publikacja 16:44",
            "Publikacja 16:51",
            "Publikacja 17:10",
            "Publikacja 17:35",
            "Publikacja 18:06",
            "Publikacja 18:14",
            "Publikacja dn. 03.11.26 godz. 17:22",
            "Publikacja godz. 16:10",
            "Publikacja pon. 17:41",
            "Publikacja pon. godz. 17:18",
            "Publikacja poniedziałek godz. 17:15",
            "Publikacja środa. godz. 18:29",
            "Publikacja, Czwartek",
            "Publikacja, pon. godz. 16:35",
            "Publikacja, pon. godz. 17:09",
            "Publikacja, środa 21:41",
            "Publikacja, środa, godz. 18:20",
            "Publikacja:  środa, 18.28",
            "Publikacja: niedziela, g.15:50",
            "Publikacja: niedziela, godz. 10:30",
            "Publikacja: niedziela, godz. 11:00",
            "Publikacja: niedziela, godz. 11:50",
            "Publikacja: niedziela, godz. 12:40",
            "Publikacja: niedziela, godz. 13:17",
            "Publikacja: niedziela, godz. 17:06",
            "Publikacja: niedziela, godz. 20:55",
            "Publikacja: niedziela, godz. 9:17",
            "Publikacja: wtorek, 19.48",
            "Publikacja: Środa, godz. 17:30",
            "Publikacja: Środa, godz. 18:49",
            "Publikacja: środa, 20.35",
            "Publikacja; środa 21.41"
        )
        archive.forEach { assertTrue(it, ZastepstwaParser.isPublicationLine(it)) }
        val content = listOf(
            "Aktualizacja planu: od 14:00 lekcje skrócone",
            "Publikacja wyników konkursu w s. 104",
            "Aktualizacja: zmiana sali na 218",
            "Aktualizacja godzin lekcji: 3. lekcja 9:50",
            "Lekcje skrócone do godz. 12:00",
            "Opublikowano nowe zasady",
            "Publikacja: uczniowie klas 4 przychodzą na 9:00"
        )
        content.forEach { assertFalse(it, ZastepstwaParser.isPublicationLine(it)) }
    }
}
