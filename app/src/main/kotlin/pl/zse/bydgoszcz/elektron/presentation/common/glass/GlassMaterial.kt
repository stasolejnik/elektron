package pl.zse.bydgoszcz.elektron.presentation.common.glass

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import pl.zse.bydgoszcz.elektron.presentation.common.theme.Glass
import pl.zse.bydgoszcz.elektron.presentation.common.theme.Pane
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Treść widoczna przez szkło: warstwa z nagranym ekranem i jej miejsce na ekranie telefonu. Szkło rysuje tę samą
 * warstwę jeszcze raz, przesuniętą pod siebie i rozmytą, więc przewijanie widać przez nie od razu, bez zrzutów
 * i ponownego składania. Położenie w pikselach ekranu, a nie okna - okna i menu są osobnymi oknami Androida.
 */
@Stable
class GlassBackdrop internal constructor(internal val layer: GraphicsLayer) {
    internal var position by mutableStateOf(Offset.Zero)
}

/** Ekran pod szkłem; null - bez rozmycia (zwykły wygląd, starszy Android) - szyba jest wtedy prawie pełna. */
val LocalGlassBackdrop = compositionLocalOf<GlassBackdrop?> { null }

@Composable
internal fun rememberGlassBackdrop(): GlassBackdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { GlassBackdrop(layer) }
}

/** Oznacza treść widoczną przez szkło. Szkło musi leżeć obok niej, nie w środku. */
internal fun Modifier.glassSource(backdrop: GlassBackdrop?): Modifier = if (backdrop == null) this else this
    .onGloballyPositioned { backdrop.position = it.positionOnScreen() }
    .drawWithContent {
        backdrop.layer.record { this@drawWithContent.drawContent() }
        drawLayer(backdrop.layer)
    }

/** Jak mocno szkło zmienia obraz pod sobą. */
@Stable
internal data class GlassOptics(
    val blur: Dp,
    /** Szerokość wygiętej krawędzi i siła załamania; 0 - płaska szyba (okna, arkusze). */
    val bezel: Dp = 0.dp,
    val refraction: Dp = 0.dp
) {
    companion object {
        /** Pasek i panel nad treścią: treść ma być jeszcze rozpoznawalna. */
        val BAR = GlassOptics(blur = 7.dp, bezel = 18.dp, refraction = 34.dp)
        val PANEL = GlassOptics(blur = 14.dp, bezel = 20.dp, refraction = 34.dp)
        /** Przyciski i przełączniki w pasku tytułu. */
        val CONTROL = GlassOptics(blur = 5.dp, bezel = 12.dp, refraction = 20.dp)
        /** Okna z tekstem: mleczna szyba. */
        val WINDOW = GlassOptics(blur = 24.dp)
    }
}

/**
 * Szklana powierzchnia: rozmyta treść spod spodu, kolor szyby, odblask i świecąca krawędź. Bez [backdrop] zostaje
 * sama szyba, prawie nieprzezroczysta - tekst jest czytelny na każdym telefonie.
 */
internal fun Modifier.glass(
    glass: Glass,
    backdrop: GlassBackdrop?,
    shape: Shape,
    pane: Pane = glass.bar,
    optics: GlassOptics = GlassOptics.BAR,
    /** Przyciemnienie ekranu pod spodem (np. za oknem dialogowym) - czytane przy rysowaniu. */
    dim: () -> Float = NO_DIM
): Modifier = this then GlassElement(glass, backdrop, shape, pane, optics, dim, top = null)

/**
 * Szyba arkusza, rysowana z jego uchwytu na całe okno (kształt przycina arkusz). [top] - położenie górnej krawędzi
 * arkusza w oknie, czytane przy rysowaniu.
 */
internal fun Modifier.glassSheet(glass: Glass, backdrop: GlassBackdrop?, top: () -> Float): Modifier =
    this then GlassElement(glass, backdrop, RectangleShape, glass.sheet, GlassOptics.WINDOW, NO_DIM, top)

private val NO_DIM = { 0f }

/**
 * Górny brzeg ekranu za paskiem tytułu: przewijana treść rozmywa się i gaśnie do koloru tła, zamiast urywać się na
 * prostej linii. [haze] - ile koloru tła jest w tej treści, [overlap] - o ile efekt wystaje pod pasek, na wolne miejsce
 * nad treścią. Bez rozmycia samo wygaszenie.
 */
