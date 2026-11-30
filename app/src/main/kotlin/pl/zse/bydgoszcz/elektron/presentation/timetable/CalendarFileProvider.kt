package pl.zse.bydgoszcz.elektron.presentation.timetable

import androidx.core.content.FileProvider

/**
 * Plik .ics z eksportu planu (cache/calendar). Osobna klasa, bo wersja z GitHuba ma już FileProvider
 * dla pobranej aktualizacji - dwa wpisy tej samej klasy w manifeście się nie łączą.
 */
class CalendarFileProvider : FileProvider() {
    companion object {
        fun authority(packageName: String) = "$packageName.calendar"
    }
}
