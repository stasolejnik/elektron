package pl.zse.bydgoszcz.elektron.presentation.common.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import pl.zse.bydgoszcz.elektron.domain.model.GlassSetting
import kotlin.math.sqrt

/** Szyba nad treścią. [limit] - granica jasności treści widocznej przez szkło: patrz [GlassTheme.limit]. */
@Immutable
class Pane internal constructor(val tint: Color, val limit: Float)

/**
 * Motyw "Szkło" (Ustawienia -> Wygląd, eksperymentalny): szkło zamiast pełnych powierzchni. Nie ma własnej
 * palety - tło, akcent i kolor zastępstw są te same co w zwykłym wyglądzie (także z tapety), a stąd wyliczane są
 * karty, szyba i jej krawędzie. null w [LocalGlass] - zwykły wygląd.
 */
@Immutable
class Glass internal constructor(
    val dark: Boolean,
    /** Przezroczystość 0% to pełne powierzchnie: bez rozmycia i bez treści pod spodem. */
    val seeThrough: Boolean,
    /** Tło ekranu pod szkłem. */
    val background: Color,
    /** Szyba nad treścią ekranu (pasek, panel "Więcej", przyciski u góry): pod spodem widać rozmytą treść. */
    val bar: Pane,
    /** Szyba okien i menu - mocniejsza, bo leży na niej dłuższy tekst. */
    val window: Pane,
    /** To samo dla arkuszy: w jasnym motywie w kolorze tła, bo leżą na nich białe karty. */
    val sheet: Pane,
    /** Kapsułka zaznaczonej zakładki. */
    val pill: Color,
    /** Kolor zaznaczonej zakładki: akcent, w razie potrzeby odrobinę jaśniejszy albo ciemniejszy, żeby był czytelny na [pill]. */
    val selected: Color,
    /** Akcent na przyciskach, przełącznikach i suwakach: dokładnie wybrany, także w oknach ([GlassTheme.onWindow]). */
    val accent: Color,
    val onAccent: Color,
    /** Udział koloru tła w treści przewijanej pod tytułem ekranu. */
    val haze: Float,
    /** Przyciski w górnym pasku. */
    val button: Color,
    /** Karty i pola leżące na szybie okna. */
    val inset: Color,
    /** Drugorzędne przyciski, chipy i tory przełączników: półprzezroczysta szarość pasująca do każdego tła. */
    val fill: Color,
    /** Lekki odblask na szybie: tyle bieli przy górnej krawędzi, dalej coraz mniej. */
    val sheen: Float,
    /** Odblask na krawędzi: mocny u góry, słabszy u dołu, prawie niewidoczny po bokach. */
    val edge: List<Color>,
    /** To samo, delikatniej - krawędzie kart w treści. */
    val cardEdge: List<Color>,
    /** Cienka linia odcinająca jasną szybę od jasnej treści (w ciemnym motywie zbędna). */
    val outline: Color,
    val shadow: Color
) {
    /** Krawędź karty. Gradient liczony na jej wymiar, więc działa dla każdej wielkości. */
    val cardBorder: BorderStroke = BorderStroke(CARD_EDGE,
        Brush.linearGradient(0f to cardEdge[0], 0.5f to cardEdge[1], 1f to cardEdge[2],
            start = Offset.Zero, end = Offset.Infinite))

    /** Krawędź przycisku w pełnym kolorze (akcent, zastępstwa): światło od góry, takie samo w obu motywach. */
    val accentBorder: BorderStroke = BorderStroke(1.dp, Brush.verticalGradient(
        0f to Color.White.copy(alpha = 0.46f), 0.5f to Color.White.copy(alpha = 0.10f), 1f to Color.White.copy(alpha = 0.24f)))

    companion object {
        val CARD_EDGE = 0.8.dp
    }
}

val LocalGlass = staticCompositionLocalOf<Glass?> { null }

/** Krawędź karty w motywie "Szkło"; null w zwykłym wyglądzie (karta bez obramowania, jak dotąd). */
@Composable
fun glassBorder(): BorderStroke? = LocalGlass.current?.cardBorder

/** Większe zaokrąglenia: przyciski i przełączniki wychodzą z nich jako kapsułki. */
val GlassShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