internal fun Modifier.glassTopEdge(backdrop: GlassBackdrop?, background: Color, haze: Float, overlap: Dp): Modifier =
    this then TopEdgeElement(backdrop, background, haze, overlap)

private data class TopEdgeElement(val backdrop: GlassBackdrop?, val background: Color, val haze: Float, val overlap: Dp) :
    ModifierNodeElement<TopEdgeNode>() {
    override fun create() = TopEdgeNode(backdrop, background, haze, overlap)
    override fun update(node: TopEdgeNode) {
        node.backdrop = backdrop; node.background = background; node.haze = haze; node.overlap = overlap
        node.invalidateDraw()
    }
    override fun InspectorInfo.inspectableProperties() { name = "glassTopEdge" }
}

private class TopEdgeNode(var backdrop: GlassBackdrop?, var background: Color, var haze: Float, var overlap: Dp) :
    Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {
    private var layer: GraphicsLayer? = null
    private var position by mutableStateOf(Offset.Zero)
    private var effectKey: Any? = null

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) { position = coordinates.positionOnScreen() }

    override fun onDetach() {
        layer?.let { requireGraphicsContext().releaseGraphicsLayer(it) }
        layer = null
        effectKey = null
    }

    override fun ContentDrawScope.draw() {
        if (size.height > 0f) {
            val area = Size(size.width, size.height + overlap.toPx())
            // Pełne tło sięga dolnej części tytułu, a gaśnięcie kończy się na wolnym miejscu nad treścią.
            val solid = (size.height - FADE.toPx()).coerceAtLeast(0f)
            if (!drawFrosted(area, solid)) drawRect(Brush.verticalGradient(0f to background, solid / area.height to background,
                1f to background.copy(alpha = 0f), endY = area.height), size = area)
        }
        drawContent()
    }

    private fun DrawScope.drawFrosted(area: Size, solid: Float): Boolean {
        val source = backdrop ?: return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        val target = layer ?: requireGraphicsContext().createGraphicsLayer().also { layer = it }
        val pad = ceil(BLUR.toPx() * 2).toInt()
        val key = listOf(area, solid, background, haze, density)
        if (effectKey != key) {
            val effect = GlassEffects.topEdge(pad.toFloat(), solid, area.height, BLUR.toPx(), background, haze) ?: return false
            target.renderEffect = effect.asComposeRenderEffect()
            effectKey = key
        }
        val shift = source.position - position
        target.record(size = IntSize(area.width.roundToInt() + 2 * pad, area.height.roundToInt() + 2 * pad)) {
            translate(shift.x + pad, shift.y + pad) { drawLayer(source.layer) }
        }
        target.topLeft = IntOffset(-pad, -pad)
        // Sąsiednia strona (przesuwanie zakładek) ma własny brzeg - ten nie wystaje poza ekran.
        target.setRectOutline(Offset(pad.toFloat(), pad.toFloat()), area)
        target.clip = true
        drawLayer(target)
        return true
    }

    private companion object {
        val BLUR = 10.dp
        val FADE = 12.dp
    }
}

private data class GlassElement(
    val glass: Glass, val backdrop: GlassBackdrop?, val shape: Shape, val pane: Pane, val optics: GlassOptics, val dim: () -> Float,
    val top: (() -> Float)?
) : ModifierNodeElement<GlassNode>() {
    override fun create() = GlassNode(glass, backdrop, shape, pane, optics, dim, top)
    override fun update(node: GlassNode) {
        node.glass = glass; node.backdrop = backdrop; node.shape = shape; node.pane = pane; node.optics = optics; node.dim = dim
        node.top = top
        node.invalidateDraw()
    }
    override fun InspectorInfo.inspectableProperties() { name = "glass" }
}

