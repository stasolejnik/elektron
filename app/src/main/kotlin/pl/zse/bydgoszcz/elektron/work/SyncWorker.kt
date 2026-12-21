package pl.zse.bydgoszcz.elektron.work

import pl.zse.bydgoszcz.elektron.data.repository.LessonNotesRepository
import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import pl.zse.bydgoszcz.elektron.domain.model.SyncErrors
import pl.zse.bydgoszcz.elektron.domain.repository.NotificationsRepository
import pl.zse.bydgoszcz.elektron.domain.sync.SyncCoordinator
import pl.zse.bydgoszcz.elektron.domain.sync.SyncRequest
import pl.zse.bydgoszcz.elektron.domain.model.SyncOutcome
import pl.zse.bydgoszcz.elektron.domain.util.runCatchingCancellable

/**
 * Cykliczna synchronizacja w tle (co 15 min). Całą pracę - pobieranie, komunikaty, powiadomienia,
 * przypomnienia, widżety - wykonuje SyncCoordinator; tu tylko polityka ponowień WorkManagera.
 */
@HiltWorker
class SyncWorker @AssistedInject constructor(
    @Assisted ctx: Context,
    @Assisted params: WorkerParameters,
    private val coordinator: SyncCoordinator,
    private val notificationsRepo: NotificationsRepository,
    private val updateNotifier: UpdateNotifier,
    private val notes: LessonNotesRepository
) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        try {
            runCatchingCancellable { notes.prunePastNotes() }
                .onFailure { Log.w(TAG, "Nie udało się usunąć minionych notatek", it) }
            val request = if (inputData.getString("source") == SyncOutcome.SUBSTITUTIONS)
                SyncRequest.of(SyncOutcome.SUBSTITUTIONS)
            else SyncRequest.full(background = inputData.getBoolean("background", false))
            val outcome = coordinator.sync(request)
            // Przerwane przez zmianę klasy / reset: dane pobiera właśnie synchronizacja nowej klasy.
            if (outcome.interrupted) return Result.success()
            if (outcome.shouldRetry) {
                // Bug audytu #9: bez limitu Result.retry() ponawiał się w nieskończoność
                // przy dłuższej awarii strony szkoły. Po MAX_RETRY_ATTEMPTS oddajemy
                // kontrolę cyklicznemu harmonogramowi (za 15 min) zamiast dobijać się dalej.
                return if (runAttemptCount >= MAX_RETRY_ATTEMPTS) Result.failure() else Result.retry()
            }
            notificationsRepo.pruneHistory()
            // Nowa wersja (gdy włączone powiadomienia o aktualizacjach) - GitHub najwyżej co 12 h.
            runCatchingCancellable { updateNotifier.checkInBackground() }
                .onFailure { Log.w(TAG, "Nie udało się sprawdzić aktualizacji w tle", it) }
            return Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "SyncWorker wyjątek", e)
            runCatchingCancellable {
                notificationsRepo.setLastSyncError(SyncErrors.userMessage(e))
            }
            return if (runAttemptCount >= MAX_RETRY_ATTEMPTS) Result.failure() else Result.retry()
        }
    }

    companion object {
        private const val TAG = "SyncWorker"
        private const val MAX_RETRY_ATTEMPTS = 5
    }
}
