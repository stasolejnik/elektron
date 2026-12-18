package pl.zse.bydgoszcz.elektron.domain.model

/**
 * Znaczniki "Nowe" i "Zmienione" w zakładce Zastępstwa: co pojawiło się albo zmieniło od poprzedniego
 * otwarcia zakładki. Po powiadomieniu od razu widać, którego wpisu dotyczyło.
 *
 * Obejrzane zastępstwo zapisujemy jako [key]: znacznik lekcji ([SubstitutionNotice.tag] - dzień, lekcja, klasa,
 * grupa, nieobecny nauczyciel) i odcisk treści ([SubstitutionNotice.fingerprint] - ID z salą i zastępcą oraz uwagi).
 * Inny odcisk przy tym samym znaczniku lekcji to poprawka szkoły (np. inna sala) - "Zmienione".
 */
object SubstitutionChanges {
    enum class Mark(val label: String) { NEW("Nowe"), CHANGED("Zmienione") }

    fun key(sub: Substitution): String = "${SubstitutionNotice.tag(sub)}$SEPARATOR${SubstitutionNotice.fingerprint(sub)}"

    /**
     * Znaczniki wpisów z [current] (ID -> znacznik); wpisy bez zmian pominięte. [viewed] null - zakładka
     * nie była jeszcze otwierana (świeża instalacja, aktualizacja aplikacji): bez znaczników, inaczej
     * wszystko byłoby "nowe".
     */
    fun marks(current: List<Substitution>, viewed: Set<String>?): Map<String, Mark> {
        if (viewed == null) return emptyMap()
        val fingerprints = viewed.mapTo(HashSet()) { it.substringAfter(SEPARATOR) }
        val lessons = viewed.mapTo(HashSet()) { it.substringBefore(SEPARATOR) }
        return current.mapNotNull { sub ->
            when {
                SubstitutionNotice.fingerprint(sub) in fingerprints -> null
                SubstitutionNotice.tag(sub) in lessons -> sub.id to Mark.CHANGED
                else -> sub.id to Mark.NEW
            }
        }.toMap()
    }

    /** [previous] obejmuje wyłącznie dni, które szkoła opublikowała w całości.
     * Korekta sali, zastępcy lub podziału grup nie oznacza powrotu do zwykłego planu.
     * Jeśli ten sam wpis stracił przypisanie do klasy, również nie ogłaszamy wycofania.
     */
    fun withdrawn(previous: List<Substitution>, current: List<Substitution>, seen: Set<String>): List<Substitution> {
        if (previous.isEmpty()) return emptyList()
        val byLesson = current.groupBy { it.date to it.lessonNumber }
        return previous.filter { old ->
            old.classShortName.isNotBlank() && old.id in seen && !old.id.startsWith("dev|") &&
                byLesson[old.date to old.lessonNumber].orEmpty().none { sub ->
                    (sub.classShortName.equals(old.classShortName, ignoreCase = true) &&
                        (sub.groupNumber == null || old.groupNumber == null || sub.groupNumber == old.groupNumber)) ||
                        (sub.classShortName.isBlank() && sub.originalTeacher == old.originalTeacher)
                }
        }.distinctBy(SubstitutionNotice::tag)
    }

    private const val SEPARATOR = '\u0002'
}
