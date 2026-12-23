package pl.zse.bydgoszcz.elektron.crash

import java.net.URLEncoder

/**
 * Treść raportu awarii - czysta logika (bez Androida), testowana w CrashReportTest.
 * Raport zawiera wyłącznie dane techniczne: wersję, wariant, model telefonu i ślad stosu.
 * Nic nie jest wysyłane automatycznie - użytkownik sam decyduje, czy go udostępnić.
 */
object CrashReport {

    const val ISSUES_URL = "https://github.com/stasolejnik/elektron/issues/new"

    /** Oficjalny adres kontaktowy dewelopera (raporty błędów, pytania). */
    const val CONTACT_EMAIL = "elektron@tuta.com"

    /** Dłuższe ślady stosu są przycinane (w e-mailu jest pełny raport z logami). */
    private const val MAX_STACK_CHARS = 8_000

    /** Ile znaków treści trafia do adresu mailto: (część programów pocztowych czyta tylko adres). */
    private const val MAX_MAILTO_BODY = 6_000

    fun format(
        versionName: String,
        versionCode: Int,
        flavor: String,
        androidVersion: String,
        sdkInt: Int,
        device: String,
        time: String,
        stackTrace: String,
        /** Wątek, na którym poleciał wyjątek (null - zgłoszenie bez awarii). */
        thread: String? = null,
        /** Dodatkowe informacje, np. klasa i stan synchronizacji. */
        details: List<Pair<String, String>> = emptyList(),
        /** Ostatnie logi aplikacji (logcat własnego procesu). */
        logs: String? = null
    ): String = buildString {
        appendLine("eLektron $versionName ($versionCode, $flavor)")
        appendLine("Android $androidVersion (API $sdkInt), $device")
        appendLine("Czas: $time")
        thread?.let { appendLine("Wątek: $it") }
        details.forEach { (k, v) -> appendLine("$k: $v") }
        if (stackTrace.isNotBlank()) {
            appendLine()
            append(trimStack(stackTrace))
        }
        logs?.trim()?.takeIf { it.isNotEmpty() }?.let {
            appendLine()
            appendLine()
            appendLine("--- Ostatnie logi aplikacji ---")
            append(it)
        }
    }

    /** Linia logcata w formacie "-v time": "10-03 12:29:29.048 D/Zygote (20620): ...". */
    private val LOG_LINE = Regex("""^\S+\s+\S+\s+([VDIWEFA])/([^(]+?)\s*\(\s*\d+\):""")

    /** Tagi spoza aplikacji, które też pomagają (praca w tle, awarie, wyjątki). */
    private val USEFUL_SYSTEM_TAGS = setOf("WM-WorkerWrapper", "AndroidRuntime", "System.err", "FirebaseMessaging")

    private const val MAX_LOG_CHARS = 48_000
    private const val MAX_LINE_CHARS = 1_000

    /** Zostają ostatnie linie, bez logów Przejazdów także przy ostrzeżeniach i błędach. */
    fun filterLogs(raw: String, appTags: Set<String>, maxLines: Int = 150): String =
        filterLogs(raw.lineSequence(), appTags, maxLines)

    internal fun filterLogs(lines: Sequence<String>, appTags: Set<String>, maxLines: Int): String {
        if (maxLines <= 0) return ""
        val tail = ArrayDeque<String>()
        var size = 0
        for (line in lines) {
            val match = LOG_LINE.find(line) ?: continue
            val tag = match.groupValues[2].trim()
            if (tag.startsWith("Transit") || tag.startsWith("Busearch", ignoreCase = true)) continue
            if (match.groupValues[1].first() !in "WEFA" && tag !in appTags && tag !in USEFUL_SYSTEM_TAGS) continue
            val kept = if (line.length <= MAX_LINE_CHARS) line else line.take(MAX_LINE_CHARS - 1) + "…"
            tail.addLast(kept)
            size += kept.length + 1
            while (tail.size > maxLines || size > MAX_LOG_CHARS) size -= tail.removeFirst().length + 1
        }
        return tail.joinToString("\n")
    }

    /** Temat e-maila z raportem. */
    fun emailSubject(report: String): String =
        if (report.lineSequence().any { it.startsWith("--- ") } && title(report) == "Awaria aplikacji") "eLektron: zgłoszenie problemu"
        else "eLektron: " + title(report)

    /**
     * Adres mailto: z tematem i treścią (przyciętą - pełna treść idzie też jako EXTRA_TEXT,
     * którą czyta większość programów pocztowych, np. Gmail).
     */
    fun mailtoUri(subject: String, body: String): String {
        val shortBody = if (body.length <= MAX_MAILTO_BODY) body
            else body.take(MAX_MAILTO_BODY).trimEnd() + "\n… (przycięto - pełny raport skopiuj przyciskiem Kopiuj logi)"
        return "mailto:$CONTACT_EMAIL?subject=${enc(subject)}&body=${enc(shortBody)}"
    }

    fun trimStack(stack: String): String =
        if (stack.length <= MAX_STACK_CHARS) stack.trimEnd()
        else stack.take(MAX_STACK_CHARS).trimEnd() + "\n… (przycięto)"

    /** Pierwsza linia śladu stosu, np. "java.lang.IllegalStateException: …" - tytuł zgłoszenia. */
    fun title(report: String): String {
        val line = report.lineSequence()
            .dropWhile { it.isNotBlank() }   // pomijamy nagłówek z wersją
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            ?.takeIf { !it.startsWith("--- ") }   // zgłoszenie bez awarii: od razu logi
            ?: return "Awaria aplikacji"
        val simple = line.substringBefore(':').substringAfterLast('.')
        val message = if (':' in line) ":" + line.substringAfter(':') else ""
        return ("Awaria: $simple$message").take(110)
    }

    /**
     * Adres nowego zgłoszenia na GitHubie z wypełnioną treścią. GitHub odrzuca zbyt długie
     * adresy, a po zakodowaniu każdy znak nowej linii zajmuje 3 znaki - dlatego raport jest
     * skracany, aż adres zmieści się w limicie. Pełny raport zostaje do "Udostępnij".
     */
    fun issueUrl(report: String, maxLength: Int = 7_500): String {
        // Nie koduj w całości długiego raportu przy każdej próbie skrócenia adresu.
        val subject = enc(title(report))
        var text = if (report.length > maxLength) report.take(maxLength) + "\n… (przycięto)" else report
        while (true) {
            val body = "Co działo się tuż przed awarią?\n\n\n---\n```\n$text\n```"
            val url = "$ISSUES_URL?title=$subject&body=${enc(body)}&labels=crash"
            if (url.length <= maxLength || text.length < 200) return url
            text = text.take(text.length * 3 / 4).trimEnd() + "\n… (przycięto)"
        }
    }

    /** "Zgłoś problem" z Ustawień: zgłoszenie bez awarii, z danymi technicznymi na dole. */
    fun feedbackUrl(
        versionName: String, versionCode: Int, flavor: String,
        androidVersion: String, sdkInt: Int, device: String
    ): String {
        val body = "Opisz problem - co się stało i co spodziewałeś/aś się zobaczyć?\n\n\n---\n" +
            "eLektron $versionName ($versionCode, $flavor)\nAndroid $androidVersion (API $sdkInt), $device"
        return "$ISSUES_URL?body=${enc(body)}"
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
}
