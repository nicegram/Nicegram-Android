package app.nicegram

import android.content.ContextWrapper
import android.database.sqlite.SQLiteDatabase
import android.os.Looper
import androidx.test.platform.app.InstrumentationRegistry
import com.appvillis.assistant_core.app.AppModule
import com.appvillis.assistant_core.app.launchLegacyCleanup
import com.appvillis.core_common.DispatchersProviderImpl
import com.appvillis.core_data.repository.legacy.LegacyRepositoryImpl_Factory
import com.appvillis.core_domain.usecase.legacy.DeleteLegacyDataUseCase
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.time.Duration.Companion.seconds

class LegacyCleanupStartupTest {
    @Test
    fun tracesMainLaunchAndWorkerDeletingIsolatedDatabase() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val directory = context.cacheDir.resolve("legacy-${UUID.randomUUID()}")
        check(directory.mkdir())
        val database = directory.resolve("user-actions-db")
        val events = CopyOnWriteArrayList<Pair<Boolean, String>>()
        val isolated = object : ContextWrapper(context) {
            override fun deleteDatabase(name: String): Boolean {
                check(Looper.myLooper() != Looper.getMainLooper())
                check(name == database.name)
                return SQLiteDatabase.deleteDatabase(database)
            }
        }
        val scope = AppModule.provideAppIOScope()
        try {
            SQLiteDatabase.openOrCreateDatabase(database, null).close()
            val cleanup = DeleteLegacyDataUseCase(LegacyRepositoryImpl_Factory.newInstance(isolated, DispatchersProviderImpl()))
            lateinit var job: Job
            instrumentation.runOnMainSync {
                job = scope.launchLegacyCleanup(CoroutineExceptionHandler { _, _ -> }, cleanup) { line ->
                    events.add((Looper.myLooper() == Looper.getMainLooper()) to line.replace(Regex("=\\d+$"), "=N"))
                }
            }
            runBlocking { withTimeout(10.seconds) { job.join() } }
            assertFalse(job.isCancelled)
            assertFalse(database.exists())
            assertEquals(listOf("legacy.cleanup submit", "legacy.cleanup returned launch_ms=N"),
                events.filter { it.first }.map { it.second })
            assertEquals(listOf("legacy.cleanup worker_start queue_ms=N", "legacy.cleanup worker_end run_ms=N"),
                events.filterNot { it.first }.map { it.second })
        } finally {
            scope.cancel()
            check(directory.deleteRecursively())
        }
    }
}
