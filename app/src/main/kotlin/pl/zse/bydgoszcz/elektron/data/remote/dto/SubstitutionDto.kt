package pl.zse.bydgoszcz.elektron.data.remote.dto

data class SubstitutionDto(
    val dateRaw: String,
    val originalTeacher: String,
    val lessonNumber: Int,
    val classShortName: String,
    val groupNumber: Int?,
    val roomOrInfo: String,
    val substituteTeacher: String?,
    val notes: String?,
    /** Tylko wpisy bez klasy (zajęcia łączone): przedmiot podany przez szkołę zamiast klasy. */
    val subject: String? = null,
    /** Klasa ustalona z uwag szkoły ("4A- uczniowie przychodzą…") dla wpisu bez klasy - patrz ClasslessSubstitutions.fromNotes. */
    val fromNotes: Boolean = false,
    /** Opis nierozpoznany. Nie zgadujemy klasy na podstawie nauczyciela ani uwag. */
    val unknownDescription: Boolean = false
)
