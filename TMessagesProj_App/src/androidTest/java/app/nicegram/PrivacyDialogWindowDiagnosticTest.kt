package app.nicegram

import android.content.DialogInterface
import android.os.Handler
import android.os.Looper
import android.view.ContextThemeWrapper
import android.view.WindowManager
import androidx.test.platform.app.InstrumentationRegistry
import com.appvillis.feature_nicegram_client.NicegramDialogs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

class PrivacyDialogWindowDiagnosticTest {
    @Test
    fun recordsDetachBeforeQueuedButtonDeliveryWithoutOpeningPolicy() {
        val events = CopyOnWriteArrayList<String>()
        val actions = CopyOnWriteArrayList<Int>()
        withAttachedFixture { root ->
            val themed = ContextThemeWrapper(root.context, androidx.appcompat.R.style.Theme_AppCompat)
            val dialog = NicegramDialogs.createContactsPermissionDialog(themed, events::add, actions::add)
            dialog.window!!.apply {
                setType(WindowManager.LayoutParams.TYPE_APPLICATION_ATTACHED_DIALOG)
                attributes = attributes.apply { token = root.windowToken }
            }
            dialog.show()
            Handler(Looper.getMainLooper()).post {
                dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
                dialog.dismiss()
            }
        }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        assertEquals(listOf(1), actions)
        assertTrue(events.toString(), events.first().startsWith("privacy.dialog shown attached="))
        assertEquals(listOf("privacy.dialog detached", "privacy.dialog button attached=false"), events.takeLast(2))
    }
}
