package pl.zse.bydgoszcz.elektron.data.remote.parser

import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ZastepstwaParserTest {

    @Test fun unknownDescriptionIsKeptWithoutGuessingTheClassOrOverwritingTheDay() {
        val date = "05.11.2026"
        val result = ZastepstwaParser.parseDetailed(Jsoup.parse("""<table>
            <tr><td>Zastępstwa w dniu $date</td></tr><tr><td>Jan Kowalski</td></tr>
            <tr><td>lekcja</td><td>opis</td><td>zastępca</td><td>uwagi</td></tr>
            <tr><td>2</td><td>1 A,1 B - 104</td><td></td><td></td></tr></table>"""))
        assertEquals(setOf(date), result.incompleteDates)
        assertEquals("1 A,1 B - 104", result.classless.single().subject)
        assertEquals("", result.classless.single().classShortName)
    }


    /** Wiersz z archiwum strony: "4 B(1) -" bez sali, z zastępcą i "złączenie grup" - dawniej przepadał, a dzień był niepełny. */
    @Test
    fun emptyDescriptionIsStillASubstitution() {
        val html = """
            <table>
              <tr><td>Zastępstwa w dniu 05.11.2026 czwartek</td></tr>
              <tr><td>Jan Kowalski</td></tr>
              <tr><td>lekcja</td><td>opis</td><td>zastępca</td><td>uwagi</td></tr>
              <tr><td>2</td><td>4 B(1) -</td><td>Anna Nowak</td><td>złączenie grup</td></tr>
            </table>
        """.trimIndent()
        val result = ZastepstwaParser.parseDetailed(Jsoup.parse(html))
        assertEquals(emptySet<String>(), result.incompleteDates)
        val sub = result.items.single()
        assertEquals(listOf("4B", 1, "", "Anna Nowak"), listOf(sub.classShortName, sub.groupNumber, sub.roomOrInfo, sub.substituteTeacher))
    }

    @Test
    fun parsesTeacherSectionWithSubstitutions() {
        val html = """
            <table>
              <tr><td class="st0">Zastępstwa w dniu 25.09.2026 piątek</td></tr>
              <tr><td class="st1">Piotr Augustyn</td></tr>
              <tr>
                <td class="st4">lekcja</td>
                <td class="st5">opis</td>
                <td class="st5">zastępca</td>
                <td class="st6">uwagi</td>
              </tr>
              <tr>
                <td class="st7">0</td>
                <td class="st8">2 D(1) - 316</td>
                <td class="st8">M. Baranowska</td>
                <td class="st9">złączenie grup</td>
              </tr>
              <tr>
                <td class="st10">3</td>
                <td class="st11">2 B(3) - Uczniowie zwolnieni do domu</td>
                <td class="st11"></td>
                <td class="st12">III gr. złączenie grup</td>
              </tr>
              <tr><td class="st1">Maria Kowalska</td></tr>
              <tr>
                <td class="st7">5</td>
                <td class="st8">3 A - 218</td>
                <td class="st8">J. Nowak</td>
                <td class="st9"></td>
              </tr>
            </table>
        """.trimIndent()

        val doc = Jsoup.parse(html)
        val result = ZastepstwaParser.parse(doc)

        assertEquals(3, result.size)

        val first = result[0]
        assertEquals("25.09.2026", first.dateRaw)
        assertEquals("Piotr Augustyn", first.originalTeacher)
        assertEquals(0, first.lessonNumber)
        assertEquals("2D", first.classShortName)
        assertEquals(1, first.groupNumber)
        assertEquals("316", first.roomOrInfo)
        assertEquals("M. Baranowska", first.substituteTeacher)
        assertEquals("złączenie grup", first.notes)

        val second = result[1]
        assertEquals(3, second.lessonNumber)
        assertEquals("2B", second.classShortName)
        assertEquals(3, second.groupNumber)
        assertEquals("Uczniowie zwolnieni do domu", second.roomOrInfo)
        assertNull(second.substituteTeacher)

        val third = result[2]
        assertEquals("Maria Kowalska", third.originalTeacher)
        assertEquals(5, third.lessonNumber)
        assertEquals("3A", third.classShortName)
        assertNull(third.groupNumber)
        assertEquals("218", third.roomOrInfo)
    }

    private fun entries(vararg descriptions: String) = ZastepstwaParser.parseDetailed(Jsoup.parse(
        "<table><tr><td>Zastępstwa w dniu 12.01.2027 wtorek</td></tr><tr><td>Anna Wzorowa</td></tr>" +
            descriptions.joinToString("") { "<tr><td>2</td><td>$it</td><td>&nbsp;</td><td>&nbsp;</td></tr>" } + "</table>"))

    /** Kilka klas w jednym opisie: osobny wpis dla każdej, z grupą z nawiasu albo z etykiety planu. */
    @Test
    fun severalClassesInOneDescription() {
        fun read(text: String) = entries(text).items.map { Triple(it.classShortName, it.groupNumber, it.roomOrInfo) }
        assertEquals(listOf(Triple("4I", 2, "Uczniowie przychodzą później"), Triple("4D", 2, "Uczniowie przychodzą później")),
            read("4I-j2,4D-j2 - Uczniowie przychodzą później"))
        assertEquals(listOf(Triple("1A", 1, "216"), Triple("1F", 2, "216")), read("1 A(1), 1 F(2) - 216"))
        assertEquals(listOf(Triple("2B", 1, "Zajęcia Świetlicowe")), read("2B-1/2 - Zajęcia Świetlicowe"))
        // Zwykłe zapisy bez zmian, także sala z literami i informacja z przecinkiem.
        assertEquals(listOf(Triple("4I", null, "105")), read("4I - 105"))
        assertEquals(listOf(Triple("4I", null, "105")), read("4I-105"))
        assertEquals(listOf(Triple("4I", 2, "pc4")), read("4 I(2) - pc4"))
        assertEquals(listOf(Triple("4I", null, "j2")), read("4I - j2"))
        assertEquals(listOf(Triple("4I", null, "aula, 4D - razem")), read("4I - aula, 4D - razem"))
    }

    /** Wiersz dla dwóch klas nie może zasłonić innego, nieczytelnego wiersza tego dnia. */
    @Test
    fun jointEntryDoesNotHideAnUnreadRow() {
        val ok = entries("4I-j2,4D-j2 - Zajęcia Świetlicowe", "2B - 105")
        assertEquals(emptySet<String>(), ok.incompleteDates)
        assertEquals(3, ok.items.size)
        val html = "<table><tr><td>Zastępstwa w dniu 12.01.2027 wtorek</td></tr>" +
            "<tr><td>2</td><td>2B - 105</td><td>&nbsp;</td><td>&nbsp;</td></tr>" +       // bez nauczyciela nad wpisem
            "<tr><td>Anna Wzorowa</td></tr><tr><td>2</td><td>4I-j2,4D-j2 - Zajęcia Świetlicowe</td><td>&nbsp;</td><td>&nbsp;</td></tr></table>"
        assertEquals(setOf("12.01.2027"), ZastepstwaParser.parseDetailed(Jsoup.parse(html)).incompleteDates)
    }
}
