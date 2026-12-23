package pl.zse.bydgoszcz.elektron.presentation.common.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import pl.zse.bydgoszcz.elektron.presentation.common.theme.Glass
import pl.zse.bydgoszcz.elektron.presentation.common.theme.LocalGlass

/** Element unosi się nad treścią ekranu (pasek tytułu, komunikat) i patrzy przez szkło na [backdrop]; null - bez rozmycia. */
@Immutable
internal class OverScreen(val backdrop: GlassBackdrop?)

/**
 * null - element leży w treści ekranu. Wtedy szkło nie może jej rozmywać (rysowałoby samo siebie) i jest płaskie:
 * pod spodem i tak ma gładkie tło albo kartę.
 */
internal val LocalOverScreen = compositionLocalOf<OverScreen?> { null }

/** Podkład pod przyciski: nad treścią prawdziwe szkło, w treści półprzezroczysta kapsułka z tą samą krawędzią. */
@Composable
internal fun Modifier.glassControl(glass: Glass, shape: Shape, flat: Color = glass.button): Modifier {
    val over = LocalOverScreen.current ?: return drawBehind {
        if (size.isEmpty()) return@drawBehind
        val outline = shape.createOutline(size, layoutDirection, this)
        drawOutline(outline, flat)
        drawEdge(outline, glass, 0.6f)
    }
    // Na ciemnym tle cienia nie widać; pusty rząd (ekran bez ikon) nie zostawia kropki.
    return (if (glass.dark) this else drawWithContent { if (!size.isEmpty()) drawContent() }
        .dropShadow(shape, Shadow(radius = 12.dp, color = Color.Black.copy(alpha = 0.10f), offset = DpOffset(0.dp, 3.dp))))
        .glass(glass, over.backdrop, shape, optics = GlassOptics.CONTROL)
}

/**
 * Ikony obok siebie leżą na jednej szklanej kapsułce, a pojedyncza na kółku (motyw "Szkło"). W zwykłym wyglądzie
 * to sam rząd ikon. Pole dotyku ikon się nie zmienia: przy [inset] kapsułka jest tylko niższa niż ich 48 dp.
 */
@Composable
fun GlassIcons(modifier: Modifier = Modifier, inset: Dp = 2.dp, content: @Composable RowScope.() -> Unit) {
    val glass = LocalGlass.current
    if (glass == null) {
        Row(modifier, verticalAlignment = Alignment.CenterVertically, content = content)
        return
    }
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Box(modifier) {
            Spacer(Modifier.matchParentSize().padding(inset).glassControl(glass, CircleShape))
            Row(verticalAlignment = Alignment.CenterVertically, content = content)
        }
    }
}

/** Kolor mniej ważnej ikony; na szklanej kapsułce wszystkie są takie same. */
@Composable
@ReadOnlyComposable
fun quietIconColor(): Color = if (LocalGlass.current == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface

/** Świecąca krawędź pola albo przełącznika w motywie "Szkło". */
@Composable
fun Modifier.glassRim(shape: Shape): Modifier = LocalGlass.current?.let { glassEdge(it, shape) } ?: this

/**
 * Obrazek na karcie: w zwykłym wyglądzie od krawędzi do krawędzi, w motywie "Szkło" wsunięty w kartę, z własnymi
 * zaokrągleniami.
 */
@Composable
@ReadOnlyComposable
fun Modifier.cardImage(): Modifier = if (LocalGlass.current == null) clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
    else padding(start = IMAGE_INSET, top = IMAGE_INSET, end = IMAGE_INSET).clip(RoundedCornerShape(24.dp - IMAGE_INSET))

private val IMAGE_INSET = 10.dp

/** Odstęp potrzebny tylko między szklanymi elementami. */
@Composable
@ReadOnlyComposable
fun glassGap(value: Dp): Dp = if (LocalGlass.current == null) 0.dp else value
