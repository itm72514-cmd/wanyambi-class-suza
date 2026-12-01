package com.example.ui.screens

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.example.data.model.ClassMeeting
import com.example.data.model.MeetingParticipant
import com.example.data.model.MeetingParticipantStatus
import com.example.data.model.UserRole
import com.example.data.repository.MediaStorageManager
import com.example.data.service.MeetingSpeechTranscriber
import com.example.data.service.PeerRtcStatus
import com.example.data.service.WebRtcMeetingEngine
import com.example.ui.ClassroomViewModel
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InAppLiveMeetingRoomDialog(
    meeting: ClassMeeting,
    viewModel: ClassroomViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    val currentUser by viewModel.currentUser.collectAsState()
    val meetings by viewModel.meetings.collectAsState()
    val allTranscripts by viewModel.transcripts.collectAsState()
    val participants by viewModel.meetingParticipants.collectAsState()
    val audioChunks by viewModel.meetingAudioChunks.collectAsState()
    val rtcSignals by viewModel.meetingRtcSignals.collectAsState()
    val meetingSyncError by viewModel.meetingSyncError.collectAsState()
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

    var showCaptions by remember { mutableStateOf(false) }
    var isHandRaised by remember { mutableStateOf(false) }
    var speechLanguage by remember { mutableStateOf("sw-TZ") }
    var messageInput by remember { mutableStateOf("") }
    var showParticipantsSheet by remember { mutableStateOf(false) }
    var selectedSpotlightUid by remember { mutableStateOf<String?>(null) }

    val rtcEngine = remember(liveMeeting.id, currentUid) {
        WebRtcMeetingEngine(
            context = context,
            meetingId = liveMeeting.id,
            localUid = currentUid,
            onSendSignal = { signal -> viewModel.sendMeetingRtcSignal(signal) }
        )
    }
    val eglBaseContext by rtcEngine.eglBaseContextFlow.collectAsState()
    val localVideoTrack by rtcEngine.localVideoTrack.collectAsState()
    val remoteVideoTracks by rtcEngine.remoteVideoTracks.collectAsState()
    val peerStatuses by rtcEngine.peerStatuses.collectAsState()
    val isMicActive by rtcEngine.isMicEnabled.collectAsState()
    val isCameraActive by rtcEngine.isCameraEnabled.collectAsState()
    val isFrontCamera by rtcEngine.isFrontCamera.collectAsState()
    val isSpeakerMuted by rtcEngine.isSpeakerMuted.collectAsState()
    val isSpeakerphoneOn by rtcEngine.isSpeakerphoneOn.collectAsState()
    val isLowDataMode by rtcEngine.isLowDataMode.collectAsState()
    val activeSpeakerUids by rtcEngine.activeSpeakerUids.collectAsState()
    val rtcError by rtcEngine.rtcError.collectAsState()

    val transcriber = remember(context) { MeetingSpeechTranscriber(context) }
    val isListeningStt by transcriber.isListening.collectAsState()
    val partialTranscript by transcriber.partialTranscript.collectAsState()
    val confirmedTranscript by transcriber.confirmedTranscript.collectAsState()
    val speechStatus by transcriber.statusMessage.collectAsState()
    val speechError by transcriber.errorMessage.collectAsState()

    val listState = rememberLazyListState()

    val latestCaptionText by remember(confirmedTranscript, partialTranscript) {
        derivedStateOf {
            listOf(confirmedTranscript.trim(), partialTranscript.trim())
                .filter { it.isNotBlank() }
                .joinToString(" ")
                .takeLast(180)
        }
    }

    LaunchedEffect(isMicActive, activeSpeakerUids, isAdmitted) {
        if (isAdmitted && liveMeeting.id.isNotBlank() && isMicActive) {
            val speakingNow = currentUid in activeSpeakerUids
            if (selfParticipant?.isSpeaking != speakingNow) {
                viewModel.updateSelfMediaState(
                    meetingId = liveMeeting.id,
                    isSpeaking = speakingNow
                )
            }
        }
    }

    fun startMicTransmission() {
        if (!isAdmitted) return
        if (!isMicAllowed) {
            Toast.makeText(context, "Msimamizi amefunga maikrofoni yako kwa sasa.", Toast.LENGTH_SHORT).show()
            return
        }
        rtcEngine.setMicEnabled(true)
        viewModel.updateSelfMediaState(
            meetingId = liveMeeting.id,
            isMicOn = true,
            isSpeaking = false
        )
        if (showCaptions) {
            transcriber.startListening(speechLanguage)
        }
    }

    fun stopMicTransmission() {
        rtcEngine.setMicEnabled(false)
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
        rtcEngine.setCameraEnabled(true)
        viewModel.updateSelfMediaState(meetingId = liveMeeting.id, isCameraOn = true)
    }

    fun stopCameraStream() {
        rtcEngine.setCameraEnabled(false)
        viewModel.updateSelfMediaState(meetingId = liveMeeting.id, isCameraOn = false)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startMicTransmission()
        } else {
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

    // Periodic 20s presence heartbeat so peers know room status is active
    LaunchedEffect(liveMeeting.id, isAdmitted) {
        if (liveMeeting.id.isNotBlank() && isAdmitted) {
            while (isActive) {
                delay(20_000L)
                viewModel.updateSelfMediaState(meetingId = liveMeeting.id)
            }
        }
    }

    // Enforce Host admission & remote mute / camera block immediately
    LaunchedEffect(isAdmitted) {
        if (!isAdmitted) {
            stopMicTransmission()
            stopCameraStream()
        }
    }

    LaunchedEffect(isMicAllowed, isCameraAllowed) {
        if (!isMicAllowed && isMicActive) {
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

    val waitingParticipants = remember(participants, liveMeeting.id) {
        participants.filter { it.meetingId == liveMeeting.id && it.status == MeetingParticipantStatus.WAITING }
    }
    val admittedParticipants = remember(participants, liveMeeting.id) {
        participants.filter { it.meetingId == liveMeeting.id && it.status == MeetingParticipantStatus.ADMITTED }
    }
    val remoteAdmittedParticipants = remember(admittedParticipants, currentUid) {
        admittedParticipants.filter { it.userId != currentUid }
    }

    // Sync WebRTC peer connections whenever admitted room participants change
    LaunchedEffect(remoteAdmittedParticipants, isAdmitted) {
        if (isAdmitted) {
            val remoteEpochs = remoteAdmittedParticipants.associate { it.userId to it.joinedAtEpochMs }
            rtcEngine.syncAdmittedParticipants(remoteEpochs)
        } else {
            rtcEngine.syncAdmittedParticipants(emptyMap())
        }
    }

    // Forward incoming WebRTC SDP offers, answers, and ICE candidates from Firestore
    LaunchedEffect(rtcSignals, remoteAdmittedParticipants, isAdmitted) {
        if (isAdmitted && rtcSignals.isNotEmpty()) {
            rtcEngine.handleIncomingSignals(rtcSignals)
        }
    }

    // Full teardown on dialog close
    DisposableEffect(liveMeeting.id, rtcEngine) {
        onDispose {
            rtcEngine.dispose()
            transcriber.stopListening()
            transcriber.destroy()
            viewModel.leaveMeetingRoom(liveMeeting.id)
            viewModel.stopObservingMeetingRoom()
        }
    }

    LaunchedEffect(roomEntries.size) {
        if (roomEntries.isNotEmpty()) {
            listState.animateScrollToItem(roomEntries.size - 1)
        }
    }

    // Remote participants with an active camera stream
    val remoteActiveVideoEntries = remember(remoteAdmittedParticipants, remoteVideoTracks) {
        remoteAdmittedParticipants.mapNotNull { member ->
            val track = remoteVideoTracks[member.userId]
            if (track != null && member.isCameraOn) member to track else null
        }
    }
    val primaryRemoteVideoEntry = remember(remoteActiveVideoEntries, selectedSpotlightUid, currentUid) {
        if (selectedSpotlightUid != null && selectedSpotlightUid != currentUid) {
            remoteActiveVideoEntries.find { it.first.userId == selectedSpotlightUid }
                ?: remoteActiveVideoEntries.firstOrNull()
        } else {
            remoteActiveVideoEntries.firstOrNull()
        }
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
            rtcEngine.dispose()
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
                                rtcEngine.dispose()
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
                        rtcEngine.dispose()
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
                        rtcEngine.dispose()
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .background(BackgroundLight)
                )
                return@Scaffold
            }

            val connectedPeerCount = peerStatuses.values.count { it == PeerRtcStatus.CONNECTED }
            val connectingPeerCount = peerStatuses.values.count { it == PeerRtcStatus.CONNECTING }
            val hasConnectedPeer = connectedPeerCount > 0

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .background(BackgroundLight)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val activeDiagnosticError = meetingSyncError ?: rtcError
                if (!activeDiagnosticError.isNullOrBlank()) {
                    Surface(
                        color = AmberContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = AmberGold,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = activeDiagnosticError,
                                color = TextPrimaryDark,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Unified stage tiles for ALL admitted members (both camera-ON and camera-OFF)
                val stageTiles = remember(
                    admittedParticipants,
                    currentUid,
                    userName,
                    currentUser?.role,
                    isMicActive,
                    isCameraActive,
                    isFrontCamera,
                    isHandRaised,
                    localVideoTrack,
                    remoteVideoTracks,
                    peerStatuses,
                    activeSpeakerUids
                ) {
                    val existingUids = admittedParticipants.map { it.userId }.toSet()
                    val combinedMembers = if (currentUid in existingUids) {
                        admittedParticipants
                    } else {
                        listOf(
                            MeetingParticipant(
                                id = currentUid,
                                meetingId = liveMeeting.id,
                                userId = currentUid,
                                name = userName,
                                role = currentUser?.role ?: UserRole.STUDENT,
                                status = MeetingParticipantStatus.ADMITTED,
                                isMicOn = isMicActive,
                                isCameraOn = isCameraActive,
                                isSpeaking = currentUid in activeSpeakerUids,
                                isHandRaised = isHandRaised
                            )
                        ) + admittedParticipants
                    }
                    combinedMembers.map { member ->
                        val isSelf = member.userId == currentUid
                        val effectiveMic = if (isSelf) isMicActive else member.isMicOn
                        val effectiveCam = if (isSelf) (isCameraActive && localVideoTrack != null) else (member.isCameraOn && remoteVideoTracks[member.userId] != null)
                        val track = if (isSelf) localVideoTrack else remoteVideoTracks[member.userId]
                        val speakingNow = (member.userId in activeSpeakerUids) ||
                            (effectiveMic && member.isSpeaking) ||
                            (isSelf && isMicActive && currentUid in activeSpeakerUids)
                        StageParticipantTileModel(
                            userId = member.userId,
                            name = member.name,
                            role = member.role,
                            isSelf = isSelf,
                            isMicOn = effectiveMic,
                            isCameraOn = effectiveCam && track != null,
                            isSpeakingNow = speakingNow,
                            isHandRaised = if (isSelf) (isHandRaised || member.isHandRaised) else member.isHandRaised,
                            isConnected = isSelf || peerStatuses[member.userId] == PeerRtcStatus.CONNECTED,
                            videoTrack = if (effectiveCam) track else null,
                            isMirror = isSelf && isFrontCamera
                        )
                    }.sortedWith(
                        compareByDescending<StageParticipantTileModel> { it.isSpeakingNow }
                            .thenByDescending { it.isHandRaised }
                            .thenByDescending { it.isCameraOn }
                            .thenBy { it.isSelf }
                    )
                }

                val spotlightTile = remember(stageTiles, selectedSpotlightUid) {
                    selectedSpotlightUid?.let { target -> stageTiles.find { it.userId == target } }
                }
                val activeSpeakingTile = stageTiles.firstOrNull { it.isSpeakingNow }
                val raisedHandCount = stageTiles.count { it.isHandRaised }

                // Google Meet / WhatsApp style Multi-Participant Video & Avatar Stage
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(276.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Brush.verticalGradient(listOf(AcademicNavyDark, AcademicNavy)))
                        .border(
                            width = 1.5.dp,
                            color = when {
                                activeSpeakingTile != null -> EmeraldAccent
                                hasConnectedPeer -> EmeraldAccent.copy(alpha = 0.85f)
                                isMicActive || isCameraActive -> EmeraldAccent.copy(alpha = 0.65f)
                                else -> IndigoPrimary.copy(alpha = 0.4f)
                            },
                            shape = RoundedCornerShape(18.dp)
                        )
                ) {
                    when {
                        stageTiles.size <= 1 || spotlightTile != null -> {
                            val focusedTile = spotlightTile ?: stageTiles.first()
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable {
                                        if (selectedSpotlightUid != null) {
                                            selectedSpotlightUid = null
                                        }
                                    }
                            ) {
                                MeetingStageTileContent(
                                    tile = focusedTile,
                                    eglBaseContext = eglBaseContext,
                                    isLargeSoloTile = true,
                                    statusMessage = meetingSyncError ?: rtcError ?: when {
                                        activeSpeakingTile != null -> "${activeSpeakingTile.name} anaongea sasa"
                                        hasConnectedPeer && isSpeakerMuted -> "Imeunganishwa Live • Spika imezimwa"
                                        hasConnectedPeer -> "Imeunganishwa Moja kwa Moja • Mnaweza kuonana"
                                        connectingPeerCount > 0 -> "Inaunganisha sauti na video..."
                                        remoteAdmittedParticipants.isNotEmpty() -> "Inaandaa muunganisho wa moja kwa moja..."
                                        else -> "Unasubiri wenzako wajiunge • Washa Sauti au Kamera"
                                    },
                                    onFlipCamera = { rtcEngine.switchCamera() }
                                )
                            }

                            // Floating Self Camera PiP when spotlighting another participant
                            if (spotlightTile != null && !spotlightTile.isSelf && isCameraActive && localVideoTrack != null && eglBaseContext != null) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(end = 10.dp, bottom = if (showCaptions) 74.dp else 44.dp)
                                        .size(width = 82.dp, height = 108.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(2.dp, EmeraldAccent, RoundedCornerShape(12.dp))
                                        .clickable { selectedSpotlightUid = currentUid }
                                ) {
                                    key("local_webrtc_pip") {
                                        WebRtcVideoSurface(
                                            eglBaseContext = eglBaseContext!!,
                                            videoTrack = localVideoTrack!!,
                                            isMirror = isFrontCamera,
                                            isOverlay = true,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                            }
                        }

                        stageTiles.size == 2 -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(top = 44.dp, start = 6.dp, end = 6.dp, bottom = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                stageTiles.forEach { tile ->
                                    MeetingStageGridTile(
                                        tile = tile,
                                        eglBaseContext = eglBaseContext,
                                        onClick = { selectedSpotlightUid = tile.userId },
                                        onFlipCamera = { rtcEngine.switchCamera() },
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                    )
                                }
                            }
                        }

                        else -> {
                            val chunkedRows = remember(stageTiles) { stageTiles.chunked(2) }
                            val gridScroll = rememberScrollState()
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(top = 44.dp, start = 6.dp, end = 6.dp, bottom = 6.dp)
                                    .verticalScroll(gridScroll),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                chunkedRows.forEach { pair ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(if (chunkedRows.size <= 2) 108.dp else 118.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        pair.forEach { tile ->
                                            MeetingStageGridTile(
                                                tile = tile,
                                                eglBaseContext = eglBaseContext,
                                                onClick = { selectedSpotlightUid = tile.userId },
                                                onFlipCamera = { rtcEngine.switchCamera() },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                            )
                                        }
                                        if (pair.size == 1) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Top Stage Status Bar: Active Speaker / Connection, Low-Data Toggle, Hand Counter, Grid Return, Flip Camera
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .fillMaxWidth()
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            Surface(
                                color = Color.Black.copy(alpha = 0.68f),
                                shape = RoundedCornerShape(20.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(
                                                when {
                                                    activeSpeakingTile != null -> EmeraldAccent
                                                    hasConnectedPeer -> EmeraldAccent
                                                    connectingPeerCount > 0 -> AmberGold
                                                    isMicActive -> EmeraldAccent
                                                    else -> Color.White.copy(alpha = 0.65f)
                                                }
                                            )
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = when {
                                            activeSpeakingTile != null -> "Anaongea: ${activeSpeakingTile.name.substringBefore(" ")}"
                                            hasConnectedPeer -> "Live (${admittedParticipants.size.coerceAtLeast(stageTiles.size)})"
                                            connectingPeerCount > 0 -> "Inaunganisha..."
                                            isMicActive -> "Maikrofoni Hai"
                                            else -> "${stageTiles.size} Chumbani"
                                        },
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            if (spotlightTile != null && stageTiles.size >= 2) {
                                Surface(
                                    color = IndigoPrimary.copy(alpha = 0.88f),
                                    shape = RoundedCornerShape(20.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(20.dp))
                                        .clickable { selectedSpotlightUid = null }
                                        .testTag("live_room_grid_view_btn")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.GridView, contentDescription = "Onyesha Wote", tint = Color.White, modifier = Modifier.size(12.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Wote (${stageTiles.size})", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                }
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (raisedHandCount > 0) {
                                Surface(color = AmberGold, shape = RoundedCornerShape(20.dp)) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.PanTool, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text("$raisedHandCount", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                }
                            }

                            Surface(
                                color = if (isLowDataMode) EmeraldAccent.copy(alpha = 0.85f) else Color.Black.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .clickable {
                                        val nextLowData = !isLowDataMode
                                        rtcEngine.setLowDataMode(nextLowData)
                                        Toast.makeText(
                                            context,
                                            if (nextLowData) "Hali ya Data Chini (kama WhatsApp) imewashwa." else "Hali ya Video HD imewashwa.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                    .testTag("live_room_data_mode_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.DataSaverOn, contentDescription = "Kipimo cha Data", tint = Color.White, modifier = Modifier.size(12.dp))
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = if (isLowDataMode) "Data Chini" else "HD",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }

                            if (isCameraActive) {
                                IconButton(
                                    onClick = { rtcEngine.switchCamera() },
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.62f))
                                        .testTag("live_room_flip_camera_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Cameraswitch,
                                        contentDescription = "Geuza Kamera",
                                        tint = Color.White,
                                        modifier = Modifier.size(17.dp)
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
                    }
                }

                // Active Participants Strip (Google Meet Filmstrip)
                if (admittedParticipants.isNotEmpty()) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(admittedParticipants, key = { it.userId }) { member ->
                            val hasRemoteVideo = member.userId == currentUid && isCameraActive ||
                                (member.isCameraOn && remoteVideoTracks.containsKey(member.userId))
                            val peerStatus = peerStatuses[member.userId]
                            val isMemberSpeaking = (member.userId in activeSpeakerUids) ||
                                (member.isMicOn && member.isSpeaking)
                            ParticipantMiniChip(
                                participant = member,
                                isSelf = member.userId == currentUid,
                                hasVideo = hasRemoteVideo,
                                isSpeakingNow = isMemberSpeaking,
                                isPeerConnected = peerStatus == PeerRtcStatus.CONNECTED,
                                isSelected = selectedSpotlightUid == member.userId,
                                onClick = {
                                    selectedSpotlightUid = if (selectedSpotlightUid == member.userId) null else member.userId
                                }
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
                            if (isMicActive) {
                                stopMicTransmission()
                            } else if (rtcEngine.hasAudioPermission()) {
                                startMicTransmission()
                            } else {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        enabled = isMicAllowed,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (isMicActive) EmeraldContainer else SurfaceLight,
                            contentColor = if (isMicActive) EmeraldAccent else IndigoPrimary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("live_room_mic_btn")
                    ) {
                        Icon(
                            imageVector = if (isMicActive) Icons.Default.Mic else Icons.Default.MicOff,
                            contentDescription = "Maikrofoni",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = if (!isMicAllowed) "Imefungwa" else if (isMicActive) "Zima Mic" else "Sauti",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }

                    // 2. Real Live WebRTC Camera Toggle
                    FilledTonalButton(
                        onClick = {
                            if (isCameraActive) {
                                stopCameraStream()
                            } else if (rtcEngine.hasCameraPermission()) {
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
                            if (next && isMicActive && rtcEngine.hasAudioPermission()) {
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
                            .weight(0.85f)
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

                    // 4. Loudspeaker / Earpiece Toggle
                    FilledTonalIconButton(
                        onClick = { rtcEngine.setSpeakerphoneEnabled(!isSpeakerphoneOn) },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = if (isSpeakerphoneOn) EmeraldContainer else SurfaceLight,
                            contentColor = if (isSpeakerphoneOn) EmeraldAccent else IndigoPrimary
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("live_room_speakerphone_btn")
                    ) {
                        Icon(
                            imageVector = if (isSpeakerphoneOn) Icons.Default.SpeakerPhone else Icons.Default.PhoneInTalk,
                            contentDescription = if (isSpeakerphoneOn) "Spika Kuu Imewaka" else "Sauti ya Sikioni"
                        )
                    }

                    // 5. Speaker Audio Mute Toggle (independent of captions)
                    FilledTonalIconButton(
                        onClick = { rtcEngine.setSpeakerMuted(!isSpeakerMuted) },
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
private fun WebRtcVideoSurface(
    eglBaseContext: EglBase.Context,
    videoTrack: VideoTrack,
    isMirror: Boolean,
    isOverlay: Boolean,
    modifier: Modifier = Modifier
) {
    val currentMirror by rememberUpdatedState(isMirror)
    var boundTrack by remember { mutableStateOf<VideoTrack?>(null) }

    AndroidView(
        factory = { ctx ->
            SurfaceViewRenderer(ctx).apply {
                init(eglBaseContext, null)
                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                setEnableHardwareScaler(true)
                setZOrderMediaOverlay(isOverlay)
                setMirror(currentMirror)
                runCatching { videoTrack.addSink(this) }
                boundTrack = videoTrack
            }
        },
        update = { renderer ->
            renderer.setMirror(currentMirror)
            if (boundTrack !== videoTrack) {
                runCatching { boundTrack?.removeSink(renderer) }
                runCatching { videoTrack.addSink(renderer) }
                boundTrack = videoTrack
            }
        },
        onRelease = { renderer ->
            runCatching { boundTrack?.removeSink(renderer) }
            boundTrack = null
            runCatching { renderer.release() }
        },
        modifier = modifier
    )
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

private data class StageParticipantTileModel(
    val userId: String,
    val name: String,
    val role: UserRole,
    val isSelf: Boolean,
    val isMicOn: Boolean,
    val isCameraOn: Boolean,
    val isSpeakingNow: Boolean,
    val isHandRaised: Boolean,
    val isConnected: Boolean,
    val videoTrack: VideoTrack?,
    val isMirror: Boolean
)

@Composable
private fun MeetingStageGridTile(
    tile: StageParticipantTileModel,
    eglBaseContext: EglBase.Context?,
    onClick: () -> Unit,
    onFlipCamera: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = AcademicNavy,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (tile.isSpeakingNow) 2.5.dp else if (tile.isHandRaised) 2.dp else 1.dp,
            color = when {
                tile.isSpeakingNow -> EmeraldAccent
                tile.isHandRaised -> AmberGold
                tile.isConnected -> Color.White.copy(alpha = 0.25f)
                else -> Color.White.copy(alpha = 0.14f)
            }
        ),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("live_stage_tile_${tile.userId}")
    ) {
        MeetingStageTileContent(
            tile = tile,
            eglBaseContext = eglBaseContext,
            isLargeSoloTile = false,
            statusMessage = null,
            onFlipCamera = onFlipCamera
        )
    }
}

@Composable
private fun MeetingStageTileContent(
    tile: StageParticipantTileModel,
    eglBaseContext: EglBase.Context?,
    isLargeSoloTile: Boolean,
    statusMessage: String?,
    onFlipCamera: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        if (tile.isCameraOn && tile.videoTrack != null && eglBaseContext != null) {
            key("webrtc_tile_${tile.userId}_${if (isLargeSoloTile) "solo" else "grid"}") {
                WebRtcVideoSurface(
                    eglBaseContext = eglBaseContext,
                    videoTrack = tile.videoTrack,
                    isMirror = tile.isMirror,
                    isOverlay = false,
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            if (tile.isSpeakingNow) {
                                listOf(Color(0xFF0E2B2A), AcademicNavyDark)
                            } else {
                                listOf(AcademicNavy, AcademicNavyDark)
                            }
                        )
                    )
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(if (isLargeSoloTile) 70.dp else 44.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                tile.isSpeakingNow -> EmeraldAccent.copy(alpha = 0.28f)
                                tile.role.isAdmin -> AmberGold.copy(alpha = 0.24f)
                                else -> IndigoPrimary.copy(alpha = 0.28f)
                            }
                        )
                        .border(
                            width = if (tile.isSpeakingNow) 2.5.dp else 1.5.dp,
                            color = if (tile.isSpeakingNow) EmeraldAccent else Color.White.copy(alpha = 0.4f),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tile.name.trim().take(2).uppercase().ifBlank { "W" },
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = if (isLargeSoloTile) 24.sp else 16.sp
                    )
                }

                if (isLargeSoloTile) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (tile.isSelf) "${tile.name} (Wewe)" else tile.name,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!statusMessage.isNullOrBlank()) {
                        Text(
                            text = statusMessage,
                            color = Color(0xFFCBD5E1),
                            fontSize = 11.sp,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (tile.isSpeakingNow) "Anaongea..." else "Kamera imezimwa",
                        color = if (tile.isSpeakingNow) EmeraldLight else Color(0xFF94A3B8),
                        fontSize = 9.sp,
                        fontWeight = if (tile.isSpeakingNow) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1
                    )
                }
            }
        }

        // Top-right Hand Raised & Self Flip badges
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(if (isLargeSoloTile) 10.dp else 5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (tile.isHandRaised) {
                Surface(color = AmberGold, shape = RoundedCornerShape(10.dp)) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.PanTool, contentDescription = "Mkono Juu", tint = Color.White, modifier = Modifier.size(11.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("Mkono", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
            if (!isLargeSoloTile && tile.isSelf && tile.isCameraOn) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.6f))
                        .clickable { onFlipCamera() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Cameraswitch, contentDescription = "Geuza Kamera", tint = Color.White, modifier = Modifier.size(15.dp))
                }
            }
        }

        // Bottom Participant Nameplate + Live Mic / Active Speaker Tag
        Surface(
            color = Color.Black.copy(alpha = 0.62f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(if (isLargeSoloTile) 10.dp else 5.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = when {
                        tile.isSpeakingNow -> Icons.Default.GraphicEq
                        tile.isMicOn -> Icons.Default.Mic
                        else -> Icons.Default.MicOff
                    },
                    contentDescription = null,
                    tint = when {
                        tile.isSpeakingNow -> EmeraldLight
                        tile.isMicOn -> EmeraldAccent
                        else -> RoseAccent.copy(alpha = 0.9f)
                    },
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = if (tile.isSelf) "${tile.name.substringBefore(" ")} (Wewe)" else tile.name.substringBefore(" "),
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ParticipantMiniChip(
    participant: MeetingParticipant,
    isSelf: Boolean,
    hasVideo: Boolean,
    isSpeakingNow: Boolean,
    isPeerConnected: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = if (isSelected) IndigoContainer else SurfaceLight,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            width = if (isSpeakingNow || participant.isMicOn || isSelected || isPeerConnected) 1.5.dp else 1.dp,
            color = when {
                isSpeakingNow -> EmeraldAccent
                participant.isHandRaised -> AmberGold
                participant.isMicOn -> EmeraldAccent.copy(alpha = 0.8f)
                isPeerConnected -> EmeraldAccent.copy(alpha = 0.6f)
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
            if (isPeerConnected && !isSelf) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(EmeraldAccent)
                )
            }
            if (isSpeakingNow) {
                Icon(Icons.Default.GraphicEq, contentDescription = "Anaongea", tint = EmeraldAccent, modifier = Modifier.size(14.dp))
            } else if (participant.isMicOn) {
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
