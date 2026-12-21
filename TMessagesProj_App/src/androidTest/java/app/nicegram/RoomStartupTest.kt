package app.nicegram

import android.content.ContextWrapper
import android.os.Handler
import android.os.Looper
import androidx.test.platform.app.InstrumentationRegistry
import com.appvillis.assistant_core.app.db.AppDatabase
import com.appvillis.assistant_core.app.db.DbModule
import com.appvillis.core_common.DispatchersProviderImpl
import com.appvillis.feature_ai_chat.AiChatModule_ProvideAiChatPersistentStorageFactory
import com.appvillis.feature_ai_chat.data.AiChatMessageDb
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit.SECONDS
import java.util.UUID

class RoomStartupTest {
    @Test
    fun mainProcessesWorkWhileFirstChatDatabaseIsCreated() {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val heartbeat = CountDownLatch(1)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = context.cacheDir.resolve("room-startup-${UUID.randomUUID()}")
        check(directory.mkdir())
        val isolated = object : ContextWrapper(context) {
            override fun getApplicationContext() = this
            override fun getDatabasePath(name: String) = directory.resolve(name)
        }
        var database: AppDatabase? = null
        val factory = AiChatModule_ProvideAiChatPersistentStorageFactory.create({
            entered.countDown()
            check(release.await(8, SECONDS))
            DbModule.provideDb(isolated).also { database = it }.aiChatDao().also {
                it.saveMessage(AiChatMessageDb("fixture", false, "synthetic", null, 1, null, true,
                    null, null, false, false, false))
            }
        }, { DispatchersProviderImpl() })
        val read = CoroutineScope(Dispatchers.Main).async { factory.get().getMessages().map { it.id } }
        try {
            assertTrue("DAO factory not exercised", entered.await(5, SECONDS))
            Handler(Looper.getMainLooper()).post { heartbeat.countDown() }
            assertTrue("Room startup blocked the main looper", heartbeat.await(1, SECONDS))
        } finally {
            release.countDown()
            try {
                assertEquals(listOf("fixture"), runBlocking { withTimeout(5000) { read.await() } })
            } finally {
                database?.close()
                check(directory.deleteRecursively())
            }
        }
    }
}
