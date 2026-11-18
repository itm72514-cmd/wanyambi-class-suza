package com.example.ui.screens

import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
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
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import android.widget.Toast
import com.example.data.local.EncryptedFileStorage
import com.example.data.model.CourseSubject
import com.example.data.model.MaterialItem
import com.example.data.model.MaterialType
import com.example.data.repository.MediaStorageManager
import com.example.ui.components.StudentWatermarkOverlay
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

/**
 * Formats milliseconds into a readable duration string (mm:ss or hh:mm:ss).
 */
fun formatVideoDuration(millis: Long): String {
    if (millis <= 0) return "00:00"
    val totalSeconds = millis / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.getDefault(), "%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
    }
}

/**
 * Media3 ExoPlayer dialog supporting real Video & Audio playback
 * from Firebase Storage URLs, direct HTTPS streams, and offline cached files,
 * plus direct Save to Downloads and safe external browser/YouTube fallback.
 */
@OptIn(UnstableApi::class)
@Composable
fun LessonVideoPlayerDialog(
    material: MaterialItem,
    course: CourseSubject? = null,
    onDismiss: () -> Unit,
    onToggleBookmark: ((String) -> Unit)? = null,
    onDownload: ((String) -> Unit)? = null,
    onSaveToPhone: ((MaterialItem) -> Unit)? = null,
    userEmail: String = "",
    localReadableFile: File? = null
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val isAudio = material.type == MaterialType.AUDIO
    val effectiveWatermarkEmail = userEmail.ifBlank { "Wanyambi Class (SUZA)" }
    var isSavingToPhone by remember { mutableStateOf(false) }

    val isFirestoreCloudUrl = material.urlOrPath.startsWith(MediaStorageManager.FIRESTORE_CLOUD_PREFIX)
    var resolvedCloudFile by remember(material.id, material.urlOrPath) { mutableStateOf<File?>(null) }
    var isResolvingCloudFile by remember(material.id, material.urlOrPath, localReadableFile?.absolutePath) {
        mutableStateOf(localReadableFile == null && isFirestoreCloudUrl)
    }

    LaunchedEffect(material.id, material.urlOrPath, localReadableFile?.absolutePath) {
        if (localReadableFile == null && isFirestoreCloudUrl) {
            isResolvingCloudFile = true
            val ext = if (isAudio) "mp3" else "mp4"
            resolvedCloudFile = MediaStorageManager.resolveCloudUriToLocalFile(
                context = context,
                cloudUrl = material.urlOrPath,
                fileNameHint = material.fileName.ifBlank { "${material.id}.$ext" }
            )
            isResolvingCloudFile = false
        } else {
            isResolvingCloudFile = false
        }
    }

    val effectiveLocalFile = localReadableFile ?: resolvedCloudFile
    val hasLocalFile = effectiveLocalFile != null && effectiveLocalFile.exists() && effectiveLocalFile.length() > 0L
    val normalizedStreamUrl = MediaStorageManager.normalizeExternalMediaUrl(material.urlOrPath)
    val hasDirectUrl = hasLocalFile || MediaStorageManager.isDirectPlayableMediaUrl(material.urlOrPath, material.mimeType)
    val isWebExternalLink = !hasLocalFile && !isResolvingCloudFile && !hasDirectUrl &&
        (material.urlOrPath.startsWith("http://", true) || material.urlOrPath.startsWith("https://", true))

    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(hasDirectUrl || isResolvingCloudFile) }
    var playerError by remember { mutableStateOf<String?>(null) }
    var currentPositionMs by remember { mutableLongStateOf(0L) }
    var totalDurationMs by remember { mutableLongStateOf(0L) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var isBookmarked by remember { mutableStateOf(material.isBookmarked) }

    val exoPlayer = remember(material.id, effectiveLocalFile?.absolutePath, normalizedStreamUrl, hasDirectUrl) {
        if (!hasDirectUrl) {
            null
        } else {
            ExoPlayer.Builder(context).build().apply {
                val uri = if (hasLocalFile) {
                    Uri.fromFile(effectiveLocalFile)
                } else {
                    Uri.parse(normalizedStreamUrl)
                }
                setMediaItem(MediaItem.fromUri(uri))
                prepare()
                playWhenReady = true
            }
        }
    }

    DisposableEffect(exoPlayer) {
        if (exoPlayer == null) {
            onDispose { }
        } else {
            val listener = object : Player.Listener {
                override fun onIsPlayingChanged(playing: Boolean) {
                    isPlaying = playing
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    isBuffering = playbackState == Player.STATE_BUFFERING
                    if (playbackState == Player.STATE_READY) {
                        val dur = exoPlayer.duration
                        if (dur > 0) totalDurationMs = dur
                        playerError = null
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    isBuffering = false
                    isPlaying = false
                    playerError = "Imeshindikana kucheza moja kwa moja: ${error.localizedMessage ?: "Kiungo hakikubaliwa au hakuna intaneti"}"
                }
            }
            exoPlayer.addListener(listener)
            onDispose {
                exoPlayer.removeListener(listener)
                exoPlayer.release()
            }
        }
    }

    LaunchedEffect(exoPlayer, isPlaying) {
        while (exoPlayer != null) {
            currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            val dur = exoPlayer.duration
            if (dur > 0) totalDurationMs = dur
            delay(350)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .background(BackgroundDark),
            color = SurfaceLight
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top Player Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AcademicNavyDark)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("player_close_btn")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Funga", tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = material.title,
                            style = MaterialTheme.typography.titleSmall.copy(
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${course?.code ?: material.courseId} • ${if (isAudio) "SAUTI / AUDIO" else "VIDEO"} • ${material.fileSizeMb} MB",
                            style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFB4C5C8)),
                            maxLines = 1
                        )
                    }
                    if (exoPlayer != null) {
                        TextButton(onClick = { showSpeedDialog = true }) {
                            Text("${playbackSpeed}x", color = EmeraldLight, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Player Stage (Video Surface / Audio Player / External Link Card)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (isAudio) 200.dp else 235.dp)
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        isWebExternalLink -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(AcademicNavy)
                                    .padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.OpenInNew,
                                    contentDescription = null,
                                    tint = AmberGold,
                                    modifier = Modifier.size(44.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "Nyenzo Hii Ipo Kwenye Kiungo cha Nje",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = material.urlOrPath,
                                    color = Color(0xFFCBD5E1),
                                    fontSize = 11.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(top = 4.dp, bottom = 14.dp)
                                )
                                Button(
                                    onClick = { MediaStorageManager.openUrlInBrowser(context, material.urlOrPath) },
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent)
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Fungua Kwenye Kivinjari / YouTube", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        playerError != null -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(AcademicNavy)
                                    .padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = RoseAccent, modifier = Modifier.size(36.dp))
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = playerError ?: "Hitilafu ya uchezaji",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center
                                )
                                if (material.urlOrPath.startsWith("http", ignoreCase = true)) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    OutlinedButton(
                                        onClick = { MediaStorageManager.openUrlInBrowser(context, material.urlOrPath) },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                                    ) {
                                        Text("Fungua Kiungo Kwenye App Nyingine")
                                    }
                                }
                            }
                        }

                        exoPlayer != null && isAudio -> {
                            // Dedicated interactive Audio Player Stage
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Brush.linearGradient(listOf(AcademicNavyDark, IndigoPrimary)))
                                    .padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.GraphicEq,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(32.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (hasLocalFile) "Inacheza Kutoka Hifadhi ya Simu (Offline)" else "Inacheza Sauti ya Wanyambi Cloud",
                                            color = Color(0xFF99F6E4),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = material.fileName.ifBlank { material.title },
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                // Slider
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Slider(
                                        value = if (totalDurationMs > 0) (currentPositionMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f) else 0f,
                                        onValueChange = { fraction ->
                                            if (totalDurationMs > 0) {
                                                exoPlayer.seekTo((fraction * totalDurationMs).toLong())
                                            }
                                        },
                                        colors = SliderDefaults.colors(
                                            thumbColor = Color.White,
                                            activeTrackColor = Color.White,
                                            inactiveTrackColor = Color.White.copy(alpha = 0.3f)
                                        )
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(formatVideoDuration(currentPositionMs), color = Color.White, fontSize = 11.sp)
                                        Text(formatVideoDuration(totalDurationMs), color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp)
                                    }
                                }

                                // Audio Transport Controls
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(onClick = { exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)) }) {
                                        Icon(Icons.Default.Replay10, contentDescription = "Rudi sekunde 10", tint = Color.White, modifier = Modifier.size(30.dp))
                                    }
                                    FilledIconButton(
                                        onClick = { if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play() },
                                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.White),
                                        modifier = Modifier.size(54.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                            contentDescription = if (isPlaying) "Simamisha" else "Cheza",
                                            tint = Color(0xFF0F172A),
                                            modifier = Modifier.size(30.dp)
                                        )
                                    }
                                    IconButton(onClick = { exoPlayer.seekTo(exoPlayer.currentPosition + 10_000L) }) {
                                        Icon(Icons.Default.Forward10, contentDescription = "Sogeza sekunde 10", tint = Color.White, modifier = Modifier.size(30.dp))
                                    }
                                }
                            }
                        }

                        exoPlayer != null -> {
                            // Media3 Video PlayerView
                            AndroidView(
                                factory = { ctx ->
                                    PlayerView(ctx).apply {
                                        player = exoPlayer
                                        useController = true
                                        layoutParams = FrameLayout.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                            StudentWatermarkOverlay(studentEmail = effectiveWatermarkEmail)
                            if (isBuffering) {
                                CircularProgressIndicator(color = Color.White)
                            }
                        }

                        else -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(AcademicNavy)
                                    .padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Default.CloudOff, contentDescription = null, tint = AmberGold, modifier = Modifier.size(40.dp))
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Nyenzo hii haina kiungo halali cha video au sauti (${material.urlOrPath}).",
                                    color = Color.White,
                                    textAlign = TextAlign.Center,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }

                // Details & Actions below player
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = material.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    if (material.description.isNotBlank()) {
                        Text(
                            text = material.description,
                            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                        )
                    }

                    // Primary Student Download Action: Save directly into phone Downloads/WanyambiClass
                    if (!MediaStorageManager.isWebStreamingPageUrl(material.urlOrPath)) {
                        Button(
                            onClick = {
                                if (onSaveToPhone != null) {
                                    onSaveToPhone(material)
                                } else if (!isSavingToPhone) {
                                    isSavingToPhone = true
                                    coroutineScope.launch {
                                        val res = MediaStorageManager.exportMaterialToPublicDownloads(
                                            context = context,
                                            material = material,
                                            encryptedStorage = EncryptedFileStorage(context)
                                        )
                                        isSavingToPhone = false
                                        val msg = res.getOrElse { it.message ?: "Imeshindikana kuhifadhi faili." }
                                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                    }
                                }
                            },
                            enabled = !isSavingToPhone,
                            colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("player_save_downloads_btn")
                        ) {
                            if (isSavingToPhone) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Inahifadhi kwenye Simu...", fontWeight = FontWeight.Bold)
                            } else {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isAudio) "Pakua Sauti Kwenye Simu (Downloads)" else "Pakua Video Kwenye Simu (Downloads)",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // Secondary Actions Row (Offline App Cache + Bookmark)
                    if (onDownload != null || onToggleBookmark != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (onDownload != null && !material.isDownloaded) {
                                FilledTonalButton(
                                    onClick = { onDownload(material.id) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Hifadhi App", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            } else if (material.isDownloaded) {
                                Surface(
                                    color = EmeraldContainer,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(Icons.Default.OfflinePin, contentDescription = null, tint = EmeraldAccent, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Offline Tayari", color = EmeraldAccent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                }
                            }

                            if (onToggleBookmark != null) {
                                OutlinedButton(
                                    onClick = {
                                        isBookmarked = !isBookmarked
                                        onToggleBookmark(material.id)
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                        contentDescription = null,
                                        tint = if (isBookmarked) IndigoPrimary else TextSecondaryDark,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (isBookmarked) "Imehifadhiwa" else "Bookmark", fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    if (effectiveLocalFile != null && effectiveLocalFile.exists()) {
                        OutlinedButton(
                            onClick = { MediaStorageManager.openFileWithExternalApp(context, effectiveLocalFile, material.mimeType) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Cheza / Fungua na App Nyingine ya Simu", fontSize = 12.sp)
                        }
                    }

                    Card(
                        colors = CardDefaults.cardColors(containerColor = SurfaceVariantLight),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("Taarifa za Faili", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("Aliyepakia: ${material.authorName}", fontSize = 12.sp, color = TextSecondaryDark)
                            Text("Ukubwa: ${material.fileSizeMb} MB • Tarehe: ${material.uploadedAt}", fontSize = 12.sp, color = TextSecondaryDark)
                            if (material.fileName.isNotBlank()) {
                                Text("Faili: ${material.fileName}", fontSize = 12.sp, color = IndigoPrimary)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSpeedDialog && exoPlayer != null) {
        AlertDialog(
            onDismissRequest = { showSpeedDialog = false },
            title = { Text("Kasi ya Uchezaji") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    playbackSpeed = spd
                                    exoPlayer.setPlaybackSpeed(spd)
                                    showSpeedDialog = false
                                }
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(if (spd == 1.0f) "1.0x (Kawaida)" else "${spd}x", fontWeight = if (playbackSpeed == spd) FontWeight.Bold else FontWeight.Normal)
                            if (playbackSpeed == spd) Icon(Icons.Default.Check, contentDescription = null, tint = IndigoPrimary)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSpeedDialog = false }) { Text("Funga") }
            }
        )
    }
}
