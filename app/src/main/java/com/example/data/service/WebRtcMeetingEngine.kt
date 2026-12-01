package com.example.data.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.model.MeetingRtcSignal
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera1Enumerator
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

enum class PeerRtcStatus {
    CONNECTING,
    CONNECTED,
    FAILED
}

data class RtcBandwidthProfile(
    val width: Int,
    val height: Int,
    val fps: Int,
    val maxVideoBitrateBps: Int,
    val maxAudioBitrateBps: Int
)

/**
 * Real-time peer-to-peer WebRTC audio & video engine backed by Cloud Firestore signaling.
 *
 * - Provides WhatsApp / Google Meet style full-duplex Opus voice (with hardware AEC + NS)
 *   and low-MB adaptive video across admitted room participants.
 * - Uses deterministic lexicographical Offerer / Polite-Peer rules to eliminate SDP glare.
 * - Serializes all native PeerConnection calls on a dedicated single-thread executor.
 */
class WebRtcMeetingEngine(
    context: Context,
    private val meetingId: String,
    private val localUid: String,
    private val onSendSignal: (MeetingRtcSignal) -> Unit
) {
    companion object {
        private const val TAG = "WebRtcMeetingEngine"
        private val factoryInitLock = Any()
        @Volatile
        private var factoryInitialized = false

        val LOW_DATA_PROFILE = RtcBandwidthProfile(
            width = 384,
            height = 288,
            fps = 15,
            maxVideoBitrateBps = 180_000,
            maxAudioBitrateBps = 20_000
        )

        val STANDARD_PROFILE = RtcBandwidthProfile(
            width = 640,
            height = 480,
            fps = 24,
            maxVideoBitrateBps = 450_000,
            maxAudioBitrateBps = 32_000
        )

        fun bandwidthProfileFor(lowDataMode: Boolean): RtcBandwidthProfile =
            if (lowDataMode) LOW_DATA_PROFILE else STANDARD_PROFILE

        fun deterministicPairId(uidA: String, uidB: String): String =
            if (uidA < uidB) "${uidA}__${uidB}" else "${uidB}__${uidA}"

        fun shouldInitiateOffer(localUid: String, remoteUid: String): Boolean =
            localUid.isNotBlank() && remoteUid.isNotBlank() && localUid < remoteUid

        fun isPolitePeer(localUid: String, remoteUid: String): Boolean =
            localUid.isNotBlank() && remoteUid.isNotBlank() && localUid > remoteUid

        private val DEFAULT_ICE_SERVERS = listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun3.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun.cloudflare.com:3478").createIceServer()
        )
    }

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val sessionEpochMs = System.currentTimeMillis()
    private val iceSeqCounter = AtomicLong(0L)
    private val isDisposed = AtomicBoolean(false)

    private val rtcExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "wanyambi-webrtc-thread").apply { isDaemon = true }
    }
    private val rtcScope = CoroutineScope(
        SupervisorJob() + rtcExecutor.asCoroutineDispatcher() + CoroutineExceptionHandler { _, t ->
            Log.w(TAG, "WebRTC error handled safely: ${t.message}")
        }
    )

    private var rootEglBase: EglBase? = null
    private var peerConnectionFactory: PeerConnectionFactory? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var videoSource: VideoSource? = null
    private var audioSource: AudioSource? = null

    private var previousAudioMode: Int = AudioManager.MODE_NORMAL
    @Suppress("DEPRECATION")
    private var previousSpeakerphoneOn: Boolean = false
    private var savedAudioState = false

    private val _eglBaseContextFlow = MutableStateFlow<EglBase.Context?>(null)
    val eglBaseContextFlow: StateFlow<EglBase.Context?> = _eglBaseContextFlow.asStateFlow()

    private val _localVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val localVideoTrack: StateFlow<VideoTrack?> = _localVideoTrack.asStateFlow()

    private val _remoteVideoTracks = MutableStateFlow<Map<String, VideoTrack>>(emptyMap())
    val remoteVideoTracks: StateFlow<Map<String, VideoTrack>> = _remoteVideoTracks.asStateFlow()

    private val _peerStatuses = MutableStateFlow<Map<String, PeerRtcStatus>>(emptyMap())
    val peerStatuses: StateFlow<Map<String, PeerRtcStatus>> = _peerStatuses.asStateFlow()

    private val _isMicEnabled = MutableStateFlow(false)
    val isMicEnabled: StateFlow<Boolean> = _isMicEnabled.asStateFlow()

    private val _isCameraEnabled = MutableStateFlow(false)
    val isCameraEnabled: StateFlow<Boolean> = _isCameraEnabled.asStateFlow()

    private val _isFrontCamera = MutableStateFlow(true)
    val isFrontCamera: StateFlow<Boolean> = _isFrontCamera.asStateFlow()

    private val _isSpeakerMuted = MutableStateFlow(false)
    val isSpeakerMuted: StateFlow<Boolean> = _isSpeakerMuted.asStateFlow()

    private val _isSpeakerphoneOn = MutableStateFlow(true)
    val isSpeakerphoneOn: StateFlow<Boolean> = _isSpeakerphoneOn.asStateFlow()

    private val _isLowDataMode = MutableStateFlow(true)
    val isLowDataMode: StateFlow<Boolean> = _isLowDataMode.asStateFlow()

    private val _activeSpeakerUids = MutableStateFlow<Set<String>>(emptySet())
    val activeSpeakerUids: StateFlow<Set<String>> = _activeSpeakerUids.asStateFlow()

    private val _rtcError = MutableStateFlow<String?>(null)
    val rtcError: StateFlow<String?> = _rtcError.asStateFlow()

    private var localAudioTrack: AudioTrack? = null
    private val peers = mutableMapOf<String, PeerEntry>()
    private val remoteAudioTracks = mutableMapOf<String, AudioTrack>()
    private val speakerLastActiveMs = mutableMapOf<String, Long>()
    private var desiredRemoteUids: Set<String> = emptySet()
    private var statsMonitorJob: Job? = null

    private class PeerEntry(
        val peerUid: String,
        var peerJoinedEpochMs: Long,
        val pairId: String,
        val isPolite: Boolean,
        val pc: PeerConnection,
        var audioTransceiver: RtpTransceiver?,
        var videoTransceiver: RtpTransceiver?,
        var makingOffer: Boolean = false,
        var ignoreOffer: Boolean = false,
        var remoteDescriptionSet: Boolean = false,
        var lastRemoteOfferTs: Long = 0L,
        var lastRemoteAnswerTs: Long = 0L,
        val pendingIce: MutableList<IceCandidate> = mutableListOf(),
        val seenSignals: MutableSet<String> = mutableSetOf()
    )

    init {
        rtcScope.launch {
            initializeFactoryInternal()
        }
        statsMonitorJob = rtcScope.launch {
            while (isActive && !isDisposed.get()) {
                pollActiveSpeakersInternal()
                delay(550L)
            }
        }
    }

    fun hasAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    private fun initializeFactoryInternal() {
        if (isDisposed.get() || peerConnectionFactory != null) return
        runCatching {
            synchronized(factoryInitLock) {
                if (!factoryInitialized) {
                    val initOpts = PeerConnectionFactory.InitializationOptions.builder(appContext)
                        .setEnableInternalTracer(false)
                        .createInitializationOptions()
                    PeerConnectionFactory.initialize(initOpts)
                    factoryInitialized = true
                }
            }

            val egl = EglBase.create()
            rootEglBase = egl
            _eglBaseContextFlow.value = egl.eglBaseContext

            val adm = runCatching {
                JavaAudioDeviceModule.builder(appContext)
                    .setUseHardwareAcousticEchoCanceler(true)
                    .setUseHardwareNoiseSuppressor(true)
                    .createAudioDeviceModule()
            }.getOrNull()

            val builder = PeerConnectionFactory.builder()
                .setVideoEncoderFactory(DefaultVideoEncoderFactory(egl.eglBaseContext, true, true))
                .setVideoDecoderFactory(DefaultVideoDecoderFactory(egl.eglBaseContext))
                .setOptions(PeerConnectionFactory.Options())
            if (adm != null) {
                builder.setAudioDeviceModule(adm)
            }
            peerConnectionFactory = builder.createPeerConnectionFactory()
            runCatching { adm?.release() }

            configureAudioRouting(speakerOn = true)
            _rtcError.value = null
        }.onFailure { err ->
            Log.w(TAG, "WebRTC init failed: ${err.message}")
            _rtcError.value = "Mfumo wa sauti/video haukuweza kuanzishwa: ${err.localizedMessage ?: "Jaribu tena"}"
        }
    }

    private fun configureAudioRouting(speakerOn: Boolean) {
        val am = audioManager ?: return
        runCatching {
            if (!savedAudioState) {
                previousAudioMode = am.mode
                @Suppress("DEPRECATION")
                previousSpeakerphoneOn = am.isSpeakerphoneOn
                savedAudioState = true
            }
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val targetType = if (speakerOn) {
                    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                } else {
                    AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
                }
                val device = am.availableCommunicationDevices.firstOrNull { it.type == targetType }
                if (device != null) {
                    am.setCommunicationDevice(device)
                }
            } else {
                @Suppress("DEPRECATION")
                am.isSpeakerphoneOn = speakerOn
            }
            _isSpeakerphoneOn.value = speakerOn
        }
    }

    fun setSpeakerphoneEnabled(enabled: Boolean) {
        rtcScope.launch {
            if (isDisposed.get()) return@launch
            configureAudioRouting(enabled)
        }
    }

    fun setSpeakerMuted(muted: Boolean) {
        _isSpeakerMuted.value = muted
        rtcScope.launch {
            if (isDisposed.get()) return@launch
            remoteAudioTracks.values.forEach { track ->
                runCatching { track.setEnabled(!muted) }
            }
        }
    }

    fun setLowDataMode(enabled: Boolean) {
        _isLowDataMode.value = enabled
        rtcScope.launch {
            if (isDisposed.get()) return@launch
            val profile = bandwidthProfileFor(enabled)
            if (_isCameraEnabled.value && videoCapturer != null) {
                runCatching {
                    videoCapturer?.changeCaptureFormat(profile.width, profile.height, profile.fps)
                }
            }
            peers.values.forEach { applyBandwidthCapsToPeerInternal(it) }
        }
    }

    fun setMicEnabled(enabled: Boolean) {
        if (enabled && !hasAudioPermission()) {
            _rtcError.value = "Ruhusa ya maikrofoni haijatolewa."
            _isMicEnabled.value = false
            return
        }
        rtcScope.launch {
            if (isDisposed.get()) return@launch
            initializeFactoryInternal()
            val factory = peerConnectionFactory ?: return@launch

            if (enabled) {
                if (localAudioTrack == null) {
                    val constraints = MediaConstraints().apply {
                        mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
                        mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
                        mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
                        mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
                    }
                    val src = factory.createAudioSource(constraints)
                    audioSource = src
                    val track = factory.createAudioTrack("wanyambi_audio_$localUid", src)
                    track.setEnabled(true)
                    localAudioTrack = track
                    attachLocalAudioTrackToAllPeers(track)
                } else {
                    localAudioTrack?.setEnabled(true)
                }
                _isMicEnabled.value = true
            } else {
                localAudioTrack?.setEnabled(false)
                _isMicEnabled.value = false
            }
        }
    }

    fun setCameraEnabled(enabled: Boolean) {
        if (enabled && !hasCameraPermission()) {
            _rtcError.value = "Ruhusa ya kamera haijatolewa."
            _isCameraEnabled.value = false
            return
        }
        rtcScope.launch {
            if (isDisposed.get()) return@launch
            initializeFactoryInternal()
            val factory = peerConnectionFactory ?: return@launch
            val egl = rootEglBase ?: return@launch

            if (enabled) {
                startLocalCameraInternal(factory, egl, _isFrontCamera.value)
            } else {
                stopLocalCameraInternal()
            }
        }
    }

    fun switchCamera() {
        rtcScope.launch {
            if (isDisposed.get()) return@launch
            val capturer = videoCapturer ?: return@launch
            runCatching {
                capturer.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
                    override fun onCameraSwitchDone(isFrontCamera: Boolean) {
                        _isFrontCamera.value = isFrontCamera
                    }

                    override fun onCameraSwitchError(errorDescription: String?) {
                        _rtcError.value = "Imeshindwa kugeuza kamera."
                    }
                })
            }
        }
    }

    private fun startLocalCameraInternal(
        factory: PeerConnectionFactory,
        egl: EglBase,
        front: Boolean
    ) {
        val profile = bandwidthProfileFor(_isLowDataMode.value)
        if (_localVideoTrack.value != null && videoCapturer != null) {
            runCatching { videoCapturer?.startCapture(profile.width, profile.height, profile.fps) }
            _localVideoTrack.value?.setEnabled(true)
            _isCameraEnabled.value = true
            return
        }

        val capturer = createCameraCapturer(preferFront = front)
        if (capturer == null) {
            _rtcError.value = "Kamera ya kifaa haikupatikana."
            _isCameraEnabled.value = false
            return
        }

        runCatching {
            val helper = SurfaceTextureHelper.create("WanyambiCapture", egl.eglBaseContext)
            val src = factory.createVideoSource(capturer.isScreencast)
            capturer.initialize(helper, appContext, src.capturerObserver)
            capturer.startCapture(profile.width, profile.height, profile.fps)

            val track = factory.createVideoTrack("wanyambi_video_$localUid", src)
            track.setEnabled(true)

            videoCapturer = capturer
            surfaceTextureHelper = helper
            videoSource = src
            _localVideoTrack.value = track
            _isCameraEnabled.value = true
            attachLocalVideoTrackToAllPeers(track)
        }.onFailure { err ->
            Log.w(TAG, "Camera start failed: ${err.message}")
            runCatching { capturer.dispose() }
            _rtcError.value = "Kamera haikuweza kuwashwa: ${err.localizedMessage ?: "Jaribu tena"}"
            _isCameraEnabled.value = false
        }
    }

    private fun stopLocalCameraInternal() {
        _isCameraEnabled.value = false
        val oldTrack = _localVideoTrack.value
        _localVideoTrack.value = null
        peers.values.forEach { entry ->
            runCatching { entry.videoTransceiver?.sender?.setTrack(null, false) }
        }
        runCatching { oldTrack?.setEnabled(false) }
        runCatching { oldTrack?.dispose() }
        runCatching { videoCapturer?.stopCapture() }
        runCatching { videoCapturer?.dispose() }
        videoCapturer = null
        runCatching { videoSource?.dispose() }
        videoSource = null
        runCatching { surfaceTextureHelper?.dispose() }
        surfaceTextureHelper = null
    }

    private fun createCameraCapturer(preferFront: Boolean): CameraVideoCapturer? {
        val enumerators = listOf(Camera2Enumerator(appContext), Camera1Enumerator(false))
        for (enumerator in enumerators) {
            val devices = runCatching { enumerator.deviceNames }.getOrNull().orEmpty()
            for (name in devices) {
                if (enumerator.isFrontFacing(name) == preferFront) {
                    val c = runCatching { enumerator.createCapturer(name, null) }.getOrNull()
                    if (c != null) return c
                }
            }
            for (name in devices) {
                val c = runCatching { enumerator.createCapturer(name, null) }.getOrNull()
                if (c != null) return c
            }
        }
        return null
    }

    private fun attachLocalAudioTrackToAllPeers(track: AudioTrack) {
        peers.values.forEach { entry ->
            runCatching {
                val transceiver = entry.audioTransceiver
                if (transceiver != null) {
                    transceiver.direction = RtpTransceiver.RtpTransceiverDirection.SEND_RECV
                    transceiver.sender.setTrack(track, false)
                } else {
                    entry.pc.addTrack(track, listOf("wanyambi_stream_$localUid"))
                }
                applyBandwidthCapsToPeerInternal(entry)
            }
        }
    }

    private fun attachLocalVideoTrackToAllPeers(track: VideoTrack) {
        peers.values.forEach { entry ->
            runCatching {
                val transceiver = entry.videoTransceiver
                if (transceiver != null) {
                    transceiver.direction = RtpTransceiver.RtpTransceiverDirection.SEND_RECV
                    transceiver.sender.setTrack(track, false)
                } else {
                    entry.pc.addTrack(track, listOf("wanyambi_stream_$localUid"))
                }
                applyBandwidthCapsToPeerInternal(entry)
            }
        }
    }

    private fun applyBandwidthCapsToPeerInternal(entry: PeerEntry) {
        val profile = bandwidthProfileFor(_isLowDataMode.value)
        runCatching {
            val videoSender = entry.videoTransceiver?.sender
            if (videoSender != null) {
                val params = videoSender.parameters
                params.encodings.forEach { encoding ->
                    encoding.maxBitrateBps = profile.maxVideoBitrateBps
                    encoding.maxFramerate = profile.fps
                }
                videoSender.parameters = params
            }
        }
        runCatching {
            val audioSender = entry.audioTransceiver?.sender
            if (audioSender != null) {
                val params = audioSender.parameters
                params.encodings.forEach { encoding ->
                    encoding.maxBitrateBps = profile.maxAudioBitrateBps
                }
                audioSender.parameters = params
            }
        }
    }

    private fun pollActiveSpeakersInternal() {
        if (isDisposed.get()) return
        val now = System.currentTimeMillis()
        if (!_isMicEnabled.value) {
            speakerLastActiveMs.remove(localUid)
        }
        // Expire stale active speakers first
        speakerLastActiveMs.entries.removeIf { (_, lastMs) -> now - lastMs > 1_250L }

        if (peers.isEmpty()) {
            val next = if (_isMicEnabled.value) setOf(localUid) else emptySet()
            if (_activeSpeakerUids.value != next) {
                _activeSpeakerUids.value = next
            }
            return
        }

        peers.values.forEach { entry ->
            runCatching {
                entry.pc.getStats { report ->
                    val ts = System.currentTimeMillis()
                    var remoteSpoke = false
                    var localSpoke = false
                    report.statsMap.values.forEach { stats ->
                        val kind = (stats.members["kind"] ?: stats.members["mediaType"]) as? String
                        val level = (stats.members["audioLevel"] as? Number)?.toDouble() ?: 0.0
                        if (kind == "audio" && level > 0.018) {
                            when (stats.type) {
                                "inbound-rtp" -> remoteSpoke = true
                                "media-source" -> localSpoke = true
                            }
                        }
                    }
                    rtcScope.launch {
                        if (isDisposed.get()) return@launch
                        if (remoteSpoke) {
                            speakerLastActiveMs[entry.peerUid] = ts
                        }
                        if (localSpoke && _isMicEnabled.value) {
                            speakerLastActiveMs[localUid] = ts
                        }
                        speakerLastActiveMs.entries.removeIf { (_, lastMs) -> ts - lastMs > 1_250L }
                        val activeSet = speakerLastActiveMs.keys.toSet()
                        if (_activeSpeakerUids.value != activeSet) {
                            _activeSpeakerUids.value = activeSet
                        }
                    }
                }
            }
        }
    }

    fun syncAdmittedParticipants(remoteJoinedEpochs: Map<String, Long>) {
        if (isDisposed.get() || meetingId.isBlank() || localUid.isBlank()) return
        val cleanMap = remoteJoinedEpochs.filterKeys { it.isNotBlank() && it != localUid }
        rtcScope.launch {
            if (isDisposed.get()) return@launch
            initializeFactoryInternal()
            desiredRemoteUids = cleanMap.keys

            val removedUids = peers.keys.filter { it !in cleanMap.keys }
            for (uid in removedUids) {
                closePeerInternal(uid)
            }

            for ((uid, epoch) in cleanMap) {
                val existing = peers[uid]
                if (existing == null) {
                    createPeerConnectionInternal(uid, epoch)
                } else if (existing.peerJoinedEpochMs == 0L && epoch > 0L) {
                    existing.peerJoinedEpochMs = epoch
                } else if (epoch > 0L && existing.peerJoinedEpochMs > 0L && existing.peerJoinedEpochMs != epoch) {
                    closePeerInternal(uid)
                    createPeerConnectionInternal(uid, epoch)
                }
            }
        }
    }

    fun handleIncomingSignals(signals: List<MeetingRtcSignal>) {
        if (isDisposed.get() || signals.isEmpty()) return
        rtcScope.launch {
            if (isDisposed.get()) return@launch
            initializeFactoryInternal()

            val ordered = signals.sortedBy { it.timestampEpochMs }
            for (signal in ordered) {
                if (signal.meetingId != meetingId) continue
                if (signal.toUid != localUid || signal.fromUid.isBlank() || signal.fromUid == localUid) continue
                if (signal.fromUid !in desiredRemoteUids) continue

                val entry = peers[signal.fromUid] ?: createPeerConnectionInternal(signal.fromUid, 0L) ?: continue
                if (entry.peerJoinedEpochMs > 0L &&
                    signal.sessionEpochMs > 0L &&
                    signal.sessionEpochMs + 15_000L < entry.peerJoinedEpochMs
                ) {
                    continue
                }
                val dedupKey = "${signal.id}_${signal.timestampEpochMs}_${signal.sessionEpochMs}"
                if (!entry.seenSignals.add(dedupKey)) continue

                when (signal.type) {
                    "offer" -> handleOfferSignal(entry, signal)
                    "answer" -> handleAnswerSignal(entry, signal)
                    "candidate" -> handleCandidateSignal(entry, signal)
                }
            }
        }
    }

    private fun createPeerConnectionInternal(remoteUid: String, peerJoinedEpochMs: Long): PeerEntry? {
        val factory = peerConnectionFactory ?: return null
        val pairId = deterministicPairId(localUid, remoteUid)
        val isPolite = isPolitePeer(localUid, remoteUid)

        val rtcConfig = PeerConnection.RTCConfiguration(DEFAULT_ICE_SERVERS).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            iceCandidatePoolSize = 4
        }

        lateinit var entry: PeerEntry
        val observer = object : PeerConnection.Observer {
            override fun onSignalingChange(newState: PeerConnection.SignalingState?) {}

            override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {
                rtcScope.launch {
                    if (isDisposed.get()) return@launch
                    val status = when (newState) {
                        PeerConnection.IceConnectionState.CONNECTED,
                        PeerConnection.IceConnectionState.COMPLETED -> PeerRtcStatus.CONNECTED
                        PeerConnection.IceConnectionState.FAILED,
                        PeerConnection.IceConnectionState.CLOSED -> PeerRtcStatus.FAILED
                        else -> PeerRtcStatus.CONNECTING
                    }
                    _peerStatuses.value = _peerStatuses.value + (remoteUid to status)
                    if (newState == PeerConnection.IceConnectionState.FAILED && shouldInitiateOffer(localUid, remoteUid)) {
                        runCatching { entry.pc.restartIce() }
                        sendOfferInternal(entry)
                    }
                }
            }

            override fun onIceConnectionReceivingChange(receiving: Boolean) {}
            override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState?) {}

            override fun onIceCandidate(candidate: IceCandidate?) {
                if (candidate == null || isDisposed.get()) return
                val seq = iceSeqCounter.incrementAndGet()
                onSendSignal(
                    MeetingRtcSignal(
                        meetingId = meetingId,
                        pairId = pairId,
                        type = "candidate",
                        fromUid = localUid,
                        toUid = remoteUid,
                        candidate = candidate.sdp,
                        sdpMid = candidate.sdpMid ?: "",
                        sdpMLineIndex = candidate.sdpMLineIndex,
                        sessionEpochMs = sessionEpochMs,
                        seq = seq
                    )
                )
            }

            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
            override fun onAddStream(stream: MediaStream?) {}
            override fun onRemoveStream(stream: MediaStream?) {}
            override fun onDataChannel(dataChannel: DataChannel?) {}

            override fun onRenegotiationNeeded() {
                rtcScope.launch {
                    if (isDisposed.get()) return@launch
                    if (shouldInitiateOffer(localUid, remoteUid) || entry.remoteDescriptionSet) {
                        sendOfferInternal(entry)
                    }
                }
            }

            override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {}

            override fun onTrack(transceiver: RtpTransceiver?) {
                val track = transceiver?.receiver?.track() ?: return
                rtcScope.launch {
                    if (isDisposed.get()) return@launch
                    when (track) {
                        is VideoTrack -> {
                            track.setEnabled(true)
                            _remoteVideoTracks.value = _remoteVideoTracks.value + (remoteUid to track)
                        }
                        is AudioTrack -> {
                            track.setEnabled(!_isSpeakerMuted.value)
                            runCatching { track.setVolume(1.5) }
                            remoteAudioTracks[remoteUid] = track
                        }
                    }
                }
            }

            override fun onRemoveTrack(receiver: RtpReceiver?) {
                val track = receiver?.track() ?: return
                rtcScope.launch {
                    if (track is VideoTrack && _remoteVideoTracks.value[remoteUid] === track) {
                        _remoteVideoTracks.value = _remoteVideoTracks.value - remoteUid
                    }
                }
            }
        }

        val pc = factory.createPeerConnection(rtcConfig, observer) ?: return null

        val audioTransceiver = runCatching {
            pc.addTransceiver(
                MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO,
                RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.SEND_RECV)
            ).also { trans ->
                localAudioTrack?.let { trans.sender.setTrack(it, false) }
            }
        }.getOrNull()

        val videoTransceiver = runCatching {
            pc.addTransceiver(
                MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO,
                RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.SEND_RECV)
            ).also { trans ->
                _localVideoTrack.value?.let { trans.sender.setTrack(it, false) }
            }
        }.getOrNull()

        entry = PeerEntry(
            peerUid = remoteUid,
            peerJoinedEpochMs = peerJoinedEpochMs,
            pairId = pairId,
            isPolite = isPolite,
            pc = pc,
            audioTransceiver = audioTransceiver,
            videoTransceiver = videoTransceiver
        )
        peers[remoteUid] = entry
        applyBandwidthCapsToPeerInternal(entry)
        _peerStatuses.value = _peerStatuses.value + (remoteUid to PeerRtcStatus.CONNECTING)

        if (shouldInitiateOffer(localUid, remoteUid)) {
            sendOfferInternal(entry)
        }
        return entry
    }

    private fun sendOfferInternal(entry: PeerEntry) {
        if (isDisposed.get() || entry.makingOffer) return
        entry.makingOffer = true
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
        }
        entry.pc.createOffer(object : SdpObserver {
            override fun onCreateSuccess(desc: SessionDescription?) {
                rtcScope.launch {
                    if (isDisposed.get() || desc == null) {
                        entry.makingOffer = false
                        return@launch
                    }
                    if (entry.pc.signalingState() != PeerConnection.SignalingState.STABLE) {
                        entry.makingOffer = false
                        return@launch
                    }
                    entry.pc.setLocalDescription(object : SimpleSdpObserver() {
                        override fun onSetSuccess() {
                            rtcScope.launch {
                                entry.makingOffer = false
                                onSendSignal(
                                    MeetingRtcSignal(
                                        meetingId = meetingId,
                                        pairId = entry.pairId,
                                        type = "offer",
                                        fromUid = localUid,
                                        toUid = entry.peerUid,
                                        sdp = desc.description,
                                        sessionEpochMs = sessionEpochMs
                                    )
                                )
                            }
                        }

                        override fun onSetFailure(error: String?) {
                            rtcScope.launch { entry.makingOffer = false }
                        }
                    }, desc)
                }
            }

            override fun onCreateFailure(error: String?) {
                rtcScope.launch { entry.makingOffer = false }
            }

            override fun onSetSuccess() {}
            override fun onSetFailure(error: String?) {}
        }, constraints)
    }

    private fun handleOfferSignal(entry: PeerEntry, signal: MeetingRtcSignal) {
        if (signal.sdp.isBlank() || signal.timestampEpochMs < entry.lastRemoteOfferTs) return
        entry.lastRemoteOfferTs = signal.timestampEpochMs

        val offerCollision = entry.makingOffer || entry.pc.signalingState() != PeerConnection.SignalingState.STABLE
        entry.ignoreOffer = !entry.isPolite && offerCollision
        if (entry.ignoreOffer) return

        val remoteOffer = SessionDescription(SessionDescription.Type.OFFER, signal.sdp)
        val applyRemoteAndAnswer = {
            entry.pc.setRemoteDescription(object : SimpleSdpObserver() {
                override fun onSetSuccess() {
                    rtcScope.launch {
                        entry.remoteDescriptionSet = true
                        flushPendingIce(entry)
                        createAndSendAnswerInternal(entry)
                    }
                }
            }, remoteOffer)
        }

        if (offerCollision) {
            entry.pc.setLocalDescription(object : SimpleSdpObserver() {
                override fun onSetSuccess() {
                    rtcScope.launch {
                        entry.makingOffer = false
                        applyRemoteAndAnswer()
                    }
                }

                override fun onSetFailure(error: String?) {
                    rtcScope.launch {
                        entry.makingOffer = false
                    }
                }
            }, SessionDescription(SessionDescription.Type.ROLLBACK, ""))
        } else {
            applyRemoteAndAnswer()
        }
    }

    private fun createAndSendAnswerInternal(entry: PeerEntry) {
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
        }
        entry.pc.createAnswer(object : SdpObserver {
            override fun onCreateSuccess(desc: SessionDescription?) {
                rtcScope.launch {
                    if (isDisposed.get() || desc == null) return@launch
                    entry.pc.setLocalDescription(object : SimpleSdpObserver() {
                        override fun onSetSuccess() {
                            onSendSignal(
                                MeetingRtcSignal(
                                    meetingId = meetingId,
                                    pairId = entry.pairId,
                                    type = "answer",
                                    fromUid = localUid,
                                    toUid = entry.peerUid,
                                    sdp = desc.description,
                                    sessionEpochMs = sessionEpochMs
                                )
                            )
                        }
                    }, desc)
                }
            }

            override fun onCreateFailure(error: String?) {}
            override fun onSetSuccess() {}
            override fun onSetFailure(error: String?) {}
        }, constraints)
    }

    private fun handleAnswerSignal(entry: PeerEntry, signal: MeetingRtcSignal) {
        if (signal.sdp.isBlank() || signal.timestampEpochMs < entry.lastRemoteAnswerTs) return
        if (entry.pc.signalingState() != PeerConnection.SignalingState.HAVE_LOCAL_OFFER) return
        entry.lastRemoteAnswerTs = signal.timestampEpochMs

        val remoteAnswer = SessionDescription(SessionDescription.Type.ANSWER, signal.sdp)
        entry.pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                rtcScope.launch {
                    entry.remoteDescriptionSet = true
                    flushPendingIce(entry)
                }
            }
        }, remoteAnswer)
    }

    private fun handleCandidateSignal(entry: PeerEntry, signal: MeetingRtcSignal) {
        if (signal.candidate.isBlank()) return
        val candidate = IceCandidate(signal.sdpMid, signal.sdpMLineIndex, signal.candidate)
        if (entry.remoteDescriptionSet) {
            runCatching { entry.pc.addIceCandidate(candidate) }
        } else {
            entry.pendingIce.add(candidate)
        }
    }

    private fun flushPendingIce(entry: PeerEntry) {
        if (entry.pendingIce.isEmpty()) return
        val copy = entry.pendingIce.toList()
        entry.pendingIce.clear()
        copy.forEach { ice ->
            runCatching { entry.pc.addIceCandidate(ice) }
        }
    }

    private fun closePeerInternal(remoteUid: String) {
        val entry = peers.remove(remoteUid)
        if (entry != null) {
            runCatching { entry.pc.close() }
            runCatching { entry.pc.dispose() }
        }
        remoteAudioTracks.remove(remoteUid)
        speakerLastActiveMs.remove(remoteUid)
        _activeSpeakerUids.value = speakerLastActiveMs.keys.toSet()
        _remoteVideoTracks.value = _remoteVideoTracks.value - remoteUid
        _peerStatuses.value = _peerStatuses.value - remoteUid
    }

    fun dispose() {
        if (!isDisposed.compareAndSet(false, true)) return
        statsMonitorJob?.cancel()
        rtcScope.cancel()
        runCatching {
            rtcExecutor.execute {
                peers.keys.toList().forEach { uid -> closePeerInternal(uid) }
                stopLocalCameraInternal()
                runCatching { localAudioTrack?.setEnabled(false) }
                runCatching { localAudioTrack?.dispose() }
                localAudioTrack = null
                runCatching { audioSource?.dispose() }
                audioSource = null
                runCatching { peerConnectionFactory?.dispose() }
                peerConnectionFactory = null
                runCatching { rootEglBase?.release() }
                rootEglBase = null
                _eglBaseContextFlow.value = null

                val am = audioManager
                if (am != null && savedAudioState) {
                    runCatching {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            am.clearCommunicationDevice()
                        } else {
                            @Suppress("DEPRECATION")
                            am.isSpeakerphoneOn = previousSpeakerphoneOn
                        }
                        am.mode = previousAudioMode
                    }
                }
                rtcExecutor.shutdown()
            }
        }
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription?) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(error: String?) {}
        override fun onSetFailure(error: String?) {}
    }
}
