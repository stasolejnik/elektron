package pl.zse.bydgoszcz.elektron.work

import android.content.Context
import androidx.concurrent.futures.CallbackToFutureAdapter
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Zastępstwa po pushu, gdy pobranie od razu się nie udało: sygnał nie ginie, a kolejne nie mnożą pobrań. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SyncSchedulerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    /** Praca, która się zaczęła i jeszcze trwa. */
    private class Endless(context: Context, parameters: WorkerParameters) : ListenableWorker(context, parameters) {
        override fun startWork() = CallbackToFutureAdapter.getFuture<Result> { "trwa" }
    }

    private fun states() = WorkManager.getInstance(context).getWorkInfosForUniqueWork(SyncScheduler.WORK_PUSH_SUBS).get().map { it.state }

    @Test fun signalDuringARunningSyncQueuesOneMore() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder().setExecutor(SynchronousExecutor())
            .setWorkerFactory(object : WorkerFactory() {
                override fun createWorker(appContext: Context, workerClassName: String, workerParameters: WorkerParameters): ListenableWorker =
                    Endless(appContext, workerParameters)
            }).build())
        val scheduler = SyncScheduler(context)
        repeat(2) { scheduler.syncSubstitutionsNow() }
        assertEquals("czeka na sieć i pobierze aktualną stronę", listOf(WorkInfo.State.ENQUEUED), states())

        val id = WorkManager.getInstance(context).getWorkInfosForUniqueWork(SyncScheduler.WORK_PUSH_SUBS).get().single().id
        WorkManagerTestInitHelper.getTestDriver(context)!!.setAllConstraintsMet(id)
        assertEquals(listOf(WorkInfo.State.RUNNING), states())
        // Trwająca praca mogła pobrać stronę przed zmianą. Dawniej drugi sygnał był wtedy pomijany.
        repeat(3) { scheduler.syncSubstitutionsNow() }
        assertEquals(setOf(WorkInfo.State.RUNNING, WorkInfo.State.BLOCKED), states().toSet())
        assertEquals("kolejne sygnały nie dokładają następnych prac", 2, states().size)
    }
}
