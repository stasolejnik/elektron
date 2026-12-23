package pl.zse.bydgoszcz.elektron.domain.model

/**
 * Jak pokazywać zastępstwo — jedno miejsce dla planu, strony głównej, zakładki Zastępstwa
 * i widżetów:
 *  - nagłówek: lekcja na zastępstwie, gdy szkoła podała ją w uwagach ("edukacja zdrowotna",
 *    "za nieobecny oddział; matematyka"); inaczej nauczyciel, który zastępuje; bez zastępcy —
 *    informacja ze strony ("Uczniowie przychodzą później", "Zajęcia Świetlicowe"),
 *  - druga linia: przy lekcji - nauczyciel i sala ("D. Musierowicz · s. 111"), inaczej sala albo tekst informacji,
 *  - uwagi ("za ostatnią lekcję") — zawsze widoczne, bez powtórzonej nazwy lekcji.
 */
object SubstitutionDisplay {
    /** Przy zastępstwie, którego klasę aplikacja wzięła z uwag szkoły ([Substitution.fromNotes]) - uczciwie, że to nie opis. */
    const val FROM_NOTES_LABEL = "Klasa podana w uwagach szkoły"


    /** Krótki token bez spacji = numer/nazwa sali ("211", "pc2", "W-6", "S1"). */
    private val ROOM = Regex("^[\\p{L}\\d.\\-/]{1,6}$")

    fun isRoom(text: String): Boolean = ROOM.matches(text.trim())

    /** Informacja szkoły (nie numer sali), np. "Zajęcia w auli"; null przy samej sali. */
    fun info(sub: Substitution): String? = shownInfo(sub).takeIf { it.isNotEmpty() && !isRoom(it) }

    /** Treść wpisu. Gdy w "okienku" jest jednak lekcja ([lessonInWindow]) - uwaga, która o niej mówi, a "Okienko dla uczniów" trafia do [notes]. */
    private fun shownInfo(sub: Substitution): String = (if (lessonInWindow(sub)) sub.notes.orEmpty() else sub.roomOrInfo).trim()

    /**
     * [infoFirst] - widok dnia w planie: informacja szkoły jest nagłówkiem także przy wpisanym
     * zastępcy, a nauczyciel trafia do drugiej linii. Strona główna, plan tygodniowy, zakładka
     * Zastępstwa, widżety i powiadomienia: najpierw nauczyciel.
     */
    fun headline(sub: Substitution, infoFirst: Boolean = false): String =
        lesson(sub)
            ?: (if (infoFirst) info(sub) else null)
            ?: sub.substituteTeacher?.trim()?.takeIf { it.isNotEmpty() }
            // Sama sala bez zastępcy jako "s. 216", nie gołe "216". Nazwa lekcji z uwag ("fizyka") to nie sala.
            ?: where(sub)
            ?: "Zastępstwo"

    /** Sama sala albo informacja szkoły ("s. 111", "Zajęcia Świetlicowe") - pole "Gdzie" obok osobno podanego zastępcy. */
    fun where(sub: Substitution): String? =
        shownInfo(sub).takeIf { it.isNotEmpty() }?.let { if (isRoom(it)) Rooms.label(it) else it }

    /** Sala lub informacja pod nagłówkiem (przy [infoFirst] - nauczyciel pod informacją); null, gdy nie ma czego dodać. */
    fun place(sub: Substitution, infoFirst: Boolean = false): String? {
        val teacher = sub.substituteTeacher?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (lesson(sub) != null) return listOfNotNull(teacher, where(sub)).joinToString(" · ")
        if (infoFirst && info(sub) != null) return teacher
        return where(sub)
    }

    private val DOUBLE_SEPARATOR = Regex("\\s*[;,]\\s*[;,]\\s*")

    fun notes(sub: Substitution): String? {
        if (lessonInWindow(sub)) return sub.roomOrInfo.trim()
        val text = sub.notes?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val (segment, lesson) = lessonSegment(sub) ?: return text
        // Fragment z dopiskiem ("j. angielski z 0 h lek. sala 204") zostaje w całości - dopisek jest ważny.
        // Sama kropka na końcu ("syst.oper.") to nie dopisek.
        if (segment.trimEnd('.', ':') != lesson) return text
        // Bez powtórzonej nazwy lekcji (jest w nagłówku): "za nieobecny oddział; matematyka" -> "za nieobecny oddział".
        return text.replaceFirst(segment, "").replace(DOUBLE_SEPARATOR, "; ")
            .trim().trim(';', ',').trim().takeIf { it.isNotEmpty() }
    }

    // Tylko wyraźnie wyliczone grupy. Treść szkoły i identyfikator zmiany pozostają bez zmian.
    private val GROUP_NOTE = Regex("""(?:^|[,;]\s*)(\d{1,2})\s*gr\.\s*(?=\p{L})""", RegexOption.IGNORE_CASE)

