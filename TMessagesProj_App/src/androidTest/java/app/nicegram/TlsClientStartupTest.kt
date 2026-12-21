package app.nicegram

import androidx.test.platform.app.InstrumentationRegistry
import com.appvillis.core_data.di.buildSharedHttpClient
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit.SECONDS

class TlsClientStartupTest {
    @Test
    fun measuresLocalClientBuildAndNextMainFrameWithoutNetwork() {
        val events = CopyOnWriteArrayList<String>()
        val frame = CountDownLatch(1)
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val client = OkHttpClient.Builder().buildSharedHttpClient { line ->
                events.add(line.replace(Regex("=\\d+$"), "=N"))
                if (line.startsWith("http.client next_frame")) frame.countDown()
            }
            assertTrue(client.sslSocketFactory.supportedCipherSuites.isNotEmpty())
        }
        assertTrue(frame.await(5, SECONDS))
        assertEquals(listOf("http.client build main=true", "http.client ready ms=N", "http.client next_frame wait_ms=N"), events)
    }
}
