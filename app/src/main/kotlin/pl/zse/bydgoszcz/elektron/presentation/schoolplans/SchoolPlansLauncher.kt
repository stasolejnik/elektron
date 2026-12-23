package pl.zse.bydgoszcz.elektron.presentation.schoolplans

import androidx.compose.runtime.compositionLocalOf
import java.time.LocalDate

/**
 * Otwieranie "Planów szkoły" z planu i ze szczegółów lekcji. Plany są warstwą w głównym oknie
 * (`ElektronNavHost`, jak "Twoje grupy"), a nie osobnym oknem dialogu: w oknie dialogu każda klatka
 * przewijania kosztowała wątek UI ponad dwa razy więcej (pomiar: mediana 28 ms zamiast 13 ms na emulatorze).
 * [isOpen] - plany są na ekranie.
 */
class SchoolPlansLauncher(val isOpen: Boolean = false, private val open: (String) -> Unit = {}) {
    fun openList() = open(LIST)
    /** Plan sali albo nauczyciela od razu na oglądanym dniu. */
    fun openPlan(id: String, date: LocalDate) = open(ScheduleTarget(id, date).encoded)

    companion object {
        /** Znacznik: lista nauczycieli i sal (bez otwartego planu). */
        const val LIST = "lista"
    }
}

val LocalSchoolPlans = compositionLocalOf { SchoolPlansLauncher() }