    private val LANGUAGE = Regex("""\bj\.(?=angielski|niemiecki|polski|francuski|hiszpański)""", RegexOption.IGNORE_CASE)

    fun noteForScreen(sub: Substitution): String? {
        val note = notes(sub)?.replace(LANGUAGE, "$0 ") ?: return null
        val first = GROUP_NOTE.find(note) ?: return note
        if (first.range.first != 0 || first.next() == null) return note
        return GROUP_NOTE.replace(note) { match ->
            val start = if (match.range.first == 0) "" else "\n"
            "${start}Grupa ${match.groupValues[1]}: "
        }
    }

    private val SEPARATORS = Regex("\\s*[;,]\\s*")
    /** Dopiski po nazwie lekcji: " - teoria", " (zabrać zeszyty)", " z 0 h lek.", " z p. Nowak", " sala 204", " na 8 h lek.". */
    private val LESSON_TAIL = Regex("\\s+-\\s+.*$|\\s*-\\s+.*$|\\s*\\(.*$|\\s+z\\s+\\d+\\s*(h|lek|godz).*$|\\s+z\\s+p\\.\\s.*$|\\s+sala\\s+.*$|\\s+na\\s+\\d+\\s*h.*$",
        RegexOption.IGNORE_CASE)
    /** "cała klasa j.angielski", "j.niemiecki -cała klasa" - dopisek o klasie, nie część nazwy. */
    private val WHOLE_CLASS = Regex("\\s*-?\\s*ca[lł]a\\s+klasa\\s*[-:]?\\s*", RegexOption.IGNORE_CASE)
    /** Uwagi organizacyjne, nie nazwa lekcji. "z piątu" (z piątku) to skąd przeniesiono lekcję. */
    private val NOT_LESSON = Regex("oddzia|lekcj|przenies|przeło[zż]|zaj[eę]ci|grup|osob|zwoln|przychodz|[sś]wietlic|uczni|^za\\s|^ze?\\s|\\d",
        RegexOption.IGNORE_CASE)
    /** Uwagi dotyczące części klasy ("grupa 1/2 zwolniona do domu") - lekcja nie dla wszystkich, bez nagłówka z lekcji. */
    private val PARTIAL = Regex("grup|osob|zwoln|przychodz|[sś]wietlic|uczni", RegexOption.IGNORE_CASE)

    /** (fragment uwag, nazwa lekcji) - pierwszy fragment uwag, który jest nazwą lekcji; tylko przy wpisanym zastępcy. */
    private fun lessonSegment(sub: Substitution): Pair<String, String>? {
        if (sub.substituteTeacher.isNullOrBlank()) return null
        val text = sub.notes?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (PARTIAL.containsMatchIn(text)) return null
        return SEPARATORS.split(text).asSequence().map { it.trim() }.mapNotNull { segment ->
            val name = segment.replace(WHOLE_CLASS, " ").trim().replace(LESSON_TAIL, "").trim().trimEnd('.', ':')
            name.takeIf { it.length in 2..40 && it.any(Char::isLetter) && !NOT_LESSON.containsMatchIn(it) }?.let { segment to it }
        }.firstOrNull()
    }

    /** Lekcja na zastępstwie podana przez szkołę w uwagach ("edukacja zdrowotna"); null, gdy jej nie ma. */
    fun lesson(sub: Substitution): String? = lessonSegment(sub)?.second

    /**
     * Wpisy, po których lekcja się dla ucznia NIE odbywa (zwolnienie klasy/grupy): bez zastępcy
     * i z informacją typu "Uczniowie zwolnieni do domu", "Uczniowie przychodzą później",
     * "lekcja odwołana", "przeniesiona na 22.10.2026 (0)". "Przeniesione do sali", "na salę 215" i "na halę" to zmiana
     * sali, a "przeniesiona z czwartku" - lekcja, która się odbywa. "Zajęcia świetlicowe" to NIE zwolnienie
     * - uczniowie są w szkole. Przeniesiona lekcja nie pojawia się w nowym terminie, zostaje informacja w planie.
     */
    private val FREES = Regex(
        "zwolnien|przychodz\\p{L}* p[oó]\\p{L}*niej|odwo[lł]an|do domu|nie odbywa|wolne od zaj|" +
            "(?:przeniesion|prze[lł]o[zż]on)\\p{L}* na (?!sal|s\\.|hal|aul)",
        RegexOption.IGNORE_CASE
    )

