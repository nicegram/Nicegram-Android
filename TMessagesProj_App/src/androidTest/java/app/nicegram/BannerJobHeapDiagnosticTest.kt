package app.nicegram

import com.appvillis.assistant_core.view.NgWidgetsHelper
import com.appvillis.core_data.diagnostics.HeapLifecycleSamples
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.time.Duration.Companion.seconds

class BannerJobHeapDiagnosticTest {
    @Test
    fun disposalBalancesCompletedBannerCollectorsAcrossRecreation() = runBlocking {
        val scope = CoroutineScope(coroutineContext + SupervisorJob())
        val pin = MutableStateFlow(false)
        val lines = mutableListOf<String>()
        val samples = HeapLifecycleSamples("banner.job") { lines.add(it.replace(Regex(" used_mib=\\d+ max_mib=\\d+$"), "")) }
        try {
            withTimeout(5.seconds) {
                repeat(5) {
                    val helper = NgWidgetsHelper(pin, MutableStateFlow(false), MutableStateFlow(false), scope, Runnable {}, samples)
                    pin.subscriptionCount.first { it == 1 }
                    helper.dispose()
                    scope.coroutineContext[Job]!!.children.toList().joinAll()
                    assertEquals(0, pin.subscriptionCount.value)
                }
            }
            assertEquals(listOf(1, 2, 4).flatMap { listOf("banner.job enter count=$it active=1", "banner.job exit count=$it active=0") }, lines)
        } finally {
            scope.cancel()
        }
    }
}
