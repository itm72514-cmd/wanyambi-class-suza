package com.example.ui.screens

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.border
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import coil.compose.AsyncImage
import com.example.data.model.ChatMessage
import com.example.data.model.UserRole
import com.example.data.repository.MediaStorageManager
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatChatAudioDuration(millis: Long): String {
    if (millis <= 0L) return "00:00"
    val totalSeconds = millis / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
}

fun nextVoicePlaybackSpeed(currentSpeed: Float): Float = when {
    currentSpeed < 1.25f -> 1.5f
    currentSpeed < 1.75f -> 2.0f
    else -> 1.0f
}

fun formatVoicePlaybackSpeed(speed: Float): String = when {
    speed >= 1.75f -> "2.0x"
    speed >= 1.25f -> "1.5x"
    else -> "1.0x"
}

/**
 * Creates and starts an ultra-compact mono AAC (.m4a) MediaRecorder (~2.5 KB/s)
 * for fast, low-MB WhatsApp-style voice notes.
 */
fun createAndStartVoiceRecorder(context: Context): Pair<MediaRecorder, File> {
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
    val outFile = File(context.cacheDir, "VoiceNote_$stamp.m4a")
    val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        MediaRecorder(context)
    } else {
        @Suppress("DEPRECATION")
        MediaRecorder()
    }
    recorder.apply {
        setAudioSource(MediaRecorder.AudioSource.MIC)
        setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        setAudioChannels(1)
        setAudioSamplingRate(16_000)
        setAudioEncodingBitRate(20_000)
        setOutputFile(outFile.absolutePath)
        prepare()
        start()
    }
    return Pair(recorder, outFile)
}

fun stopAndReleaseRecorder(recorder: MediaRecorder?) {
    if (recorder == null) return
    runCatching { recorder.stop() }
    runCatching { recorder.reset() }
    runCatching { recorder.release() }
}

/**
 * WhatsApp-style attachment grid panel for importing Photos, Videos, Audio, or Documents.
 */
@Composable
fun WhatsAppAttachmentPanel(
    visible: Boolean,
    onPickPhoto: () -> Unit,
    onPickVideo: () -> Unit,
    onPickAudio: () -> Unit,
    onPickDocument: () -> Unit,
    onDismiss: () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(expandFrom = Alignment.Bottom) + fadeIn(),
        exit = shrinkVertically(shrinkTowards = Alignment.Bottom) + fadeOut()
    ) {
        Surface(
            color = SurfaceLight,
            tonalElevation = 3.dp,
            shadowElevation = 6.dp,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Ingiza / Tuma Faili Kwenye Mazungumzo",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            color = TextPrimaryDark
                        )
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Funga menyu ya viambatisho",
                            tint = TextMutedDark,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    AttachmentGridItem(
                        icon = Icons.Default.Image,
                        label = "Picha",
                        subLabel = "Gallery",
                        containerColor = IndigoPrimary,
                        testTag = "chat_attach_photo",
                        onClick = onPickPhoto
                    )
                    AttachmentGridItem(
                        icon = Icons.Default.Videocam,
                        label = "Video",
                        subLabel = "MP4 / Clip",
                        containerColor = RoseAccent,
                        testTag = "chat_attach_video",
                        onClick = onPickVideo
                    )
                    AttachmentGridItem(
                        icon = Icons.Default.Headphones,
                        label = "Sauti",
                        subLabel = "MP3 / Audio",
                        containerColor = AmberGold,
                        testTag = "chat_attach_audio",
                        onClick = onPickAudio
                    )
                    AttachmentGridItem(
                        icon = Icons.Default.Description,
                        label = "Nyaraka",
                        subLabel = "PDF / Docs",
                        containerColor = EmeraldAccent,
                        testTag = "chat_attach_document",
                        onClick = onPickDocument
                    )
                }

                Text(
                    text = "Picha zinabanwa kiotomatiki • Faili nyingine kikomo ni 12 MB",
                    style = MaterialTheme.typography.labelSmall.copy(color = TextMutedDark),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun AttachmentGridItem(
    icon: ImageVector,
    label: String,
    subLabel: String,
    containerColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .defaultMinSize(minWidth = 56.dp, minHeight = 48.dp)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(containerColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.Bold,
                color = TextPrimaryDark
            ),
            maxLines = 1
        )
        Text(
            text = subLabel,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                color = TextMutedDark
            ),
            maxLines = 1
        )
    }
}

/**
 * Live WhatsApp-style Voice Recording bar replacing the input pill while recording.
 */
