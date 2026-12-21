package app.nicegram

import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ArchiveExportPreparationTest {
    @get:Rule val temp = TemporaryFolder()

    @Test
    fun `failed temp cleanup reports failure without a picker and allows another preparation`() = runBlocking {
        val real = temp.newFolder("export")
        val refused = object : File(real.path) { override fun delete() = false }
        var pickers = 0
        var successes = 0
        var notices = 0
        val errors = mutableListOf<Exception>()
        suspend fun attempt(dir: File) = runArchiveExportPreparation(
            prepare = { prepareExportDirectory(dir); pickers++ },
            onSuccess = { successes++ }, onError = { errors.add(it) }, showError = { notices++ },
        )
        attempt(refused)
        assertTrue(errors.single() is IOException)
        assertEquals("Failed to clear export directory: $real", errors.single().message)
        assertEquals(0, pickers)
        assertEquals(0, successes)
        assertEquals(1, notices)
        attempt(real)
        assertEquals(1, pickers)
        assertEquals(1, successes)
        assertEquals(1, notices)
    }

    @Test
    fun `an unavailable workspace fails before snapshot creation`() {
        val blocked = temp.newFile("not-a-directory").resolve("snapshot")
        assertThrows(IOException::class.java) { prepareExportDirectory(blocked) }
        assertFalse(blocked.exists())
    }

    @Test
    fun `cancelled preparation neither opens picker nor reports a storage failure`() {
        assertThrows(CancellationException::class.java) {
            runBlocking {
                runArchiveExportPreparation({ throw CancellationException() }, { fail() }, { fail() }, { fail() })
            }
        }
    }
}