/**
 * Kolory szkła przy wybranej przezroczystości. Na każdym poziomie (GlassThemeTest: wszystkie wyglądy i akcenty, także przy
 * najgorszej treści pod spodem) napisy na szybach mają kontrast co najmniej 4.5:1: im bardziej przezroczysta szyba, tym
 * mocniej treść pod nią jest przygaszana (w jasnym motywie rozjaśniana), a drugorzędny tekst i akcent - w razie
 * potrzeby - odrobinę mocniejsze.
 */
object GlassTheme {
    /** Wartość przy przezroczystości 0, 50 (domyślna) i 100 procent; pomiędzy - równomiernie. */
    private class Scale(val none: Float, val usual: Float, val most: Float) {
        fun at(percent: Int): Float {
            val level = percent.coerceIn(0, 100) / 50f
            return if (level <= 1f) none + (usual - none) * level else usual + (most - usual) * (level - 1f)
        }
    }

    /** Udział koloru karty nad tłem: w ciemnym karty są spokojniejsze niż zwykle, bo kształt pokazuje krawędź. */
    private val CARD_DARK = Scale(1f, 0.62f, 0.26f)
    private val CARD_LIGHT = Scale(1f, 1f, 0.45f)
    private val BAR_DARK = Scale(1f, 0.70f, 0.30f)
    private val BAR_LIGHT = Scale(1f, 0.66f, 0.24f)
    private val WINDOW = Scale(1f, 0.84f, 0.50f)
    private val PILL_DARK = Scale(1f, 0.92f, 0.80f)
    private val PILL_LIGHT = Scale(1f, 0.86f, 0.72f)
    private val HAZE = Scale(1f, 0.9f, 0.74f)

    /** Najjaśniejsze (w jasnym motywie najciemniejsze) dopuszczalne tło napisów: pasek - wprost, okna - o tyle inne niż szyba. */
    private const val BAR_WORST_DARK = 0.43f
    private const val BAR_WORST_LIGHT = 0.60f
    private val WINDOW_WORST_DARK = Scale(0f, 0.05f, 0.11f)
    private val WINDOW_WORST_LIGHT = Scale(0f, 0.08f, 0.17f)
    private const val SHEEN_DARK = 0.07f

    fun scheme(base: ColorScheme, dark: Boolean, transparency: Int = GlassSetting.DEFAULT_TRANSPARENCY): ColorScheme {
        val share = (if (dark) CARD_DARK else CARD_LIGHT).at(transparency)
        if (share >= 1f) return base
        val card = base.surfaceContainerHighest.copy(alpha = share).compositeOver(base.background)
        return base.copy(
            surfaceContainerHighest = card,
            // Karta równa surfaceVariant straciłaby czarny (biały) tekst na rzecz szarego (contentColorFor).
            surfaceVariant = if (card != base.surfaceVariant) base.surfaceVariant
                else base.surfaceVariant.let { it.copy(blue = if (it.blue > 0.5f) it.blue - 1 / 255f else it.blue + 1 / 255f) },
            onSurfaceVariant = Contrast.readable(base.onSurfaceVariant, card, dark)
        )
    }

