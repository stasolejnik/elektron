package pl.zse.bydgoszcz.elektron.domain.repository

import kotlinx.coroutines.flow.Flow
import pl.zse.bydgoszcz.elektron.domain.model.Substitution
import java.time.LocalDate
import pl.zse.bydgoszcz.elektron.domain.model.SchoolNotice
import kotlinx.coroutines.flow.flowOf

interface SubstitutionsRepository {
    suspend fun syncAll(): Result<Unit>
    /** Poprzednie wpisy tylko z dni zastąpionych pełną stroną. */
    suspend fun syncWithPrevious(onPrevious: (List<Substitution>) -> Unit): Result<Unit> = syncAll()

    /** Usuwa zastępstwa symulowane w trybie dewelopera. Zwraca liczbę usuniętych. */
    suspend fun deleteSimulated(): Int = 0
    fun observeForDay(day: LocalDate): Flow<List<Substitution>>
    fun observeFrom(day: LocalDate): Flow<List<Substitution>>
    suspend fun getForClassAndDay(classShortName: String, day: LocalDate): List<Substitution>
    suspend fun getAllFrom(day: LocalDate): List<Substitution>
    /**
     * Informacje szkoły ze strony zastępstw (dzień -> tekst, podział na linie zachowany) od [day].
     * Działa offline z ostatnio pobranej strony.
     */
    fun observeNotices(day: LocalDate): Flow<Map<LocalDate, SchoolNotice>> = flowOf(emptyMap())
    /** Zapis pojedynczego wpisu (np. z pusha FCM). */
    suspend fun upsertOne(sub: Substitution)
}
