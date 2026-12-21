package app.nicegram

import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException

internal fun prepareExportDirectory(directory: File) {
    if (directory.exists() && !directory.deleteRecursively()) {
        throw IOException("Failed to clear export directory: $directory")
    }
    if (!directory.mkdirs()) throw IOException("Failed to create export directory: $directory")
}

internal suspend fun runArchiveExportPreparation(
    prepare: suspend () -> Unit,
    onSuccess: () -> Unit,
    onError: (Exception) -> Unit,
    showError: () -> Unit,
) {
    try {
        prepare()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        onError(e)
        showError()
        return
    }
    onSuccess()
}
