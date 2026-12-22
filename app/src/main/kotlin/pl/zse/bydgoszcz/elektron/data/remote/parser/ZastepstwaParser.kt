package pl.zse.bydgoszcz.elektron.data.remote.parser

import pl.zse.bydgoszcz.elektron.domain.model.LessonGroups
import pl.zse.bydgoszcz.elektron.domain.model.SchoolNotice

import android.util.Log
import org.jsoup.nodes.Document
import pl.zse.bydgoszcz.elektron.data.remote.dto.SubstitutionDto
import pl.zse.bydgoszcz.elektron.data.remote.sources.zse.SchoolEndpoints
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

/**
 * Parser zastępstw z zastepstwa.zse.bydgoszcz.pl (ISO-8859-2 — wymuszone na poziomie HTTP).
 *
 * Przykład HTML (eksport Optivum):
 *   <TR><TD class=st0 COLSPAN=4>Zastępstwa w dniu 01.10.2026 czwartek</TD></TR>
 *   <TR><TD class=st1 COLSPAN=4>Izabela Kowalska</TD></TR>
 *   <TR><TD class=st4>lekcja</TD><TD class=st5>opis</TD><TD class=st5>zastępca</TD><TD class=st6>uwagi</TD></TR>
 *   <TR><TD class=st14>7</TD><TD class=st15>1 D(2) - Zajęcia Świetlicowe</TD><TD>&nbsp;</TD><TD>&nbsp;</TD></TR>
 *   <TR><TD class=st10>&nbsp;</TD>...</TR>      <- pusty odstęp między nauczycielami
 *
 * WAŻNE: nazwy klas CSS (st0, st7, st14...) Optivum nadaje przy KAŻDYM eksporcie od nowa,
 * numerując kolejne style strony - zmieniają się z dnia na dzień. Dawniej parser rozpoznawał
 * wiersze po "st7"/"st10" i 30.09.2026 odczytał 1 zastępstwo z kilkunastu (zgubił m.in. 1D).
 * Teraz wyłącznie struktura tabeli:
 *  - 1 komórka + "Zastępstwa w dniu dd.mm.rrrr" -> data,
 *  - 1 komórka tuż przed nagłówkami kolumn (albo tuż przed pierwszym wpisem, gdy
 *    nagłówków brak) -> nieobecny nauczyciel; wcześniejsza jednokomórkowa informacja
 *    zostaje nadpisana przez nazwisko stojące bezpośrednio nad wpisami,
 *  - 4 komórki, pierwsza to numer lekcji -> wpis; puste wiersze - pomijane.
 */
object ZastepstwaParser {
    private const val TAG = "ZastepstwaParser"
    /** Etykieta grupy z planu: "j2", "1/2". */
    private const val PLAN_LABEL = "[jJ]\\d{1,2}|\\d{1,2}/\\d{1,2}"
    private const val ONE_GROUP = "\\d+\\s*[A-Z]-(?:$PLAN_LABEL)"
    private const val ANY_GROUP = "\\d+\\s*[A-Z](?:\\(\\d+\\)|-(?:$PLAN_LABEL))"
    private val DATE_RE = Regex("Zastępstwa w dniu\\s+(\\d{2}\\.\\d{2}\\.\\d{4})")
    // Opis może być pusty ("4 B(1) -" przy złączeniu grup) - dawniej wiersz przepadał, a dzień był "niepełny".
    private val DESC_RE = Regex("^(\\d+)\\s*([A-Z])(?:\\((\\d+)\\))?\\s*-\\s*(.*)$")
    /**
     * Klasy z grupami w jednym opisie, zapisane etykietami z planu: "4I-j2,4D-j2 - Uczniowie przychodzą później"
     * (18.10.2026), także "1 A(1),1 F(2) - 216" i pojedyncze "2B-1/2 - …". Dawniej [DESC_RE] czytał z tego całą 4I
     * z dopiskiem "j2,4D-j2 - …" (odwołana lekcja wszystkich), a 4D nie dostawała nic. Każda klasa musi mieć grupę -
     * "1 A,1 B - 104" to nadal nieznany opis, a "4I-105" klasa i sala.
     */
    private val JOINT_RE = Regex("^(${ONE_GROUP}(?:\\s*,\\s*$ANY_GROUP)*|$ANY_GROUP(?:\\s*,\\s*$ANY_GROUP)+)\\s*-\\s*(.*)$")
    private val JOINT_CLASS = Regex("(\\d+)\\s*([A-Z])(?:\\((\\d+)\\)|-($PLAN_LABEL))")
    /**
     * Wpis bez klasy, np. "Wychowanie fizyczne - Zajęcia Świetlicowe": zajęcia łączone kilku klas,
     * dla których Optivum podaje przedmiot zamiast klasy (9.10.2026). Nie da się go przypisać żadnej
     * klasie, ale to znany zapis - dawniej cały dzień był "niekompletny" i strona główna pokazywała
     * stały błąd, którego "Spróbuj ponownie" nie usuwało. Zaczyna się od litery, nie od numeru klasy.
     */
    private val CLASSLESS_RE = Regex("^(\\p{L}[^-]*?)\\s+-\\s+(\\S.*)$")
    private val COLUMN_HEADERS = setOf("lekcja", "opis", "zastępca", "uwagi")