private class GlassNode(
    var glass: Glass, var backdrop: GlassBackdrop?, var shape: Shape, var pane: Pane, var optics: GlassOptics, var dim: () -> Float,
    var top: (() -> Float)?
) : Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {
    private var layer: GraphicsLayer? = null
    /** Lewy górny róg na ekranie. */
    private var position by mutableStateOf(Offset.Zero)
    /** Arkusz: miejsce uchwytu w oknie i wymiary okna. */
    private var inWindow by mutableStateOf(Rect.Zero)
    /** Efekt zależy tylko od wymiarów i ustawień szkła - przy przewijaniu treści nie jest tworzony od nowa. */
    private var effectKey: Any? = null

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        val local = coordinates.positionInWindow()
        if (top != null) inWindow = Rect(local, coordinates.findRootCoordinates().size.toSize())
        position = coordinates.positionOnScreen() - if (top != null) local else Offset.Zero
    }

    override fun onDetach() {
        layer?.let { requireGraphicsContext().releaseGraphicsLayer(it) }
        layer = null
        effectKey = null
    }

    override fun ContentDrawScope.draw() {
        val sheetTop = top
        if (sheetTop != null) {
            translate(-inWindow.left, -inWindow.top) { drawSheet(inWindow.size, sheetTop()) }
            drawContent()
            return
        }
        // Pusty rząd przycisków (ekran bez ikon) nie zostawia kropki.
        if (size.isEmpty()) { drawContent(); return }
        val outline = shape.createOutline(size, layoutDirection, this)
        drawPane(outline, size)
        drawSheen(outline, glass)
        drawContent()
        drawEdge(outline, glass)
    }

    /** Arkusz: szyba na całe okno, odblask przy górnej krawędzi i sama krawędź z zaokrąglonymi rogami. */
    private fun DrawScope.drawSheet(window: Size, sheetTop: Float) {
        if (window.isEmpty()) return
        drawPane(Outline.Rectangle(window.toRect()), window)
        val corner = CornerRadius(SHEET_CORNER.toPx())
        val body = Outline.Rounded(RoundRect(Rect(0f, sheetTop, window.width, window.height + corner.y), topLeft = corner, topRight = corner))
        val fade = 90.dp.toPx()
        drawOutline(body, Brush.verticalGradient(0f to Color.White.copy(alpha = if (glass.dark) 0.05f else 0.35f), 1f to Color.Transparent,
            startY = sheetTop, endY = sheetTop + fade))
        drawOutline(body, Brush.verticalGradient(0f to glass.edge[0], 1f to Color.Transparent, startY = sheetTop, endY = sheetTop + fade),
            style = Stroke(2.dp.toPx()))
    }

    private fun DrawScope.drawPane(outline: Outline, size: Size) {
        val source = backdrop
        if (source != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            drawBackdrop(source, outline, size)
            drawOutline(outline, pane.tint)
        } else drawOutline(outline, pane.tint.copy(alpha = if (glass.seeThrough) SOLID else 1f))
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun DrawScope.drawBackdrop(source: GlassBackdrop, outline: Outline, size: Size) {
        val target = layer ?: requireGraphicsContext().createGraphicsLayer().also { layer = it }
        // Zapas wokół szyby - rozmycie i załamanie przy krawędzi sięgają po treść spoza niej.
        val pad = ceil(optics.blur.toPx() * 2 + optics.refraction.toPx()).toInt()
        val shift = source.position - position
        val shade = dim()
        target.record(size = IntSize(size.width.roundToInt() + 2 * pad, size.height.roundToInt() + 2 * pad)) {
            // Poza ekranem nie ma treści: bez tła rozmycie przy jego krawędzi byłoby przezroczyste i szarzało.
            drawRect(glass.background)
            translate(shift.x + pad, shift.y + pad) { drawLayer(source.layer) }
            // Przed efektem: granica jasności treści (czytelność napisów) obowiązuje też na przyciemnionym ekranie.
            if (shade > 0f) drawRect(Color.Black.copy(alpha = shade))
        }
        target.topLeft = IntOffset(-pad, -pad)
        val radius = (outline as? Outline.Rounded)?.roundRect?.topLeftCornerRadius?.x ?: 0f
        val key = listOf(size, radius, optics, density, pane.limit, glass.dark)
        if (effectKey != key) {
            target.renderEffect = GlassEffects.create(size, pad.toFloat(), radius, optics.blur.toPx(),
                optics.bezel.toPx(), optics.refraction.toPx(), pane.limit, glass.dark).asComposeRenderEffect()
            effectKey = key
        }
        when (outline) {
            is Outline.Rounded -> if (outline.roundRect.hasEqualCorners()) {
                target.setRoundRectOutline(Offset(pad.toFloat(), pad.toFloat()), size, radius)
            } else target.setPathOutline(Path().apply {
                addRoundRect(outline.roundRect); translate(Offset(pad.toFloat(), pad.toFloat()))
            })
            else -> target.setRectOutline(Offset(pad.toFloat(), pad.toFloat()), size)
        }
        target.clip = true
        drawLayer(target)
    }

    private fun RoundRect.hasEqualCorners() =
        topLeftCornerRadius == topRightCornerRadius && topLeftCornerRadius == bottomLeftCornerRadius &&
            topLeftCornerRadius == bottomRightCornerRadius

    private companion object {
        /** Szyba bez rozmytej treści pod spodem. */
        const val SOLID = 0.97f
        /** Jak GlassShapes.extraLarge - kształt arkusza. */
        val SHEET_CORNER = 32.dp
    }
}

