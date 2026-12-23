package pl.zse.bydgoszcz.elektron.presentation.common.glass

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.launch
import pl.zse.bydgoszcz.elektron.presentation.common.theme.Glass
import pl.zse.bydgoszcz.elektron.presentation.common.theme.LocalGlass
import kotlin.math.abs
import kotlin.math.sqrt

/** Czy przez szkło widać treść, a jeśli nie - dlaczego. */
internal enum class GlassBlur(/** Do raportu "Zgłoś problem". */ val report: String) {
    ON("z rozmyciem"),
    /** Rozmycie okien wyłączone w Androidzie (opcje programisty, ułatwienia dostępu). */
    SYSTEM("bez rozmycia: ustawienia Androida"),
    /** Android przed 13 albo telefon z małą pamięcią. */
    UNSUPPORTED("bez rozmycia: ten telefon")
}

/**
 * Czy szkło może rozmywać treść. Rozmycie warstwy odświeżanej razem z treścią działa poprawnie od Androida 13;
 * wyłącza je też telefon z małą pamięcią i systemowe "ogranicz rozmycie". Oszczędzanie baterii nic tu nie zmienia:
 * kto chce mniej rozmycia, ustawia mniejszą przezroczystość.
 */
internal object GlassSupport {
    fun check(context: Context): GlassBlur = when {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU -> GlassBlur.UNSUPPORTED
        context.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true -> GlassBlur.UNSUPPORTED
        runCatching { Settings.Global.getInt(context.contentResolver, "disable_window_blurs", 0) }.getOrDefault(0) != 0 -> GlassBlur.SYSTEM
        else -> GlassBlur.ON
    }
}

/** Ustawienie Androida można zmienić tylko poza aplikacją, więc wystarcza sprawdzenie przy każdym powrocie do niej. */
@Composable
internal fun rememberGlassBlur(): GlassBlur {
    val context = LocalContext.current
    var blur by remember { mutableStateOf(GlassSupport.check(context)) }
    LifecycleResumeEffect(context) { blur = GlassSupport.check(context); onPauseOrDispose { } }
    return blur
}

/** Cała treść okna aplikacji: przez nią patrzą szklane okna, menu i arkusze. W zwykłym wyglądzie nic nie zmienia. */
@Composable
fun GlassWindow(content: @Composable () -> Unit) {
    // Przy przezroczystości 0% nic nie widać przez szkło, więc nie ma też nagrywania i rozmywania ekranu.
    val blur = if (LocalGlass.current?.seeThrough == true) rememberGlassBlur() else null
    val backdrop = if (blur == GlassBlur.ON) rememberGlassBackdrop() else null
    // Raport awarii zawiera logi aplikacji: przy błędzie rysowania musi być widać, że motyw był włączony.
    LaunchedEffect(blur) { blur?.let { Log.i("Glass", "Motyw Szkło ${it.report}") } }
    CompositionLocalProvider(LocalGlassBackdrop provides backdrop) {
        Box(Modifier.fillMaxSize().glassSource(backdrop)) { content() }
    }
}

/** Ile miejsca na dole ekranu zajmuje pływający pasek - listy kończą się nad nim, a przewijana treść pod nim przechodzi. */
val LocalDockInset = compositionLocalOf { 0.dp }

/**
 * Wymiary szklanego paska, liczone z jego szerokości, liczby zakładek i najdłuższego podpisu. Na każdym ekranie i przy
 * każdej wielkości liter: kapsułka zaznaczenia jest wyraźnie szersza niż wyższa, podpis mieści się w niej z zapasem (także
 * przy zaokrągleniu), nie dotyka ona podpisu obok, a przy końcu paska ma z boku taki sam odstęp jak od góry i dołu.
 */