    /**
     * Daty ("dd.mm.rrrr") z nagłówków "Zastępstwa w dniu ..." - także dni BEZ wpisów (szkoła
     * odwołała wszystkie zastępstwa). Repozytorium zastępuje tylko te dni.
     */
    fun pageDates(doc: Document): Set<String> =
        doc.select("table tr").mapNotNull { row ->
            val cells = row.select("> td, > th")
            if (cells.size != 1) null else DATE_RE.find(cells[0].text())?.groupValues?.get(1)
        }.toSet()

    /**
     * Informacja szkoły dopisana pod datą (np. o oddawaniu krwi): tekst w tej samej komórce co
     * "Zastępstwa w dniu dd.mm.rrrr dzień", po <BR><BR>, kolejne linie rozdzielone <BR>.
     * Osobno dla każdego dnia ("dd.mm.rrrr" -> informacja); dzień bez niczego nie ma wpisu. Podział na
     * linie zostaje, puste linie na początku i końcu znikają (w środku najwyżej jedna).
     *
     * Linie publikacji ("Publikacja: niedziela, godz. 13:17", "Opublikowano: …", "Aktualizacja 19:11")
     * nie są treścią - dawniej pokazywały się jako osobna "informacja szkoły". Ostatnia z nich trafia do
     * [SchoolNotice.updated]. Obrazki z serwerów szkoły (np. skrócony plan zajęć) - [SchoolNotice.images].
     * Bez nazw klas CSS - te Optivum nadaje przy każdym eksporcie od nowa.
     */
    fun notices(doc: Document): Map<String, SchoolNotice> {
        val out = linkedMapOf<String, SchoolNotice>()
        for (row in doc.select("table tr")) {
            val cells = row.select("> td, > th")
            if (cells.size != 1) continue
            val date = DATE_RE.find(cells[0].text())?.groupValues?.get(1) ?: continue
            val lines = cellLines(cells[0])
            val header = lines.indexOfFirst { DATE_RE.containsMatchIn(it) }
            val after = lines.drop(header + 1)
            val (meta, content) = after.partition(::isPublicationLine)
            val body = content
                .fold(mutableListOf<String>()) { acc, line -> if (!(line.isEmpty() && acc.lastOrNull()?.isEmpty() != false)) acc += line; acc }
                .dropLastWhile { it.isEmpty() }
            val images = cells[0].select("img[src]").mapNotNull { SchoolEndpoints.schoolImage(it.absUrl("src").ifBlank { it.attr("src") }) }.distinct()
            if (body.isEmpty() && images.isEmpty() && meta.isEmpty()) continue
            val notice = SchoolNotice(body.joinToString("\n"), images, meta.lastOrNull()?.let(::cleanPublicationLine)?.trimEnd('.', ',', ';'))
            out[date] = out[date]?.let { SchoolNotice(listOf(it.text, notice.text).filter(String::isNotBlank).joinToString("\n"),
                (it.images + notice.images).distinct(), notice.updated ?: it.updated) } ?: notice
        }
        return out
    }

