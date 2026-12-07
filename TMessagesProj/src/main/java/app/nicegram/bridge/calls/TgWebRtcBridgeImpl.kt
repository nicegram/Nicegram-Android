package app.nicegram.bridge.calls

import android.content.Context
import com.appvillis.core_common.DispatchersProvider
import com.appvillis.core_domain.bridge.TgWebRtcBridge
import com.appvillis.core_domain.entry.calls.IceCandidateEntry
import com.appvillis.core_domain.entry.calls.IceServerEntry
import com.appvillis.core_domain.entry.calls.PeerConnectionStateEntry
import com.appvillis.core_domain.entry.calls.SdpEntry
import com.appvillis.core_domain.entry.calls.WebRtcEventEntry
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.telegram.messenger.voip.NativeInstance
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.time.Duration.Companion.seconds

@Singleton
class TgWebRtcBridgeImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dispatchersProvider: DispatchersProvider,
) : TgWebRtcBridge {

    private var factory: PeerConnectionFactory? = null
    private var eglBase: EglBase? = null

    private val peerConnection = MutableStateFlow<PeerConnection?>(null)
    private var audioSource: AudioSource? = null
    private var audioTrack: AudioTrack? = null
    private var videoSource: VideoSource? = null
    private var videoTrack: VideoTrack? = null
    private var capturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var capturing = false
    private var frontCamera = true

    private val _localVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val localVideoTrack: StateFlow<VideoTrack?> = _localVideoTrack.asStateFlow()

    private val _remoteVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val remoteVideoTrack: StateFlow<VideoTrack?> = _remoteVideoTrack.asStateFlow()

    val eglContext: EglBase.Context?
        get() = eglBase?.eglBaseContext

    override fun open(iceServers: List<IceServerEntry>): Flow<WebRtcEventEntry> = callbackFlow {
        val observer = object : PeerConnection.Observer {
            override fun onSignalingChange(newState: PeerConnection.SignalingState?) = Unit
            override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) = Unit
            override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
            override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState?) = Unit
            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
            override fun onAddStream(stream: MediaStream?) = Unit
            override fun onRemoveStream(stream: MediaStream?) = Unit
            override fun onDataChannel(dataChannel: DataChannel?) = Unit
            override fun onRenegotiationNeeded() = Unit

            override fun onIceCandidate(candidate: IceCandidate) {
                trySend(WebRtcEventEntry.LocalIceCandidate(candidate.toEntry()))
            }

            override fun onConnectionChange(newState: PeerConnection.PeerConnectionState) {
                trySend(WebRtcEventEntry.ConnectionStateChanged(newState.toEntry()))
            }

            override fun onAddTrack(receiver: RtpReceiver, mediaStreams: Array<out MediaStream>?) {
                (receiver.track() as? VideoTrack)?.let { _remoteVideoTrack.value = it }
            }
        }
        val connection = withContext(dispatchersProvider.io()) { createSession(iceServers, observer) }
        awaitClose { release(connection) }
    }

    override suspend fun createOffer(): SdpEntry {
        val connection = awaitPeerConnection()
        val offer = suspendCancellableCoroutine { continuation ->
            connection.createOffer(object : SdpObserver {
                override fun onCreateSuccess(sdp: SessionDescription) = continuation.resume(sdp)
                override fun onCreateFailure(error: String?) =
                    continuation.resumeWithException(IllegalStateException("createOffer: $error"))
                override fun onSetSuccess() = Unit
                override fun onSetFailure(error: String?) = Unit
            }, mediaConstraints())
        }
        setDescription { observer -> connection.setLocalDescription(observer, offer) }
        return SdpEntry(type = offer.type.canonicalForm(), sdp = offer.description)
    }

    override suspend fun createAnswer(): SdpEntry {
        val connection = awaitPeerConnection()
        val answer = suspendCancellableCoroutine { continuation ->
            connection.createAnswer(object : SdpObserver {
                override fun onCreateSuccess(sdp: SessionDescription) = continuation.resume(sdp)
                override fun onCreateFailure(error: String?) =
                    continuation.resumeWithException(IllegalStateException("createAnswer: $error"))
                override fun onSetSuccess() = Unit
                override fun onSetFailure(error: String?) = Unit
            }, mediaConstraints())
        }
        setDescription { observer -> connection.setLocalDescription(observer, answer) }
        return SdpEntry(type = answer.type.canonicalForm(), sdp = answer.description)
    }

    override suspend fun setRemoteSdp(sdp: SdpEntry) {
        val connection = awaitPeerConnection()
        val description = SessionDescription(SessionDescription.Type.fromCanonicalForm(sdp.type), sdp.sdp)
        setDescription { observer -> connection.setRemoteDescription(observer, description) }
    }

    override fun addIceCandidate(candidate: IceCandidateEntry) {
        peerConnection.value?.addIceCandidate(IceCandidate(candidate.sdpMid, candidate.sdpMLineIndex, candidate.candidate))
    }

    override fun setAudioEnabled(enabled: Boolean) {
        audioTrack?.setEnabled(enabled)
    }

    override fun setVideoEnabled(enabled: Boolean) {
        val track = videoTrack ?: return
        track.setEnabled(enabled)
        if (enabled) startCapture() else stopCapture()
        _localVideoTrack.value = if (enabled) track else null
    }

    override fun setFrontCamera(front: Boolean) {
        if (frontCamera == front) return
        frontCamera = front
        val name = cameraName(front) ?: return
        capturer?.switchCamera(null, name)
    }

    private suspend fun awaitPeerConnection(): PeerConnection =
        withTimeout(PEER_CONNECTION_TIMEOUT) { peerConnection.filterNotNull().first() }

    private fun createSession(iceServers: List<IceServerEntry>, observer: PeerConnection.Observer): PeerConnection {
        val factory = ensureFactory()
        val config = PeerConnection.RTCConfiguration(iceServers.map { it.toIceServer() }).apply {
            iceTransportsType = PeerConnection.IceTransportsType.RELAY
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }
        val connection = checkNotNull(factory.createPeerConnection(config, observer)) { "Failed to create peer connection" }
        val audioSource = factory.createAudioSource(MediaConstraints())
        val audioTrack = factory.createAudioTrack(AUDIO_TRACK_ID, audioSource)
        val videoSource = factory.createVideoSource(false)
        val videoTrack = factory.createVideoTrack(VIDEO_TRACK_ID, videoSource)
        videoTrack.setEnabled(false)
        connection.addTrack(audioTrack, listOf(STREAM_ID))
        connection.addTrack(videoTrack, listOf(STREAM_ID))
        this.audioSource = audioSource
        this.audioTrack = audioTrack
        this.videoSource = videoSource
        this.videoTrack = videoTrack
        frontCamera = true
        peerConnection.value = connection
        return connection
    }

    private fun ensureFactory(): PeerConnectionFactory {
        factory?.let { return it }
        NativeInstance.ngInitWebRtc()
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context)
                .setNativeLibraryLoader { true }
                .createInitializationOptions()
        )
        val egl = EglBase.create()
        val audioDeviceModule = JavaAudioDeviceModule.builder(context)
            .setUseHardwareAcousticEchoCanceler(true)
            .setUseHardwareNoiseSuppressor(true)
            .createAudioDeviceModule()
        val created = PeerConnectionFactory.builder()
            .setAudioDeviceModule(audioDeviceModule)
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(egl.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(egl.eglBaseContext))
            .createPeerConnectionFactory()
        audioDeviceModule.release()
        eglBase = egl
        factory = created
        return created
    }

    private fun startCapture() {
        if (capturing) return
        val source = videoSource ?: return
        val egl = eglBase ?: return
        val capturer = capturer ?: run {
            val name = cameraName(frontCamera) ?: return
            val created = Camera2Enumerator(context).createCapturer(name, null)
            val helper = SurfaceTextureHelper.create(CAPTURE_THREAD, egl.eglBaseContext)
            created.initialize(helper, context, source.capturerObserver)
            surfaceTextureHelper = helper
            this.capturer = created
            created
        }
        capturer.startCapture(CAPTURE_WIDTH, CAPTURE_HEIGHT, CAPTURE_FPS)
        capturing = true
    }

    private fun stopCapture() {
        if (!capturing) return
        try {
            capturer?.stopCapture()
        } catch (e: InterruptedException) {
            Timber.e(e)
        }
        capturing = false
    }

    private fun cameraName(front: Boolean): String? {
        val enumerator = Camera2Enumerator(context)
        return enumerator.deviceNames.firstOrNull { enumerator.isFrontFacing(it) == front }
            ?: enumerator.deviceNames.firstOrNull()
    }

    private fun release(connection: PeerConnection) {
        if (peerConnection.value !== connection) {
            connection.dispose()
            return
        }
        peerConnection.value = null
        _localVideoTrack.value = null
        _remoteVideoTrack.value = null
        stopCapture()
        capturer?.dispose()
        capturer = null
        connection.dispose()
        videoSource?.dispose()
        videoSource = null
        audioSource?.dispose()
        audioSource = null
        surfaceTextureHelper?.dispose()
        surfaceTextureHelper = null
        audioTrack = null
        videoTrack = null
    }

    private suspend fun setDescription(block: (SdpObserver) -> Unit) = suspendCancellableCoroutine { continuation ->
        block(object : SdpObserver {
            override fun onSetSuccess() = continuation.resume(Unit)
            override fun onSetFailure(error: String?) =
                continuation.resumeWithException(IllegalStateException("setDescription: $error"))
            override fun onCreateSuccess(sdp: SessionDescription) = Unit
            override fun onCreateFailure(error: String?) = Unit
        })
    }

    private fun mediaConstraints() = MediaConstraints().apply {
        mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
        mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
    }

    private companion object {
        const val STREAM_ID = "stream"
        const val AUDIO_TRACK_ID = "audio0"
        const val VIDEO_TRACK_ID = "video0"
        const val CAPTURE_THREAD = "NicegramCallCapture"
        const val CAPTURE_WIDTH = 1280
        const val CAPTURE_HEIGHT = 720
        const val CAPTURE_FPS = 30
        val PEER_CONNECTION_TIMEOUT = 10.seconds
    }
}

private fun IceServerEntry.toIceServer(): PeerConnection.IceServer {
    val builder = PeerConnection.IceServer.builder(urls)
    username?.let { builder.setUsername(it) }
    credential?.let { builder.setPassword(it) }
    return builder.createIceServer()
}

private fun IceCandidate.toEntry() = IceCandidateEntry(
    candidate = sdp,
    sdpMid = sdpMid,
    sdpMLineIndex = sdpMLineIndex,
)

private fun PeerConnection.PeerConnectionState.toEntry(): PeerConnectionStateEntry = when (this) {
    PeerConnection.PeerConnectionState.NEW -> PeerConnectionStateEntry.New
    PeerConnection.PeerConnectionState.CONNECTING -> PeerConnectionStateEntry.Connecting
    PeerConnection.PeerConnectionState.CONNECTED -> PeerConnectionStateEntry.Connected
    PeerConnection.PeerConnectionState.DISCONNECTED -> PeerConnectionStateEntry.Disconnected
    PeerConnection.PeerConnectionState.FAILED -> PeerConnectionStateEntry.Failed
    PeerConnection.PeerConnectionState.CLOSED -> PeerConnectionStateEntry.Closed
}
