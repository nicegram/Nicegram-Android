package app.nicegram

import android.os.Build
import android.os.SystemClock
import android.os.Trace

class ProviderStartupBoundary {
    private var start: Long? = null

    fun begin() {
        start = SystemClock.uptimeMillis()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Trace.beginAsyncSection(SECTION, 0)
    }

    fun end(): String? {
        val began = start ?: return null
        val elapsed = SystemClock.uptimeMillis() - began
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Trace.endAsyncSection(SECTION, 0)
        start = null
        return "$SECTION ms=$elapsed"
    }

    private companion object {
        const val SECTION = "startup.attach_to_oncreate"
    }
}
