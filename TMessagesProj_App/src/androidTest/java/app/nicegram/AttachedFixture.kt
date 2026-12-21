package app.nicegram

import android.app.Presentation
import android.content.Context
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.widget.FrameLayout
import androidx.core.view.doOnAttach
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit.SECONDS

internal fun withAttachedFixture(block: (FrameLayout) -> Unit) {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val attached = CountDownLatch(1)
    lateinit var root: FrameLayout
    var display: VirtualDisplay? = null
    var dialog: Presentation? = null
    try {
        instrumentation.runOnMainSync {
            val context = instrumentation.targetContext
            display = (context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager)
                .createVirtualDisplay("view-fixture", 200, 200, 160, null, DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION)
            dialog = Presentation(context, display!!.display).also {
                root = FrameLayout(it.context)
                root.doOnAttach { attached.countDown() }
                it.setContentView(root)
                it.show()
            }
        }
        assertTrue("fixture window not attached", attached.await(5, SECONDS))
        instrumentation.runOnMainSync { block(root) }
    } finally {
        instrumentation.runOnMainSync { dialog?.dismiss(); display?.release() }
    }
}
