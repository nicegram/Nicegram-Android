package app.nicegram

import android.database.sqlite.SQLiteDatabase
import androidx.test.platform.app.InstrumentationRegistry
import com.appvillis.core_domain.entry.att.AttPlacement.AttPlacementType.Chat
import com.appvillis.feature_attention_economy.data.AttAdActionsRepositoryImpl
import com.appvillis.feature_attention_economy.data.db.AttAdActionDb
import com.appvillis.feature_attention_economy.data.db.AttAdActionsDao
import com.appvillis.feature_attention_economy.domain.entities.AttAdAction.AttAdActionType.View
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.lang.reflect.Proxy
import java.util.UUID
import kotlin.time.Duration.Companion.seconds

class AdHistoryReopenDeviceTest {
    @Test
    fun missingDatabaseDoesNotEmitEmptyHistoryAndRecoversAfterCreation() = runBlocking {
        val file = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir.resolve("fixture-${UUID.randomUUID()}.db")
        var attempts = 0
        val rows = flow {
            attempts++
            val id = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                db.rawQuery("SELECT id FROM fixture", null).use { cursor -> check(cursor.moveToFirst()); cursor.getString(0) }
            }
            emit(listOf(AttAdActionDb(id, Chat, 1, null, null, null, View)))
        }
        val type = AttAdActionsDao::class.java
        val dao = Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, _ ->
            check(method.name == "getAttAdActionsFlow")
            rows
        } as AttAdActionsDao
        try {
            withTimeout(75.seconds) {
                val result = async(start = CoroutineStart.UNDISPATCHED) { AttAdActionsRepositoryImpl(dao).actionsFlow(Chat, View).first() }
                assertEquals(1, attempts)
                assertFalse(result.isCompleted)
                SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
                    db.execSQL("CREATE TABLE fixture(id TEXT)")
                    db.execSQL("INSERT INTO fixture VALUES ('restored')")
                }
                assertEquals(listOf("restored"), result.await().map { it.adId })
                assertEquals(2, attempts)
            }
        } finally {
            SQLiteDatabase.deleteDatabase(file)
        }
    }
}
