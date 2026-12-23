package pl.zse.bydgoszcz.elektron.presentation.common.glass

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

/** Szklany pasek: kapsułka zaznaczenia ma dobry kształt i nie dotyka podpisów na żadnym ekranie, także z literami 200%. */
class GlassBarSizeTest {
    /** "Zastępstwa" literami 11 sp - najdłuższy podpis na pasku. */
    private val widest = 52f

    private fun size(screen: Int, tabs: Int, letters: Float = 1f): GlassBarSize =
        GlassBarSize.of(minOf(screen - 32, 520).dp, tabs, (widest * letters).dp, (11 * letters).dp)

    private fun everywhere(tabs: IntRange, screens: IntProgression = 320..600 step 5, check: (String, GlassBarSize, Dp) -> Unit) {
        for (screen in screens) for (count in tabs) for (letters in listOf(0.85f, 1f, 1.3f, 1.5f, 2f)) {
            val size = size(screen, count, letters)
            check("$screen dp, $count zakładek, litery $letters: $size", size, (widest * letters * size.label).dp)
        }
    }

    @Test fun pillIsAWideCapsule() = everywhere(2..6) { name, size, _ ->
        assertTrue(name, (size.slot + size.wider) / size.pill >= 1.2f)
    }

    @Test fun pillDoesNotTouchTheNextLabel() = everywhere(2..5) { name, size, label ->
        assertTrue(name, (size.slot - label) / 2 - size.wider / 2 >= 2.9.dp)
    }

    @Test fun labelFitsInsideTheRoundedPill() = everywhere(2..5) { name, size, label ->
        // Dolna krawędź liter: tam zaokrąglenie kapsułki zabiera najwięcej miejsca z boku.
        val radius = size.pill.value / 2
        val below = (size.icon.value + size.line.value) / 2 - size.line.value * 0.22f
        val half = (size.slot + size.wider).value / 2 - radius + sqrt(radius * radius - below * below)
        assertTrue("$name miejsce $half", label.value / 2 <= half - 1.9f)
    }

    @Test fun contentFitsInHeightAndTouchTargetStays() = everywhere(2..7) { name, size, _ ->
        assertTrue(name, size.icon + size.line <= size.pill)
        assertTrue(name, size.height >= 48.dp)
    }

    @Test fun tabsFillTheBarUnlessThereAreOnlyAFew() {
        for (screen in 320..600 step 5) for (count in 2..7) {
            val size = size(screen, count)
            val room = minOf(screen - 32, 520).toFloat()
            assertTrue("$screen dp, $count", size.width.value <= room + 0.01f)
            if (size.slot < 100.dp) assertEquals("$screen dp, $count", room, size.width.value, 0.01f)
        }
        assertEquals(316f, size(411, 3).width.value, 0.01f)
    }

    /** Przy zwykłych literach podpisy nie maleją bez potrzeby. */
    @Test fun labelsStayReadableOnUsualPhones() {
        for (screen in listOf(360, 384, 393, 411, 430)) assertEquals("$screen dp", 1f, size(screen, 5).label, 0.03f)
        assertTrue(size(320, 5).label * 11 >= 9f)
        assertTrue(size(320, 5, 2f).label * 22 >= 9f)
    }
}
