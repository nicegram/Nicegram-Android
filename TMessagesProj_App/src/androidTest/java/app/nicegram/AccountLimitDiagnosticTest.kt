package app.nicegram

import android.content.Context
import android.content.ContextWrapper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.UserConfig
import java.util.UUID
import java.util.function.Consumer

class AccountLimitDiagnosticTest {
    @Test fun distinguishesPreferenceReadFromSlotScan() {
        val base = InstrumentationRegistry.getInstrumentation().targetContext
        val fixture = "fixture-${UUID.randomUUID()}"
        val prefs = base.getSharedPreferences(fixture, Context.MODE_PRIVATE)
        val context = object : ContextWrapper(base) {
            override fun getSharedPreferences(name: String, mode: Int) = prefs
        }
        val loader = object : ApplicationLoader() { init { attachBaseContext(context) } }
        val oldContext = ApplicationLoader.applicationContext
        val oldMax = UserConfig.MAX_ACCOUNT_COUNT
        val oldDefault = UserConfig.MAX_ACCOUNT_DEFAULT_COUNT
        try {
            ApplicationLoader.applicationContext = context
            val initialize = ApplicationLoader::class.java.getDeclaredMethod("setMaxAccountCount", Consumer::class.java)
            initialize.isAccessible = true
            val lines = mutableListOf<String>()
            val sink = Consumer<String> { lines.add(it.replace(Regex("ms=\\d+$"), "ms=N")) }
            initialize.invoke(loader, sink)
            assertEquals(listOf("limit.prefs begin", "limit.prefs ready ms=N", "limit.scan begin", "limit.scan ready ms=N"), lines)
            lines.clear()
            initialize.invoke(loader, sink)
            assertEquals(listOf("limit.prefs begin", "limit.prefs ready ms=N"), lines)
        } finally {
            ApplicationLoader.applicationContext = oldContext
            UserConfig.MAX_ACCOUNT_COUNT = oldMax
            UserConfig.MAX_ACCOUNT_DEFAULT_COUNT = oldDefault
            base.deleteSharedPreferences(fixture)
        }
    }
}
