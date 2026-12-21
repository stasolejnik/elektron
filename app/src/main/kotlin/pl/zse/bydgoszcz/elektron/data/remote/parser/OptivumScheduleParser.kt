package pl.zse.bydgoszcz.elektron.data.remote.parser

import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import pl.zse.bydgoszcz.elektron.domain.model.LessonGroups
import pl.zse.bydgoszcz.elektron.domain.model.SchoolSchedule
import pl.zse.bydgoszcz.elektron.domain.model.ScheduleLesson
import java.time.LocalTime

/**
 * Plan nauczyciela (plany/n*.html) albo sali (plany/s*.html) - ta sama tabela co plan oddziału, inna
 * kolejność pól w komórce:
 *  - nauczyciel: `<a class="o">5D</a>-1/2 <span class="p">przedmiot</span> <a class="s">104</a>`,
 *  - sala:       `<a class="n">Kw</a> <a class="o">2I</a>-2/2 <span class="p">przedmiot</span>`,
 *  - kilka oddziałów naraz: `<a class="o">1A</a>-j2,<a class="o">1F</a>-j2 ...`,
 *  - komórka samym tekstem ("5H 108 jp") i "N" (nieobecność) - tekst bez rozbioru / pomijane.
 * Linie komórki (po `<br>`) to osobne lekcje w tym samym czasie; identyczne linie liczą się raz.
 */
object OptivumScheduleParser {

    private val ID_RE = Regex("([ons]\\d+)\\.html")
    private val VALID_FROM = Regex("Obowiązuje od:\\s*(\\d{2}\\.\\d{2}\\.\\d{4})")
    // Dopisek grupy po oddziale: "-1/2", "-j1"; przecinek oddziela kolejny oddział.
    private val GROUP_SUFFIX = Regex("^-(\\d{1,2}/\\d{1,2}|[A-Za-z]{0,3}\\d{1,2})")
    // Oddziały w komórce tekstowej: "5H", "5B,5D", "3A_2" (oddział z grupą).
    private val CLASS_LIST = Regex("^\\d\\p{L}{1,2}(_\\d)?(,\\d\\p{L}{1,2}(_\\d)?)*$")
    private val ROOM_CODE = Regex("^(?=.*\\d)[\\p{L}\\d-]{1,6}$")

    /** null - strona bez tabeli planu (inny układ albo ucięta odpowiedź). */
    fun parse(doc: Document, id: String): SchoolSchedule? {
        val kind = SchoolSchedule.kindOf(id) ?: return null
        val table = doc.select("table.tabela").singleOrNull() ?: return null
        if (!doc.text().contains("wygenerowano", ignoreCase = true)) return null
        val title = doc.selectFirst("span.tytulnapis")?.text()?.trim()
            ?: doc.title().substringAfter(" - ", doc.title()).trim()
        val bells = mutableMapOf<Int, Pair<LocalTime, LocalTime>>()
        val lessons = mutableListOf<ScheduleLesson>()
        for (row in table.select("tr")) {
            if (!row.isBellRow()) continue
            val number = row.selectFirst("td.nr")?.text()?.trim()?.toIntOrNull() ?: return null
            // Układ jak w planie oddziału: numer 0-12, godziny i dokładnie 5 dni. Inny - nowy eksport, którego
            // nie umiemy czytać (null -> "strona zmieniła wygląd" zamiast planu z pomieszanymi dniami).
            val days = row.select("td.l")
            if (number !in 0..12 || days.size != 5) return null
            if (number in bells) return null
            bells[number] = row.optivumBell() ?: return null
            days.forEachIndexed { index, td ->
                cell(td).distinct().forEach { line -> lessons += line.toLesson(index + 1, number) }
            }
        }
        if (bells.isEmpty()) return null
        return SchoolSchedule(id, kind, title, VALID_FROM.find(doc.text())?.groupValues?.get(1), bells, lessons)
    }

    private data class Line(
        val subject: String?, val classes: List<String>,
        val teacher: String?, val teacherId: String?, val room: String?, val roomId: String?
    ) {
        fun toLesson(day: Int, number: Int) = ScheduleLesson(day, number, subject, classes, teacher, teacherId, room, roomId)
    }

    private sealed interface Token {
        data class Subject(val text: String) : Token
        data class Link(val kind: Char, val text: String, val id: String?) : Token
        data class Text(val text: String) : Token
        object Break : Token
    }

