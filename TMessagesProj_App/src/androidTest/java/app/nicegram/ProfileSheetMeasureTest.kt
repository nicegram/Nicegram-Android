package app.nicegram

import android.app.Dialog
import android.view.View
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileSheetMeasureTest {
    @Test
    fun recordsDetachedSheetStateWithoutSwallowingComposeFailure() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val dialog = Dialog(instrumentation.targetContext)
            val root = FrameLayout(dialog.context)
            dialog.setContentView(root)
            root.addView(ComposeView(dialog.context))
            val events = mutableListOf<String>()
            val size = View.MeasureSpec.makeMeasureSpec(200, View.MeasureSpec.EXACTLY)
            val failure = runCatching {
                measureProfileSheet(dialog.window, root, events::add) { root.measure(size, size) }
            }.exceptionOrNull()
            assertTrue(failure is IllegalStateException)
            assertTrue(failure!!.stackTrace.any { it.methodName == "getWindowRecomposer" })
            assertEquals(listOf("profile.sheet measure_failed attached=false token=false decor_attached=false type=${dialog.window!!.attributes.type}"), events)
        }
    }
}
