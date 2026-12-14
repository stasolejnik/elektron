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

    private const val SEPARATOR = '\u0002'
}