    /**
     * Okienko i zwolnienie dotyczą całej klasy, chyba że uwaga mówi tylko o grupie, a wpis nie ma numeru grupy
     * ("okienko dla grupy 2/2" albo "Zajęcia Świetlicowe" z "I gr. - do domu" przy "1 I"): reszta klasy
     * ma wtedy zajęcia, a nie wiadomo, której grupy z planu to dotyczy - lekcja zostaje z informacją szkoły.
     */
    private val WINDOW = Regex("okienk", RegexOption.IGNORE_CASE)

    /**
     * "Okienko dla uczniów" (nie ma nauczyciela), a uwagi mówią o lekcji w tej godzinie: "złączenie grup - matematyka w sali 105",
     * "przeniesione z 0h lek.", "1A - j. angielski z p. Kowalską". "Na 1 godz. … z p. …" to inna godzina - okienko zostaje.
     */
    private val LESSON_IN_WINDOW = Regex("z[lł][aą]czeni\\p{L}* grup|(?:przeniesion|prze[lł]o[zż]on)\\p{L}* ze?\\b|\\bz p\\.", RegexOption.IGNORE_CASE)
    private val HOUR_IN_NOTES = Regex("\\bna (\\d+)\\.? ?(?:h|godz|lek)", RegexOption.IGNORE_CASE)

    private fun lessonInWindow(sub: Substitution): Boolean {
        val notes = sub.notes ?: return false
        return sub.substituteTeacher.isNullOrBlank() && WINDOW.containsMatchIn(sub.roomOrInfo) && !FREES.containsMatchIn(notes) &&
            LESSON_IN_WINDOW.containsMatchIn(notes) && HOUR_IN_NOTES.findAll(notes).all { it.groupValues[1].toInt() == sub.lessonNumber }
    }

    /**
     * Uwaga o części uczniów z wpisu, także gdy wpis ma numer grupy: "osoby uczęszczające na religię - świetlica; pozostałe osoby zwolnione
     * do domu", "uczniowie uczestniczący w religii - świetlica". Reszta zostaje w szkole, więc lekcja zostaje z informacją szkoły.
     */
    private val PART_OF_STUDENTS = Regex("(?<!wszystkie )\\bosoby\\b|ucz[eę]szczaj|uczestnicz[aą]c", RegexOption.IGNORE_CASE)
    // Także "dot. uczęszczających na religię, reszta zwolniona do domu": część klasy zostaje w szkole.
    private val GROUP = Regex("grup|\\bgr\\.|\\breszt|\\bpozosta[lł]|\\bdot\\.|ucz[eę]szczaj|\\bosoby\\b", RegexOption.IGNORE_CASE)

    fun freesLesson(sub: Substitution): Boolean {
        if (!sub.substituteTeacher.isNullOrBlank() || PART_OF_STUDENTS.containsMatchIn(sub.notes ?: "")) return false
        val text = sub.roomOrInfo + " " + (sub.notes ?: "")
        if (sub.groupNumber == null && GROUP.containsMatchIn(text)) return false
        return FREES.containsMatchIn(text) || WINDOW.containsMatchIn(text) && !lessonInWindow(sub)
    }

    /**
     * Lekcja odbywa się: nie ma zwolnienia ani dnia wolnego ([SchoolCalendar] - święta, przerwy, ferie,
     * wakacje, koniec zajęć klas maturalnych). Wspólna reguła przypomnień, powiadomienia na żywo, strony głównej,
     * widżetów i Przejazdów.
     */
    fun takesPlace(lesson: Lesson): Boolean =
        !lesson.hidden && !lesson.personalDayOff && !SchoolCalendar.isDayOff(lesson.date) && !SchoolCalendar.classFinished(lesson.className, lesson.date) &&
            lesson.shortened?.suspended != true &&
            !cancelled(lesson)

    /** Zwolnienie grupy nie odwołuje zajęć pozostałych widocznych grup. */
    private fun cancelled(lesson: Lesson): Boolean {
        val sub = lesson.substitution?.takeIf(::freesLesson) ?: return false
        if (sub.groupNumber == null || lesson.groups.isEmpty()) return true
        return groupsWithLesson(lesson).isEmpty()
    }

    private fun groupsWithLesson(lesson: Lesson): List<LessonGroup> {
        val freed = lesson.substitutions.filter(::freesLesson)
        return lesson.groups.filterNot { group -> freed.any { LessonGroups.substitutionMatchesGroups(it, listOf(group)) } }
    }

    fun cancellationLabel(lesson: Lesson, sub: Substitution): String {
        if (sub.groupNumber == null || cancelled(lesson)) return "Lekcja się nie odbywa"
        val freed = (lesson.substitutions.filter(::freesLesson).mapNotNull { it.groupNumber } + sub.groupNumber).distinct().sorted()
        return if (freed.size == 1) "Grupa ${freed.single()} nie ma zajęć"
            else "Grupy ${freed.dropLast(1).joinToString(", ")} i ${freed.last()} nie mają zajęć"
    }

