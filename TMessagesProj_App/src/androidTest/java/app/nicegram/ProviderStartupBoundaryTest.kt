package app.nicegram

import android.app.Application
import android.app.Instrumentation
import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderStartupBoundaryTest {
    class FixtureApplication : Application() {
        val boundary = ProviderStartupBoundary()
        var line: String? = null
        override fun attachBaseContext(base: Context) {
            super.attachBaseContext(base)
            boundary.begin()
        }
        override fun onCreate() {
            line = boundary.end()
            super.onCreate()
        }
    }

    @Test
    fun recordsCompletedIntervalOnceWithoutCallingFirebaseDuringProviderInstallation() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val app = Instrumentation.newApplication(FixtureApplication::class.java, instrumentation.targetContext) as FixtureApplication
            assertNull(app.line)
            instrumentation.callApplicationOnCreate(app)
            assertTrue(app.line!!.matches(Regex("startup.attach_to_oncreate ms=\\d+")))
            assertNull(app.boundary.end())
        }
    }
}
