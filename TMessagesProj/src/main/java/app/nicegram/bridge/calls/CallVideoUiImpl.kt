package app.nicegram.bridge.calls

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.appvillis.core_ui.contract.calls.CallVideoUi
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack
import javax.inject.Inject

class CallVideoUiImpl @Inject constructor(
    private val webRtcBridge: TgWebRtcBridgeImpl,
) : CallVideoUi {

    @Composable
    override fun LocalVideo(modifier: Modifier) {
        val track by webRtcBridge.localVideoTrack.collectAsState()
        VideoRenderer(track = track, mirror = true, mediaOverlay = true, modifier = modifier)
    }

    @Composable
    override fun RemoteVideo(modifier: Modifier) {
        val track by webRtcBridge.remoteVideoTrack.collectAsState()
        VideoRenderer(track = track, mirror = false, mediaOverlay = false, modifier = modifier)
    }

    @Composable
    private fun VideoRenderer(track: VideoTrack?, mirror: Boolean, mediaOverlay: Boolean, modifier: Modifier) {
        val eglContext: EglBase.Context = remember { webRtcBridge.eglContext } ?: return
        var renderer by remember { mutableStateOf<SurfaceViewRenderer?>(null) }
        DisposableEffect(track, renderer) {
            val sink = renderer
            if (sink != null) runCatching { track?.addSink(sink) }
            onDispose { if (sink != null) runCatching { track?.removeSink(sink) } }
        }
        AndroidView(
            factory = { context ->
                SurfaceViewRenderer(context).apply {
                    init(eglContext, null)
                    setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                    setEnableHardwareScaler(true)
                    setZOrderMediaOverlay(mediaOverlay)
                }.also { renderer = it }
            },
            modifier = modifier,
            update = { it.setMirror(mirror) },
            onRelease = { view ->
                if (renderer === view) renderer = null
                view.release()
            },
        )
    }
}
