package pl.zse.bydgoszcz.elektron.work

import pl.zse.bydgoszcz.elektron.domain.model.Announcement
import pl.zse.bydgoszcz.elektron.domain.model.Substitution
import pl.zse.bydgoszcz.elektron.domain.model.SchoolNotice
import java.time.LocalDate

interface NotificationSink {
    suspend fun postSubstitution(sub: Substitution, originalSubject: String? = null)
    suspend fun postWithdrawal(sub: Substitution) {}
    suspend fun postAnnouncement(ann: Announcement)
    /** Komunikat o planie klasy (np. "Wybierz klasę ponownie"); [deepLink] - ekran po dotknięciu. */
    suspend fun postGeneric(title: String, body: String, deepLink: String?)
    /** Nowa albo zmieniona informacja szkoły na dzień [date]. */
    suspend fun postSchoolNotice(date: LocalDate, notice: SchoolNotice) {}
}
