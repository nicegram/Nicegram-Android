package app.nicegram

import android.content.Context
import android.content.ContextWrapper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class DoubleBottomStartupDiagnosticTest {
    @Test fun recordsOnlyStartupStagesAndDuration() {
        val base = InstrumentationRegistry.getInstrumentation().targetContext
        val fixture = "fixture-${UUID.randomUUID()}"
        val prefs = base.getSharedPreferences(fixture, Context.MODE_PRIVATE)
        val context = object : ContextWrapper(base) {
            override fun getSharedPreferences(name: String, mode: Int) = prefs
        }
        val lines = mutableListOf<String>()
        try {
            check(prefs.edit().putString("PREFS_NG_DBOT_HASH", "private fixture").commit())
            NicegramDoubleBottom.init(context) { lines.add(it) }
            assertTrue(NicegramDoubleBottom.hasDbot())
            assertEquals(2, lines.size)
            assertEquals("dbot.prefs begin", lines.first())
            assertTrue(lines.last().matches(Regex("dbot.prefs ready ms=\\d+")))
        } finally {
            base.deleteSharedPreferences(fixture)
        }
    }
}