    private fun cell(td: Element): List<Line> {
        val tokens = mutableListOf<Token>()
        td.childNodes().forEach { tokenize(it, tokens) }
        val lines = mutableListOf<MutableList<Token>>(mutableListOf())
        tokens.forEach { if (it is Token.Break) lines += mutableListOf<Token>() else lines.last() += it }
        return lines.mapNotNull(::line)
    }

    private fun line(tokens: List<Token>): Line? {
        if (tokens.isEmpty()) return null
        if (tokens.all { it is Token.Text }) {
            val text = tokens.joinToString(" ") { (it as Token.Text).text }.replace(' ', ' ').trim().replace(Regex("\\s+"), " ")
            if (text.isEmpty() || text.equals("N", ignoreCase = true) || text.all { it == '-' }) return null
            return textLine(text)
        }
        var subject: String? = null
        val classes = mutableListOf<String>()
        var teacher: String? = null
        var teacherId: String? = null
        var room: String? = null
        var roomId: String? = null
        var lastWasClass = false
        for (token in tokens) {
            when (token) {
                is Token.Subject -> { subject = token.text.takeUnless { it.startsWith("#") } ?: subject; lastWasClass = false }
                is Token.Link -> {
                    when (token.kind) {
                        'o' -> classes += token.text
                        'n' -> { teacher = token.text; teacherId = token.id }
                        's' -> { room = token.text; roomId = token.id }
                    }
                    lastWasClass = token.kind == 'o'
                }
                is Token.Text -> {
                    val t = token.text.trim()
                    val group = GROUP_SUFFIX.find(t)
                    if (lastWasClass && group != null && classes.isNotEmpty()) {
                        val label = LessonGroups.displayLabel(group.groupValues[1]).replace("Grupa ", "gr. ")
                        classes[classes.lastIndex] = "${classes.last()} $label"
                    }
                    lastWasClass = false
                }
                Token.Break -> Unit
            }
        }
        if (subject == null && classes.isEmpty() && teacher == null && room == null) return null
        return Line(subject, classes, teacher, teacherId, room, roomId)
    }

    /** "5H 108 jp" (oddział, sala, przedmiot) albo cały tekst jako nazwa zajęć. */
    private fun textLine(text: String): Line {
        val w = text.split(' ')
        if (w.size >= 3 && w[0].matches(Regex("""\p{Lu}\p{L}""")) && CLASS_LIST.matches(w[1])) {
            return Line(w.drop(2).joinToString(" "), w[1].split(','), w[0], null, null, null)
        }
        if (w.size >= 2 && CLASS_LIST.matches(w[0]) && !ROOM_CODE.matches(w[1])) {
            return Line(w.drop(1).joinToString(" "), w[0].split(','), null, null, null, null)
        }
        return if (w.size >= 3 && CLASS_LIST.matches(w[0]) && ROOM_CODE.matches(w[1]))
            Line(w.drop(2).joinToString(" "), w[0].split(',').map { it.replace(Regex("_(\\d)$"), " gr. $1") }, null, null, w[1], null)
        else Line(text, emptyList(), null, null, null, null)
    }

    private fun tokenize(node: Node, out: MutableList<Token>) {
        when (node) {
            is TextNode -> node.text().takeIf { it.isNotBlank() }?.let { out += Token.Text(it) }
            is Element -> when (node.tagName().lowercase()) {
                "br" -> out += Token.Break
                "a" -> {
                    val text = node.text().trim()
                    val href = node.attr("href").trim()
                    val kind = node.classNames().firstOrNull { it in setOf("o", "n", "s") }?.first() ?: href.firstOrNull()
                    if (text.isNotEmpty() && kind in setOf('o', 'n', 's')) out += Token.Link(kind!!, text, ID_RE.find(href)?.groupValues?.get(1))
                    else if (text.isNotEmpty()) out += Token.Text(text)
                }
                "span" -> {
                    val text = node.text().trim()
                    when {
                        node.hasClass("p") -> if (text.isNotEmpty()) out += Token.Subject(text)
                        node.hasClass("o") || node.hasClass("n") || node.hasClass("s") ->
                            if (text.isNotEmpty() && text != "@") out += Token.Link(node.className().first(), text, null)
                        else -> node.childNodes().forEach { tokenize(it, out) }
                    }
                }
                else -> node.childNodes().forEach { tokenize(it, out) }
            }
            else -> Unit
        }
    }
}