@Composable
fun WhatsAppVoiceRecordingBar(
    elapsedMillis: Long,
    amplitudeLevels: List<Float>,
    onCancel: () -> Unit,
    onStopAndSend: () -> Unit
) {
    val pulseTransition = rememberInfiniteTransition(label = "voice_pulse")
    val dotAlpha by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 550),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot_alpha"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Cancel / Discard Voice Note
        IconButton(
            onClick = onCancel,
            modifier = Modifier
                .size(48.dp)
                .testTag("chat_voice_cancel_button")
        ) {
            Icon(
                imageVector = Icons.Default.DeleteOutline,
                contentDescription = "Futa rekodi ya sauti",
                tint = RoseAccent,
                modifier = Modifier.size(26.dp)
            )
        }

        // Live Timer + Animated Waveform Pill
        Surface(
            color = RoseContainer.copy(alpha = 0.55f),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .alpha(dotAlpha)
                        .clip(CircleShape)
                        .background(RoseAccent)
                )
                Text(
                    text = formatChatAudioDuration(elapsedMillis),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = RoseAccent
                    )
                )

                // Mini live audio level bars
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    amplitudeLevels.forEach { level ->
                        val barHeight = (6f + level.coerceIn(0f, 1f) * 18f).dp
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(barHeight)
                                .clip(RoundedCornerShape(2.dp))
                                .background(RoseAccent.copy(alpha = 0.85f))
                        )
                    }
                }

                Text(
                    text = "Inarekodi...",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = TextSecondaryDark,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        // Stop & Send Voice Note
        FloatingActionButton(
            onClick = onStopAndSend,
            containerColor = EmeraldAccent,
            contentColor = Color.White,
            shape = CircleShape,
            modifier = Modifier
                .size(48.dp)
                .testTag("chat_voice_send_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Send,
                contentDescription = "Tuma ujumbe wa sauti",
                modifier = Modifier.size(21.dp)
            )
        }
    }
}

/**
 * WhatsApp-style inline playable Voice Note / Audio bubble inside ChatBubble.
 */
