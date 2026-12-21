package app.nicegram

import android.view.View
import android.view.Window

fun measureProfileSheet(window: Window?, root: View, measure: Runnable) =
    measureProfileSheet(window, root, ::recordStartupBreadcrumb, measure)

fun measureProfileSheet(window: Window?, root: View, breadcrumb: (String) -> Unit, measure: Runnable) {
    try {
        measure.run()
    } catch (failure: IllegalStateException) {
        breadcrumb("profile.sheet measure_failed attached=${root.isAttachedToWindow} token=${root.windowToken != null} decor_attached=${window?.peekDecorView()?.isAttachedToWindow} type=${window?.attributes?.type}")
        throw failure
    }
}
