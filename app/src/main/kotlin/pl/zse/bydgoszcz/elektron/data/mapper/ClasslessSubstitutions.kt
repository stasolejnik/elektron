package pl.zse.bydgoszcz.elektron.data.mapper

import pl.zse.bydgoszcz.elektron.data.remote.dto.SubstitutionDto
import pl.zse.bydgoszcz.elektron.domain.model.LessonGroups
import pl.zse.bydgoszcz.elektron.domain.model.ScheduleLesson
import java.text.Normalizer
import java.util.Locale

/**
 * Zastępstwa bez klasy, np. "Wychowanie fizyczne - Zajęcia Świetlicowe": przy zajęciach łączonych
 * kilku klas Optivum podaje przedmiot zamiast klasy. Klasę (i grupę) ustalamy z zapisanego planu,
 * w tej samej dacie i lekcji:
 *  1. grupa prowadzona przez nieobecnego nauczyciela (strona zastępstw: "Dariusz Czyżewski",
 *     lista nauczycieli planu: "D.Czyżewski" - nazwisko i inicjał imienia); gdy w szkole jest kilku
 *     nauczycieli o tym nazwisku i inicjale, nie zgadujemy;
 *  2. w lekcjach bez takiej grupy: grupa łączona bez nauczyciela w planie klasy ("wf-j2 #1AF") ze
 *     zgodnym przedmiotem - tylko gdy w tej lekcji klasy jest dokładnie jedna taka grupa I gdy zapisany
 *     plan klasy współdzielącej grupę (tu 1A) potwierdza nauczyciela tej samej grupy.
 * Bez dopasowania wpis nie dotyczy żadnej zapisanej klasy - zostaje bez klasy ([unassigned]).
 */
internal object ClasslessSubstitutions {
    /**
     * Grupa lekcji z zapisanego planu. [subject] - nazwa z planu (z etykietą grupy, np. "wf-2/2"),
     * [classRef] - znacznik z planu ("#1AF" - grupa łączona z innymi klasami).
     */
    data class Slot(val dateRaw: String, val lessonNumber: Int, val classShortName: String, val subject: String?,
        val teacherName: String?, val classRef: String? = null)

    /** [teacherNames] - wszyscy nauczyciele z listy planu (do wykrycia niejednoznacznych nazwisk). */
    fun resolve(entries: List<SubstitutionDto>, slots: List<Slot>, teacherNames: Collection<String> = emptyList()): List<SubstitutionDto> =
        entries.flatMap { entry ->
            val sameLesson = slots.filter { it.dateRaw == entry.dateRaw && it.lessonNumber == entry.lessonNumber }
            val ambiguous = teacherNames.count { teacherMatches(entry.originalTeacher, it) } > 1
            val byTeacher = if (ambiguous) emptyList() else sameLesson.filter { teacherMatches(entry.originalTeacher, it.teacherName) }
            val taughtClasses = byTeacher.mapTo(HashSet()) { it.classShortName }
            // Grupa łączona bez nauczyciela tylko z potwierdzeniem: w planie klasy współdzielącej tę grupę
            // ("#1AF" - 1A i 1F) ta sama grupa ma nieobecnego nauczyciela. Sam przedmiot nie wystarcza -
            // nauczyciel mógł prowadzić inną grupę, a wpis (np. zwolnienie) trafiłby do niewłaściwych uczniów.
            val joined = sameLesson.filter { slot ->
                slot.classShortName !in taughtClasses && slot.teacherName == null && slot.classRef?.startsWith("#") == true &&
                    subjectMatches(entry.subject, slot.subject) && byTeacher.any { confirms(it, slot) }
            }.groupBy { it.classShortName }.values.mapNotNull { it.singleOrNull() }
            (byTeacher + joined).map { slot ->
                val label = slot.subject?.let(LessonGroups::parse)?.label
                entry.copy(classShortName = slot.classShortName, groupNumber = label?.let(LessonGroups::labelNumber))
            }
        }.distinctBy { listOf(it.dateRaw, it.lessonNumber, it.classShortName, it.groupNumber, it.originalTeacher) }

    /** Lekcja nauczyciela [taught] w innej klasie potwierdza grupę łączoną [joint]: ta sama grupa, a klasa należy do łączenia. */
    internal fun confirms(taught: Slot, joint: Slot): Boolean {
        val a = LessonGroups.parse(taught.subject) ?: return false
        val b = LessonGroups.parse(joint.subject) ?: return false
        if (!a.base.equals(b.base, ignoreCase = true) || a.label != b.label) return false
        return normalizeClass(taught.classShortName) in jointClasses(joint.classRef)
    }