@Composable
fun WhatsAppVoiceNotePlayer(
    message: ChatMessage,
    isMe: Boolean,
    onOpenFullPlayer: (ChatMessage) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val rawUrl = message.attachmentUrl.orEmpty()
    val isVoiceNote = (message.attachmentTitle ?: "").startsWith("VoiceNote_", ignoreCase = true)

    var isLoading by remember(message.id) { mutableStateOf(false) }
    var isPlaying by remember(message.id) { mutableStateOf(false) }
    var currentMs by remember(message.id) { mutableLongStateOf(0L) }
    var totalMs by remember(message.id) { mutableLongStateOf(0L) }
    var playbackSpeed by remember(message.id) { mutableFloatStateOf(1.0f) }
    var mediaPlayer by remember(message.id) { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(message.id) {
        onDispose {
            runCatching {
                mediaPlayer?.let { mp ->
                    if (mp.isPlaying) mp.stop()
                    mp.release()
                }
            }
            mediaPlayer = null
        }
    }

    LaunchedEffect(isPlaying, mediaPlayer) {
        while (isPlaying && mediaPlayer != null) {
            val mp = mediaPlayer ?: break
            runCatching {
                if (mp.isPlaying) {
                    currentMs = mp.currentPosition.toLong().coerceAtLeast(0L)
                    if (mp.duration > 0) totalMs = mp.duration.toLong()
                }
            }
            delay(180L)
        }
    }

    fun applySpeedToPlayer(mp: MediaPlayer, speed: Float) {
        runCatching {
            mp.playbackParams = mp.playbackParams.setSpeed(speed)
        }
    }

    fun cyclePlaybackSpeed() {
        val next = nextVoicePlaybackSpeed(playbackSpeed)
        playbackSpeed = next
        val mp = mediaPlayer
        if (mp != null && isPlaying) {
            applySpeedToPlayer(mp, next)
        }
    }

    fun togglePlayback() {
        val existing = mediaPlayer
        if (existing != null) {
            runCatching {
                if (existing.isPlaying) {
                    existing.pause()
                    isPlaying = false
                } else {
                    existing.start()
                    applySpeedToPlayer(existing, playbackSpeed)
                    isPlaying = true
                }
            }.onFailure {
                isPlaying = false
            }
            return
        }

        if (rawUrl.isBlank() || isLoading) return
        isLoading = true
        coroutineScope.launch {
            val preparedSource: Uri? = if (rawUrl.startsWith(MediaStorageManager.FIRESTORE_CLOUD_PREFIX)) {
                val localFile = MediaStorageManager.resolveCloudUriToLocalFile(
                    context = context,
                    cloudUrl = rawUrl,
                    fileNameHint = message.attachmentTitle ?: "${message.id}.m4a"
                )
                localFile?.takeIf { it.exists() && it.length() > 0L }?.let { Uri.fromFile(it) }
            } else {
                Uri.parse(MediaStorageManager.normalizeExternalMediaUrl(rawUrl))
            }

            if (preparedSource == null) {
                isLoading = false
                Toast.makeText(context, "Imeshindikana kupakua sauti hii.", Toast.LENGTH_SHORT).show()
                return@launch
            }

            runCatching {
                val mp = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .build()
                    )
                    setDataSource(context, preparedSource)
                    setOnPreparedListener { readyPlayer ->
                        isLoading = false
                        totalMs = readyPlayer.duration.toLong().coerceAtLeast(0L)
                        readyPlayer.start()
                        applySpeedToPlayer(readyPlayer, playbackSpeed)
                        isPlaying = true
                    }
                    setOnCompletionListener {
                        isPlaying = false
                        currentMs = 0L
                        runCatching { it.seekTo(0) }
                    }
                    setOnErrorListener { _, _, _ ->
                        isLoading = false
                        isPlaying = false
                        Toast.makeText(context, "Hitilafu wakati wa kucheza sauti.", Toast.LENGTH_SHORT).show()
                        true
                    }
                    prepareAsync()
                }
                mediaPlayer = mp
            }.onFailure {
                isLoading = false
                Toast.makeText(context, "Imeshindikana kucheza sauti.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val accentColor = if (isMe) EmeraldAccent else IndigoPrimary

    Row(
        modifier = Modifier
            .widthIn(min = 196.dp, max = 236.dp)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .clickable(onClick = { togglePlayback() })
                .testTag("chat_voice_play_button_${message.id}"),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(accentColor),
                contentAlignment = Alignment.Center
            ) {
                when {
                    isLoading -> CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    isPlaying -> Icon(
                        imageVector = Icons.Default.Pause,
                        contentDescription = "Simamisha sauti",
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                    else -> Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Cheza sauti",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 4.dp)
        ) {
            Slider(
                value = if (totalMs > 0L) (currentMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f) else 0f,
                onValueChange = { fraction ->
                    val mp = mediaPlayer
                    if (mp != null && totalMs > 0L) {
                        val targetMs = (fraction * totalMs).toInt()
                        runCatching {
                            mp.seekTo(targetMs)
                            currentMs = targetMs.toLong()
                        }
                    }
                },
                colors = SliderDefaults.colors(
                    thumbColor = accentColor,
                    activeTrackColor = accentColor,
                    inactiveTrackColor = Color.Black.copy(alpha = 0.16f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(20.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        totalMs > 0L && isPlaying -> "${formatChatAudioDuration(currentMs)} / ${formatChatAudioDuration(totalMs)}"
                        totalMs > 0L -> formatChatAudioDuration(totalMs)
                        isVoiceNote -> "Sauti"
                        else -> message.attachmentTitle ?: "Sauti"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextSecondaryDark
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Surface(
                    color = accentColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { cyclePlaybackSpeed() }
                        .testTag("chat_voice_speed_button_${message.id}")
                ) {
                    Text(
                        text = formatVoicePlaybackSpeed(playbackSpeed),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = accentColor
                        ),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

fun resolveAvatarColor(avatarId: String, role: UserRole): Color {
    return when (avatarId) {
        "avatar_amina" -> Color(0xFF0F5C58)
        "avatar_peter" -> Color(0xFF157A74)
        "avatar_kelvin" -> Color(0xFF2563EB)
        "avatar_grace" -> Color(0xFFC81E4A)
        "avatar_rashid" -> Color(0xFFB45309)
        "avatar_superadmin" -> Color(0xFFD97706)
        "avatar_coadmin" -> Color(0xFF1E40AF)
        "avatar_fatma" -> Color(0xFF1B7F5C)
        else -> when (role) {
            UserRole.SUPER_ADMIN, UserRole.ADMIN, UserRole.CO_ADMIN -> AmberGold
            UserRole.CR -> IndigoPrimary
            UserRole.STUDENT -> EmeraldAccent
        }
    }
}

/**
 * Shared WhatsApp-style circular user avatar rendering either their uploaded photo
 * (including firestore://cloud_files/) or a color-coded preset avatar with initials.
 */
@Composable
fun UserProfileAvatar(
    name: String,
    role: UserRole,
    profilePhotoUri: String?,
    avatarId: String = "avatar_cow",
    size: Dp = 36.dp,
    borderColor: Color = Color.White.copy(alpha = 0.7f),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val resolvedModel by produceState<Any?>(
        initialValue = profilePhotoUri?.takeIf {
            it.startsWith("http", true) || it.startsWith("content://", true) || it.startsWith("file://", true)
        },
        key1 = profilePhotoUri
    ) {
        value = when {
            profilePhotoUri.isNullOrBlank() -> null
            profilePhotoUri.startsWith(MediaStorageManager.FIRESTORE_CLOUD_PREFIX) ->
                MediaStorageManager.resolveCloudUriToLocalFile(
                    context = context,
                    cloudUrl = profilePhotoUri,
                    fileNameHint = "avatar_${name.hashCode()}.jpg"
                )
            profilePhotoUri.startsWith("http", true) ||
                profilePhotoUri.startsWith("content://", true) ||
                profilePhotoUri.startsWith("file://", true) -> profilePhotoUri
            else -> null
        }
    }

    val initials = name.trim()
        .split(Regex("\\s+"))
        .mapNotNull { it.firstOrNull()?.uppercaseChar()?.toString() }
        .take(2)
        .joinToString("")
        .ifBlank { "W" }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(resolveAvatarColor(avatarId, role))
            .border(1.dp, borderColor, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (resolvedModel != null) {
            AsyncImage(
                model = resolvedModel,
                contentDescription = "Picha ya $name",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape)
            )
        } else {
            Text(
                text = initials,
                color = Color.White,
                fontSize = (size.value * 0.38f).sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

data class ChatMemberPreviewInfo(
    val id: String,
    val name: String,
    val role: UserRole,
    val regNumber: String,
    val year: Int,
    val bio: String,
    val specialization: String,
    val email: String,
    val phone: String,
    val avatarId: String,
    val profilePhotoUri: String?,
    val isCurrentUser: Boolean,
    val showPhone: Boolean,
    val showEmail: Boolean
)

/**
 * WhatsApp-style Profile Preview Modal when tapping a member's avatar or name in Group Chat.
 */
@Composable
fun ChatMemberProfileDialog(
    member: ChatMemberPreviewInfo,
    onEditOwnProfile: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                UserProfileAvatar(
                    name = member.name,
                    role = member.role,
                    profilePhotoUri = member.profilePhotoUri,
                    avatarId = member.avatarId,
                    size = 86.dp,
                    borderColor = IndigoPrimary.copy(alpha = 0.35f)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = member.name,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = when (member.role) {
                            UserRole.SUPER_ADMIN, UserRole.ADMIN, UserRole.CO_ADMIN -> AmberContainer
                            UserRole.CR -> IndigoContainer
                            UserRole.STUDENT -> EmeraldContainer
                        },
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = when (member.role) {
                                UserRole.SUPER_ADMIN -> "Super Admin"
                                UserRole.CO_ADMIN -> "Co-Admin"
                                UserRole.ADMIN -> "Admin"
                                UserRole.CR -> "Class Rep (CR)"
                                UserRole.STUDENT -> "Mwanafunzi"
                            },
                            color = when (member.role) {
                                UserRole.SUPER_ADMIN, UserRole.ADMIN, UserRole.CO_ADMIN -> AmberGold
                                UserRole.CR -> IndigoPrimary
                                UserRole.STUDENT -> EmeraldAccent
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    if (member.regNumber.isNotBlank()) {
                        Surface(color = SurfaceVariantLight, shape = RoundedCornerShape(8.dp)) {
                            Text(
                                text = "${member.regNumber} • Mwaka ${member.year}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TextSecondaryDark,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = SurfaceVariantLight.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Kuhusu (Status)",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = IndigoPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = member.bio.ifBlank { "Mwanachama wa Wanyambi Class • Animal Health & Production" },
                            style = MaterialTheme.typography.bodySmall.copy(color = TextPrimaryDark)
                        )
                    }
                }

                if (member.specialization.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Biotech, contentDescription = null, tint = EmeraldAccent, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Utaalamu: ${member.specialization}",
                            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                        )
                    }
                }

                if (member.showEmail && member.email.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Email, contentDescription = null, tint = IndigoPrimary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = member.email,
                            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                        )
                    }
                }

                if (member.showPhone && member.phone.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Phone, contentDescription = null, tint = EmeraldAccent, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = member.phone,
                            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (member.isCurrentUser && onEditOwnProfile != null) {
                Button(
                    onClick = {
                        onDismiss()
                        onEditOwnProfile()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Hariri Wasifu Wangu", fontWeight = FontWeight.Bold)
                }
            } else {
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
                ) {
                    Text("Sawa")
                }
            }
        },
        dismissButton = {
            if (member.isCurrentUser && onEditOwnProfile != null) {
                TextButton(onClick = onDismiss) { Text("Funga") }
            }
        }
    )
}