@Immutable
internal data class GlassBarSize(
    val count: Int,
    /** Szerokość zakładki. */
    val slot: Dp,
    /** O tyle kapsułka jest szersza od zakładki. */
    val wider: Dp,
    val icon: Dp,
    /** Wielkość podpisu względem zwykłej. */
    val label: Float,
    /** Wysokość wiersza podpisu. */
    val line: Dp,
    /** Wysokość kapsułki. */
    val pill: Dp
) {
    /** Cały pasek: przy kilku zakładkach węższy niż ekran, żeby kapsułka nie była długim paskiem. */
    val width: Dp get() = slot * count + side * 2
    val height: Dp get() = pill + INSET * 2
    /** Odstęp zakładek od boku paska: skrajna kapsułka też jest wtedy na środku swojej zakładki. */
    val side: Dp get() = INSET + wider / 2

    /** Połowa szerokości kapsułki na wysokości dolnej krawędzi liter - tam zaokrąglenie zabiera najwięcej miejsca. */
    internal val roomAtLabel: Dp get() {
        val radius = pill.value / 2
        val below = (icon.value + line.value) / 2 - line.value * 0.22f
        return ((slot + wider).value / 2 - radius + sqrt((radius * radius - below * below).coerceAtLeast(0f))).dp
    }

    companion object {
        val INSET = 4.dp
        /** Kapsułka jest co najmniej tyle razy szersza niż wyższa. */
        const val SHAPE = 1.25f
        /** Pasek ma co najmniej 48 dp wysokości (dotyk). */
        private val LOWEST = 40.dp
        private val WIDEST_SLOT = 100.dp
        private val PADDING = 11.dp
        private val SMALLEST_LABEL = 7.5.dp

        /** [width] - miejsce na pasek, [widest] i [font] - najdłuższy podpis i wielkość jego liter przy zwykłej wielkości. */
        fun of(width: Dp, count: Int, widest: Dp, font: Dp): GlassBarSize {
            val roomy = fit(width, count, widest, font, wider = 8.dp, icon = 26.dp, gap = 4.dp)
            // Wąski ekran albo dużo zakładek: węższa kapsułka i mniejsza ikona zamiast bardzo małych liter.
            return if (roomy.label * font.value >= minOf(10f, font.value * 0.93f)) roomy
                else fit(width, count, widest, font, wider = 4.dp, icon = 24.dp, gap = 3.dp)
        }

        private fun fit(width: Dp, count: Int, widest: Dp, font: Dp, wider: Dp, icon: Dp, gap: Dp): GlassBarSize {
            val slot = minOf((width - INSET * 2 - wider) / count, WIDEST_SLOT)
            val smallest = (SMALLEST_LABEL / font).coerceAtMost(1f)
            fun size(label: Float): GlassBarSize {
                val line = font * label * (4 / 3f)
                return GlassBarSize(count, slot, wider, icon, label, line,
                    pill = minOf(icon + line + PADDING, (slot + wider) / SHAPE).coerceAtLeast(maxOf(LOWEST, icon + line + 1.dp)))
            }
            var label = 1f
            while (label > smallest) {
                val size = size(label)
                val half = widest * label / 2
                if (half <= slot / 2 - wider / 2 - gap && half <= size.roomAtLabel - 2.dp) return size
                label -= 0.01f
            }
            return size(smallest)
        }
    }
}

private val GLASS_BAR_MARGIN = 16.dp
private val GLASS_BAR_MAX_WIDTH = 520.dp

/** Odstęp paska od boku ekranu szerokości [screen] - na szerszym ekranie pasek jest wyśrodkowany. */
internal fun glassBarSide(screen: Dp): Dp = maxOf(GLASS_BAR_MARGIN, (screen - GLASS_BAR_MAX_WIDTH) / 2)

/** Odstęp paska od dołu ekranu: nad kreską gestów albo przyciskami Androida. */
@Composable
private fun glassBarBottom(): Dp = maxOf(WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 2.dp, 14.dp)

/** Podpis zakładki na szklanym pasku w zwykłej wielkości. */
@Composable
private fun glassBarLabel(): TextStyle = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 11.sp * (4 / 3f))

/** Podpis pomniejszony tak, jak wyszło z [GlassBarSize]. */
@Composable
internal fun GlassBarSize.labelStyle(): TextStyle = glassBarLabel().let {
    it.copy(fontSize = it.fontSize * label, lineHeight = it.lineHeight * label)
}

@Composable
private fun rememberGlassBarSize(captions: List<String>, width: Dp): GlassBarSize {
    val density = LocalDensity.current
    val style = glassBarLabel()
    val measurer = rememberTextMeasurer()
    return remember(captions, width, density, style) {
        val widest = captions.maxOfOrNull { measurer.measure(it, style, maxLines = 1, softWrap = false).size.width } ?: 0
        with(density) { GlassBarSize.of(width, captions.size.coerceAtLeast(1), widest.toDp(), style.fontSize.toDp()) }
    }
}

/**
 * Pływający pasek z zakładkami o podpisach [captions]: szklana kapsuła z odstępem od krawędzi ekranu. Dotyk obok niej
 * trafia w treść pod spodem.
 */
