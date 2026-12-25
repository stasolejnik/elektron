package pl.zse.bydgoszcz.elektron.domain.model

/**
 * "Możliwe zastępstwo": wpis ze strony zastępstw bez przypisanej klasy (np. zajęcia łączone, przy których szkoła podała
 * przedmiot zamiast klasy), którego dzień, numer lekcji i nauczyciel ("Za: …") zgadzają się z lekcją w planie. Szkoła nie
 * mówi, której klasy dotyczy, więc to tylko wskazówka - lekcja z własnym zastępstwem (także z klasą wziętą z uwag) jej nie
 * dostaje.
 */
object PossibleSubstitutions {

    fun attach(lessons: List<Lesson>, substitutions: List<Substitution>): List<Lesson> {
        val classless = substitutions.filter { it.classShortName.isBlank() && !it.fromNotes }
            .groupBy { it.date to it.lessonNumber }
        if (classless.isEmpty()) return lessons
        return lessons.map { lesson ->
            if (lesson.substitutions.isNotEmpty()) return@map lesson
            val matching = classless[lesson.date to lesson.number].orEmpty()
                .filter { sub -> lesson.groups.any { matches(sub, it) } }
            if (matching.isEmpty()) lesson else lesson.copy(possibleSubstitutions = matching)
        }
    }

    fun matches(sub: Substitution, group: LessonGroup): Boolean = sameTeacher(sub.originalTeacher, group.teacherFullName)

    /** Nauczyciel z zastępstwa ("Izabela Kowalska") to nauczyciel grupy ("I. Kowalska"): to samo nazwisko i inicjał imienia. */
    fun sameTeacher(name: String, planned: String?): Boolean {
        val a = parts(name) ?: return false
        val b = planned?.let(::parts) ?: return false
        return a.surname == b.surname && (a.initial == null || b.initial == null || a.initial == b.initial)
    }

    private val WORD_BREAK = Regex("[\\s.]+")

    private data class Name(val initial: Char?, val surname: String)

    /** "Izabela Kowalska", "I. Kowalska", "I.Kowalska" -> (i, kowalska); samo nazwisko - bez inicjału. */
    private fun parts(name: String): Name? {
        val words = name.trim().lowercase().split(WORD_BREAK).filter { it.isNotEmpty() }
        if (words.isEmpty()) return null
        return Name(words.first().first().takeIf { words.size > 1 }, words.last())
    }
}
