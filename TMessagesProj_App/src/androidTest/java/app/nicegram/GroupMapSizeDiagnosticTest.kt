package app.nicegram

import com.appvillis.feature_nicegram_client.internal.data.groupcollect.datasource.local.impl.GroupTimestampSerializer
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Test

class GroupMapSizeDiagnosticTest {
    @Test
    fun recordsOnlyGrowthBandsBeforeSerializingSyntheticMap() {
        val lines = mutableListOf<String>()
        val serializer = GroupTimestampSerializer { lines.add(it.replace(Regex(" used_mib=\\d+ max_mib=\\d+$"), "")) }
        val gson = Gson()
        for (size in listOf(64, 65, 64, 512, 2048)) {
            val values = (1..size).associate { (999000000L + it) to 123456789L }
            assertEquals(gson.toJson(values), serializer.toJson(gson, values))
        }
        assertEquals(listOf(64, 512, 2048).map { "group.timestamps serialize entries=$it" }, lines)
    }
}
