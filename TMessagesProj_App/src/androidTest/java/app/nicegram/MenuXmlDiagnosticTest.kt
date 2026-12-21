package app.nicegram

import android.widget.FrameLayout
import androidx.test.platform.app.InstrumentationRegistry
import com.appvillis.feature_nicegram_client.presentation.inflateNgMenuButton
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit.SECONDS

class MenuXmlDiagnosticTest {
    @Test
    fun recordsRealInflationAndNextMainFrame() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val events = CopyOnWriteArrayList<String>()
        val frame = CountDownLatch(1)
        instrumentation.runOnMainSync {
            val parent = FrameLayout(instrumentation.targetContext)
            val binding = inflateNgMenuButton(parent) { line ->
                events.add(line.replace(Regex("=\\d+$"), "=N"))
                if (line.startsWith("menu.xml next_frame ")) frame.countDown()
            }
            assertEquals(parent, binding.root.parent)
        }
        assertTrue("main frame not observed", frame.await(5, SECONDS))
        assertEquals(listOf("menu.xml begin", "menu.xml inflated ms=N", "menu.xml next_frame wait_ms=N"), events)
    }
}
