package app.nicegram

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class SessionRestoreWorkspaceTest {
    @get:Rule val temp = TemporaryFolder()

    @Test
    fun `preview cannot remove a snapshot while import is staging it`() {
        val started = CountDownLatch(1)
        val entered = CountDownLatch(1)
        val executor = Executors.newSingleThreadExecutor()
        val payload = byteArrayOf(1, 2, 3)
        try {
            val next = SessionRestoreWorkspace.use(temp.root) { directory ->
                val source = directory.resolve("account0/dc2conf.dat")
                source.parentFile!!.mkdirs()
                source.writeBytes(payload)
                val preview = executor.submit {
                    started.countDown()
                    SessionRestoreWorkspace.use(temp.root) {
                        entered.countDown()
                        assertFalse(it.resolve("account0/dc2conf.dat").exists())
                    }
                }
                assertTrue(started.await(5, TimeUnit.SECONDS))
                entered.await(1, TimeUnit.SECONDS)
                assertArrayEquals(payload, source.readBytes())
                preview
            }
            next.get(5, TimeUnit.SECONDS)
        } finally {
            executor.shutdownNow()
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS))
        }
    }
}