    /** [base] - kolory bez zmian z tego motywu ([scheme]). */
    fun glass(base: ColorScheme, dark: Boolean, transparency: Int = GlassSetting.DEFAULT_TRANSPARENCY): Glass {
        // Jasne kolory z tapety mają karty ciemniejsze od tła - szyba bierze jaśniejszy z dwóch.
        val color = if (dark) lerp(base.surfaceContainerHigh, Color.White, 0.06f)
            else if (base.background.luminance() > base.surfaceContainerHigh.luminance()) base.background else base.surfaceContainerHigh
        val bar = pane(color, (if (dark) BAR_DARK else BAR_LIGHT).at(transparency), if (dark) BAR_WORST_DARK else BAR_WORST_LIGHT, dark)
        fun window(tint: Color) = pane(tint, WINDOW.at(transparency), brightness(tint) +
            if (dark) WINDOW_WORST_DARK.at(transparency) else -WINDOW_WORST_LIGHT.at(transparency), dark)
        // Kapsułka leży na szybie.
        val pill = if (dark) lerp(color, Color.White, 0.08f).copy(alpha = PILL_DARK.at(transparency))
            else lerp(color, Color.Black, 0.075f).copy(alpha = PILL_LIGHT.at(transparency))
        return Glass(
            dark = dark,
            seeThrough = transparency > 0,
            background = base.background,
            bar = bar,
            window = window(color),
            sheet = window(if (dark) color else base.background),
            pill = pill,
            selected = Contrast.readable(base.primary, pill.compositeOver(worst(bar, dark)), dark),
            accent = base.primary,
            onAccent = base.onPrimary,
            haze = HAZE.at(transparency),
            button = if (dark) Color.White.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.78f),
            inset = if (dark) Color.White.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.62f),
            fill = if (dark) Color.White.copy(alpha = 0.11f) else Color.Black.copy(alpha = 0.06f),
            sheen = if (dark) SHEEN_DARK else 0.4f,
            edge = if (dark) listOf(white(0.42f), white(0.08f), white(0.22f)) else listOf(white(1f), white(0.45f), white(0.9f)),
            cardEdge = if (dark) listOf(white(0.19f), white(0.08f), white(0.13f))
                else listOf(line(base, 0.75f), line(base, 0.45f), line(base, 0.9f)),
            outline = if (dark) Color.Transparent else Color.Black.copy(alpha = 0.10f),
            shadow = Color.Black.copy(alpha = if (dark) 0.5f else 0.16f)
        )
    }

    /**
     * Kolory wewnątrz okna z [glass]: karty i pola są jaśniejszym szkłem, a drugorzędny tekst oraz napisy w kolorze akcentu,
     * zastępstw i błędu - w razie potrzeby mocniejsze, bo przez szybę może prześwitywać dowolna treść. Kolory zmieniają się
     * możliwie mało: na szybie mają kontrast 4.5:1, a w najgorszym miejscu (karta pod odblaskiem) co najmniej 3:1.
     */
    fun onWindow(base: ColorScheme, glass: Glass): ColorScheme {
        val pane = worst(glass.sheet, glass.dark)
        val card = windowWorst(glass, glass.sheet)
        fun colored(color: Color) = Contrast.readable(Contrast.readable(color, pane, glass.dark), card, glass.dark, 3f)
        return base.copy(
            surfaceContainerLow = glass.inset, surfaceContainer = glass.inset, surfaceContainerHigh = glass.inset,
            surfaceContainerHighest = glass.inset,
            onSurfaceVariant = Contrast.readable(base.onSurfaceVariant, card, glass.dark),
            primary = colored(base.primary),
            tertiary = colored(base.tertiary),
            error = colored(base.error)
        )
    }

    /** Tło napisów na szybie przy najgorszej treści pod spodem: białej w ciemnym motywie, czarnej w jasnym. */
    internal fun worst(pane: Pane, dark: Boolean): Color {
        val seen = if (dark) pane.limit.coerceAtMost(1f) else pane.limit.coerceAtLeast(0f)
        return pane.tint.compositeOver(Color(seen, seen, seen))
    }

    /** To samo w oknie. W ciemnym motywie jeszcze jaśniej jest na karcie i pod odblaskiem przy górnej krawędzi. */
    internal fun windowWorst(glass: Glass, pane: Pane): Color {
        val plain = worst(pane, glass.dark)
        return if (glass.dark) glass.inset.compositeOver(white(glass.sheen).compositeOver(plain)) else plain
    }

    private fun pane(color: Color, alpha: Float, worst: Float, dark: Boolean) =
        Pane(color.copy(alpha = alpha), limit(brightness(color), alpha, worst, dark))

    /**
     * Do jakiej jasności (0..1) przygasić treść pod szybą, żeby tło napisów nie było jaśniejsze niż [worst]; w jasnym
     * motywie - od jakiej ją rozjaśnić, żeby nie było ciemniejsze. 1 (w jasnym 0) - treść bez zmian.
     */
    internal fun limit(color: Float, alpha: Float, worst: Float, dark: Boolean): Float =
        if (alpha >= 1f) { if (dark) 1f else 0f } else ((worst - alpha * color) / (1f - alpha)).coerceIn(0f, 1f)

    /** Jasność tak jak liczy ją soczewka szkła: pierwiastek z luminancji. */
    internal fun brightness(color: Color): Float = sqrt(color.copy(alpha = 1f).luminance())

    private fun white(alpha: Float) = Color.White.copy(alpha = alpha)
    private fun line(base: ColorScheme, alpha: Float) = base.outlineVariant.copy(alpha = alpha)
}
