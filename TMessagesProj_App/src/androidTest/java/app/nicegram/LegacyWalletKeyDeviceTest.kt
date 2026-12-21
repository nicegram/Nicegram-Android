package app.nicegram

import android.content.Context
import android.content.ContextWrapper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.UUID

class LegacyWalletKeyDeviceTest {
    @Test
    fun skipsKeyCreationOnlyWhenLegacyStorageIsEmpty() {
        val base = InstrumentationRegistry.getInstrumentation().targetContext
        val fixture = "fixture-${UUID.randomUUID()}"
        val isolated = base.getSharedPreferences(fixture, Context.MODE_PRIVATE)
        var keyAttempts = 0
        val context = object : ContextWrapper(base) {
            override fun getSharedPreferences(name: String, mode: Int) = isolated
            override fun getApplicationContext(): Context {
                keyAttempts++
                throw IllegalStateException("synthetic unavailable keystore")
            }
        }
        val migration = Class.forName("com.appvillis.core_data.datasource.local.impl.LegacyWalletAddressesMigration")
            .getConstructor(Context::class.java).newInstance(context)
        val read = migration.javaClass.getDeclaredMethod("readLegacyValue").apply { isAccessible = true }
        try {
            assertNull(read.invoke(migration))
            assertEquals(0, keyAttempts)
            check(isolated.edit().putString("fixture", "opaque").commit())
            assertNull(read.invoke(migration))
            assertEquals(1, keyAttempts)
            assertEquals("opaque", isolated.getString("fixture", null))
        } finally {
            base.deleteSharedPreferences(fixture)
        }
    }
}