/** Lekki odblask od góry - szyba wygląda na wypukłą, a nie na jednolity prostokąt. */
internal fun DrawScope.drawSheen(outline: Outline, glass: Glass) {
    drawOutline(outline, Brush.verticalGradient(0f to Color.White.copy(alpha = glass.sheen), 0.55f to Color.White.copy(alpha = 0f)))
}

/** Krawędź: światło na brzegu, najmocniejsze u góry, a z [ring] także cienka linia od zewnątrz (w jasnym motywie). */
internal fun DrawScope.drawEdge(outline: Outline, glass: Glass, strength: Float = 1f, ring: Boolean = true) {
    val width = 1.dp.toPx()
    if (ring && glass.outline.isSpecified && glass.outline.alpha > 0f) drawOutline(outline, glass.outline, style = Stroke(width * 1.6f))
    val (high, low, back) = glass.edge
    drawOutline(outline, Brush.linearGradient(
        0f to high.copy(alpha = high.alpha * strength), 0.42f to low.copy(alpha = low.alpha * strength),
        0.62f to low.copy(alpha = low.alpha * strength), 1f to back.copy(alpha = back.alpha * strength),
        start = Offset(size.width * 0.3f, 0f), end = Offset(size.width * 0.7f, size.height)), style = Stroke(width))
}

/** Sama świecąca krawędź - dla przycisków i pól, pod którymi tło jest gładkie. */
internal fun Modifier.glassEdge(glass: Glass, shape: Shape, strength: Float = 0.6f): Modifier = drawWithContent {
    drawContent()
    drawEdge(shape.createOutline(size, layoutDirection, this), glass, strength)
}

