package pl.zse.bydgoszcz.elektron.presentation.common.theme

import pl.zse.bydgoszcz.elektron.domain.model.AccentSetting
import androidx.compose.runtime.remember
import android.os.Build
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import pl.zse.bydgoszcz.elektron.domain.model.LookSetting
import androidx.compose.runtime.CompositionLocalProvider
import pl.zse.bydgoszcz.elektron.domain.model.GlassSetting

/**
 * Motyw eLektrona — spójna identyfikacja z logo zamiast kolorów z tapety,
 * tła i proporcje wzorowane na iOS (grupowane tło, białe karty, większe zaokrąglenia).
 */
val ElektronShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ElektronTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    /** Kolory z tapety (Material You, Android 12+). Domyślnie wyłączone — paleta z logo. */
    dynamicColor: Boolean = false,
    /** Kolor akcentu (Ustawienia -> Wygląd); nie dotyczy kolorów z tapety. */
    accent: AccentSetting = AccentSetting(),
    /** Główny wygląd (Ustawienia -> Wygląd); nie dotyczy kolorów z tapety. */
    look: LookSetting = LookSetting(),
    /** Motyw "Szkło" (Ustawienia -> Wygląd): te same kolory, ale szklany pasek, karty i okna. */
    glass: GlassSetting = GlassSetting(),
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val base = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        else -> remember(darkTheme, accent, look) { Looks.scheme(darkTheme, accent, look) }
    }
    // Kolor zastępstw (tertiary) - także przy kolorach z tapety, gdy wybrany jest konkretny.
    val scheme = remember(base, darkTheme, accent.substitution, accent.substitutionCustom) {
        SubstitutionTheme.apply(base, accent.substitution, accent.substitutionCustom, darkTheme)
    }
    val material = remember(scheme, darkTheme, glass) { if (glass.enabled) GlassTheme.glass(scheme, darkTheme, glass.transparency) else null }
    MaterialTheme(
        colorScheme = remember(scheme, darkTheme, glass) { if (glass.enabled) GlassTheme.scheme(scheme, darkTheme, glass.transparency) else scheme },
        typography = ElektronTypography,
        shapes = if (glass.enabled) GlassShapes else ElektronShapes
    ) { CompositionLocalProvider(LocalGlass provides material, content = content) }
}