    /** "#1AF" -> {"1A", "1F"}; "#1A2B" -> {"1A", "2B"}. */
    internal fun jointClasses(ref: String?): Set<String> {
        val result = mutableSetOf<String>()
        var number = ""
        CLASS_REF_PART.findAll(ref.orEmpty().removePrefix("#")).forEach { m ->
            if (m.groupValues[1].isNotEmpty()) number = m.groupValues[1]
            else if (number.isNotEmpty()) result += number + m.groupValues[2].uppercase(Locale.ROOT)
        }
        return result
    }

    private val CLASS_REF_PART = Regex("(\\d+)|(\\p{L})")

    private fun normalizeClass(name: String) = name.filter { !it.isWhitespace() }.uppercase(Locale.ROOT)

    /** "Dariusz Czyżewski" (strona zastępstw) i "D.Czyżewski" (plan): to samo nazwisko i pierwsza litera imienia. */
    fun teacherMatches(pageName: String, planName: String?): Boolean {
        val page = parts(pageName) ?: return false
        val plan = parts(planName ?: return false) ?: return false
        return page.second == plan.second && page.first.isNotEmpty() && plan.first.isNotEmpty() && page.first[0] == plan.first[0]
    }

    /**
     * Przedmiot ze strony zastępstw ("Wychowanie fizyczne", "Język angielski") i z planu ("wf-j2",
     * "j.angielski-2/2"): skrót z pierwszych liter ("wf"), skrót z inicjałów i ostatniego słowa
     * ("jangielski") albo ten sam początek pierwszego słowa (co najmniej 3 litery).
     */
    fun subjectMatches(pageSubject: String?, planSubject: String?): Boolean {
        val words = normalize(pageSubject ?: return false).split(NOT_LETTERS).filter { it.isNotEmpty() }
        val base = normalize(LessonGroups.parse(planSubject)?.base ?: return false).replace(NOT_LETTERS, "")
        if (words.isEmpty() || base.isEmpty()) return false
        val initials = words.joinToString("") { it.take(1) }
        val initialsAndLast = words.dropLast(1).joinToString("") { it.take(1) } + words.last()
        return base == initials || base == initialsAndLast || base == words.joinToString("") ||
            (base.length >= 3 && words.first().startsWith(base)) || (words.first().length >= 3 && base.startsWith(words.first()))
    }

    private val NOT_LETTERS = Regex("[^a-z]+")
    private val NAME_BREAK = Regex("[\\s.]+")
    private val ACCENTS = Regex("\\p{M}+")

    /** (imię albo inicjał, nazwisko) - bez wielkości liter i polskich znaków. */
    private fun parts(name: String): Pair<String, String>? {
        val tokens = normalize(name).split(NAME_BREAK).filter { it.isNotEmpty() }
        if (tokens.size < 2) return null
        return tokens.first() to tokens.last()
    }

    private fun normalize(text: String): String =
        Normalizer.normalize(text.replace('ł', 'l').replace('Ł', 'L'), Normalizer.Form.NFD)
            .replace(ACCENTS, "").lowercase(Locale.ROOT).trim()

    /**
     * Wpisy, których nie przypisał zapisany plan klasy, a plan nieobecnego nauczyciela podaje oddziały tej lekcji:
     * "1D-j2,1I-j2 wf" -> 1D i 1I, grupa 2. Grupa łączona ma w planach klas tylko "#1DI" bez nauczyciela, więc bez
     * planu nauczyciela wpis zostawał bez klasy, choć uczeń miał tę lekcję. [lessonsOf] - lekcje z planu nauczyciela
     * w dniu i o numerze wpisu. Przedmiot musi się zgadzać; oddziały tylko z listy klas szkoły [known].
     */
    fun fromTeacherPlan(entries: List<SubstitutionDto>, known: Set<String>, lessonsOf: (SubstitutionDto) -> List<ScheduleLesson>): List<SubstitutionDto> {
        val upperKnown = known.associateBy { it.uppercase(Locale.ROOT) }
        return entries.flatMap { entry ->
            lessonsOf(entry).filter { entry.subject == null || subjectMatches(entry.subject, it.subject) }
                .flatMap { it.classes }
                .mapNotNull { name ->
                    val short = upperKnown[normalizeClass(name.substringBefore(' '))] ?: return@mapNotNull null
                    entry.copy(classShortName = short, groupNumber = PLAN_GROUP.find(name)?.groupValues?.get(1)?.toIntOrNull())
                }
        }.distinctBy { listOf(it.dateRaw, it.lessonNumber, it.classShortName, it.groupNumber, it.originalTeacher) }
    }

    /** Grupa oddziału w planie nauczyciela: "1D gr. 2". */
    private val PLAN_GROUP = Regex("gr\\.\\s*(\\d+)")

