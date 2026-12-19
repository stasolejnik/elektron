package pl.zse.bydgoszcz.elektron.data.remote.parser

import org.jsoup.Jsoup
import org.jsoup.nodes.Entities

/**
 * Drobne narzędzia do czyszczenia HTML-a z RSS i strony szkoły.
 * RSS używa CDATA z HTML-em w <description> — wyciągamy z tego lead,
 * obrazek i czysty tekst. Encje (&quot;, &amp;) dekodujemy przez Jsoup.
 */
object HtmlSanitizer {
    data class Preview(val excerpt: String?, val image: String?)

    fun preview(html: String?): Preview {
        if (html.isNullOrBlank()) return Preview(null, null)
        val doc = Jsoup.parse(html)
        val excerpt = doc.selectFirst("p")?.text()?.trim()?.ifBlank { null }
            ?: doc.text().trim().ifBlank { null }
        val image = doc.selectFirst("img")?.attr("src")?.takeIf { it.isNotBlank() }
        return Preview(excerpt, image)
    }

    fun unescape(escaped: String?): String? {
        if (escaped.isNullOrBlank()) return null
        return Entities.unescape(escaped)
    }
}
