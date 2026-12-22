package pl.zse.bydgoszcz.elektron.presentation.common.theme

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
}