    /**
     * Wpisy bez klasy, których [resolve] nie przypisał żadnej lekcji z zapisanego planu - zostają bez klasy
     * (classShortName ""). Ten sam wpis to ten sam dzień, lekcja i nieobecny nauczyciel.
     */
    fun unassigned(entries: List<SubstitutionDto>, resolved: List<SubstitutionDto>): List<SubstitutionDto> {
        val assigned = resolved.mapTo(HashSet()) { it.copy(classShortName = "", groupNumber = null) }
        return entries.filter { it.copy(classShortName = "", groupNumber = null) !in assigned }
            .map { it.copy(classShortName = "", groupNumber = null) }
    }

    // Kropka przed cyfrą to zwykle data albo godzina ("10.4"), ale "kl.4A" to klasa.
    private val ARABIC_CLASS = Regex("(?:(?<![\\p{L}\\d.])|(?<=[kK][lL]\\.))([1-5])(\\p{L})(?![\\p{L}\\d])")
    private val ROMAN_CLASS = Regex("(?<![\\p{L}\\d])(IV|V|I{1,3}) ?(\\p{Lu})(?![\\p{L}\\d])")
    private val ROMAN = mapOf("I" to 1, "II" to 2, "III" to 3, "IV" to 4, "V" to 5)
    private val UNCHANGED_AFTER = Regex("^\\s*[-–:]?\\s*(bez\\s+zmian|normalnie|zgodnie\\s+z\\s+planem|wg\\.?\\s+planu|wed[lł]ug\\s+planu)", RegexOption.IGNORE_CASE)
    /** "z klasą 1h", "oddział 2h", "kl. 3h" - mała "h" po słowie klasa to klasa, a nie godzina lekcyjna. */
    private val CLASS_WORD_BEFORE = Regex("(?:klas\\p{L}*|oddzia\\p{L}*|kl\\.)\\s*$", RegexOption.IGNORE_CASE)
    private val UNCHANGED_BEFORE = Regex("bez\\s+zmian\\s*(dla|:)", RegexOption.IGNORE_CASE)

    /**
     * Klasa z dopiskiem "bez zmian" ("4A - lekcja w s. 218; 2C bez zmian", "bez zmian dla 2C") - nic się dla niej
     * nie zmienia, więc nie dostaje kopii zastępstwa. Fragment do najbliższego średnika, przecinka albo kropki.
     */
    private fun unchanged(notes: String, range: IntRange): Boolean {
        val after = notes.substring(range.last + 1).takeWhile { it !in ";,.\n" }
        val before = notes.substring(0, range.first).takeLastWhile { it !in ";.\n" }
        return UNCHANGED_AFTER.containsMatchIn(after) || UNCHANGED_BEFORE.containsMatchIn(before)
    }

    /**
     * Klasy wymienione w uwagach szkoły: "4A-", "2D", "2i", rzymskie "IVJ" - tylko te z listy klas [known].
     * Bez spacji między cyfrą a literą ("na 4 h lek." to godziny), a mała "h" jest klasą tylko po słowie klasa
     * ("z klasą 1h"; "1h lekcji" to godzina).
     */
    fun classesInNotes(notes: String?, known: Set<String>): List<String> {
        if (notes.isNullOrBlank()) return emptyList()
        val found = ARABIC_CLASS.findAll(notes).mapNotNull { m ->
            val letter = m.groupValues[2]
            val hours = letter == "h" && !CLASS_WORD_BEFORE.containsMatchIn(notes.substring(0, m.range.first))
            if (hours || unchanged(notes, m.range)) null else m.groupValues[1] + letter.uppercase(Locale.ROOT)
        } + ROMAN_CLASS.findAll(notes).mapNotNull { m ->
            if (unchanged(notes, m.range)) null else "${ROMAN.getValue(m.groupValues[1])}${m.groupValues[2]}"
        }
        val upperKnown = known.associateBy { it.uppercase(Locale.ROOT) }
        return found.mapNotNull { upperKnown[it] }.distinct().toList()
    }

    /**
     * Wpisy bez klasy, których uwagi wymieniają klasę ("Osoby z 4F świetlica, osoby z 4A przychodzą na 4 h lek."):
     * kopia dla każdej wymienionej klasy, cała klasa (bez grupy), z oznaczeniem [SubstitutionDto.fromNotes].
     * [hasLesson] - czy zapisany plan klasy ma tego dnia lekcję o tym numerze; null - planu tej klasy nie ma na
     * telefonie (wtedy wierzymy uwagom). Klasa bez takiej lekcji w planie jest pomijana - uwagi mogły dotyczyć innej.
     */
    fun fromNotes(unassigned: List<SubstitutionDto>, known: Set<String>, hasLesson: (dateRaw: String, lesson: Int, classShortName: String) -> Boolean?): List<SubstitutionDto> =
        unassigned.flatMap { entry ->
            classesInNotes(entry.notes, known)
                .filter { hasLesson(entry.dateRaw, entry.lessonNumber, it) != false }
                .map { entry.copy(classShortName = it, groupNumber = null, fromNotes = true) }
        }
}
