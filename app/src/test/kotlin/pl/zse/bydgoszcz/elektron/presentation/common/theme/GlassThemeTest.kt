package pl.zse.bydgoszcz.elektron.presentation.common.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.contentColorFor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.zse.bydgoszcz.elektron.domain.model.AccentColor
import pl.zse.bydgoszcz.elektron.domain.model.AccentSetting
import pl.zse.bydgoszcz.elektron.domain.model.BaseLook
import pl.zse.bydgoszcz.elektron.domain.model.LookSetting
import pl.zse.bydgoszcz.elektron.domain.model.SubstitutionColor

/** Motyw "Szkło": napisy są czytelne w każdym wyglądzie, akcencie i kolorze zastępstw, przy każdej przezroczystości. */
class GlassThemeTest {
    private val looks = BaseLook.entries.filter { it != BaseLook.CUSTOM }.map { LookSetting(it) } +
        (0..330 step 30).flatMap { hue -> listOf(0f, 0.5f, 1f).map { LookSetting(BaseLook.CUSTOM, hue.toFloat(), it) } }
    private val accents = AccentColor.entries.filter { it != AccentColor.CUSTOM }.map { AccentSetting(it) } +
        listOf(0xFFFFFF00, 0xFF00FF00, 0xFFFFFFFF, 0xFF101010, 0xFFE0A000).map { AccentSetting(AccentColor.CUSTOM, it) } +
        SubstitutionColor.entries.map { AccentSetting(substitution = it) }

    private fun everywhere(check: (name: String, base: ColorScheme, dark: Boolean, transparency: Int) -> Unit) {
        for (dark in listOf(false, true)) for (look in looks) for (accent in accents) {
            val base = SubstitutionTheme.apply(Looks.scheme(dark, accent, look), accent.substitution, accent.substitutionCustom, dark)
            for (transparency in 0..100 step 10) check("$look ${accent.color} ${accent.substitution} ciemny=$dark $transparency%", base, dark, transparency)
        }
    }

    private fun readable(name: String, text: Color, background: Color, least: Float = 4.5f) {
        val value = Contrast.of(text, background)
        assertTrue("$name: $value", value >= least - 0.01f)
    }

    @Test fun textOnGlassIsReadableOverAnyContent() = everywhere { name, base, dark, transparency ->
        val glass = GlassTheme.glass(base, dark, transparency)
        val bar = GlassTheme.worst(glass.bar, dark)
        readable("$name napisy na pasku", base.onSurface, bar)
        readable("$name wybrana zakładka", glass.selected, glass.pill.compositeOver(bar))
        // Przyciski są w dokładnie wybranym akcencie, także w oknach.
        assertEquals(name, base.primary, glass.accent)
        assertEquals(name, base.onPrimary, glass.onAccent)
        val window = GlassTheme.onWindow(base, glass)
        for (pane in listOf(glass.window, glass.sheet)) {
            val card = GlassTheme.windowWorst(glass, pane)
            for ((place, background) in listOf("okno" to GlassTheme.worst(pane, dark), "karta w oknie" to card)) {
                readable("$name $place", window.onSurface, background)
                readable("$name $place, drugorzędny tekst", window.onSurfaceVariant, background)
            }
            for ((what, color) in listOf("akcent" to window.primary, "zastępstwo" to window.tertiary, "czerwień" to window.error)) {
                readable("$name okno, $what", color, GlassTheme.worst(pane, dark))
                readable("$name karta w oknie, $what", color, card, 3f)
            }
        }
    }

    @Test fun textOnCardsIsReadable() = everywhere { name, base, dark, transparency ->
        val scheme = GlassTheme.scheme(base, dark, transparency)
        val card = scheme.surfaceContainerHighest
        readable("$name karta", scheme.onSurface, card)
        readable("$name karta, drugorzędny tekst", scheme.onSurfaceVariant, card)
        // Karta równa surfaceVariant dostałaby szary tekst zamiast czarnego albo białego.
        assertEquals(name, scheme.onSurface, scheme.contentColorFor(card))
    }

    @Test fun moreTransparentMeansLessTint() {
        for (dark in listOf(false, true)) {
            val base = Looks.scheme(dark, AccentSetting(), LookSetting())
            val levels = (0..100 step 5).map { GlassTheme.glass(base, dark, it) }
            levels.zipWithNext { less, more ->
                assertTrue(more.bar.tint.alpha < less.bar.tint.alpha)
                assertTrue(more.window.tint.alpha < less.window.tint.alpha)
                assertTrue("okna są pełniejsze niż pasek", more.window.tint.alpha > more.bar.tint.alpha)
            }
        }
    }

    @Test fun zeroMeansSolidSurfaces() {
        for (dark in listOf(false, true)) {
            val base = Looks.scheme(dark, AccentSetting(), LookSetting())
            val glass = GlassTheme.glass(base, dark, 0)
            assertFalse(glass.seeThrough)
            for (pane in listOf(glass.bar, glass.window, glass.sheet)) assertEquals(1f, pane.tint.alpha)
            assertEquals(base.surfaceContainerHighest, GlassTheme.scheme(base, dark, 0).surfaceContainerHighest)
            assertTrue(GlassTheme.glass(base, dark, 5).seeThrough)
        }
    }

    /** Tło, akcent i kolor zastępstw to nadal wybór ucznia. */
    @Test fun chosenColorsStay() = everywhere { name, base, dark, transparency ->
        val scheme = GlassTheme.scheme(base, dark, transparency)
        assertEquals(name, base.background, scheme.background)
        assertEquals(name, base.primary, scheme.primary)
        assertEquals(name, base.primaryContainer, scheme.primaryContainer)
        assertEquals(name, base.tertiary, scheme.tertiary)
        assertEquals(name, base.tertiaryContainer, scheme.tertiaryContainer)
    }

    @Test fun contentUnderClearGlassIsDimmedOrLifted() {
        // Pół przezroczysta biała szyba nad czernią dawałaby 0,5: treść trzeba rozjaśnić, żeby tło miało 0,8.
        assertEquals(0.6f, GlassTheme.limit(1f, 0.5f, 0.8f, dark = false), 0.001f)
        assertEquals(0f, GlassTheme.limit(1f, 0.9f, 0.8f, dark = false), 0.001f)
        // Ciemna szyba nad bielą: przygaszona, żeby tło nie było jaśniejsze niż 0,4.
        assertEquals(0.6f, GlassTheme.limit(0.2f, 0.5f, 0.4f, dark = true), 0.001f)
        assertEquals(1f, GlassTheme.limit(0.2f, 0.9f, 0.4f, dark = true), 0.001f)
        assertNotEquals(GlassTheme.limit(0.2f, 1f, 0.4f, dark = true), GlassTheme.limit(1f, 1f, 0.8f, dark = false))
    }
}
