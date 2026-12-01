package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.data.model.*
import com.example.data.repository.MediaStorageManager
import com.example.ui.ClassroomViewModel
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun DiscussionAndMeetingsScreen(
    viewModel: ClassroomViewModel,
    modifier: Modifier = Modifier,
    onOpenOwnProfile: (() -> Unit)? = null
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Chat, 1 = Meetings, 2 = Transcripts
    val messages by viewModel.chatMessages.collectAsState()
    val meetings by viewModel.meetings.collectAsState()
    val currentUser by viewModel.currentUser.collectAsState()
    val studentProfile by viewModel.studentProfile.collectAsState()
    val students by viewModel.students.collectAsState()
    val transcripts by viewModel.transcripts.collectAsState()

    var showScheduleDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BackgroundLight)
    ) {
        // Tab header
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = SurfaceLight,
            contentColor = IndigoPrimary
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Mazungumzo", fontWeight = FontWeight.Bold)
                    }
                },
                modifier = Modifier.testTag("tab_group_chat")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.VideoCall, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Mikutano (${meetings.size})", fontWeight = FontWeight.Bold)
                    }
                },
                modifier = Modifier.testTag("tab_meetings")
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Nakala (${transcripts.size})", fontWeight = FontWeight.Bold)
                    }
                },
                modifier = Modifier.testTag("tab_transcripts")
            )
        }

        val isDiscussionProtected by viewModel.isDiscussionProtectedWithPin.collectAsState()
        Surface(
            color = if (isDiscussionProtected) RoseContainer.copy(alpha = 0.5f) else SurfaceVariantLight,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (isDiscussionProtected) Icons.Default.Lock else Icons.Default.LockOpen,
                        contentDescription = null,
                        tint = if (isDiscussionProtected) RoseAccent else IndigoPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isDiscussionProtected) "Mazungumzo Yamewekewa Ulinzi wa PIN" else "Mazungumzo ya Darasa (Wazi)",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = if (isDiscussionProtected) RoseAccent else TextSecondaryDark
                        )
                    )
                }

                TextButton(
                    onClick = { viewModel.toggleDiscussionPinProtection(!isDiscussionProtected) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier
                        .height(28.dp)
                        .testTag("toggle_discussion_pin_protection")
                ) {
                    Text(
                        text = if (isDiscussionProtected) "Zima PIN" else "Weka PIN",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isDiscussionProtected) RoseAccent else IndigoPrimary
                    )
                }
            }
        }

        val isUploading by viewModel.isUploading.collectAsState()
        val uploadProgress by viewModel.uploadProgress.collectAsState()

        when (selectedTab) {
            0 -> {
                val context = LocalContext.current
                // Group Chat WhatsApp Style
                WhatsAppStyleChatView(
                    messages = messages,
                    currentUser = currentUser,
                    activeMembersCount = students.count { it.status == StudentStatus.ACTIVE } + 1,
                    isUploading = isUploading,
                    uploadProgress = uploadProgress ?: 0f,
                    students = students,
                    currentStudentProfile = studentProfile,
                    onOpenOwnProfile = onOpenOwnProfile,
                    onSendMessage = { text, attType, attTitle ->
                        viewModel.sendChatMessage(text, attType, attTitle, context)
                    },
                    onUploadAndSendFile = { uri, caption ->
                        viewModel.uploadAndSendChatAttachment(context, uri, caption)
                    },
                    onDeleteMessage = { viewModel.deleteChatMessage(it) },
                    onReportMessage = { viewModel.reportChatMessage(it) }
                )
            }
            1 -> {
                // Chronological Meeting Schedule & Virtual Study Rooms
                ChronologicalMeetingsView(
                    viewModel = viewModel,
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                // Audio discussion transcripts directly stored in Cloud Firestore
                MeetingTranscriptsTabContent(
                    viewModel = viewModel,
                    transcripts = transcripts,
                    meetings = meetings,
                    onShareToChat = { transcriptText ->
                        viewModel.sendChatMessage(text = transcriptText)
                        selectedTab = 0
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }

    val context = androidx.compose.ui.platform.LocalContext.current

    if (showScheduleDialog) {
        ScheduleMeetingDialog(
            onDismiss = { showScheduleDialog = false },
            onConfirm = { title, desc, time, duration, platform, link ->
                viewModel.scheduleMeeting(title, desc, time, duration, platform, link, context = context)
                showScheduleDialog = false
            }
        )
    }
}

@Composable
fun WhatsAppStyleChatView(
    messages: List<ChatMessage>,
    currentUser: CurrentUser?,
    activeMembersCount: Int,
    onSendMessage: (String, MaterialType?, String?) -> Unit,
    isUploading: Boolean = false,
    uploadProgress: Float = 0f,
    onUploadAndSendFile: ((Uri, String) -> Unit)? = null,
    onDeleteMessage: ((String) -> Unit)? = null,
    onReportMessage: ((String) -> Unit)? = null,
    students: List<StudentMember> = emptyList(),
    currentStudentProfile: StudentProfile? = null,
    onOpenOwnProfile: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var textInput by remember { mutableStateOf("") }
    var showAttachmentMenu by remember { mutableStateOf(false) }
    var pendingFileUri by remember { mutableStateOf<Uri?>(null) }
    var pendingFileName by remember { mutableStateOf("") }
    var pendingFileType by remember { mutableStateOf<MaterialType?>(null) }
    var viewingChatVideoUrl by remember { mutableStateOf<ChatMessage?>(null) }
    var inspectedMember by remember { mutableStateOf<ChatMemberPreviewInfo?>(null) }

    fun resolveMemberPreview(
        senderId: String,
        senderName: String,
        senderRole: UserRole,
        isMe: Boolean
    ): ChatMemberPreviewInfo {
        if (isMe && currentUser != null) {
            return ChatMemberPreviewInfo(
                id = currentUser.id,
                name = currentStudentProfile?.name?.ifBlank { currentUser.name } ?: currentUser.name,
                role = currentUser.role,
                regNumber = currentStudentProfile?.regNumber?.ifBlank { currentUser.regNumber } ?: currentUser.regNumber,
                year = currentStudentProfile?.academicYear ?: 1,
                bio = currentStudentProfile?.bio?.ifBlank { currentUser.bio } ?: currentUser.bio,
                specialization = currentStudentProfile?.specialization?.ifBlank { currentUser.specialization } ?: currentUser.specialization,
                email = currentStudentProfile?.email?.ifBlank { currentUser.email } ?: currentUser.email,
                phone = currentStudentProfile?.phone?.ifBlank { currentUser.phone } ?: currentUser.phone,
                avatarId = currentStudentProfile?.avatarId ?: currentUser.avatarId,
                profilePhotoUri = currentStudentProfile?.profilePhotoUri ?: currentUser.profilePhotoUri,
                isCurrentUser = true,
                showPhone = currentStudentProfile?.showPhoneInProfile ?: false,
                showEmail = currentStudentProfile?.showEmailInProfile ?: true
            )
        }
        val matched = students.firstOrNull {
            (senderId.isNotBlank() && it.id == senderId) || it.name.equals(senderName, ignoreCase = true)
        }
        return ChatMemberPreviewInfo(
            id = matched?.id ?: senderId,
            name = matched?.name ?: senderName,
            role = matched?.role ?: senderRole,
            regNumber = matched?.regNumber.orEmpty(),
            year = matched?.year ?: 1,
            bio = matched?.bio.orEmpty(),
            specialization = matched?.specialization.orEmpty(),
            email = matched?.email.orEmpty(),
            phone = matched?.phone.orEmpty(),
            avatarId = matched?.avatarId ?: "avatar_cow",
            profilePhotoUri = matched?.profilePhotoUri,
            isCurrentUser = false,
            showPhone = matched?.showPhoneInProfile ?: false,
            showEmail = matched?.showEmailInProfile ?: true
        )
    }

    // Voice note recording state
    var isRecordingVoice by remember { mutableStateOf(false) }
    var activeRecorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var activeRecordFile by remember { mutableStateOf<File?>(null) }
    var recordStartTimeMs by remember { mutableLongStateOf(0L) }
    var recordElapsedMs by remember { mutableLongStateOf(0L) }
    var amplitudeHistory by remember { mutableStateOf(List(16) { 0.15f }) }

    fun startVoiceRecordingNow() {
        stopAndReleaseRecorder(activeRecorder)
        activeRecorder = null
        runCatching {
            val (rec, outFile) = createAndStartVoiceRecorder(context)
            activeRecorder = rec
            activeRecordFile = outFile
            recordStartTimeMs = System.currentTimeMillis()
            recordElapsedMs = 0L
            amplitudeHistory = List(16) { 0.15f }
            showAttachmentMenu = false
            isRecordingVoice = true
        }.onFailure { err ->
            stopAndReleaseRecorder(activeRecorder)
            activeRecorder = null
            activeRecordFile?.delete()
            activeRecordFile = null
            isRecordingVoice = false
            Toast.makeText(
                context,
                "Imeshindikana kuanza kurekodi sauti: ${err.localizedMessage ?: "Jaribu tena"}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    fun cancelVoiceRecording() {
        stopAndReleaseRecorder(activeRecorder)
        activeRecorder = null
        activeRecordFile?.let { runCatching { it.delete() } }
        activeRecordFile = null
        isRecordingVoice = false
        recordElapsedMs = 0L
    }

    fun stopAndSendVoiceRecording() {
        val recorder = activeRecorder
        val recordFile = activeRecordFile
        activeRecorder = null
        activeRecordFile = null
        isRecordingVoice = false
        recordElapsedMs = 0L

        stopAndReleaseRecorder(recorder)

        if (recordFile == null || !recordFile.exists() || recordFile.length() < 512L) {
            runCatching { recordFile?.delete() }
            Toast.makeText(context, "Rekodi ya sauti ni fupi sana, tafadhali rekodi tena.", Toast.LENGTH_SHORT).show()
            return
        }

        if (recordFile.length() > MediaStorageManager.MAX_FIRESTORE_CLOUD_BYTES) {
            runCatching { recordFile.delete() }
            Toast.makeText(context, "Rekodi ya sauti imezidi 12 MB.", Toast.LENGTH_LONG).show()
            return
        }

        if (onUploadAndSendFile != null) {
            onUploadAndSendFile(Uri.fromFile(recordFile), "")
        } else {
            runCatching { recordFile.delete() }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            stopAndReleaseRecorder(activeRecorder)
            activeRecorder = null
        }
    }

    LaunchedEffect(isRecordingVoice) {
        while (isRecordingVoice) {
            recordElapsedMs = (System.currentTimeMillis() - recordStartTimeMs).coerceAtLeast(0L)
            val amp = runCatching { activeRecorder?.maxAmplitude ?: 0 }.getOrDefault(0)
            val normalized = (amp.toFloat() / 16000f).coerceIn(0.14f, 1f)
            amplitudeHistory = amplitudeHistory.drop(1) + normalized
            delay(120L)
        }
    }

    val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startVoiceRecordingNow()
        } else {
            Toast.makeText(
                context,
                "Ruhusa ya kipaza sauti (Microphone) inahitajika ili kurekodi ujumbe wa sauti.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    val handlePickedUri: (Uri?) -> Unit = { uri ->
        if (uri != null) {
            val info = MediaStorageManager.inspectUri(context, uri)
            if (!info.mimeType.startsWith("image/", true) && info.sizeBytes > MediaStorageManager.MAX_FIRESTORE_CLOUD_BYTES) {
                Toast.makeText(
                    context,
                    "Faili ni kubwa (${info.sizeMb} MB). Kwa wingu la bure kwenye chat, tumia faili chini ya 12 MB au weka kiungo.",
                    Toast.LENGTH_LONG
                ).show()
            } else {
                pendingFileUri = uri
                pendingFileName = info.fileName
                pendingFileType = info.detectedType
            }
        }
    }

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = handlePickedUri
    )

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = handlePickedUri
    )

    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Chat Sub-header
        Surface(
            color = SurfaceVariantLight,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(EmeraldLight)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "$activeMembersCount Wapo Mtandaoni",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = TextSecondaryDark
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                if (currentUser != null) {
                    val ownPreview = resolveMemberPreview(
                        senderId = currentUser.id,
                        senderName = currentUser.name,
                        senderRole = currentUser.role,
                        isMe = true
                    )
                    Surface(
                        color = IndigoContainer,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { inspectedMember = ownPreview }
                            .testTag("chat_own_profile_chip")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 4.dp, end = 10.dp, top = 4.dp, bottom = 4.dp)
                        ) {
                            UserProfileAvatar(
                                name = ownPreview.name,
                                role = ownPreview.role,
                                profilePhotoUri = ownPreview.profilePhotoUri,
                                avatarId = ownPreview.avatarId,
                                size = 26.dp,
                                borderColor = IndigoPrimary.copy(alpha = 0.4f)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${ownPreview.name.substringBefore(" ")} • Wasifu",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = IndigoPrimary,
                                    fontWeight = FontWeight.Bold
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    Surface(
                        color = IndigoContainer,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = "Majadiliano ya Masomo",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = IndigoPrimary,
                                fontWeight = FontWeight.Bold
                            ),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }

        // Messages Stream
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            contentPadding = PaddingValues(vertical = 8.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            color = SurfaceLight,
                            shape = RoundedCornerShape(16.dp),
                            tonalElevation = 1.dp,
                            modifier = Modifier.widthIn(max = 320.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Forum,
                                    contentDescription = null,
                                    tint = EmeraldAccent,
                                    modifier = Modifier.size(32.dp)
                                )
                                Text(
                                    text = "Mazungumzo ya Darasa",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimaryDark
                                    )
                                )
                                Text(
                                    text = "Andika ujumbe, rekodi sauti (Voice Note), au ingiza picha, video, sauti na nyaraka chini.",
                                    style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
            items(messages, key = { it.id }) { message ->
                val isMe = currentUser != null && (message.senderId == currentUser.id || message.senderName == currentUser.name)
                val canDelete = isMe || currentUser?.role?.isAdmin == true
                val senderProfile = resolveMemberPreview(
                    senderId = message.senderId,
                    senderName = message.senderName,
                    senderRole = message.senderRole,
                    isMe = isMe
                )
                ChatBubble(
                    message = message,
                    isMe = isMe,
                    canDelete = canDelete,
                    senderProfile = senderProfile,
                    onClickProfile = { inspectedMember = senderProfile },
                    onDelete = { onDeleteMessage?.invoke(message.id) },
                    onReport = { onReportMessage?.invoke(message.id) },
                    onOpenAttachment = { msg ->
                        val url = msg.attachmentUrl
                        if (!url.isNullOrBlank()) {
                            when {
                                msg.attachmentType == MaterialType.VIDEO || msg.attachmentType == MaterialType.AUDIO -> {
                                    viewingChatVideoUrl = msg
                                }
                                url.startsWith(MediaStorageManager.FIRESTORE_CLOUD_PREFIX) -> {
                                    coroutineScope.launch {
                                        Toast.makeText(context, "Inaandaa faili...", Toast.LENGTH_SHORT).show()
                                        val file = MediaStorageManager.resolveCloudUriToLocalFile(
                                            context = context,
                                            cloudUrl = url,
                                            fileNameHint = msg.attachmentTitle ?: "chat_file"
                                        )
                                        if (file != null && file.exists()) {
                                            val mime = msg.attachmentMimeType?.takeIf { it.isNotBlank() }
                                                ?: MediaStorageManager.inferMimeType(file.name, msg.attachmentType ?: MaterialType.DOCUMENT)
                                            MediaStorageManager.openFileWithExternalApp(context, file, mime)
                                        } else {
                                            Toast.makeText(context, "Imeshindikana kufungua kiambatisho.", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                                else -> {
                                    MediaStorageManager.openUrlInBrowser(context, url)
                                }
                            }
                        } else {
                            Toast.makeText(context, "Faili hili lilitumwa kama ujumbe wa maandishi tu.", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }
        }

        // Upload progress indicator
        AnimatedVisibility(visible = isUploading) {
            Surface(color = IndigoContainer, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Inapakia kiambatisho...",
                            style = MaterialTheme.typography.labelSmall.copy(color = IndigoPrimary, fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "${(uploadProgress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall.copy(color = IndigoPrimary, fontWeight = FontWeight.Bold)
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { uploadProgress },
                        color = IndigoPrimary,
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp))
                    )
                }
            }
        }

        // Real picked file preview banner
        AnimatedVisibility(visible = pendingFileUri != null) {
            Surface(
                color = EmeraldContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = when (pendingFileType) {
                            MaterialType.VIDEO -> Icons.Default.PlayCircle
                            MaterialType.AUDIO -> Icons.Default.GraphicEq
                            MaterialType.PHOTO -> Icons.Default.Image
                            else -> Icons.Default.Description
                        },
                        contentDescription = null,
                        tint = EmeraldAccent
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = pendingFileName,
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = EmeraldAccent,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Ongeza ujumbe (hiari) kisha gusa Tuma",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = TextSecondaryDark,
                                fontSize = 10.sp
                            )
                        )
                    }
                    IconButton(
                        onClick = { pendingFileUri = null; pendingFileName = ""; pendingFileType = null },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Ondoa faili", tint = EmeraldAccent)
                    }
                }
            }
        }

        // WhatsApp-style Attachment Grid (Picha, Video, Sauti, Nyaraka)
        WhatsAppAttachmentPanel(
            visible = showAttachmentMenu && !isRecordingVoice,
            onPickPhoto = {
                showAttachmentMenu = false
                mediaPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onPickVideo = {
                showAttachmentMenu = false
                mediaPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                )
            },
            onPickAudio = {
                showAttachmentMenu = false
                documentPickerLauncher.launch(arrayOf("audio/*"))
            },
            onPickDocument = {
                showAttachmentMenu = false
                documentPickerLauncher.launch(
                    arrayOf(
                        "application/pdf",
                        "application/msword",
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                        "application/vnd.ms-powerpoint",
                        "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                        "application/vnd.ms-excel",
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                        "text/plain",
                        "*/*"
                    )
                )
            },
            onDismiss = { showAttachmentMenu = false }
        )

        // Bottom Input Row (WhatsApp style: Attachment + Message Field + Quick Photo + Mic/Send FAB)
        Surface(
            color = SurfaceLight,
            shadowElevation = 8.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (isRecordingVoice) {
                WhatsAppVoiceRecordingBar(
                    elapsedMillis = recordElapsedMs,
                    amplitudeLevels = amplitudeHistory,
                    onCancel = { cancelVoiceRecording() },
                    onStopAndSend = { stopAndSendVoiceRecording() }
                )
            } else {
                val canSend = textInput.isNotBlank() || pendingFileUri != null
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    // Rounded Message Composer Pill
                    Surface(
                        color = BackgroundLight,
                        shape = RoundedCornerShape(26.dp),
                        border = BorderStroke(1.dp, SurfaceVariantLight),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { showAttachmentMenu = !showAttachmentMenu },
                                enabled = !isUploading,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("chat_attachment_button")
                            ) {
                                Icon(
                                    imageVector = if (showAttachmentMenu) Icons.Default.Close else Icons.Default.AttachFile,
                                    contentDescription = "Ingiza faili au media",
                                    tint = if (showAttachmentMenu) RoseAccent else IndigoPrimary
                                )
                            }

                            TextField(
                                value = textInput,
                                onValueChange = {
                                    textInput = it
                                    if (showAttachmentMenu) showAttachmentMenu = false
                                },
                                placeholder = {
                                    Text(
                                        text = if (pendingFileUri != null) "Andika maelezo ya faili..." else "Andika ujumbe...",
                                        color = TextMutedDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                maxLines = 4,
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                    disabledContainerColor = Color.Transparent,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent,
                                    disabledIndicatorColor = Color.Transparent,
                                    focusedTextColor = TextPrimaryDark,
                                    unfocusedTextColor = TextPrimaryDark
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("chat_message_input")
                            )

                            if (textInput.isBlank() && pendingFileUri == null) {
                                IconButton(
                                    onClick = {
                                        showAttachmentMenu = false
                                        mediaPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    enabled = !isUploading,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("chat_quick_photo_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PhotoCamera,
                                        contentDescription = "Chagua picha haraka",
                                        tint = TextSecondaryDark,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    // Dynamic Send / Voice Mic FAB (WhatsApp pattern)
                    FloatingActionButton(
                        onClick = {
                            if (isUploading) return@FloatingActionButton
                            if (canSend) {
                                val pickedUri = pendingFileUri
                                if (pickedUri != null && onUploadAndSendFile != null) {
                                    val caption = textInput.trim()
                                    textInput = ""
                                    pendingFileUri = null
                                    pendingFileName = ""
                                    pendingFileType = null
                                    showAttachmentMenu = false
                                    onUploadAndSendFile(pickedUri, caption)
                                } else if (textInput.isNotBlank()) {
                                    onSendMessage(textInput.trim(), null, null)
                                    textInput = ""
                                    showAttachmentMenu = false
                                    coroutineScope.launch {
                                        listState.animateScrollToItem(messages.size)
                                    }
                                }
                            } else {
                                val hasPerm = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasPerm) {
                                    startVoiceRecordingNow()
                                } else {
                                    recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        },
                        containerColor = if (isUploading) TextMutedDark else EmeraldAccent,
                        contentColor = Color.White,
                        shape = CircleShape,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag(if (canSend) "chat_send_button" else "chat_voice_record_button")
                    ) {
                        Icon(
                            imageVector = if (canSend) Icons.AutoMirrored.Filled.Send else Icons.Default.Mic,
                            contentDescription = if (canSend) "Tuma ujumbe" else "Rekodi sauti",
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }

    viewingChatVideoUrl?.let { msg ->
        val syntheticMaterial = MaterialItem(
            id = "chat_${msg.id}",
            courseId = "MAZUNGUMZO",
            semesterId = "CHAT",
            title = msg.attachmentTitle ?: "Faili ya Mazungumzo",
            description = msg.text,
            type = msg.attachmentType ?: MaterialType.VIDEO,
            urlOrPath = msg.attachmentUrl.orEmpty(),
            authorName = msg.senderName,
            authorRole = msg.senderRole,
            uploadedAt = msg.timestamp,
            mimeType = msg.attachmentMimeType.orEmpty()
        )
        LessonVideoPlayerDialog(
            material = syntheticMaterial,
            course = null,
            onDismiss = { viewingChatVideoUrl = null },
            userEmail = currentUser?.email.orEmpty()
        )
    }

    inspectedMember?.let { member ->
        ChatMemberProfileDialog(
            member = member,
            onEditOwnProfile = onOpenOwnProfile,
            onDismiss = { inspectedMember = null }
        )
    }
}

@Composable
fun ChatBubble(
    message: ChatMessage,
    isMe: Boolean,
    canDelete: Boolean = false,
    senderProfile: ChatMemberPreviewInfo? = null,
    onClickProfile: () -> Unit = {},
    onDelete: () -> Unit = {},
    onReport: () -> Unit = {},
    onOpenAttachment: (ChatMessage) -> Unit = {}
) {
    var showActionMenu by remember { mutableStateOf(false) }
    val hasAttachment = message.attachmentType != null
    val isShortSingleLineText = !hasAttachment &&
        message.text.isNotBlank() &&
        message.text.length <= 24 &&
        !message.text.contains('\n')

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMe) Alignment.End else Alignment.Start
    ) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start
        ) {
            if (!isMe) {
                UserProfileAvatar(
                    name = senderProfile?.name ?: message.senderName,
                    role = senderProfile?.role ?: message.senderRole,
                    profilePhotoUri = senderProfile?.profilePhotoUri,
                    avatarId = senderProfile?.avatarId ?: "avatar_cow",
                    size = 28.dp,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { onClickProfile() }
                        .testTag("chat_sender_avatar_${message.id}")
                )
                Spacer(modifier = Modifier.width(5.dp))
            }

            Box {
                Surface(
                    color = if (isMe) EmeraldContainer else SurfaceLight,
                    shape = RoundedCornerShape(
                        topStart = 14.dp,
                        topEnd = 14.dp,
                        bottomStart = if (isMe) 14.dp else 3.dp,
                        bottomEnd = if (isMe) 3.dp else 14.dp
                    ),
                    shadowElevation = 1.dp,
                    modifier = Modifier
                        .widthIn(min = 60.dp, max = 278.dp)
                        .clip(
                            RoundedCornerShape(
                                topStart = 14.dp,
                                topEnd = 14.dp,
                                bottomStart = if (isMe) 14.dp else 3.dp,
                                bottomEnd = if (isMe) 3.dp else 14.dp
                            )
                        )
                        .clickable {
                            if (canDelete || !isMe || !message.attachmentUrl.isNullOrBlank()) {
                                showActionMenu = true
                            }
                        }
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        // Incoming sender header (compact wrap-content, never fillMaxWidth)
                        if (!isMe) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable { onClickProfile() }
                                    .padding(bottom = 1.dp)
                            ) {
                                Text(
                                    text = senderProfile?.name ?: message.senderName,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = when (message.senderRole) {
                                            UserRole.SUPER_ADMIN, UserRole.ADMIN, UserRole.CO_ADMIN -> AmberGold
                                            UserRole.CR -> IndigoPrimary
                                            UserRole.STUDENT -> EmeraldAccent
                                        }
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 185.dp)
                                )
                                if (message.senderRole.isAdmin) {
                                    Surface(
                                        color = AmberGold,
                                        shape = RoundedCornerShape(3.dp)
                                    ) {
                                        Text(
                                            text = if (message.senderRole == UserRole.SUPER_ADMIN) "SUPER" else if (message.senderRole == UserRole.CO_ADMIN) "CO" else "ADMIN",
                                            color = Color.White,
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 3.dp, vertical = 0.5.dp)
                                        )
                                    }
                                } else if (message.senderRole == UserRole.CR) {
                                    Surface(
                                        color = IndigoPrimary,
                                        shape = RoundedCornerShape(3.dp)
                                    ) {
                                        Text(
                                            text = "CR",
                                            color = Color.White,
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 3.dp, vertical = 0.5.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Attached Material preview
                        if (hasAttachment) {
                            if (message.attachmentType == MaterialType.AUDIO && !message.attachmentUrl.isNullOrBlank()) {
                                WhatsAppVoiceNotePlayer(
                                    message = message,
                                    isMe = isMe,
                                    onOpenFullPlayer = onOpenAttachment
                                )
                            } else {
                                if (message.attachmentType == MaterialType.PHOTO && !message.attachmentUrl.isNullOrBlank()) {
                                    val bubbleContext = androidx.compose.ui.platform.LocalContext.current
                                    val chatImageModel by produceState<Any?>(
                                        initialValue = message.attachmentUrl.takeIf {
                                            !it.startsWith(MediaStorageManager.FIRESTORE_CLOUD_PREFIX)
                                        },
                                        key1 = message.id,
                                        key2 = message.attachmentUrl
                                    ) {
                                        val rawUrl = message.attachmentUrl
                                        value = if (rawUrl.startsWith(MediaStorageManager.FIRESTORE_CLOUD_PREFIX)) {
                                            MediaStorageManager.resolveCloudUriToLocalFile(
                                                context = bubbleContext,
                                                cloudUrl = rawUrl,
                                                fileNameHint = message.attachmentTitle ?: "${message.id}.jpg"
                                            )
                                        } else rawUrl
                                    }
                                    if (chatImageModel != null) {
                                        AsyncImage(
                                            model = chatImageModel,
                                            contentDescription = message.attachmentTitle ?: "Picha",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .width(232.dp)
                                                .height(148.dp)
                                                .padding(vertical = 2.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable { onOpenAttachment(message) }
                                        )
                                    }
                                }
                                if (message.attachmentType != MaterialType.PHOTO || message.attachmentUrl.isNullOrBlank()) {
                                    Surface(
                                        color = Color.Black.copy(alpha = 0.06f),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .width(232.dp)
                                            .padding(vertical = 2.dp)
                                            .clickable { onOpenAttachment(message) }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = when (message.attachmentType) {
                                                    MaterialType.VIDEO -> Icons.Default.PlayCircle
                                                    MaterialType.AUDIO -> Icons.Default.GraphicEq
                                                    MaterialType.PHOTO -> Icons.Default.Image
                                                    else -> Icons.Default.Description
                                                },
                                                contentDescription = null,
                                                tint = IndigoPrimary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = message.attachmentTitle ?: "Kiambatisho",
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = TextPrimaryDark
                                                    ),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (!message.attachmentUrl.isNullOrBlank()) {
                                                    Text(
                                                        text = if (message.attachmentType == MaterialType.VIDEO) "Gusa kucheza" else "Gusa kufungua",
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            color = IndigoPrimary,
                                                            fontSize = 9.sp
                                                        )
                                                    )
                                                }
                                            }
                                            if (!message.attachmentUrl.isNullOrBlank()) {
                                                Icon(
                                                    imageVector = Icons.Default.OpenInNew,
                                                    contentDescription = null,
                                                    tint = IndigoPrimary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (isShortSingleLineText) {
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = message.text,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = TextPrimaryDark,
                                        lineHeight = 19.sp
                                    ),
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Text(
                                    text = message.timestamp,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = TextMutedDark,
                                        fontSize = 9.sp
                                    )
                                )
                            }
                        } else {
                            if (message.text.isNotBlank()) {
                                Text(
                                    text = message.text,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = TextPrimaryDark,
                                        lineHeight = 19.sp
                                    )
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .padding(top = 1.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = message.timestamp,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = TextMutedDark,
                                        fontSize = 9.sp
                                    )
                                )
                                if (canDelete || !isMe) {
                                    Icon(
                                        imageVector = Icons.Default.MoreVert,
                                        contentDescription = "Chaguo za ujumbe",
                                        tint = TextMutedDark.copy(alpha = 0.7f),
                                        modifier = Modifier.size(11.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                DropdownMenu(
                    expanded = showActionMenu,
                    onDismissRequest = { showActionMenu = false }
                ) {
                    if (!message.attachmentUrl.isNullOrBlank()) {
                        DropdownMenuItem(
                            text = { Text("Fungua / Pakua Faili") },
                            leadingIcon = { Icon(Icons.Default.OpenInNew, contentDescription = null, tint = IndigoPrimary) },
                            onClick = {
                                showActionMenu = false
                                onOpenAttachment(message)
                            }
                        )
                    }
                    if (canDelete) {
                        DropdownMenuItem(
                            text = { Text("Futa Ujumbe", color = RoseAccent) },
                            leadingIcon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = RoseAccent) },
                            onClick = {
                                showActionMenu = false
                                onDelete()
                            }
                        )
                    }
                    if (!isMe) {
                        DropdownMenuItem(
                            text = { Text("Ripoti Ujumbe") },
                            leadingIcon = { Icon(Icons.Default.Flag, contentDescription = null, tint = AmberGold) },
                            onClick = {
                                showActionMenu = false
                                onReport()
                            }
                        )
                    }
                }
            }

            if (isMe) {
                Spacer(modifier = Modifier.width(5.dp))
                UserProfileAvatar(
                    name = senderProfile?.name ?: message.senderName,
                    role = senderProfile?.role ?: message.senderRole,
                    profilePhotoUri = senderProfile?.profilePhotoUri,
                    avatarId = senderProfile?.avatarId ?: "avatar_cow",
                    size = 24.dp,
                    borderColor = EmeraldAccent.copy(alpha = 0.4f),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { onClickProfile() }
                        .testTag("chat_self_avatar_${message.id}")
                )
            }
        }
    }
}

@Composable
fun MeetingsListView(
    meetings: List<ClassMeeting>,
    currentUser: CurrentUser?,
    onScheduleMeeting: () -> Unit
) {
    Scaffold(
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onScheduleMeeting,
                containerColor = IndigoPrimary,
                contentColor = Color.White,
                icon = { Icon(Icons.Default.AddComment, contentDescription = null) },
                text = { Text("Ratiba Mkutano Mpya", fontWeight = FontWeight.Bold) },
                modifier = Modifier.testTag("schedule_meeting_fab")
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = IndigoContainer),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Groups, contentDescription = null, tint = IndigoPrimary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Mikutano ya Majadiliano ya Darasa",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = IndigoPrimary
                                )
                            )
                        }
                        Text(
                            text = "Vikao vya sauti au video kupitia Google Meet, Zoom au mfumo wa darasa kwa ajili ya kupitia topics ngumu za kila semester.",
                            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark),
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }

            items(meetings) { meeting ->
                MeetingItemCard(meeting = meeting)
            }

            item {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
fun MeetingItemCard(meeting: ClassMeeting) {
    val context = LocalContext.current
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceLight),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (meeting.isLive) {
                    Surface(
                        color = RoseContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(RoseAccent)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "KIKAO KINAENDELEA",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = RoseAccent
                                )
                            )
                        }
                    }
                } else {
                    Surface(
                        color = SurfaceVariantLight,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "KIMEANDALIWA",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = TextSecondaryDark
                            ),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Surface(
                    color = IndigoContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = meeting.platform,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = IndigoPrimary
                        ),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = meeting.title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = TextPrimaryDark
                )
            )

            Text(
                text = meeting.description,
                style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark),
                modifier = Modifier.padding(top = 4.dp)
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Schedule, contentDescription = null, tint = TextMutedDark, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = meeting.scheduledTime,
                    style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark, fontWeight = FontWeight.Medium)
                )

                Spacer(modifier = Modifier.width(12.dp))
                Icon(Icons.Default.Person, contentDescription = null, tint = TextMutedDark, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Mwenyekiti: ${meeting.hostName}",
                    style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Button(
                onClick = { MediaStorageManager.openUrlInBrowser(context, meeting.meetLink) },
                enabled = meeting.meetLink.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (meeting.isLive) RoseAccent else IndigoPrimary
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.VideoCall, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (meeting.isLive) "Jiunge na Mkutano Sasa (Live)" else "Fungua Kiungo cha Mkutano",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun ScheduleMeetingDialog(
    onDismiss: () -> Unit,
    onConfirm: (title: String, desc: String, time: String, duration: String, platform: String, link: String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var time by remember { mutableStateOf("Leo saa 11:00 Jioni") }
    var duration by remember { mutableStateOf("Dakika 60") }
    var platform by remember { mutableStateOf("Google Meet") }
    var link by remember { mutableStateOf("https://meet.google.com/study-session") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ratiba Mkutano wa Majadiliano") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Mada ya Mkutano (Title)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Madhumuni na Agenda ya Kikao") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = time,
                    onValueChange = { time = it },
                    label = { Text("Tarehe & Saa ya Kuanza") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = platform,
                    onValueChange = { platform = it },
                    label = { Text("Jukwaa (Google Meet / Zoom)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = link,
                    onValueChange = { link = it },
                    label = { Text("Kiungo cha Kujiunga (Meeting Link)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isNotBlank()) {
                        onConfirm(title.trim(), desc.trim(), time.trim(), duration.trim(), platform.trim(), link.trim())
                    }
                },
                enabled = title.isNotBlank()
            ) {
                Text("Weka Ratiba")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Ghairi")
            }
        }
    )
}

@Composable
fun MeetingTranscriptsTabContent(
    viewModel: ClassroomViewModel,
    transcripts: List<MeetingTranscript>,
    meetings: List<ClassMeeting>,
    onShareToChat: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val currentUser by viewModel.currentUser.collectAsState()
    val isAdminOrCr = currentUser?.role?.isAdmin == true || currentUser?.role == UserRole.CR

    var searchQuery by remember { mutableStateOf("") }
    var selectedMeetingForRecording by remember { mutableStateOf<ClassMeeting?>(null) }
    var showSelectMeetingDialog by remember { mutableStateOf(false) }

    val filteredTranscripts = remember(transcripts, searchQuery) {
        if (searchQuery.isBlank()) transcripts
        else {
            transcripts.filter {
                it.meetingTitle.contains(searchQuery, ignoreCase = true) ||
                        it.text.contains(searchQuery, ignoreCase = true) ||
                        it.authorName.contains(searchQuery, ignoreCase = true) ||
                        (it.courseCode?.contains(searchQuery, ignoreCase = true) == true)
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Spacer(modifier = Modifier.height(12.dp))

                // Hero Banner
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = IndigoContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(IndigoPrimary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.RecordVoiceOver,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = "Nakala za Sauti (Firestore Synced)",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = IndigoPrimary
                                        )
                                    )
                                    Text(
                                        text = "Ubadilishaji wa sauti kuwa maandishi papo hapo",
                                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = "Rekodi mijadala ya darasa, masomo ya vitendo vya mifugo (SUZA Animal Health & Production), na mikutano ya mtandaoni kwa Kiswahili au Kiingereza. Nakala huhifadhiwa moja kwa moja kwenye Cloud Firestore kwa rejea ya wote.",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = TextPrimaryDark,
                                lineHeight = 18.sp
                            )
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Button(
                            onClick = {
                                if (meetings.isNotEmpty()) {
                                    showSelectMeetingDialog = true
                                } else {
                                    // Fallback to a general discussion session meeting object
                                    selectedMeetingForRecording = ClassMeeting(
                                        id = "adhoc_${System.currentTimeMillis()}",
                                        title = "Mjadala Mkuu wa Darasa (Animal Health)",
                                        description = "Mazungumzo ya ana kwa ana na maswali ya wanafunzi",
                                        scheduledTime = "Leo, 17:00",
                                        scheduledDateEpochMs = System.currentTimeMillis(),
                                        dateDisplay = "Leo",
                                        timeDisplay = "Sasa",
                                        duration = "Dakika 45",
                                        platform = "Darasa la Ana kwa Ana",
                                        meetLink = "https://suza.ac.tz",
                                        hostName = currentUser?.name ?: "Mwanafunzi"
                                    )
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("btn_record_new_transcript")
                        ) {
                            Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Anza Kurekodi Sauti kwa Maikrofoni", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Search Bar
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Tafuta nakala ya mkutano, mada, au maneno...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextMutedDark) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "Futa")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = SurfaceLight,
                        unfocusedContainerColor = SurfaceLight
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("transcript_search_input")
                )
            }

            // Transcript Items
            if (filteredTranscripts.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.Hearing,
                                contentDescription = null,
                                tint = TextMutedDark,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (searchQuery.isBlank()) "Bado Hakuna Nakala Zilizorekodiwa" else "Hakuna nakala inayofanana na utafutaji",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "Bonyeza kitufe cha kurekodi hapo juu au alama ya maikrofoni kwenye kadi yoyote ya mkutano ili kuanza kurekodi maelezo na maelekezo ya mwalimu.",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = TextSecondaryDark,
                                    textAlign = TextAlign.Center
                                ),
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
            } else {
                items(filteredTranscripts, key = { it.id }) { transcript ->
                    TranscriptCardItem(
                        transcript = transcript,
                        canDelete = isAdminOrCr || currentUser?.name == transcript.authorName,
                        onCopy = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = ClipData.newPlainText("Nakala ya Mkutano", transcript.text)
                            clipboard.setPrimaryClip(clip)
                            Toast.makeText(context, "Nakala imenakiliwa kwenye clipboard!", Toast.LENGTH_SHORT).show()
                        },
                        onShareToChat = {
                            onShareToChat("📢 [Nakala ya Sauti - ${transcript.meetingTitle}]\n\n\"${transcript.text}\"\n\n— Imenakiliwa na ${transcript.authorName} (${transcript.timestampDisplay})")
                        },
                        onDelete = {
                            viewModel.deleteMeetingTranscript(transcript.id)
                            Toast.makeText(context, "Nakala imefutwa", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(48.dp))
            }
        }

        // Floating Action Button to record speech
        FloatingActionButton(
            onClick = {
                if (meetings.isNotEmpty()) {
                    showSelectMeetingDialog = true
                } else {
                    selectedMeetingForRecording = ClassMeeting(
                        id = "adhoc_${System.currentTimeMillis()}",
                        title = "Mjadala wa Darasa (Animal Health)",
                        description = "Mazungumzo na masomo ya vitendo",
                        scheduledTime = "Leo, 17:00",
                        scheduledDateEpochMs = System.currentTimeMillis(),
                        dateDisplay = "Leo",
                        timeDisplay = "Sasa",
                        duration = "Dakika 30",
                        platform = "Darasa la SUZA",
                        meetLink = "https://suza.ac.tz",
                        hostName = currentUser?.name ?: "Mwanafunzi"
                    )
                }
            },
            containerColor = RoseAccent,
            contentColor = Color.White,
            shape = CircleShape,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("fab_record_transcript")
        ) {
            Icon(Icons.Default.Mic, contentDescription = "Rekodi Sauti")
        }
    }

    // Modal to pick meeting to record for
    if (showSelectMeetingDialog) {
        AlertDialog(
            onDismissRequest = { showSelectMeetingDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.VideoCall, contentDescription = null, tint = IndigoPrimary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Chagua Mkutano wa Kurekodi", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(meetings.distinctBy { it.id }, key = { "pick_${it.id}" }) { meeting ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = SurfaceVariantLight,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showSelectMeetingDialog = false
                                    selectedMeetingForRecording = meeting
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = meeting.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Text(
                                        text = "${meeting.dateDisplay} • ${meeting.timeDisplay}",
                                        style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark)
                                    )
                                }
                                Icon(Icons.Default.Mic, contentDescription = null, tint = RoseAccent, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSelectMeetingDialog = false
                        selectedMeetingForRecording = ClassMeeting(
                            id = "adhoc_${System.currentTimeMillis()}",
                            title = "Mjadala wa Jumla wa Darasa (General Discussion)",
                            description = "Mazungumzo ya wazi ya wanafunzi na walimu",
                            scheduledTime = "Leo, 17:00",
                            scheduledDateEpochMs = System.currentTimeMillis(),
                            dateDisplay = "Leo",
                            timeDisplay = "Sasa",
                            duration = "Kikao Huria",
                            platform = "Darasa la SUZA",
                            meetLink = "https://suza.ac.tz",
                            hostName = currentUser?.name ?: "Mwanafunzi"
                        )
                    }
                ) {
                    Text("Mjadala wa Jumla (Bila Mkutano)")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSelectMeetingDialog = false }) {
                    Text("Ghairi")
                }
            }
        )
    }

    // Active Transcription Dialog
    if (selectedMeetingForRecording != null) {
        MeetingTranscriptionDialog(
            meeting = selectedMeetingForRecording!!,
            viewModel = viewModel,
            onDismiss = { selectedMeetingForRecording = null }
        )
    }
}

@Composable
private fun TranscriptCardItem(
    transcript: MeetingTranscript,
    canDelete: Boolean,
    onCopy: () -> Unit,
    onShareToChat: () -> Unit,
    onDelete: () -> Unit
) {
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceLight),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("transcript_item_${transcript.id}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = IndigoPrimary.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Icon(Icons.Default.EventNote, contentDescription = null, tint = IndigoPrimary, modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = transcript.meetingTitle,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = IndigoPrimary,
                                    fontWeight = FontWeight.Bold
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        color = if (transcript.language.contains("sw", ignoreCase = true)) EmeraldContainer else IndigoContainer,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = if (transcript.language.contains("sw", ignoreCase = true)) "Kiswahili" else "English",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (transcript.language.contains("sw", ignoreCase = true)) EmeraldAccent else IndigoPrimary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Text(
                    text = transcript.timestampDisplay,
                    style = MaterialTheme.typography.labelSmall.copy(color = TextMutedDark, fontSize = 11.sp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Author and Role
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Default.AccountCircle, contentDescription = null, tint = TextMutedDark, modifier = Modifier.size(16.dp))
                Text(
                    text = transcript.authorName,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                )
                Surface(
                    color = if (transcript.authorRole.isAdmin) EmeraldContainer else SurfaceVariantLight,
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        text = if (transcript.authorRole.isAdmin) "Mwalimu" else if (transcript.authorRole == UserRole.CR) "CR" else "Mwanafunzi",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (transcript.authorRole.isAdmin) EmeraldAccent else TextSecondaryDark,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Transcript text block
            Surface(
                color = SurfaceVariantLight,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = transcript.text,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = TextPrimaryDark,
                        lineHeight = 22.sp
                    ),
                    modifier = Modifier.padding(14.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Action row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = onCopy,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("transcript_copy_btn_${transcript.id}")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Nakili", fontSize = 12.sp)
                    }

                    TextButton(
                        onClick = onShareToChat,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("transcript_share_btn_${transcript.id}")
                    ) {
                        Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Tuma Kwenye Chat", fontSize = 12.sp)
                    }
                }

                if (canDelete) {
                    IconButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("transcript_delete_btn_${transcript.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Futa Nakala",
                            tint = RoseAccent.copy(alpha = 0.8f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Futa Nakala Hii?") },
            text = { Text("Je, una uhakika unataka kufuta nakala hii kutoka Cloud Firestore? Hatua hii haiwezi kurudishwa.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RoseAccent)
                ) {
                    Text("Futa")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Ghairi")
                }
            }
        )
    }
}
