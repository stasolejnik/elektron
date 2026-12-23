package pl.zse.bydgoszcz.elektron.presentation.common.theme

import pl.zse.bydgoszcz.elektron.domain.model.SubstitutionColor
import pl.zse.bydgoszcz.elektron.domain.model.AccentColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.zse.bydgoszcz.elektron.domain.model.AccentMath
import pl.zse.bydgoszcz.elektron.domain.model.AccentSetting
import pl.zse.bydgoszcz.elektron.domain.model.BaseLook
import pl.zse.bydgoszcz.elektron.domain.model.LookSetting

/** Czerwone przyciski usuwania i komunikaty błędów są czytelne na tle i kartach każdego wyglądu. */
class LooksContrastTest {
    private fun contrast(a: Color, b: Color) = AccentMath.contrast(a.toArgb().toLong() and 0xFFFFFFFF, b.toArgb().toLong() and 0xFFFFFFFF)

    @Test fun destructiveTextIsReadableInEveryLook() {
        val looks = BaseLook.entries.filter { it != BaseLook.CUSTOM }.map { LookSetting(it) } +
            (0..350 step 10).map { LookSetting(BaseLook.CUSTOM, it.toFloat(), 1f) }
        for (look in looks) for (dark in listOf(false, true)) {
            val scheme = Looks.scheme(dark, AccentSetting(), look)
            for (surface in listOf(scheme.background, scheme.surfaceContainer, scheme.surfaceContainerHigh)) {
                val value = contrast(scheme.error, surface)
                assertTrue("$look ciemny=$dark: $value", value >= 4.5)
            }
            if (look.look != BaseLook.CLASSIC) assertTrue("$look onError", contrast(scheme.onError, scheme.error) >= 4.5)
        }
    }

    @Test fun accentAndSubstitutionTextIsReadableInEveryLook() {
        val looks = BaseLook.entries.filter { it != BaseLook.CUSTOM }.map { LookSetting(it) } +
            (0..330 step 30).map { LookSetting(BaseLook.CUSTOM, it.toFloat(), 1f) }
        val hues = (0..330 step 30).map { AccentMath.fromHsl(it.toFloat(), 1f, 0.5f) }
        val accents = AccentColor.entries.filter { it != AccentColor.CUSTOM }.map { AccentSetting(it) } +
            hues.map { AccentSetting(AccentColor.CUSTOM, it) }
        val substitutions = SubstitutionColor.entries.filter { it != SubstitutionColor.CUSTOM }.map { it to SubstitutionColor.DEFAULT_CUSTOM } +
            hues.map { SubstitutionColor.CUSTOM to it }
        for (look in looks) for (dark in listOf(false, true)) {
            for (accent in accents) {
                val scheme = Looks.scheme(dark, accent, look)
                for (surface in listOf(scheme.background, scheme.surfaceContainerHigh)) {
                    val value = contrast(scheme.primary, surface)
                    assertTrue("$look ciemne=$dark, akcent $accent: $value", value >= 4.49)
                }
                assertTrue("$look napis na przycisku", contrast(scheme.onPrimary, scheme.primary) >= 4.5)
            }
            val base = Looks.scheme(dark, AccentSetting(), look)
            for ((color, custom) in substitutions) {
                val scheme = SubstitutionTheme.apply(base, color, custom, dark)
                for (surface in listOf(scheme.background, scheme.surfaceContainerHigh)) {
                    val value = contrast(scheme.tertiary, surface)
                    assertTrue("$look ciemne=$dark, zastępstwo $color: $value", value >= 4.49)
                }
            }
        }
    }

    @Test fun classicLookKeepsItsColors() {
        for (color in AccentColor.entries.filter { it != AccentColor.CUSTOM }) {
            val accent = AccentSetting(color)
            if (Looks.scheme(false, accent, LookSetting()).primary != Accents.light(accent).primary) throw AssertionError("$color")
        }
        val base = Looks.scheme(false, AccentSetting(), LookSetting())
        assertTrue(SubstitutionTheme.apply(base, SubstitutionColor.DEFAULT, SubstitutionColor.DEFAULT_CUSTOM, false).tertiary == base.tertiary)
    }
}
