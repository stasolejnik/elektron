package pl.zse.bydgoszcz.elektron.presentation.common.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/** Czytelność napisów: stosunek jasności tekstu i tła według WCAG (mały tekst potrzebuje co najmniej 4,5:1). */
internal object Contrast {
    fun of(a: Color, b: Color): Float {
        val first = a.luminance() + 0.05f
        val second = b.luminance() + 0.05f
        return if (first > second) first / second else second / first
    }

    /** Kolor przesuwany do bieli (ciemny motyw) albo czerni (jasny) tylko tyle, ile trzeba do czytelności małego napisu. */
    fun readable(color: Color, background: Color, dark: Boolean, least: Float = 4.5f): Color {
        val target = if (dark) Color.White else Color.Black
        var step = 0
        while (step < 20) {
            val candidate = lerp(color, target, step / 20f)
            if (of(candidate, background) >= least) return candidate
            step++
        }
        return target
    }
}
