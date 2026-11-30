package pl.zse.bydgoszcz.elektron.domain.model

import java.time.LocalDate

data class Substitution(
    val id: String,
    val date: LocalDate,
    val lessonNumber: Int,
    val classShortName: String,
    val groupNumber: Int?,
    val roomOrInfo: String,
    val substituteTeacher: String?,
    val notes: String?,
    val originalTeacher: String,
    val originalSubject: String? = null
) {
    /**
     * Klasa wzięta z uwag szkoły (wpis zajęć łączonych bez klasy, np. "4A- uczniowie przychodzą na 10.45"), a nie z opisu
     * zastępstwa. Aplikacja zaznacza to przy wpisie. Znacznik w identyfikatorze - bez zmiany bazy danych.
     */
    val fromNotes: Boolean get() = id.endsWith(FROM_NOTES_ID_SUFFIX)

    companion object {
        const val FROM_NOTES_ID_SUFFIX = "|uwagi"
    }
}
