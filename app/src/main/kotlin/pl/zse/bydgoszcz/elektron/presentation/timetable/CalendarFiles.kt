package pl.zse.bydgoszcz.elektron.presentation.timetable

import java.io.File
import java.util.concurrent.TimeUnit

/** Osobny plik dla każdej akcji. Poprzedni odbiorca może jeszcze czytać swój eksport. */
internal class CalendarFiles(cache: File) {
    private val dir = File(cache, "calendar")
    private val lifetime = TimeUnit.DAYS.toMillis(1)

    fun prepare(content: String): File {
        dir.mkdirs()
        val cutoff = System.currentTimeMillis() - lifetime
        dir.listFiles()?.filter { it.isFile && it.extension == "ics" && it.lastModified() < cutoff }
            ?.forEach { it.delete() }
        val file = File.createTempFile("plan-", ".ics", dir)
        try {
            file.writeText(content)
            return file
        } catch (e: Exception) {
            file.delete()
            throw e
        }
    }

    /** Po obrocie ekranu odczytujemy dokładnie plik wybrany przed otwarciem okna zapisu. */
    fun pending(name: String): File {
        require(name.startsWith("plan-") && name.endsWith(".ics") && File(name).name == name)
        return File(dir, name)
    }
}
