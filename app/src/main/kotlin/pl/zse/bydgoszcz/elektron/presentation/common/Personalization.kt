package pl.zse.bydgoszcz.elektron.presentation.common

import pl.zse.bydgoszcz.elektron.domain.model.TeacherAliases
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import pl.zse.bydgoszcz.elektron.domain.model.SubjectStyle
import pl.zse.bydgoszcz.elektron.domain.model.SubjectStyles
import pl.zse.bydgoszcz.elektron.domain.model.TimetableLook

/** Personalizacja dostępna w całym UI (podawana w ElektronActivity). */
data class Personalization(
    val styles: Map<String, SubjectStyle> = emptyMap(),
    val look: TimetableLook = TimetableLook(),
    val teachers: TeacherAliases = TeacherAliases(),
    /** Podpowiedzi o obsłudze (Ustawienia -> Wygląd -> Pokazuj podpowiedzi). */
    val hints: Boolean = true
) {
    /** Nazwa przedmiotu do wyświetlenia (własna albo ze strony szkoły, bez sufiksu grupy). */
    fun subjectName(subject: String?): String? = SubjectStyles.displayName(subject, styles)

    fun subjectColor(subject: String?): Color? = SubjectStyles.colorOf(subject, styles)?.let { Color(it) }
}

val LocalPersonalization = compositionLocalOf { Personalization() }

/**
 * Tekst, który tylko objaśnia obsługę - null, gdy uczeń ukrył podpowiedzi. Stanów, błędów, ostrzeżeń, skutków
 * usuwania i wyborów potrzebnych do działania tu nie przepuszczamy: są widoczne zawsze.
 */
@Composable
@ReadOnlyComposable
fun hint(text: String?): String? = text.takeIf { LocalPersonalization.current.hints }