    /**
     * [lesson] - zajęcia pozostałych grup (z ich zastępstwem, jeśli jest), [label] - "Grupa 1 nie ma zajęć",
     * [description] - to samo z treścią szkoły: "Grupa 1 nie ma zajęć (Uczniowie zwolnieni do domu)".
     */
    data class GroupRelease(val lesson: Lesson, val label: String, val description: String)

    /**
     * Zwolniona jest tylko część grup, a lekcja się odbywa - przypomnienie, powiadomienie na żywo, widżety, Start, siatka
     * tygodnia i udostępniany plan pokazują zajęcia pozostałych grup i podpis. Samo "Uczniowie zwolnieni do domu" czytali
     * też uczniowie, którzy mają lekcję. Null - zwykła lekcja, zwykłe zastępstwo albo zwolnieni są wszyscy.
     */
    fun groupRelease(lesson: Lesson): GroupRelease? {
        val sub = lesson.substitutions.firstOrNull { it.groupNumber != null && freesLesson(it) } ?: return null
        val groups = groupsWithLesson(lesson)
        if (groups.isEmpty() || cancelled(lesson)) return null
        val subs = lesson.substitutions.filter { !freesLesson(it) && LessonGroups.substitutionMatchesGroups(it, groups) }
        val label = cancellationLabel(lesson, sub)
        val reason = listOfNotNull(info(sub), notes(sub)).joinToString(" · ")
        return GroupRelease(lesson.copy(groups = groups, substitution = LessonGroups.pickSubstitution(subs, groups), substitutions = subs),
            label, if (reason.isEmpty()) label else "$label ($reason)")
    }

    /**
     * Numer grupy, gdy zastępstwo dotyczy tylko części grup pokazanych przy lekcji; null - gdy wszystkich. Uczeń, który nie
     * wybrał grup, widział nauczyciela i salę drugiej grupy jak swoje.
     */
    fun onlyGroup(lesson: Lesson, sub: Substitution): Int? =
        sub.groupNumber?.takeIf { lesson.groups.any { group -> !LessonGroups.substitutionMatchesGroups(sub, listOf(group)) } }

    /** Grupa, której dotyczy [Lesson.substitution] ([onlyGroup]); null także wtedy, gdy każda grupa jest zwolniona osobnym wpisem. */
    fun changedGroup(lesson: Lesson): Int? = lesson.substitution?.takeUnless { cancelled(lesson) }?.let { onlyGroup(lesson, it) }

    /** Zastępstwa i zwolnienia pozostałych grup, gdy na tej samej lekcji każda ma własny wpis ([Lesson.substitution] to tylko jeden z nich). */
    fun otherGroups(lesson: Lesson): List<Substitution> {
        val shown = changedGroup(lesson) ?: return emptyList()
        return lesson.substitutions.filter {
            it.groupNumber != shown && onlyGroup(lesson, it) != null && LessonGroups.substitutionMatchesGroups(it, lesson.groups)
        }.distinctBy { it.groupNumber }
    }

    /**
     * "Grupa 2: B. Lis · s. 216 · za nieobecny oddział". Bez [showTeacher] albo [showRoom] (ustawienia widżetów)
     * zastępca i sala znikają: "Grupa 2: zastępstwo".
     */
    fun groupChange(sub: Substitution, showTeacher: Boolean = true, showRoom: Boolean = true): String {
        val hasTeacher = !sub.substituteTeacher.isNullOrBlank()
        val shown = if (hasTeacher && !showRoom && isRoom(sub.roomOrInfo)) sub.copy(roomOrInfo = "") else sub
        val change = if (hasTeacher && !showTeacher) listOf(lesson(shown) ?: "zastępstwo", where(shown)) else {
            listOf(headline(shown), place(shown))
        }
        return "Grupa ${sub.groupNumber}: " + (change + notes(shown)).filterNotNull().joinToString(" · ")
    }

    /** [lesson] - zajęcia wszystkich grup według planu, [changes] - co i w której grupie się zmienia ([groupChange]). */
    data class GroupSubstitution(val lesson: Lesson, val changes: List<String>)

    /** Zastępstwo tylko części pokazanych grup - do krótkich treści: powiadomienia, widżety, Start i udostępniany plan. */
    fun groupSubstitution(lesson: Lesson, showTeacher: Boolean = true, showRoom: Boolean = true): GroupSubstitution? {
        val sub = lesson.substitution?.takeIf { changedGroup(lesson) != null } ?: return null
        return GroupSubstitution(lesson.copy(substitution = null, substitutions = emptyList()),
            (otherGroups(lesson) + sub).sortedBy { it.groupNumber }.map { groupChange(it, showTeacher, showRoom) })
    }
}
