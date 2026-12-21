package app.nicegram

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import timber.log.Timber

class ChannelCollectionFailureTest {
    @Test
    fun recordsOriginWithoutExceptionPayloads() {
        val origin = NullPointerException("private channel title")
        val wrapper = IllegalStateException("private invite link", origin)
        origin.addSuppressed(IllegalArgumentException("private peer"))
        val tree = object : Timber.Tree() {
            var recorded: Throwable? = null
            var rendered = ""
            override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
                rendered = message
                recorded = t
            }
        }
        Timber.plant(tree)
        try {
            reportChannelCollectionFailure(wrapper)
            assertFalse(tree.rendered.contains("private"))
            val report = tree.recorded
            assertNotNull(report)
            requireNotNull(report)
            assertEquals("Channel collection: java.lang.NullPointerException", report.message)
            assertArrayEquals(origin.stackTrace, report.stackTrace)
            assertNull(report.cause)
            assertEquals(0, report.suppressed.size)
        } finally {
            Timber.uproot(tree)
        }
    }
}