@Composable
internal fun GlassBar(
    glass: Glass, backdrop: GlassBackdrop?, captions: List<String>, dim: () -> Float, content: @Composable BoxScope.(GlassBarSize) -> Unit
) {
    BoxWithConstraints(
        Modifier.fillMaxWidth().windowInsetsPadding(NavigationBarDefaults.windowInsets.only(WindowInsetsSides.Horizontal))
            .padding(start = GLASS_BAR_MARGIN, end = GLASS_BAR_MARGIN, top = 8.dp, bottom = glassBarBottom()),
        contentAlignment = Alignment.Center
    ) {
        val size = rememberGlassBarSize(captions, minOf(maxWidth, GLASS_BAR_MAX_WIDTH))
        // Przybycie albo ubycie zakładki zmienia wymiary paska - płynnie, bez skoku.
        val width by animateDpAsState(size.width, spring(stiffness = Spring.StiffnessMedium), label = "barWidth")
        val height by animateDpAsState(size.height, spring(stiffness = Spring.StiffnessMedium), label = "barHeight")
        Box(
            Modifier.width(width).height(height)
                .glassShadow(glass, CircleShape)
                .glass(glass, backdrop, CircleShape, dim = dim)
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
                .padding(horizontal = size.side, vertical = GlassBarSize.INSET),
        ) { content(size) }
    }
}

/** Miękki cień pod szkłem unoszącym się nad treścią. */
internal fun Modifier.glassShadow(glass: Glass, shape: Shape): Modifier =
    dropShadow(shape, Shadow(radius = 22.dp, color = glass.shadow, offset = DpOffset(0.dp, 6.dp)))

/**
 * Kapsułka zaznaczenia: przepływa na sprężynie i lekko się przy tym rozciąga, a na dolnym pasku przy przesuwaniu stron
 * idzie za palcem. [target] - środek jako część szerokości; null - zaznaczonej pozycji tu nie ma. Położenie czytane przy
 * rysowaniu, bez ponownego składania w każdej klatce. [wider] - o ile kapsułka jest szersza od pozycji (ujemne - węższa),
 * [inset] - odstęp od góry i dołu.
 */
@Composable
internal fun BoxScope.GlassPill(
    glass: Glass, count: Int, wider: Dp, color: Color = glass.pill, inset: Dp = 0.dp, strength: Float = 0.42f,
    target: () -> Float?
) {
    val latest by rememberUpdatedState(target)
    val center = remember { Animatable(target() ?: 0.5f, visibilityThreshold = 0.0005f) }
    val shown = remember { Animatable(if (target() == null) 0f else 1f) }
    LaunchedEffect(Unit) {
        snapshotFlow { latest() }.collect { to ->
            launch { shown.animateTo(if (to == null) 0f else 1f, tween(160)) }
            // launch bez czekania: nowy ruch przejmuje prędkość poprzedniego, jak sprężyna prowadzona palcem.
            if (to != null) launch {
                if (shown.value == 0f) center.snapTo(to)
                else center.animateTo(to, spring(dampingRatio = 0.74f, stiffness = 430f))
            }
        }
    }
    val share by animateFloatAsState(1f / count, spring(stiffness = Spring.StiffnessMedium), label = "pillWidth")
    Spacer(Modifier.matchParentSize().drawBehind {
        if (shown.value <= 0f) return@drawBehind
        val side = -wider.toPx() / 2
        val stretch = (abs(center.velocity) * 0.11f).coerceAtMost(0.3f)
        val width = ((size.width * share + wider.toPx()) * (1f + stretch)).coerceAtMost(size.width - 2 * side)
        val height = (size.height - 2 * inset.toPx()) * (1f - stretch * 0.32f)
        val left = (size.width * center.value - width / 2).coerceIn(side, size.width - side - width)
        val top = (size.height - height) / 2
        val outline = Outline.Rounded(RoundRect(left, top, left + width, top + height, CornerRadius(height / 2)))
        drawOutline(outline, color, alpha = shown.value)
        // Bez zewnętrznej linii: kapsułka leży na szybie, a druga obwódka tylko by ją pogrubiała.
        drawEdge(outline, glass, strength * shown.value, ring = false)
    })
}

/**
 * Treść wokół pływającego paska gaśnie do koloru tła: nad paskiem ledwie zauważalnie, a pod nim całkiem - urwane
 * wiersze nie wystają spod szyby. [inset] - miejsce paska ([LocalDockInset]).
 */
@Composable
internal fun BoxScope.GlassFade(background: Color, inset: Dp) {
    val above = 18.dp
    val below = glassBarBottom()
    Spacer(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(inset + above).drawBehind {
        val full = size.height
        val bar = (above + 8.dp).toPx() / full
        val end = 1f - (below + 6.dp).toPx() / full
        drawRect(Brush.verticalGradient(0f to background.copy(alpha = 0f), bar to background.copy(alpha = 0.38f),
            (bar + end) / 2 to background.copy(alpha = 0.8f), end to background, 1f to background))
    })
}
