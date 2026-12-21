package app.nicegram

import android.app.Activity
import android.content.res.Configuration
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class LocaleApplyAllDiagnosticTest {
    @Test
    fun countsOnlyChangedActivityResourcesAcrossPostedPass() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val base = instrumentation.targetContext
        val target = base.resources.configuration.locales[0]
        val other = if (target == Locale.FRENCH) Locale.GERMAN else Locale.FRENCH
        val isolated = base.createConfigurationContext(Configuration(base.resources.configuration).apply { setLocale(other) })
        var needsChange = false
        lateinit var changed: Activity
        lateinit var unchanged: Activity
        val events = mutableListOf<String>()
        try {
            instrumentation.runOnMainSync {
                changed = object : Activity() {
                    override fun getApplicationContext() = base
                    override fun getResources() = if (needsChange) isolated.resources else base.resources
                }
                unchanged = object : Activity() {
                    override fun getApplicationContext() = base
                    override fun getResources() = base.resources
                }
                NgActivityLocale.onActivityCreated(changed, null)
                NgActivityLocale.onActivityCreated(unchanged, null)
                needsChange = true
            }
            NgActivityLocale.applyAll { events.add(it.replace(Regex("(\\w+_ms)=\\d+"), "$1=N")) }
            instrumentation.waitForIdleSync()
            assertEquals(target, isolated.resources.configuration.locales[0])
            assertEquals(listOf("locale.apply begin", "locale.apply first_update", "locale.apply done visited=2 changed=1 update_ms=N total_ms=N"), events)
        } finally {
            instrumentation.runOnMainSync {
                NgActivityLocale.onActivityDestroyed(changed)
                NgActivityLocale.onActivityDestroyed(unchanged)
            }
        }
    }
}
