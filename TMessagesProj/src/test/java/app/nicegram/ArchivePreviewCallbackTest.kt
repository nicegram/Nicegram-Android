package app.nicegram

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ArchivePreviewCallbackTest {
    @Test
    fun `provider refusal reports the error without opening account selection`() {
        val denied = IllegalStateException("Only owner is able to interact with pending/trashed item")
        var selections = 0
        val failures = mutableListOf<Throwable>()
        ArchivePreviewCallback({ selections++ }, { failures.add(it) }).onError(denied)
        assertSame(denied, failures.single())
        assertEquals(0, selections)
    }

    @Test
    fun `successful empty preview is still delivered`() {
        var selections = 0
        val callback = ArchivePreviewCallback(
            onParsed = {
                selections++
                assertEquals(0, it.size)
            },
            onFailure = { throw it },
        )
        callback.onSuccess(emptyList())
        assertEquals(1, selections)
    }
}
