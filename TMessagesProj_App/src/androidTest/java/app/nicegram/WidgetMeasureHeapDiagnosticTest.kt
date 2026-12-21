package app.nicegram

import android.view.View
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.appvillis.assistant_core.view.NgWidgetsView
import com.appvillis.core_data.diagnostics.HeapLifecycleSamples
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetMeasureHeapDiagnosticTest {
    @Test
    fun samplesAttachedWidgetMeasurementsWithSyntheticParagraphs() = withAttachedFixture { root ->
        val owner = object : SavedStateRegistryOwner {
            override val lifecycle = LifecycleRegistry(this)
            val controller = SavedStateRegistryController.create(this)
            override val savedStateRegistry get() = controller.savedStateRegistry
        }
        owner.controller.performRestore(null)
        owner.lifecycle.currentState = Lifecycle.State.RESUMED
        root.rootView.setViewTreeLifecycleOwner(owner)
        root.rootView.setViewTreeSavedStateRegistryOwner(owner)
        val events = mutableListOf<String>()
        val samples = HeapLifecycleSamples("widget.measure") { events.add(it.replace(Regex(" used_mib=\\d+ max_mib=\\d+$"), "")) }
        val widget = NgWidgetsView(root.context, samples = samples)
        val text = TextMeasurer(createFontFamilyResolver(root.context), Density(root.context), LayoutDirection.Ltr)
        var paragraphs = 0
        widget.addView(object : View(root.context) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                val size = text.measure("Synthetic paragraph ${++paragraphs}").size
                setMeasuredDimension(size.width, size.height)
            }
        })
        try {
            root.addView(widget)
            repeat(5) {
                val before = paragraphs
                widget.measure(View.MeasureSpec.makeMeasureSpec(150 + it, View.MeasureSpec.EXACTLY), 0)
                assertTrue(paragraphs > before)
            }
            assertEquals(listOf(1, 2, 4).flatMap { listOf("widget.measure enter count=$it active=1", "widget.measure exit count=$it active=0") }, events)
        } finally {
            root.removeView(widget)
            owner.lifecycle.currentState = Lifecycle.State.DESTROYED
        }
    }
}
