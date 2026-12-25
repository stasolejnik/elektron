package pl.zse.bydgoszcz.elektron.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import pl.zse.bydgoszcz.elektron.domain.model.SyncOutcome
import androidx.work.workDataOf

@Singleton
class SyncScheduler @Inject constructor(
    @ApplicationContext private val context: Context
) {
    /**
     * Zastępstwa po pushu, gdy od razu się nie udało. Praca, która dopiero czeka, i tak pobierze aktualną stronę. Trwająca mogła
     * ją pobrać przed zmianą, więc nowa ustawia się za nią (dawniej sygnał był wtedy pomijany). Wołane poza wątkiem ekranu.
     */
    fun syncSubstitutionsNow() {
        val manager = WorkManager.getInstance(context)
        val states = manager.getWorkInfosForUniqueWork(WORK_PUSH_SUBS).get().map { it.state }
        if (states.any { it == WorkInfo.State.ENQUEUED || it == WorkInfo.State.BLOCKED }) return
        val req = OneTimeWorkRequestBuilder<SyncWorker>()
            .setInputData(workDataOf("source" to SyncOutcome.SUBSTITUTIONS))
            .setConstraints(networkConstraints())
            // Starszy WorkManager wymagałby powiadomienia usługi pierwszoplanowej.
            .apply {
                if (android.os.Build.VERSION.SDK_INT >= 31) setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            }
            .build()
        manager.enqueueUniqueWork(WORK_PUSH_SUBS, ExistingWorkPolicy.APPEND_OR_REPLACE, req)
    }

    fun ensurePeriodic() {
        // 15 min = realne minimum WorkManagera (Androida nie da się oszukać krócej bez
        // backendu wysyłającego push). UPDATE zamiast KEEP, żeby ta zmiana z 30 na 15 min
        // faktycznie dotarła też do osób, które już mają zaplanowaną starą, 30-minutową pracę.
        val req = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
            .setInputData(workDataOf("background" to true))
            .setConstraints(networkConstraints())
            .setInitialDelay(1, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, req)
    }

    private fun networkConstraints() = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    companion object {
        const val WORK_PUSH_SUBS = "elektron_push_substitutions_sync"
        const val WORK_PERIODIC = "elektron_periodic_sync"
    }
}
