package pl.zse.bydgoszcz.elektron.domain.model

/** Motyw "Szkło" (Ustawienia -> Wygląd, eksperymentalny). Przezroczystość jest pamiętana także przy wyłączonym motywie. */
data class GlassSetting(
    val enabled: Boolean = false,
    /** Procent: 0 - pełne powierzchnie, 100 - najwięcej treści widać przez szkło. */
    val transparency: Int = DEFAULT_TRANSPARENCY
) {
    companion object {
        const val DEFAULT_TRANSPARENCY = 50
    }
}
