package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.data.model.ClassMeeting
import com.example.data.model.MeetingTranscript
import com.example.data.model.UserRole
import com.example.data.service.MeetingSpeechTranscriber
import com.example.ui.ClassroomViewModel
import com.example.ui.theme.*

/**
 * Interactive Dialog to capture live audio from device microphone,
 * transcribe meeting speech into text, and save directly into Cloud Firestore
 * for group reference.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MeetingTranscriptionDialog(
    meeting: ClassMeeting,
    viewModel: ClassroomViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val transcripts by viewModel.transcripts.collectAsState()
    val meetingTranscripts = remember(transcripts, meeting.id) {
        transcripts.filter { it.meetingId == meeting.id || it.meetingId.isBlank() }
    }

    // Initialize Speech Transcriber
    val transcriber = remember { MeetingSpeechTranscriber(context) }
    DisposableEffect(Unit) {
        onDispose {
            transcriber.stopListening()
            transcriber.destroy()
        }
    }

    val isListening by transcriber.isListening.collectAsState()
    val isSpeechAvailable by transcriber.isSpeechAvailable.collectAsState()
    val partialText by transcriber.partialTranscript.collectAsState()
    val confirmedText by transcriber.confirmedTranscript.collectAsState()
    val audioRms by transcriber.audioRmsLevel.collectAsState()
    val statusMsg by transcriber.statusMessage.collectAsState()
    val errorMsg by transcriber.errorMessage.collectAsState()

    var editableTranscriptText by remember { mutableStateOf("") }
    var selectedLanguage by remember { mutableStateOf("sw-TZ") } // "sw-TZ" au "en-US"
    var showSavedTranscriptsTab by remember { mutableStateOf(false) }
    var permissionDeniedAlert by remember { mutableStateOf(false) }
    var recordingConsentGranted by remember { mutableStateOf(false) }
    var showConsentRequiredHint by remember { mutableStateOf(false) }

    // Sync confirmed speech into editable text area
    LaunchedEffect(confirmedText) {
        if (confirmedText.isNotBlank()) {
            editableTranscriptText = confirmedText
        }
    }

    // Permission launcher for dangerous permission RECORD_AUDIO
    val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            permissionDeniedAlert = false
            transcriber.startListening(selectedLanguage)
        } else {
            permissionDeniedAlert = true
            transcriber.stopListening()
        }
    }

    // Pulsing animation for active mic recording
    val infiniteTransition = rememberInfiniteTransition(label = "mic_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    Dialog(
        onDismissRequest = {
            transcriber.stopListening()
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = SurfaceLight),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.92f)
                .padding(vertical = 12.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isListening) RoseContainer else IndigoContainer
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isListening) Icons.Default.Mic else Icons.Default.MicNone,
                                contentDescription = "Maikrofoni",
                                tint = if (isListening) RoseAccent else IndigoPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Column {
                            Text(
                                text = "Kunakili Mazungumzo (Live Transcript)",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimaryDark
                                )
                            )
                            Text(
                                text = meeting.title,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = IndigoPrimary,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            transcriber.stopListening()
                            onDismiss()
                        },
                        modifier = Modifier.testTag("close_transcript_dialog_btn")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Funga", tint = TextMutedDark)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Navigation Segment Tabs: Kinasa Sauti / Nakala Zilizohifadhiwa
                TabRow(
                    selectedTabIndex = if (showSavedTranscriptsTab) 1 else 0,
                    containerColor = SurfaceVariantLight,
                    contentColor = IndigoPrimary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                ) {
                    Tab(
                        selected = !showSavedTranscriptsTab,
                        onClick = { showSavedTranscriptsTab = false },
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Kinasa Sauti & Maandishi", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        },
                        modifier = Modifier.testTag("tab_live_transcriber")
                    )
                    Tab(
                        selected = showSavedTranscriptsTab,
                        onClick = { showSavedTranscriptsTab = true },
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.LibraryBooks, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Nakala za Darasa (${meetingTranscripts.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        },
                        modifier = Modifier.testTag("tab_saved_transcripts")
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (!showSavedTranscriptsTab) {
                    // =========================================================================
                    // VIEW 1: LIVE RECORDING & TRANSCRIPTION
                    // =========================================================================

                    // Permission warning banner if denied
                    if (permissionDeniedAlert) {
                        Surface(
                            color = RoseContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = RoseAccent)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Ruhusa ya Maikrofoni inahitajika ili kurekodi mazungumzo ya mkutano.",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = RoseAccent,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                            }
                        }
                    }

                    // Recording status card with live audio visualization
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isListening) Color(0xFFF0FDF4) else SurfaceVariantLight
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            // Explicit participant consent checkbox
                            Surface(
                                color = if (showConsentRequiredHint && !recordingConsentGranted) RoseContainer.copy(alpha = 0.6f) else IndigoContainer.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 10.dp)
                                    .clickable {
                                        recordingConsentGranted = !recordingConsentGranted
                                        if (recordingConsentGranted) showConsentRequiredHint = false
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = recordingConsentGranted,
                                        onCheckedChange = {
                                            recordingConsentGranted = it
                                            if (it) showConsentRequiredHint = false
                                        }
                                    )
                                    Text(
                                        text = "Ninathibitisha washiriki wa mkutano wamejulishwa na kuridhia maneno ya kipindi kunukuliwa (maandishi pekee yanahifadhiwa).",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = if (showConsentRequiredHint && !recordingConsentGranted) RoseAccent else TextPrimaryDark
                                        )
                                    )
                                }
                            }

                            // Pulsing Mic Button
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .scale(if (isListening) pulseScale else 1f)
                                    .clip(CircleShape)
                                    .background(
                                        if (isListening) {
                                            Brush.linearGradient(listOf(RoseAccent, Color(0xFFE11D48)))
                                        } else if (recordingConsentGranted) {
                                            Brush.linearGradient(listOf(EmeraldAccent, Color(0xFF047857)))
                                        } else {
                                            Brush.linearGradient(listOf(TextMutedDark, TextSecondaryDark))
                                        }
                                    )
                                    .clickable {
                                        if (isListening) {
                                            transcriber.stopListening()
                                        } else if (!recordingConsentGranted) {
                                            showConsentRequiredHint = true
                                        } else {
                                            val hasPermission = ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.RECORD_AUDIO
                                            ) == PackageManager.PERMISSION_GRANTED

                                            if (hasPermission) {
                                                transcriber.startListening(selectedLanguage)
                                            } else {
                                                recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            }
                                        }
                                    }
                                    .testTag("toggle_mic_record_btn"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isListening) Icons.Default.Mic else Icons.Default.MicNone,
                                    contentDescription = if (isListening) "Simamisha kurekodi" else "Anza kurekodi",
                                    tint = Color.White,
                                    modifier = Modifier.size(36.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Text(
                                text = if (isListening) "Maikrofoni inasikiliza moja kwa moja..." else "Bonyeza maikrofoni kuanza kurekodi",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = if (isListening) RoseAccent else TextPrimaryDark
                                )
                            )

                            // Language Selector & Status
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = statusMsg,
                                    style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )

                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilterChip(
                                        selected = selectedLanguage == "sw-TZ",
                                        onClick = {
                                            selectedLanguage = "sw-TZ"
                                            if (isListening) {
                                                transcriber.stopListening()
                                                transcriber.startListening("sw-TZ")
                                            }
                                        },
                                        label = { Text("Kiswahili", fontSize = 11.sp) },
                                        modifier = Modifier.testTag("chip_lang_sw")
                                    )
                                    FilterChip(
                                        selected = selectedLanguage == "en-US",
                                        onClick = {
                                            selectedLanguage = "en-US"
                                            if (isListening) {
                                                transcriber.stopListening()
                                                transcriber.startListening("en-US")
                                            }
                                        },
                                        label = { Text("English", fontSize = 11.sp) },
                                        modifier = Modifier.testTag("chip_lang_en")
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Live Partial Speech Preview
                    AnimatedVisibility(visible = partialText.isNotBlank()) {
                        Surface(
                            color = AmberContainer.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    color = AmberGold,
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "...$partialText",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = TextPrimaryDark,
                                        fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                                    )
                                )
                            }
                        }
                    }

                    // Editable Transcript Text Area
                    Text(
                        text = "Maandishi Yaliyotafsiriwa (Transcribed Text):",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = TextPrimaryDark
                        )
                    )

                    OutlinedTextField(
                        value = editableTranscriptText,
                        onValueChange = {
                            editableTranscriptText = it
                            transcriber.setFullTranscript(it)
                        },
                        placeholder = {
                            Text(
                                "Maandishi ya hotuba ya mkutano yatajitokeza hapa kiotomatiki unapozungumza kwenye kipaza sauti..."
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(vertical = 6.dp)
                            .testTag("transcript_text_input"),
                        shape = RoundedCornerShape(14.dp)
                    )

                    // Quick Helpers & Actions
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = {
                                editableTranscriptText = ""
                                transcriber.clearTranscript()
                            },
                            enabled = editableTranscriptText.isNotBlank(),
                            modifier = Modifier.testTag("clear_transcript_btn")
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Futa", fontSize = 12.sp)
                        }

                        // Preset Animal Health topics helper for quick emulation testing
                        TextButton(
                            onClick = {
                                val sampleSpeech = when ((1..3).random()) {
                                    1 -> "Dkt. Mwambingu ameeleza taratibu za kutibu homa ya mapafu kwa mbuzi (CCPP) kwa kutumia dawa za Tylosin na Oxytetracycline."
                                    2 -> "Katika somo la AHP 107, mwalimu amesisitiza umuhimu wa uwiano wa protini kwenye chakula cha ng'ombe wa maziwa kufikia asilimia 16."
                                    else -> "Wanafunzi wote wanatakiwa kurekodi uzito wa kuku wa nyama (Broilers) kila mwisho wa juma kwa ajili ya taarifa ya utafiti."
                                }
                                transcriber.appendSampleSpeech(sampleSpeech)
                                editableTranscriptText = transcriber.confirmedTranscript.value
                            },
                            modifier = Modifier.testTag("sample_speech_helper_btn")
                        ) {
                            Icon(Icons.Default.AutoFixHigh, contentDescription = null, tint = EmeraldAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Weka Mfano wa Sauti", fontSize = 12.sp, color = EmeraldAccent)
                        }
                    }

                    // Save to Firestore Button
                    Button(
                        onClick = {
                            val textToSave = editableTranscriptText.trim()
                            if (textToSave.isNotBlank()) {
                                viewModel.saveMeetingTranscript(
                                    meetingId = meeting.id,
                                    meetingTitle = meeting.title,
                                    courseCode = meeting.courseCode ?: "AHP",
                                    text = textToSave,
                                    isSummary = false,
                                    language = if (selectedLanguage.startsWith("sw")) "sw" else "en"
                                )
                                showSavedTranscriptsTab = true
                            }
                        },
                        enabled = editableTranscriptText.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("save_transcript_firestore_btn")
                    ) {
                        Icon(Icons.Default.CloudUpload, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Hifadhi Nakala kwenye Firestore",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }

                } else {
                    // =========================================================================
                    // VIEW 2: SAVED MEETING TRANSCRIPTS IN FIRESTORE
                    // =========================================================================
                    if (meetingTranscripts.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    Icons.Default.Notes,
                                    contentDescription = null,
                                    tint = TextMutedDark,
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "Bado hakuna nakala ya sauti iliyohifadhiwa kwa kikao hiki.",
                                    style = MaterialTheme.typography.bodyMedium.copy(color = TextSecondaryDark),
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Rudi kwenye kichupo cha 'Kinasa Sauti' kurekodi mazungumzo ya mkutano.",
                                    style = MaterialTheme.typography.bodySmall.copy(color = TextMutedDark),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(meetingTranscripts) { transcript ->
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = SurfaceVariantLight),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    imageVector = Icons.Default.RecordVoiceOver,
                                                    contentDescription = null,
                                                    tint = IndigoPrimary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = transcript.authorName,
                                                    style = MaterialTheme.typography.labelMedium.copy(
                                                        fontWeight = FontWeight.Bold,
                                                        color = TextPrimaryDark
                                                    )
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Surface(
                                                    color = if (transcript.authorRole.isAdmin) EmeraldContainer else IndigoContainer,
                                                    shape = RoundedCornerShape(6.dp)
                                                ) {
                                                    Text(
                                                        text = if (transcript.authorRole.isAdmin) "Mwalimu" else "Mwanafunzi",
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = if (transcript.authorRole.isAdmin) EmeraldAccent else IndigoPrimary,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }

                                            Text(
                                                text = transcript.timestampDisplay,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    color = TextMutedDark,
                                                    fontSize = 10.sp
                                                )
                                            )
                                        }

                                        Spacer(modifier = Modifier.height(8.dp))

                                        Text(
                                            text = transcript.text,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                color = TextPrimaryDark,
                                                lineHeight = 20.sp
                                            )
                                        )

                                        Spacer(modifier = Modifier.height(8.dp))

                                        // Action buttons: Post to Group Chat / Delete
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.End,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            TextButton(
                                                onClick = {
                                                    viewModel.sendChatMessage(
                                                        text = "📢 [Nakala ya Mkutano: ${meeting.title}]\n\n${transcript.text}"
                                                    )
                                                    onDismiss()
                                                }
                                            ) {
                                                Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Tuma Kwenye Chat", fontSize = 11.sp)
                                            }

                                            IconButton(
                                                onClick = {
                                                    viewModel.deleteMeetingTranscript(transcript.id)
                                                },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.Delete,
                                                    contentDescription = "Futa",
                                                    tint = TextMutedDark,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedButton(
                        onClick = { showSavedTranscriptsTab = false },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Rekodi Nakala Mpya kwa Sauti")
                    }
                }
            }
        }
    }
}
