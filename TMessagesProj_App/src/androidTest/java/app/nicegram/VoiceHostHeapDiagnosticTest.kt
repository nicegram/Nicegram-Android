package app.nicegram

import com.appvillis.core_data.diagnostics.HeapLifecycleSamples
import com.appvillis.feature_transcription.api.voiceinput.VoiceInputView
import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceHostHeapDiagnosticTest {
    @Test
    fun repeatedVoiceHostAttachmentEmitsBoundedAggregateSamples() {
        withAttachedFixture { root ->
            val events = mutableListOf<String>()
            val samples = HeapLifecycleSamples("voice.host") { events.add(it.replace(Regex(" used_mib=\\d+ max_mib=\\d+$"), "")) }
            repeat(5) {
                val host = VoiceInputView(root.context, samples = samples)
                root.addView(host)
                root.removeView(host)
            }
            assertEquals(listOf(1, 2, 4).flatMap { listOf("voice.host enter count=$it active=1", "voice.host exit count=$it active=0") }, events)
        }
    }
}
