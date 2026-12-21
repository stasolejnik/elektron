package pl.zse.bydgoszcz.elektron.data.remote.parser

import org.jsoup.nodes.Document

object NewsArticleParser {
    fun parse(doc: Document): String? {
        // Szkoła używa .main-content, nie article ani .content.
        val container = doc.selectFirst(".main-content") ?: doc.selectFirst("article") ?: doc.selectFirst("main") ?: doc.selectFirst(".content") ?: return null
        if (container.tagName() != "article") {
            if (container.selectFirst("h1, h2, h3") == null) return null
            // Stałe strony szkoły podlinkowane z RSS nie mają daty. Nie zapisuj zwykłych stron błędu.
            val schoolPage = container.hasClass("main-content") && container.selectFirst("h1") != null &&
                container.selectFirst(".page") != null
            if (!schoolPage && NewsArchiveParser.parseArticleDate(doc) == null) return null
        }
        val article = container.clone()
        article.selectFirst("h1")?.remove()
        article.select(".page-subtitle, nav, footer, script, style, noscript").remove()
        return article.html().takeIf { article.text().isNotBlank() || article.selectFirst("img, iframe[src], object[data], embed[src]") != null }
    }
}
