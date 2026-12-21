package app.nicegram

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import com.appvillis.core_domain.entry.att.AttPlacement
import com.appvillis.core_domain.entry.att.AttPlacement.AttPlacementType.Chat
import com.appvillis.core_domain.entry.att.AttPlacement.AttPlacementType.Pin
import com.appvillis.feature_attention_economy.data.AttPlacementsRepositoryImpl
import com.google.gson.JsonParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.UUID

class PlacementPersistenceDeviceTest {
    @Test fun placementsRoundTripThroughAndroidPreferencesWithLegacyJson() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val fixture = "fixture-${UUID.randomUUID()}"
        val prefs = context.getSharedPreferences(fixture, Context.MODE_PRIVATE)
        try {
            val entries = arrayListOf(AttPlacement(Chat, 14), AttPlacement(Pin, 26))
            AttPlacementsRepositoryImpl(prefs).setPlacements(entries)
            assertEquals(
                JsonParser.parseString("""[{"id":"Chat","placementCooldown":14},{"id":"Pin","placementCooldown":26}]"""),
                JsonParser.parseString(prefs.getString("PREF_PLACEMENTS", null))
            )
            val reloaded = AttPlacementsRepositoryImpl(prefs)
            assertEquals(entries, listOf(reloaded.getPlacement(Chat), reloaded.getPlacement(Pin)))
            reloaded.setPlacements(emptyList())
            assertEquals("[]", prefs.getString("PREF_PLACEMENTS", null))
        } finally {
            context.deleteSharedPreferences(fixture)
        }
    }
}