    /**
     * Znacznik publikacji, nie treść: "Publikacja: niedziela, godz. 13:17", "Aktualizacja wt. 7:45", "Publikacja, Czwartek",
     * "Publikacja dn. 03.11.26 godz. 17:22", "Publikacja; środa 21.41". Linia zaczyna się od słowa kluczowego, a reszta to
     * wyłącznie dni tygodnia, daty, godziny i słowa pomocnicze ("godz.", "g.", "dn.", "r."). "Aktualizacja planu: od 14:00
     * lekcje skrócone" to już treść. Dawniej ścisły wzorzec przepuszczał nowe zapisy (przecinek, średnik, brak godziny),
     * które trafiały do karty i powiadomienia "Informacja szkoły" jako jedyna treść.
     */
    internal fun isPublicationLine(line: String): Boolean {
        val trimmed = line.trim()
        val rest = publicationRest(trimmed) ?: run {
            // Literówka w słowie kluczowym ("Atkualizacja godz. 8:00"): pierwsze słowo podobne do słowa kluczowego
            // (najwyżej 2 zmiany liter). Krótkie słowa ("Lekcje") nie pasują.
            val first = KEYWORD_RE.find(trimmed)?.value ?: return false
            val fixed = PUBLICATION_KEYWORDS.firstOrNull { editDistance(first.lowercase(), it) in 1..2 } ?: return false
            publicationRest(fixed + trimmed.substring(first.length))
        } ?: return false
        return META_TOKEN.findAll(rest.replace(STAFF_SIGNATURE, "$1")).all { it.value.isBlank() || ALLOWED_META.matches(it.value) }
    }

    /** Reszta linii po słowie kluczowym publikacji; null - linia nie zaczyna się od niego. */
    private fun publicationRest(line: String): String? =
        PUBLICATION_START.find(line)?.let { line.substring(it.range.last + 1) }

    /** Znacznik publikacji do pokazania: literówka w słowie kluczowym poprawiona ("Atkualizacja" -> "Aktualizacja"). */
    internal fun cleanPublicationLine(line: String): String {
        val trimmed = line.trim()
        if (PUBLICATION_START.containsMatchIn(trimmed)) return trimmed
        val first = KEYWORD_RE.find(trimmed)?.value ?: return trimmed
        val fixed = PUBLICATION_KEYWORDS.firstOrNull { editDistance(first.lowercase(), it) in 1..2 } ?: return trimmed
        return fixed.replaceFirstChar { if (first.first().isUpperCase()) it.titlecase() else it.toString() } + trimmed.substring(first.length)
    }

    // Tylko krótki podpis po godzinie na końcu wiersza, jak w watcherze.
    private val STAFF_SIGNATURE = Regex("""(\d{1,2}[.:]\d{2})\s*\(\p{Lu}\p{L}{1,2}\)[.,;]?$""")
    private val PUBLICATION_START = Regex("^(publikacja|opublikowan[oy]|aktualizacja|zaktualizowan[oy])(?!\\p{L})", RegexOption.IGNORE_CASE)
    /** Kawałki reszty linii: data, godzina, słowo, liczba, pojedynczy znak. */
    private val META_TOKEN = Regex("\\d{1,2}\\.\\d{1,2}\\.\\d{2,4}|\\d{1,2}[.:]\\d{2}|\\p{L}+|\\d+|\\S")
    /** Dozwolone w znaczniku: dni tygodnia (pełne i skróty), daty, godziny, słowa pomocnicze i znaki interpunkcyjne. */
    private val ALLOWED_META = Regex(
        "(?iu)poniedzia[lł]ek|pon|wtorek|wt|wto|[sś]roda|[sś]r|[sś]ro|czwartek|czw|pi[aą]tek|pt|pi[aą]|sobota|sob|" +
            "niedziela|niedz|ndz|nd|dzi[sś]|dzisiaj|jutro|godz|godzina|g|dn|dnia|r|o|z|w|zast[eę]pstw|zast[eę]pstwa|strony|" +
            "\\d{1,2}\\.\\d{1,2}\\.\\d{2,4}|\\d{1,2}[.:]\\d{2}|[.,:;()\\-–]")

    private val KEYWORD_RE = Regex("^\\p{L}{8,}")
    private val PUBLICATION_KEYWORDS = listOf("publikacja", "opublikowano", "opublikowany", "aktualizacja", "zaktualizowano", "zaktualizowany")

