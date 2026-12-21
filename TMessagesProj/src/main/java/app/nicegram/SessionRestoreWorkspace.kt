package app.nicegram

import java.io.File
import java.io.IOException

internal object SessionRestoreWorkspace {
    @Synchronized
    fun <T> use(filesDir: File, operation: (File) -> T): T {
        val directory = File(filesDir, "session_restore_temp")
        if (directory.exists() && !directory.deleteRecursively()) {
            throw IOException("Failed to clear export directory: $directory")
        }
        directory.mkdirs()
        return operation(directory)
    }
}