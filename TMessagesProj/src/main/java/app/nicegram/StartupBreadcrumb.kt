package app.nicegram

import com.google.firebase.crashlytics.FirebaseCrashlytics

internal fun recordStartupBreadcrumb(message: String) {
    try {
        FirebaseCrashlytics.getInstance().log(message)
    } catch (_: IllegalStateException) {
    }
}