    /** Odległość Damerau-Levenshteina (zamiana sąsiednich liter to jedna zmiana). */
    private fun editDistance(a: String, b: String): Int {
        if (kotlin.math.abs(a.length - b.length) > 2) return 3
        val d = Array(a.length + 1) { i -> IntArray(b.length + 1) { j -> if (i == 0) j else if (j == 0) i else 0 } }
        for (i in 1..a.length) for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + cost)
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) d[i][j] = minOf(d[i][j], d[i - 2][j - 2] + 1)
        }
        return d[a.length][b.length]
    }

    private val SPACES = Regex("[ \\t]+")

    /** Linie tekstu komórki: <br> i bloki (p, div) dzielą linie, reszta tekstu sklejana spacjami. */
    private fun cellLines(cell: Element): List<String> {
        val sb = StringBuilder()
        fun walk(node: Node) {
            when (node) {
                is TextNode -> sb.append(node.wholeText.replace('\n', ' ').replace('\r', ' '))
                is Element -> {
                    val block = node.tagName().lowercase() in setOf("p", "div", "li")
                    if (node.tagName().equals("br", ignoreCase = true)) sb.append('\n')
                    else {
                        if (block) sb.append('\n')
                        node.childNodes().forEach(::walk)
                        if (block) sb.append('\n')
                    }
                }
                else -> {}
            }
        }
        cell.childNodes().forEach(::walk)
        return sb.toString().split('\n').map { it.replace('\u00A0', ' ').replace(SPACES, " ").trim() }
    }

    /**
     * Stopka eksportu Optivum ("Przygotowano za pomocą programu firmy VULCAN") jest za tabelą.
     * Bez niej odpowiedź mogła zostać ucięta (zerwane połączenie, HTTP 200) - brakujące wiersze
     * wyglądałyby jak odwołane zastępstwa i dzień zostałby zastąpiony skróconą listą.
     */
    fun hasFooter(doc: Document): Boolean =
        doc.select("a[href*=vulcan]").isNotEmpty() || doc.text().contains("Przygotowano za pomoc", ignoreCase = true)

    fun hasRecognizedLayout(doc: Document): Boolean {
        if (pageDates(doc).isNotEmpty()) return true
        // Pusty eksport w dni wolne jest poprawny; strona awarii HTTP 200 nie jest.
        return doc.title().trim().equals("Inf. o zast.", ignoreCase = true) &&
            doc.select("table tr").none { row ->
                row.select("> td, > th").firstOrNull()?.text()?.trim()?.toIntOrNull() != null
            }
    }

    fun parse(doc: Document): List<SubstitutionDto> = parseDetailed(doc).items

    /**
     * Wynik parsowania z kontrolą kompletności: [incompleteDates] - dni ("dd.mm.rrrr"), w których
     * nie każdy wiersz z numerem lekcji udało się odczytać (np. nietypowy zapis klasy, którego
     * nie obejmuje DESC_RE). Takich dni repozytorium nie zastępuje w całości.
     */
    data class Result(val items: List<SubstitutionDto>, val incompleteDates: Set<String>,
        /** Wpisy bez klasy (zajęcia łączone) - klasę ustala repozytorium z planu po nauczycielu. */
        val classless: List<SubstitutionDto> = emptyList())

    fun parseDetailed(doc: Document): Result {
        val tables = doc.select("table")
        if (tables.isEmpty()) {
            Log.w(TAG, "Brak <table> w dokumencie zastępstw")
            return Result(emptyList(), emptySet())
        }
        val out = mutableListOf<SubstitutionDto>()
        // Wiersze z numerem lekcji per dzień vs odczytane wpisy - różnica = dzień niekompletny.
        val lessonRows = mutableMapOf<String, Int>()
        val classless = mutableListOf<SubstitutionDto>()
        var currentDate: String? = null
        var currentTeacher: String? = null
        var candidateTeacher: String? = null   // ostatni jednokomórkowy wiersz (nie data)
        var warnings = 0
        val malformedDays = mutableSetOf<String>()
        // Odczytane wiersze (nie wpisy: jeden wiersz bywa wpisem dla kilku klas).
        val readRows = mutableMapOf<String, Int>()

        // Wszystkie tabele po kolei (dotąd: tylko pierwsza) - eksport bywa dzielony.
        for (row in tables.select("tr")) {
            val cells = row.select("> td, > th")
            if (cells.isEmpty()) continue
            val texts = cells.map { it.text().replace('\u00A0', ' ').trim() }

            if (cells.size == 1) {
                val text = texts[0]
                val date = DATE_RE.find(text)?.groupValues?.get(1)
                when {
                    date != null -> {
                        currentDate = date
                        currentTeacher = null
                        candidateTeacher = null
                    }
                    text.toIntOrNull() != null -> currentDate?.let(malformedDays::add)
                    text.isNotBlank() -> candidateTeacher = text
                }
                continue
            }

            if (cells.size != 4) {
                if (texts.firstOrNull()?.any(Char::isDigit) == true) currentDate?.let(malformedDays::add)
                continue
            }
            if (texts.all { it.isEmpty() }) continue                 // odstęp między nauczycielami

            // Nagłówki kolumn zaczynają blok nauczyciela z wiersza tuż nad nimi.
            if (texts.map { it.lowercase() }.toSet() == COLUMN_HEADERS) {
                currentTeacher = candidateTeacher
                candidateTeacher = null
                continue
            }

            val lessonNo = texts[0].toIntOrNull()
            if (lessonNo == null && texts[0].any(Char::isDigit)) currentDate?.let(malformedDays::add)
            if (lessonNo != null) currentDate?.let { lessonRows[it] = (lessonRows[it] ?: 0) + 1 }
            // Blok nauczyciela bez wiersza nagłówków kolumn - nazwisko tuż nad wpisem.
            if (lessonNo != null && candidateTeacher != null) {
                currentTeacher = candidateTeacher
                candidateTeacher = null
            }
            if (lessonNo == null || lessonNo !in 0..12) {
                Log.w(TAG, "Nieprawidłowy numer lekcji")
                warnings++
                continue
            }
            val date = currentDate
            val teacher = currentTeacher
            if (date == null || teacher == null) {
                Log.w(TAG, "Wiersz danych bez kontekstu daty/nauczyciela — pomijam")
                warnings++
                continue
            }
            fun read() { readRows[date] = (readRows[date] ?: 0) + 1 }
            fun entry(classShort: String, group: Int?, roomOrInfo: String) = SubstitutionDto(
                dateRaw = date,
                originalTeacher = teacher,
                lessonNumber = lessonNo,
                classShortName = classShort,
                groupNumber = group,
                roomOrInfo = roomOrInfo,
                substituteTeacher = texts[2].takeIf { it.isNotBlank() },
                notes = texts[3].takeIf { it.isNotBlank() }
            )
            val joint = JOINT_RE.find(texts[1])
            if (joint != null) {
                out += JOINT_CLASS.findAll(joint.groupValues[1]).map { c ->
                    val group = c.groupValues[3].toIntOrNull() ?: c.groupValues[4].takeIf { it.isNotEmpty() }?.let(LessonGroups::labelNumber)
                    entry(c.groupValues[1] + c.groupValues[2], group, joint.groupValues[2].trim())
                }
                read()
                continue
            }
            val m = DESC_RE.find(texts[1])
            val joined = if (m == null) CLASSLESS_RE.find(texts[1]) else null
            if (joined != null) {
                // Bez nazwiska nauczyciela: logi trafiają do raportu "Zgłoś problem" (polityka prywatności).
                Log.i(TAG, "Wpis bez klasy (zajęcia łączone): $date, lekcja $lessonNo")
                // Bez klasy (""), przedmiot ze strony w subject - repozytorium dopasuje lekcję z planu.
                classless += SubstitutionDto(date, teacher, lessonNo, "", null, joined.groupValues[2].trim(),
                    texts[2].takeIf { it.isNotBlank() }, texts[3].takeIf { it.isNotBlank() }, subject = joined.groupValues[1].trim())
                read()
                continue
            }
            if (m == null) {
                Log.w(TAG, "Nie udało się sparsować opisu: $date, lekcja $lessonNo")
                warnings++
                malformedDays += date
                if (texts[1].isNotBlank()) classless += SubstitutionDto(date, teacher, lessonNo, "", null, "",
                    texts[2].takeIf { it.isNotBlank() }, texts[3].takeIf { it.isNotBlank() }, subject = texts[1], unknownDescription = true)
                read()
                continue
            }
            val classShort = "${m.groupValues[1]}${m.groupValues[2]}"
            val group = m.groupValues[3].takeIf { it.isNotBlank() }?.toIntOrNull()
            val roomOrInfo = m.groupValues[4].trim()
            if (roomOrInfo.isEmpty()) Log.i(TAG, "Pusty opis sali lub informacji, lekcja $lessonNo")
            out += entry(classShort, group, roomOrInfo)
            read()
        }
        val incomplete = lessonRows.filter { (date, rows) -> (readRows[date] ?: 0) < rows }.keys + malformedDays
        if (incomplete.isNotEmpty()) {
            Log.w(TAG, "Niekompletnie odczytane dni: $incomplete (wiersze z lekcją: $lessonRows, odczytane: $readRows)")
        }
        Log.i(TAG, "Sparsowano ${out.size} zastępstw (ostrzeżeń=$warnings)")
        return Result(out, incomplete, classless)
    }
}
