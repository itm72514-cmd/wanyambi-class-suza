package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.data.model.ClassMeeting
import com.example.data.model.UserRole
import com.example.data.repository.MediaStorageManager
import com.example.data.service.MeetingSpeechTranscriber
import com.example.ui.ClassroomViewModel
import com.example.ui.theme.*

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

    val liveMeeting = remember(meetings, meeting) {
        meetings.find { it.id == meeting.id } ?: meeting
    }
    val roomEntries = remember(allTranscripts, liveMeeting.id) {
        allTranscripts
            .filter { it.meetingId == liveMeeting.id }
            .sortedBy { it.timestampEpochMs }
    }

    val isStaff = currentUser?.role?.isAdmin == true || currentUser?.role == UserRole.CR
    val userName = currentUser?.name?.ifBlank { "Mwanafunzi" } ?: "Mwanafunzi"

    var isMicActive by remember { mutableStateOf(false) }
    var isHandRaised by remember { mutableStateOf(false) }
    var speechLanguage by remember { mutableStateOf("sw-TZ") }
    var messageInput by remember { mutableStateOf("") }

    val transcriber = remember(context) { MeetingSpeechTranscriber(context) }
    val isListening by transcriber.isListening.collectAsState()
    val partialTranscript by transcriber.partialTranscript.collectAsState()
    val confirmedTranscript by transcriber.confirmedTranscript.collectAsState()
    val audioRmsLevel by transcriber.audioRmsLevel.collectAsState()
    val speechStatus by transcriber.statusMessage.collectAsState()
    val speechError by transcriber.errorMessage.collectAsState()

    val listState = rememberLazyListState()

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            isMicActive = true
            transcriber.startListening(speechLanguage)
        } else {
            isMicActive = false
            Toast.makeText(
                context,
                "Ruhusa ya maikrofoni (RECORD_AUDIO) inahitajika ili kunukuu sauti.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            transcriber.stopListening()
            transcriber.destroy()
        }
    }

    LaunchedEffect(roomEntries.size) {
        if (roomEntries.isNotEmpty()) {
            listState.animateScrollToItem(roomEntries.size - 1)
        }
    }

    val hasExternalHttpsLink = !liveMeeting.platform.contains("Classroom Live", ignoreCase = true) &&
        liveMeeting.meetLink.startsWith("https://", ignoreCase = true)

    Dialog(
        onDismissRequest = {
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
                                        "LIVE SASA • ${liveMeeting.hostName}"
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
                                transcriber.stopListening()
                                onDismiss()
                            },
                            modifier = Modifier.testTag("live_room_close_btn")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Toka kwenye Chumba")
                        }
                    },
                    actions = {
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
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .background(BackgroundLight)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Stage & Live Voice / Audio Level Banner
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Brush.verticalGradient(listOf(AcademicNavyDark, AcademicNavy)))
                        .padding(14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isListening) EmeraldAccent.copy(alpha = 0.25f)
                                            else IndigoPrimary.copy(alpha = 0.25f)
                                        )
                                        .border(
                                            width = 2.dp,
                                            color = if (isListening) EmeraldAccent else IndigoPrimary,
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isListening) Icons.Default.GraphicEq else Icons.Default.RecordVoiceOver,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = userName,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = when {
                                            isListening -> "Maikrofoni Iko Wazi (${if (speechLanguage == "sw-TZ") "Kiswahili" else "English"})"
                                            liveMeeting.isLive -> "Mkutano Uko LIVE • Andika au zungumza"
                                            else -> "Chumba cha Maandalizi & Majadiliano"
                                        },
                                        color = if (isListening) EmeraldAccent else Color(0xFFCBD5E1),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            if (isHandRaised) {
                                Surface(color = AmberGold, shape = RoundedCornerShape(8.dp)) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.PanTool, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Mkono Juu", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                }
                            }
                        }

                        if (isListening) {
                            LinearProgressIndicator(
                                progress = { audioRmsLevel.coerceIn(0.08f, 1f) },
                                color = EmeraldAccent,
                                trackColor = Color.White.copy(alpha = 0.2f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp))
                            )
                        }

                        if (hasExternalHttpsLink) {
                            OutlinedButton(
                                onClick = { MediaStorageManager.openUrlInBrowser(context, liveMeeting.meetLink) },
                                border = BorderStroke(1.dp, EmeraldAccent),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("live_room_external_link_btn")
                            ) {
                                Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp), tint = EmeraldAccent)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Fungua Video Kwenye ${liveMeeting.platform}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Live Speech-to-Text Panel (only expands/shows detail cleanly)
                Surface(
                    color = SurfaceLight,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, IndigoPrimary.copy(alpha = 0.2f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.ClosedCaption, contentDescription = null, tint = IndigoPrimary, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Matini ya Sauti (Live Speech)",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, color = IndigoPrimary)
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(
                                    selected = speechLanguage == "sw-TZ",
                                    onClick = {
                                        speechLanguage = "sw-TZ"
                                        if (isListening) {
                                            transcriber.stopListening()
                                            transcriber.startListening("sw-TZ")
                                        }
                                    },
                                    label = { Text("SW", fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                                )
                                FilterChip(
                                    selected = speechLanguage == "en-US",
                                    onClick = {
                                        speechLanguage = "en-US"
                                        if (isListening) {
                                            transcriber.stopListening()
                                            transcriber.startListening("en-US")
                                        }
                                    },
                                    label = { Text("EN", fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                                )
                            }
                        }

                        val livePreview = buildString {
                            if (confirmedTranscript.isNotBlank()) append(confirmedTranscript)
                            if (partialTranscript.isNotBlank()) {
                                if (isNotEmpty()) append(" ")
                                append(partialTranscript)
                            }
                        }
                        Text(
                            text = speechError ?: livePreview.ifBlank { speechStatus },
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = if (speechError != null) RoseAccent else TextPrimaryDark
                            ),
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )

                        if (confirmedTranscript.isNotBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(onClick = { transcriber.clearTranscript() }) {
                                    Text("Futa", fontSize = 11.sp, color = TextSecondaryDark)
                                }
                                Button(
                                    onClick = {
                                        val textToSave = confirmedTranscript.trim()
                                        if (textToSave.isNotBlank()) {
                                            viewModel.saveMeetingTranscript(
                                                meetingId = liveMeeting.id,
                                                meetingTitle = liveMeeting.title,
                                                courseCode = liveMeeting.courseCode ?: "Darasa",
                                                text = "$userName (Sauti): $textToSave",
                                                isSummary = false,
                                                language = if (speechLanguage.startsWith("sw")) "sw" else "en"
                                            )
                                            transcriber.clearTranscript()
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Tuma Kwenye Chumba", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // Interactive Control Bar (Mic, Hand Raise, Complete toggle, Leave)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = {
                            if (isListening || isMicActive) {
                                isMicActive = false
                                transcriber.stopListening()
                            } else {
                                val hasPerm = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasPerm) {
                                    isMicActive = true
                                    transcriber.startListening(speechLanguage)
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (isListening) EmeraldContainer else SurfaceLight,
                            contentColor = if (isListening) EmeraldAccent else IndigoPrimary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("live_room_mic_btn")
                    ) {
                        Icon(
                            imageVector = if (isListening) Icons.Default.Mic else Icons.Default.MicOff,
                            contentDescription = "Maikrofoni",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isListening) "Zima Mic" else "Ongea",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    FilledTonalButton(
                        onClick = {
                            val nextRaised = !isHandRaised
                            isHandRaised = nextRaised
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
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("live_room_hand_btn")
                    ) {
                        Icon(Icons.Default.PanTool, contentDescription = "Nyanyua Mkono", modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isHandRaised) "Mkono Juu" else "Nyanyua",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (isStaff) {
                        FilledTonalButton(
                            onClick = {
                                viewModel.toggleMeetingCompleted(liveMeeting.id, !liveMeeting.isCompleted)
                            },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = if (liveMeeting.isCompleted) IndigoContainer else SurfaceLight,
                                contentColor = IndigoPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(0.9f)
                                .heightIn(min = 48.dp)
                                .testTag("live_room_complete_btn")
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = "Kamilisha", modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (liveMeeting.isCompleted) "Rejesha" else "Maliza",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Real-time Collaborative Meeting Feed (Q&A, Hand Raises, Speech Transcripts)
                Text(
                    text = "Mazungumzo & Maswali Ndani ya Mkutano (${roomEntries.size})",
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
                                .padding(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Chumba kipo wazi! Andika swali au mchango wako hapa chini, au tumia 'Ongea' kunukuu sauti moja kwa moja kwa washiriki wote.",
                                style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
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

                // Bottom Live Room Message Composer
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
}
