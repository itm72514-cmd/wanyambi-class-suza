package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.ClassMeeting
import com.example.data.model.MeetingParticipant
import com.example.data.model.MeetingParticipantStatus
import com.example.data.model.MeetingVideoFrame
import com.example.data.model.UserRole
import com.example.data.repository.MediaStorageManager
import com.example.data.service.MeetingMediaEngine
import com.example.data.service.MeetingSpeechTranscriber
import com.example.ui.ClassroomViewModel
import com.example.ui.theme.*
import java.util.concurrent.Executors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InAppLiveMeetingRoomDialog(
    meeting: ClassMeeting,
    viewModel: ClassroomViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val currentUser by viewModel.currentUser.collectAsState()
    val meetings by viewModel.meetings.collectAsState()
    val allTranscripts by viewModel.transcripts.collectAsState()
    val participants by viewModel.meetingParticipants.collectAsState()
    val audioChunks by viewModel.meetingAudioChunks.collectAsState()
    val videoFrames by viewModel.meetingVideoFrames.collectAsState()
    val selfParticipant by viewModel.currentMeetingParticipant.collectAsState()

    val liveMeeting = remember(meetings, meeting) {
        meetings.find { it.id == meeting.id } ?: meeting
    }
    val roomEntries = remember(allTranscripts, liveMeeting.id) {
        allTranscripts
            .filter { it.meetingId == liveMeeting.id }
            .sortedBy { it.timestampEpochMs }
    }

    val isStaff = currentUser?.role?.isAdmin == true || currentUser?.role == UserRole.CR
    val currentUid = currentUser?.id?.takeIf { it.isNotBlank() } ?: "local_test_user"
    val userName = currentUser?.name?.ifBlank { "Mwanafunzi" } ?: "Mwanafunzi"

    val myStatus = if (isStaff) {
        MeetingParticipantStatus.ADMITTED
    } else {
        selfParticipant?.status ?: if (liveMeeting.requireHostApproval) {
            MeetingParticipantStatus.WAITING
        } else {
            MeetingParticipantStatus.ADMITTED
        }
    }
    val isAdmitted = isStaff || myStatus == MeetingParticipantStatus.ADMITTED
    val isMicAllowed = isStaff || (selfParticipant?.isMicAllowed != false)
    val isCameraAllowed = isStaff || (selfParticipant?.isCameraAllowed != false)

    var isMicActive by remember { mutableStateOf(false) }
    var isCameraActive by remember { mutableStateOf(false) }
    var useFrontCamera by remember { mutableStateOf(true) }
    var showCaptions by remember { mutableStateOf(false) }
    var isHandRaised by remember { mutableStateOf(false) }
    var speechLanguage by remember { mutableStateOf("sw-TZ") }
    var messageInput by remember { mutableStateOf("") }
    var showParticipantsSheet by remember { mutableStateOf(false) }
    var selectedSpotlightUid by remember { mutableStateOf<String?>(null) }

    val mediaEngine = remember(context) { MeetingMediaEngine(context) }
    val isCapturingAudio by mediaEngine.isCapturingAudio.collectAsState()
    val micRmsLevel by mediaEngine.micRmsLevel.collectAsState()
    val isSpeakerMuted by mediaEngine.isSpeakerMuted.collectAsState()
    val audioEngineError by mediaEngine.audioEngineError.collectAsState()

    val transcriber = remember(context) { MeetingSpeechTranscriber(context) }
    val isListeningStt by transcriber.isListening.collectAsState()
    val partialTranscript by transcriber.partialTranscript.collectAsState()
    val confirmedTranscript by transcriber.confirmedTranscript.collectAsState()
    val speechStatus by transcriber.statusMessage.collectAsState()
    val speechError by transcriber.errorMessage.collectAsState()

    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    var activePreviewView by remember { mutableStateOf<PreviewView?>(null) }
    var boundPreviewUseCase by remember { mutableStateOf<Preview?>(null) }

    val listState = rememberLazyListState()

    val latestCaptionText by remember(confirmedTranscript, partialTranscript) {
        derivedStateOf {
            listOf(confirmedTranscript.trim(), partialTranscript.trim())
                .filter { it.isNotBlank() }
                .joinToString(" ")
                .takeLast(180)
        }
    }

    // Mirror Compose state into thread-safe refs for Dispatchers.IO AudioRecord callback
    val captionsEnabledRef = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    val latestCaptionRef = remember { java.util.concurrent.atomic.AtomicReference("") }
    LaunchedEffect(showCaptions, latestCaptionText) {
        captionsEnabledRef.set(showCaptions)
        latestCaptionRef.set(latestCaptionText)
    }

    fun startMicTransmission() {
        if (!isAdmitted) return
        if (!isMicAllowed) {
            Toast.makeText(context, "Msimamizi amefunga maikrofoni yako kwa sasa.", Toast.LENGTH_SHORT).show()
            return
        }
        isMicActive = true
        mediaEngine.startAudioCapture { audioBase64, rms, seq ->
            viewModel.publishMeetingAudioChunk(
                meetingId = liveMeeting.id,
                audioBase64 = audioBase64,
                rmsLevel = rms,
                seq = seq,
                captionText = if (captionsEnabledRef.get()) latestCaptionRef.get() else ""
            )
        }
        viewModel.updateSelfMediaState(
            meetingId = liveMeeting.id,
            isMicOn = true,
            isSpeaking = true
        )
        if (showCaptions) {
            transcriber.startListening(speechLanguage)
        }
    }

    fun stopMicTransmission() {
        isMicActive = false
        mediaEngine.stopAudioCapture()
        transcriber.stopListening()
        viewModel.updateSelfMediaState(
            meetingId = liveMeeting.id,
            isMicOn = false,
            isSpeaking = false
        )
    }

    fun startCameraStream() {
        if (!isAdmitted) return
        if (!isCameraAllowed) {
            Toast.makeText(context, "Msimamizi amezuia kamera yako kwa sasa.", Toast.LENGTH_SHORT).show()
            return
        }
        isCameraActive = true
        viewModel.updateSelfMediaState(meetingId = liveMeeting.id, isCameraOn = true)
    }

    fun stopCameraStream() {
        isCameraActive = false
        viewModel.updateSelfMediaState(meetingId = liveMeeting.id, isCameraOn = false)
        viewModel.publishMeetingVideoFrame(
            meetingId = liveMeeting.id,
            frameBase64 = "",
            isCameraOn = false,
            seq = System.currentTimeMillis()
        )
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startMicTransmission()
        } else {
            isMicActive = false
            Toast.makeText(
                context,
                "Ruhusa ya maikrofoni (RECORD_AUDIO) inahitajika ili kuongea mkutanoni.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startCameraStream()
        } else {
            isCameraActive = false
            Toast.makeText(
                context,
                "Ruhusa ya kamera (CAMERA) inahitajika ili kuwasha video.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    // Observe room & join lobby/room immediately
    LaunchedEffect(liveMeeting.id) {
        if (liveMeeting.id.isNotBlank()) {
            viewModel.startObservingMeetingRoom(liveMeeting.id)
            viewModel.joinMeetingRoom(liveMeeting)
        }
    }

    // Start AudioTrack playback whenever admitted (completely independent of Captions ON/OFF)
    LaunchedEffect(isAdmitted) {
        if (isAdmitted) {
            mediaEngine.startAudioPlayback()
        } else {
            stopMicTransmission()
            stopCameraStream()
            mediaEngine.stopAudioPlayback()
        }
    }

    // Play incoming remote voice chunks immediately
    LaunchedEffect(audioChunks, isAdmitted, isSpeakerMuted) {
        if (isAdmitted) {
            mediaEngine.enqueueRemoteAudioChunks(audioChunks, currentUid)
        }
    }

    // Enforce Host remote mute / camera block immediately
    LaunchedEffect(isMicAllowed, isCameraAllowed) {
        if (!isMicAllowed && (isMicActive || isCapturingAudio)) {
            stopMicTransmission()
            Toast.makeText(context, "Msimamizi amezima maikrofoni yako.", Toast.LENGTH_SHORT).show()
        }
        if (!isCameraAllowed && isCameraActive) {
            stopCameraStream()
            Toast.makeText(context, "Msimamizi amezima kamera yako.", Toast.LENGTH_SHORT).show()
        }
    }

    // Push live speech captions to participant record whenever caption text changes while CC is ON
    LaunchedEffect(latestCaptionText, showCaptions, isAdmitted) {
        if (isAdmitted && showCaptions && latestCaptionText.isNotBlank()) {
            viewModel.updateSelfMediaState(
                meetingId = liveMeeting.id,
                liveCaption = latestCaptionText
            )
        } else if (!showCaptions && isAdmitted) {
            transcriber.stopListening()
        }
    }

    // Keep CameraX Preview surface synced safely when PreviewView switches between Full Stage and PiP
    LaunchedEffect(boundPreviewUseCase, activePreviewView, isCameraActive, isAdmitted) {
        runCatching {
            boundPreviewUseCase?.surfaceProvider = if (isCameraActive && isAdmitted) {
                activePreviewView?.surfaceProvider
            } else {
                null
            }
        }
    }

    // Bind / Unbind CameraX when local camera is active & admitted
    DisposableEffect(isCameraActive, useFrontCamera, isAdmitted, lifecycleOwner) {
        var boundProvider: ProcessCameraProvider? = null
        var isDisposed = false
        if (isCameraActive && isAdmitted && mediaEngine.hasCameraPermission()) {
            val providerFutureResult = runCatching { ProcessCameraProvider.getInstance(context) }
            val providerFuture = providerFutureResult.getOrNull()
            if (providerFuture == null) {
                isCameraActive = false
                Toast.makeText(
                    context,
                    "Kamera ya kifaa haikupatikana kwa sasa.",
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                val mainExecutor = ContextCompat.getMainExecutor(context)
                val listener = Runnable {
                    if (isDisposed || !isCameraActive || !isAdmitted) return@Runnable
                    runCatching {
                        val provider = providerFuture.get()
                        if (isDisposed || !isCameraActive || !isAdmitted) return@Runnable
                        boundProvider = provider
                        val selector = if (useFrontCamera) {
                            CameraSelector.DEFAULT_FRONT_CAMERA
                        } else {
                            CameraSelector.DEFAULT_BACK_CAMERA
                        }
                        val preview = Preview.Builder().build().also {
                            it.surfaceProvider = activePreviewView?.surfaceProvider
                        }
                        boundPreviewUseCase = preview
                        var lastFrameSentMs = 0L
                        var frameSeq = 0L
                        val analysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                            .also { analyzer ->
                                analyzer.setAnalyzer(cameraExecutor) { imageProxy ->
                                    try {
                                        if (!isDisposed && isCameraActive && isAdmitted) {
                                            val now = System.currentTimeMillis()
                                            if (now - lastFrameSentMs >= 700L) {
                                                lastFrameSentMs = now
                                                val b64 = mediaEngine.encodeImageProxyToJpegBase64(
                                                    imageProxy = imageProxy,
                                                    isFrontCamera = useFrontCamera
                                                )
                                                if (!b64.isNullOrBlank()) {
                                                    frameSeq += 1L
                                                    viewModel.publishMeetingVideoFrame(
                                                        meetingId = liveMeeting.id,
                                                        frameBase64 = b64,
                                                        isCameraOn = true,
                                                        seq = frameSeq
                                                    )
                                                }
                                            }
                                        }
                                    } catch (_: Throwable) {
                                        // Guard analyzer executor from vendor camera frame issues
                                    } finally {
                                        runCatching { imageProxy.close() }
                                    }
                                }
                            }

                        provider.unbindAll()
                        provider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
                    }.onFailure { err ->
                        isCameraActive = false
                        Toast.makeText(
                            context,
                            "Kamera haikuweza kuwashwa: ${err.localizedMessage ?: "Jaribu tena"}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
                runCatching { providerFuture.addListener(listener, mainExecutor) }
                    .onFailure {
                        isCameraActive = false
                    }
            }
        }

        onDispose {
            isDisposed = true
            runCatching { boundPreviewUseCase?.surfaceProvider = null }
            boundPreviewUseCase = null
            runCatching { boundProvider?.unbindAll() }
        }
    }

    // Full teardown on dialog close
    DisposableEffect(liveMeeting.id) {
        onDispose {
            mediaEngine.stopAll()
            transcriber.stopListening()
            transcriber.destroy()
            runCatching { cameraExecutor.shutdownNow() }
            viewModel.leaveMeetingRoom(liveMeeting.id)
            viewModel.stopObservingMeetingRoom()
        }
    }

    LaunchedEffect(roomEntries.size) {
        if (roomEntries.isNotEmpty()) {
            listState.animateScrollToItem(roomEntries.size - 1)
        }
    }

    val waitingParticipants = remember(participants, liveMeeting.id) {
        participants.filter { it.meetingId == liveMeeting.id && it.status == MeetingParticipantStatus.WAITING }
    }
    val admittedParticipants = remember(participants, liveMeeting.id) {
        participants.filter { it.meetingId == liveMeeting.id && it.status == MeetingParticipantStatus.ADMITTED }
    }

    val remoteActiveFrames = remember(videoFrames, currentUid) {
        videoFrames.filter { it.senderId != currentUid && it.isCameraOn && it.frameBase64.isNotBlank() }
    }

    val primaryRemoteFrame: MeetingVideoFrame? = remember(remoteActiveFrames, selectedSpotlightUid) {
        if (selectedSpotlightUid != null && selectedSpotlightUid != currentUid) {
            remoteActiveFrames.find { it.senderId == selectedSpotlightUid } ?: remoteActiveFrames.firstOrNull()
        } else {
            remoteActiveFrames.maxByOrNull { it.timestampEpochMs }
        }
    }

    val decodedPrimaryRemoteBitmap: Bitmap? = remember(primaryRemoteFrame?.frameBase64, primaryRemoteFrame?.seq) {
        primaryRemoteFrame?.frameBase64?.let { mediaEngine.decodeFrameBase64(it) }
    }

    // Latest active spoken caption across remote & local participants (shown ONLY when showCaptions == true)
    val latestChunkSpeaker = remember(audioChunks) {
        audioChunks.lastOrNull { it.captionText.isNotBlank() }
    }
    val remoteCaptionParticipant = remember(admittedParticipants, currentUid) {
        admittedParticipants.lastOrNull { it.userId != currentUid && it.liveCaption.isNotBlank() }
    }

    val activeStageCaptionSpeaker = when {
        latestCaptionText.isNotBlank() -> userName
        latestChunkSpeaker != null -> latestChunkSpeaker.senderName
        remoteCaptionParticipant != null -> remoteCaptionParticipant.name
        else -> null
    }
    val activeStageCaptionText = when {
        latestCaptionText.isNotBlank() -> latestCaptionText
        latestChunkSpeaker != null -> latestChunkSpeaker.captionText
        remoteCaptionParticipant != null -> remoteCaptionParticipant.liveCaption
        else -> speechError ?: speechStatus
    }

    val hasExternalHttpsLink = !liveMeeting.platform.contains("Classroom Live", ignoreCase = true) &&
        liveMeeting.meetLink.startsWith("https://", ignoreCase = true)

    Dialog(
        onDismissRequest = {
            mediaEngine.stopAll()
            transcriber.stopListening()
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            topBar = {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(if (liveMeeting.isLive) RoseAccent else EmeraldAccent)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                Text(
                                    text = liveMeeting.title,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (liveMeeting.isLive) {
                                        "LIVE • ${admittedParticipants.size.coerceAtLeast(1)} Chumbani"
                                    } else {
                                        "${liveMeeting.dateDisplay} ${liveMeeting.timeDisplay} • ${liveMeeting.hostName}"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (liveMeeting.isLive) RoseAccent else TextSecondaryDark,
                                        fontWeight = if (liveMeeting.isLive) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = {
                                mediaEngine.stopAll()
                                transcriber.stopListening()
                                onDismiss()
                            },
                            modifier = Modifier.testTag("live_room_close_btn")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Toka kwenye Chumba")
                        }
                    },
                    actions = {
                        if (isStaff && waitingParticipants.isNotEmpty()) {
                            FilledTonalButton(
                                onClick = { viewModel.admitAllParticipants(liveMeeting.id) },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = AmberContainer,
                                    contentColor = AmberGold
                                ),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .padding(end = 4.dp)
                                    .heightIn(min = 40.dp)
                                    .testTag("live_room_admit_all_btn")
                            ) {
                                Icon(Icons.Default.GroupAdd, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Ruhusu (${waitingParticipants.size})", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        if (isStaff) {
                            FilledTonalButton(
                                onClick = {
                                    viewModel.toggleMeetingLive(liveMeeting.id, !liveMeeting.isLive)
                                },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = if (liveMeeting.isLive) RoseContainer else EmeraldContainer,
                                    contentColor = if (liveMeeting.isLive) RoseAccent else EmeraldAccent
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .padding(end = 6.dp)
                                    .heightIn(min = 40.dp)
                                    .testTag("live_room_toggle_live_btn")
                            ) {
                                Icon(
                                    imageVector = if (liveMeeting.isLive) Icons.Default.StopCircle else Icons.Default.Sensors,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (liveMeeting.isLive) "Zima" else "Washa",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = SurfaceLight)
                )
            }
        ) { innerPadding ->
            if (!isStaff && myStatus == MeetingParticipantStatus.WAITING) {
                MeetingLobbyWaitingView(
                    meeting = liveMeeting,
                    userName = userName,
                    onLeave = {
                        mediaEngine.stopAll()
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .background(BackgroundLight)
                )
                return@Scaffold
            }

            if (!isStaff && myStatus == MeetingParticipantStatus.DENIED) {
                MeetingAccessDeniedView(
                    meeting = liveMeeting,
                    onLeave = {
                        mediaEngine.stopAll()
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .background(BackgroundLight)
                )
                return@Scaffold
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .background(BackgroundLight)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Google Meet-style Video & Audio Stage with optional bottom Captions Overlay
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(236.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Brush.verticalGradient(listOf(AcademicNavyDark, AcademicNavy)))
                        .border(
                            width = 1.5.dp,
                            color = if (isCapturingAudio || isCameraActive) EmeraldAccent else IndigoPrimary.copy(alpha = 0.4f),
                            shape = RoundedCornerShape(18.dp)
                        )
                ) {
                    val showRemoteFull = decodedPrimaryRemoteBitmap != null &&
                        (selectedSpotlightUid != currentUid || !isCameraActive)

                    when {
                        showRemoteFull && decodedPrimaryRemoteBitmap != null -> {
                            Image(
                                bitmap = decodedPrimaryRemoteBitmap.asImageBitmap(),
                                contentDescription = "Video ya ${primaryRemoteFrame?.senderName ?: "Mshiriki"}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        isCameraActive -> {
                            key("full_cam_preview") {
                                AndroidView(
                                    factory = { ctx ->
                                        PreviewView(ctx).apply {
                                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                                            scaleType = PreviewView.ScaleType.FILL_CENTER
                                        }
                                    },
                                    update = { view ->
                                        if (activePreviewView !== view) {
                                            activePreviewView = view
                                        }
                                    },
                                    onRelease = { view ->
                                        if (activePreviewView === view) {
                                            boundPreviewUseCase?.surfaceProvider = null
                                            activePreviewView = null
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                        else -> {
                            val activeSpeakerName = audioChunks.lastOrNull()?.senderName
                                ?: admittedParticipants.firstOrNull { it.isMicOn || it.isSpeaking }?.name
                                ?: liveMeeting.hostName
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isCapturingAudio) EmeraldAccent.copy(alpha = 0.25f)
                                            else IndigoPrimary.copy(alpha = 0.28f)
                                        )
                                        .border(
                                            width = 2.5.dp,
                                            color = if (isCapturingAudio) EmeraldAccent else Color.White.copy(alpha = 0.45f),
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = activeSpeakerName.take(2).uppercase(),
                                        color = Color.White,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 24.sp
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = if (isCapturingAudio) "$userName anaongea sasa" else activeSpeakerName,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = audioEngineError ?: when {
                                        isCapturingAudio -> "Sauti yako inasikika moja kwa moja chumbani"
                                        isSpeakerMuted -> "Spika imezimwa • Washa spika kusikiliza sauti"
                                        else -> "Washa Kamera au Maikrofoni kushiriki moja kwa moja"
                                    },
                                    color = if (audioEngineError != null) AmberGold else Color(0xFFCBD5E1),
                                    fontSize = 11.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    // Picture-in-Picture Local Camera Mini Tile when viewing remote speaker video
                    if (showRemoteFull && isCameraActive) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                                .size(width = 88.dp, height = 118.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .border(2.dp, EmeraldAccent, RoundedCornerShape(12.dp))
                                .clickable { selectedSpotlightUid = currentUid }
                        ) {
                            key("pip_cam_preview") {
                                AndroidView(
                                    factory = { ctx ->
                                        PreviewView(ctx).apply {
                                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                                            scaleType = PreviewView.ScaleType.FILL_CENTER
                                        }
                                    },
                                    update = { view ->
                                        if (activePreviewView !== view) {
                                            activePreviewView = view
                                        }
                                    },
                                    onRelease = { view ->
                                        if (activePreviewView === view) {
                                            boundPreviewUseCase?.surfaceProvider = null
                                            activePreviewView = null
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }

                    // Top Stage Status Pills (Live Audio / Camera Flip / Hand Raised)
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(20.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isCapturingAudio) Icons.Default.GraphicEq else Icons.Default.HeadsetMic,
                                    contentDescription = null,
                                    tint = if (isCapturingAudio) EmeraldAccent else Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = if (isCapturingAudio) "Sauti Hai" else "${admittedParticipants.size.coerceAtLeast(1)} Chumbani",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (isHandRaised) {
                                Surface(color = AmberGold, shape = RoundedCornerShape(20.dp)) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.PanTool, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Mkono Juu", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                }
                            }

                            if (isCameraActive) {
                                IconButton(
                                    onClick = { useFrontCamera = !useFrontCamera },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.58f))
                                        .testTag("live_room_flip_camera_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Cameraswitch,
                                        contentDescription = "Geuza Kamera",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Independent Bottom Captions Overlay (`chini maandishi`) ONLY when showCaptions == true
                    if (showCaptions) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.78f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                .testTag("live_room_captions_overlay")
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = activeStageCaptionSpeaker?.let { "$it (Manukuu)" } ?: "Manukuu Hai (CC)",
                                        color = EmeraldAccent,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        FilterChip(
                                            selected = speechLanguage == "sw-TZ",
                                            onClick = {
                                                speechLanguage = "sw-TZ"
                                                if (isListeningStt || isMicActive) {
                                                    transcriber.stopListening()
                                                    transcriber.startListening("sw-TZ")
                                                }
                                            },
                                            label = { Text("SW", fontSize = 9.sp, fontWeight = FontWeight.Bold) },
                                            modifier = Modifier.height(24.dp)
                                        )
                                        FilterChip(
                                            selected = speechLanguage == "en-US",
                                            onClick = {
                                                speechLanguage = "en-US"
                                                if (isListeningStt || isMicActive) {
                                                    transcriber.stopListening()
                                                    transcriber.startListening("en-US")
                                                }
                                            },
                                            label = { Text("EN", fontSize = 9.sp, fontWeight = FontWeight.Bold) },
                                            modifier = Modifier.height(24.dp)
                                        )
                                        if (confirmedTranscript.isNotBlank()) {
                                            TextButton(
                                                onClick = {
                                                    val clean = confirmedTranscript.trim()
                                                    if (clean.isNotBlank()) {
                                                        viewModel.saveMeetingTranscript(
                                                            meetingId = liveMeeting.id,
                                                            meetingTitle = liveMeeting.title,
                                                            courseCode = liveMeeting.courseCode ?: "Darasa",
                                                            text = "$userName (Manukuu): $clean",
                                                            isSummary = false,
                                                            language = if (speechLanguage.startsWith("sw")) "sw" else "en"
                                                        )
                                                        transcriber.clearTranscript()
                                                    }
                                                },
                                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                                modifier = Modifier.height(24.dp)
                                            ) {
                                                Text("Hifadhi", fontSize = 9.sp, color = EmeraldAccent, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                                Text(
                                    text = activeStageCaptionText,
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    } else if (isCapturingAudio) {
                        // Subtle RMS level bar at stage bottom when Mic is live without captions
                        LinearProgressIndicator(
                            progress = { micRmsLevel.coerceIn(0.06f, 1f) },
                            color = EmeraldAccent,
                            trackColor = Color.White.copy(alpha = 0.18f),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(4.dp)
                        )
                    }
                }

                // Active Participants Strip (Google Meet Filmstrip)
                if (admittedParticipants.isNotEmpty()) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(admittedParticipants, key = { it.userId }) { member ->
                            val memberFrame = videoFrames.find { it.senderId == member.userId && it.isCameraOn && it.frameBase64.isNotBlank() }
                            ParticipantMiniChip(
                                participant = member,
                                isSelf = member.userId == currentUid,
                                hasVideo = memberFrame != null,
                                isSelected = selectedSpotlightUid == member.userId,
                                onClick = { selectedSpotlightUid = member.userId }
                            )
                        }
                    }
                }

                // Primary Google Meet-style Media Controls Row (48.dp+ touch targets)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 1. Live Voice Mic Toggle
                    FilledTonalButton(
                        onClick = {
                            if (isMicActive || isCapturingAudio) {
                                stopMicTransmission()
                            } else if (mediaEngine.hasAudioPermission()) {
                                startMicTransmission()
                            } else {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        enabled = isMicAllowed,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (isMicActive || isCapturingAudio) EmeraldContainer else SurfaceLight,
                            contentColor = if (isMicActive || isCapturingAudio) EmeraldAccent else IndigoPrimary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("live_room_mic_btn")
                    ) {
                        Icon(
                            imageVector = if (isMicActive || isCapturingAudio) Icons.Default.Mic else Icons.Default.MicOff,
                            contentDescription = "Maikrofoni",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = if (!isMicAllowed) "Imefungwa" else if (isMicActive || isCapturingAudio) "Zima Mic" else "Sauti",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }

                    // 2. Real CameraX Video Toggle
                    FilledTonalButton(
                        onClick = {
                            if (isCameraActive) {
                                stopCameraStream()
                            } else if (mediaEngine.hasCameraPermission()) {
                                startCameraStream()
                            } else {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        enabled = isCameraAllowed,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (isCameraActive) EmeraldContainer else SurfaceLight,
                            contentColor = if (isCameraActive) EmeraldAccent else IndigoPrimary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("live_room_camera_btn")
                    ) {
                        Icon(
                            imageVector = if (isCameraActive) Icons.Default.Videocam else Icons.Default.VideocamOff,
                            contentDescription = "Kamera",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = if (isCameraActive) "Zima Cam" else "Kamera",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }

                    // 3. Independent Captions (Manukuu CC) Toggle
                    FilledTonalButton(
                        onClick = {
                            val next = !showCaptions
                            showCaptions = next
                            if (next && (isMicActive || isCapturingAudio) && mediaEngine.hasAudioPermission()) {
                                transcriber.startListening(speechLanguage)
                            } else if (!next) {
                                transcriber.stopListening()
                            }
                        },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (showCaptions) IndigoContainer else SurfaceLight,
                            contentColor = IndigoPrimary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp),
                        modifier = Modifier
                            .weight(0.9f)
                            .heightIn(min = 48.dp)
                            .testTag("live_room_captions_btn")
                    ) {
                        Icon(
                            imageVector = if (showCaptions) Icons.Default.ClosedCaption else Icons.Default.ClosedCaptionDisabled,
                            contentDescription = "Manukuu (Captions)",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("CC", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    // 4. Speaker Audio Mute Toggle (independent of captions)
                    FilledTonalIconButton(
                        onClick = { mediaEngine.setSpeakerMuted(!isSpeakerMuted) },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = if (isSpeakerMuted) RoseContainer else SurfaceLight,
                            contentColor = if (isSpeakerMuted) RoseAccent else IndigoPrimary
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("live_room_speaker_btn")
                    ) {
                        Icon(
                            imageVector = if (isSpeakerMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = if (isSpeakerMuted) "Washa Spika" else "Zima Spika"
                        )
                    }
                }

                // Secondary Action Strip: Hand Raise, Participants & Lobby Management, Complete, External Fallback
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = {
                            val nextRaised = !isHandRaised
                            isHandRaised = nextRaised
                            viewModel.updateSelfMediaState(meetingId = liveMeeting.id, isHandRaised = nextRaised)
                            if (nextRaised) {
                                viewModel.saveMeetingTranscript(
                                    meetingId = liveMeeting.id,
                                    meetingTitle = liveMeeting.title,
                                    courseCode = liveMeeting.courseCode ?: "Darasa",
                                    text = "$userName amenyanyua mkono kuomba nafasi ya kuzungumza.",
                                    isSummary = false,
                                    language = "sw"
                                )
                            }
                        },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (isHandRaised) AmberGold.copy(alpha = 0.25f) else SurfaceLight,
                            contentColor = if (isHandRaised) AmberGold else TextPrimaryDark
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("live_room_hand_btn")
                    ) {
                        Icon(Icons.Default.PanTool, contentDescription = "Nyanyua Mkono", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isHandRaised) "Mkono Juu" else "Nyanyua", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    FilledTonalButton(
                        onClick = { showParticipantsSheet = true },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (isStaff && waitingParticipants.isNotEmpty()) AmberContainer else SurfaceLight,
                            contentColor = if (isStaff && waitingParticipants.isNotEmpty()) AmberGold else IndigoPrimary
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier
                            .weight(1.1f)
                            .heightIn(min = 48.dp)
                            .testTag("live_room_participants_btn")
                    ) {
                        Icon(Icons.Default.Groups, contentDescription = "Washiriki", modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        val label = if (isStaff && waitingParticipants.isNotEmpty()) {
                            "Washiriki (${admittedParticipants.size} + ${waitingParticipants.size})"
                        } else {
                            "Washiriki (${admittedParticipants.size.coerceAtLeast(1)})"
                        }
                        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    if (isStaff) {
                        FilledTonalButton(
                            onClick = { viewModel.toggleMeetingCompleted(liveMeeting.id, !liveMeeting.isCompleted) },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = if (liveMeeting.isCompleted) IndigoContainer else SurfaceLight,
                                contentColor = IndigoPrimary
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier
                                .weight(0.8f)
                                .heightIn(min = 48.dp)
                                .testTag("live_room_complete_btn")
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = "Kamilisha", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(if (liveMeeting.isCompleted) "Rejesha" else "Maliza", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    } else if (hasExternalHttpsLink) {
                        OutlinedButton(
                            onClick = { MediaStorageManager.openUrlInBrowser(context, liveMeeting.meetLink) },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier
                                .weight(0.8f)
                                .heightIn(min = 48.dp)
                                .testTag("live_room_external_link_btn")
                        ) {
                            Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("Nje", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Live Discussion & Q&A Feed
                Text(
                    text = "Maswali & Majadiliano Ndani ya Kikao (${roomEntries.size})",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, color = TextPrimaryDark)
                )

                Surface(
                    color = SurfaceLight,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    if (roomEntries.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Chumba cha mkutano kipo tayari! Washa Sauti au Kamera hapo juu, au andika swali hapa chini.",
                                style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark),
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(roomEntries, key = { it.id }) { entry ->
                                val isMine = entry.authorName == currentUser?.name
                                Surface(
                                    color = if (isMine) IndigoContainer.copy(alpha = 0.55f) else SurfaceVariantLight,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "${entry.authorName} • ${entry.timestampDisplay}",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = IndigoPrimary
                                            )
                                            if (isStaff || isMine) {
                                                IconButton(
                                                    onClick = { viewModel.deleteMeetingTranscript(entry.id) },
                                                    modifier = Modifier.size(28.dp)
                                                ) {
                                                    Icon(
                                                        Icons.Default.DeleteOutline,
                                                        contentDescription = "Futa",
                                                        tint = TextMutedDark,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = entry.text,
                                            style = MaterialTheme.typography.bodySmall.copy(color = TextPrimaryDark)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom Chat Composer
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = messageInput,
                        onValueChange = { messageInput = it },
                        placeholder = { Text("Andika swali au hoja ya mkutano...", fontSize = 13.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = SurfaceLight,
                            unfocusedContainerColor = SurfaceLight
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("live_room_chat_input")
                    )

                    FilledIconButton(
                        onClick = {
                            val trimmed = messageInput.trim()
                            if (trimmed.isNotBlank()) {
                                viewModel.saveMeetingTranscript(
                                    meetingId = liveMeeting.id,
                                    meetingTitle = liveMeeting.title,
                                    courseCode = liveMeeting.courseCode ?: "Darasa",
                                    text = trimmed,
                                    isSummary = false,
                                    language = "sw"
                                )
                                messageInput = ""
                            }
                        },
                        enabled = messageInput.isNotBlank(),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = IndigoPrimary,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .size(52.dp)
                            .testTag("live_room_send_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Tuma Ujumbe")
                    }
                }
            }
        }
    }

    if (showParticipantsSheet) {
        ParticipantsAndLobbyDialog(
            meeting = liveMeeting,
            isStaff = isStaff,
            currentUid = currentUid,
            waitingParticipants = waitingParticipants,
            admittedParticipants = admittedParticipants,
            onToggleLobbyMode = { requireApproval ->
                viewModel.toggleMeetingAdmissionMode(liveMeeting.id, requireApproval)
            },
            onAdmitAll = { viewModel.admitAllParticipants(liveMeeting.id) },
            onAdmitOne = { uid -> viewModel.admitParticipant(liveMeeting.id, uid) },
            onDenyOne = { uid -> viewModel.denyParticipant(liveMeeting.id, uid) },
            onToggleMicAllowed = { uid, allowed ->
                viewModel.setParticipantMicAllowed(liveMeeting.id, uid, allowed)
            },
            onToggleCameraAllowed = { uid, allowed ->
                viewModel.setParticipantCameraAllowed(liveMeeting.id, uid, allowed)
            },
            onDismiss = { showParticipantsSheet = false }
        )
    }
}

@Composable
private fun MeetingLobbyWaitingView(
    meeting: ClassMeeting,
    userName: String,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.padding(24.dp), contentAlignment = Alignment.Center) {
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = SurfaceLight),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CircularProgressIndicator(color = IndigoPrimary)
                Text(
                    text = "Unasubiri Ruhusa ya Msimamizi",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Habari $userName, msimamizi wa '${meeting.title}' atakapokubali ombi lako au akiruhusu wote, utaingia chumbani moja kwa moja.",
                    style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark),
                    textAlign = TextAlign.Center
                )
                OutlinedButton(
                    onClick = onLeave,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Ondoka kwenye Chumba")
                }
            }
        }
    }
}

@Composable
private fun MeetingAccessDeniedView(
    meeting: ClassMeeting,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.padding(24.dp), contentAlignment = Alignment.Center) {
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = RoseContainer.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Default.Block, contentDescription = null, tint = RoseAccent, modifier = Modifier.size(44.dp))
                Text(
                    text = "Hukupewa Ruhusa ya Kuingia",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = RoseAccent),
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Msimamizi wa mkutano '${meeting.title}' amekuzuia au amekuondoa kwenye kikao hiki.",
                    style = MaterialTheme.typography.bodySmall.copy(color = TextPrimaryDark),
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = onLeave,
                    colors = ButtonDefaults.buttonColors(containerColor = RoseAccent),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Funga Chumba")
                }
            }
        }
    }
}

@Composable
private fun ParticipantMiniChip(
    participant: MeetingParticipant,
    isSelf: Boolean,
    hasVideo: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = if (isSelected) IndigoContainer else SurfaceLight,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            width = if (participant.isMicOn || isSelected) 1.5.dp else 1.dp,
            color = when {
                participant.isMicOn -> EmeraldAccent
                isSelected -> IndigoPrimary
                else -> IndigoPrimary.copy(alpha = 0.18f)
            }
        ),
        modifier = Modifier
            .clickable(onClick = onClick)
            .heightIn(min = 40.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (participant.role.isAdmin) AmberGold else IndigoPrimary),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = participant.name.take(1).uppercase(),
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = if (isSelf) "${participant.name} (Wewe)" else participant.name,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimaryDark,
                maxLines = 1
            )
            if (participant.isMicOn) {
                Icon(Icons.Default.Mic, contentDescription = null, tint = EmeraldAccent, modifier = Modifier.size(13.dp))
            }
            if (participant.isCameraOn || hasVideo) {
                Icon(Icons.Default.Videocam, contentDescription = null, tint = IndigoPrimary, modifier = Modifier.size(13.dp))
            }
            if (participant.isHandRaised) {
                Icon(Icons.Default.PanTool, contentDescription = null, tint = AmberGold, modifier = Modifier.size(13.dp))
            }
        }
    }
}

@Composable
private fun ParticipantsAndLobbyDialog(
    meeting: ClassMeeting,
    isStaff: Boolean,
    currentUid: String,
    waitingParticipants: List<MeetingParticipant>,
    admittedParticipants: List<MeetingParticipant>,
    onToggleLobbyMode: (Boolean) -> Unit,
    onAdmitAll: () -> Unit,
    onAdmitOne: (String) -> Unit,
    onDenyOne: (String) -> Unit,
    onToggleMicAllowed: (String, Boolean) -> Unit,
    onToggleCameraAllowed: (String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Groups, contentDescription = null, tint = IndigoPrimary)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Washiriki & Idhini (${admittedParticipants.size})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isStaff) {
                    item {
                        Surface(
                            color = IndigoContainer.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Idhinisha Kabla ya Kuingia (Lobby)",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                    Text(
                                        text = "Washiriki wapya wasubiri ruhusa yako",
                                        fontSize = 10.sp,
                                        color = TextSecondaryDark
                                    )
                                }
                                Switch(
                                    checked = meeting.requireHostApproval,
                                    onCheckedChange = onToggleLobbyMode
                                )
                            }
                        }
                    }

                    if (waitingParticipants.isNotEmpty()) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Wanasubiri Ruhusa (${waitingParticipants.size})",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = AmberGold
                                )
                                Button(
                                    onClick = onAdmitAll,
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("Ruhusu Wote", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        items(waitingParticipants, key = { "wait_${it.userId}" }) { waiting ->
                            Surface(
                                color = AmberContainer.copy(alpha = 0.4f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(waiting.name, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        Text("Anasubiri ruhusa", fontSize = 10.sp, color = TextSecondaryDark)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        FilledTonalButton(
                                            onClick = { onAdmitOne(waiting.userId) },
                                            colors = ButtonDefaults.filledTonalButtonColors(
                                                containerColor = EmeraldContainer,
                                                contentColor = EmeraldAccent
                                            ),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Text("Ruhusu", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                        IconButton(
                                            onClick = { onDenyOne(waiting.userId) },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = "Kataa", tint = RoseAccent)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Text(
                        text = "Walio Ndani ya Chumba (${admittedParticipants.size})",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = IndigoPrimary
                    )
                }

                items(admittedParticipants, key = { "in_${it.userId}" }) { member ->
                    Surface(
                        color = SurfaceVariantLight,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (member.userId == currentUid) "${member.name} (Wewe)" else member.name,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                                Text(
                                    text = buildString {
                                        append(if (member.role.isAdmin) "Msimamizi" else "Mshiriki")
                                        if (member.isMicOn) append(" • Anaongea")
                                        if (member.isCameraOn) append(" • Video Wazi")
                                    },
                                    fontSize = 10.sp,
                                    color = TextSecondaryDark
                                )
                            }

                            if (isStaff && member.userId != currentUid) {
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    IconButton(
                                        onClick = { onToggleMicAllowed(member.userId, !member.isMicAllowed) },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (member.isMicAllowed) Icons.Default.Mic else Icons.Default.MicOff,
                                            contentDescription = "Dhibiti Maikrofoni",
                                            tint = if (member.isMicAllowed) EmeraldAccent else RoseAccent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onToggleCameraAllowed(member.userId, !member.isCameraAllowed) },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (member.isCameraAllowed) Icons.Default.Videocam else Icons.Default.VideocamOff,
                                            contentDescription = "Dhibiti Kamera",
                                            tint = if (member.isCameraAllowed) IndigoPrimary else RoseAccent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDenyOne(member.userId) },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PersonRemove,
                                            contentDescription = "Ondoa Mshiriki",
                                            tint = RoseAccent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Funga")
            }
        }
    )
}