/** Rozmycie, mocniejsze kolory i załamanie światła przy krawędzi (Android 13+). */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private object GlassEffects {
    /**
     * Soczewka: środek szyby jest płaski, a w pasie [bezel] przy krawędzi obraz pochodzi z miejsca dalej na zewnątrz,
     * tym dalej, im bliżej brzegu - jak w grubej szybie ze szlifowanym brzegiem. Treść jaśniejsza niż [limit]
     * (w jasnym motywie ciemniejsza) jest łagodnie sprowadzana do tej granicy, z zachowaniem koloru.
     */
    private const val LENS = """
        uniform shader content;
        uniform float2 size;
        uniform float origin;
        uniform float radius;
        uniform float bezel;
        uniform float amount;
        uniform float limit;
        uniform float dark;
        half4 seen(float2 at) {
            half4 c = content.eval(at);
            float y = sqrt(dot(float3(c.rgb * c.rgb), float3(0.2126, 0.7152, 0.0722)));
            float near = clamp(0.5 + (dark > 0.5 ? limit - y : y - limit) / 0.3, 0.0, 1.0);
            float soft = 0.15 * near * (1.0 - near);
            if (dark > 0.5) return half4(c.rgb * half((mix(limit, y, near) - soft) / max(y, 0.001)), c.a);
            float lifted = mix(limit, y, near) + soft;
            return half4(mix(c.rgb, half3(c.a), half(clamp((lifted - y) / max(1.0 - y, 0.001), 0.0, 1.0))), c.a);
        }
        float edge(float2 p, float2 h) {
            float2 q = abs(p) - h + radius;
            return min(max(q.x, q.y), 0.0) + length(max(q, float2(0.0))) - radius;
        }
        half4 main(float2 at) {
            float2 h = size * 0.5;
            float2 p = at - origin - h;
            float depth = -edge(p, h);
            if (depth >= bezel || depth < 0.0) return seen(at);
            float2 slope = float2(edge(p + float2(1.0, 0.0), h) - edge(p - float2(1.0, 0.0), h),
                edge(p + float2(0.0, 1.0), h) - edge(p - float2(0.0, 1.0), h));
            float2 outwards = normalize(slope + float2(0.00001));
            float t = 1.0 - depth / bezel;
            float bend = 1.0 - sqrt(max(0.0, 1.0 - t * t));
            return seen(at - outwards * bend * amount);
        }
    """

    /**
     * Górny brzeg: rozmyta treść wtapiana w kolor tła, coraz bardziej przezroczysta między [solid] a [end]. Poza ekranem
     * nie ma treści, więc rozmycie przy jego krawędzi dopełnia kolor tła - inaczej szarzałaby.
     */
    private const val EDGE = """
        uniform shader content;
        layout(color) uniform half4 tone;
        uniform float origin;
        uniform float solid;
        uniform float end;
        uniform float haze;
        half4 main(float2 at) {
            float t = clamp((at.y - origin - solid) / max(end - solid, 1.0), 0.0, 1.0);
            float keep = 1.0 - t * t * (3.0 - 2.0 * t);
            half4 below = content.eval(at);
            half3 seen = below.rgb + tone.rgb * (1.0 - below.a);
            half3 mixed = mix(seen, tone.rgb, half(haze * mix(1.0, 0.67, t)));
            return half4(mixed, 1.0) * half(keep);
        }
    """

    /** Telefon, który nie przyjmie soczewki, dostaje samo rozmycie (bez ponawiania przy każdej klatce). */
    private var lens = true

    /** To samo dla górnego brzegu: bez efektu zostaje zwykłe wygaszenie. */
    private var edge = true

    fun topEdge(origin: Float, solid: Float, end: Float, blur: Float, background: Color, haze: Float): RenderEffect? {
        if (!edge) return null
        return runCatching {
            val shader = RuntimeShader(EDGE).apply {
                setColorUniform("tone", background.toArgb())
                setFloatUniform("origin", origin)
                setFloatUniform("solid", solid)
                setFloatUniform("end", end)
                setFloatUniform("haze", haze)
            }
            RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(shader, "content"),
                RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.CLAMP))
        }.getOrElse {
            edge = false
            Log.w("Glass", "Bez rozmycia górnego brzegu", it)
            null
        }
    }

    fun create(
        size: Size, origin: Float, radius: Float, blur: Float, bezel: Float, amount: Float, limit: Float, dark: Boolean
    ): RenderEffect {
        val frosted = frosted(blur, limit = null, dark)
        if (!lens) return frosted(blur, limit, dark)
        return runCatching {
            val shader = RuntimeShader(LENS).apply {
                setFloatUniform("size", size.width, size.height)
                setFloatUniform("origin", origin)
                setFloatUniform("radius", radius)
                setFloatUniform("bezel", bezel.coerceAtMost(size.minDimension / 2))
                setFloatUniform("amount", amount)
                setFloatUniform("limit", limit)
                setFloatUniform("dark", if (dark) 1f else 0f)
            }
            RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(shader, "content"), frosted)
        }.getOrElse {
            lens = false
            Log.w("Glass", "Bez załamania światła przy krawędzi", it)
            frosted(blur, limit, dark)
        }
    }

    /** Rozmycie i mocniejsze kolory. [limit] - gdy nie ma soczewki, granicę jasności zastępuje przygaszenie całej treści. */
    private fun frosted(blur: Float, limit: Float?, dark: Boolean): RenderEffect {
        val colors = ColorMatrix().apply { setSaturation(1.45f) }
        if (limit != null) {
            val keep = if (dark) limit else 1f - limit
            val lift = if (dark) 0f else limit * 255f
            colors.postConcat(ColorMatrix(floatArrayOf(keep, 0f, 0f, 0f, lift, 0f, keep, 0f, 0f, lift, 0f, 0f, keep, 0f, lift, 0f, 0f, 0f, 1f, 0f)))
        }
        return RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(colors),
            RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.CLAMP))
    }
}
