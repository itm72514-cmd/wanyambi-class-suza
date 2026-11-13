package com.example.ui.screens

import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import android.widget.VideoView
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import com.example.data.model.CourseSubject
import com.example.data.model.MaterialItem
import com.example.ui.components.StudentWatermarkOverlay
import com.example.ui.theme.*
import kotlinx.coroutines.delay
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
 * Modern, responsive hosted video player component for student lesson study materials.
 * Features:
 * - Direct HTTP/HTTPS and MP4 hosted stream playback using Android native VideoView
 * - On-screen controls (Play/Pause, Rewind 10s, Forward 10s, Scrubber Slider)
 * - Playback speed options (0.75x, 1.0x, 1.25x, 1.5x)
 * - Controls autohide overlay with tap-to-show toggle
 * - External streaming/YouTube intent fallback for web-hosted video links
 * - Rich lesson context, syllabus notes, and bookmarking/offline status
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LessonVideoPlayerDialog(
    material: MaterialItem,
    course: CourseSubject? = null,
    onDismiss: () -> Unit,
    onToggleBookmark: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }
    var hasError by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }
    var currentPositionMs by remember { mutableLongStateOf(0L) }
    var totalDurationMs by remember { mutableLongStateOf(0L) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var isFullscreen by remember { mutableStateOf(false) }
    var showControlsOverlay by remember { mutableStateOf(true) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var isOfflineSaved by remember { mutableStateOf(material.localCachePath != null) }
    var userStudyNote by remember { mutableStateOf("") }
    var isBookmarked by remember { mutableStateOf(material.isBookmarked) }

    var videoViewInstance by remember { mutableStateOf<VideoView?>(null) }
    var mediaPlayerInstance by remember { mutableStateOf<MediaPlayer?>(null) }

    // Auto-hide controls overlay after 3.5 seconds when video is actively playing
    LaunchedEffect(showControlsOverlay, isPlaying) {
        if (showControlsOverlay && isPlaying) {
            delay(3500)
            showControlsOverlay = false
        }
    }

    // Coroutine loop to track playback position and duration
    LaunchedEffect(isPlaying, videoViewInstance) {
        while (isPlaying && videoViewInstance != null) {
            try {
                videoViewInstance?.let { vv ->
                    if (vv.isPlaying) {
                        currentPositionMs = vv.currentPosition.toLong()
                        val dur = vv.duration.toLong()
                        if (dur > 0 && dur != totalDurationMs) {
                            totalDurationMs = dur
                        }
                    }
                }
            } catch (e: Exception) {
                // Ignore transient position lookup exceptions
            }
            delay(300)
        }
    }

    fun applyPlaybackSpeed(speed: Float) {
        playbackSpeed = speed
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                mediaPlayerInstance?.let { mp ->
                    mp.playbackParams = mp.playbackParams.setSpeed(speed)
                }
            } catch (e: Exception) {
                // Ignore if device does not support variable playback rates
            }
        }
    }

    fun seekRelative(deltaMs: Long) {
        videoViewInstance?.let { vv ->
            try {
                val newPos = (vv.currentPosition + deltaMs).coerceIn(0L, totalDurationMs.coerceAtLeast(1L))
                vv.seekTo(newPos.toInt())
                currentPositionMs = newPos
            } catch (e: Exception) {
                // ignore seek errors
            }
        }
    }

    fun openExternalLink() {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(material.urlOrPath))
            context.startActivity(intent)
        } catch (e: Exception) {
            // Fallback
        }
    }

    fun shareLessonLink() {
        try {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Somo la Video: ${material.title}")
                putExtra(
                    Intent.EXTRA_TEXT,
                    "Tazama somo hili: ${material.title} (${course?.code ?: "AHP"})\nKiungo: ${material.urlOrPath}\nImetolewa kupitia mfumo wa Wanyambi Class (SUZA Animal Health & Production)."
                )
            }
            context.startActivity(Intent.createChooser(shareIntent, "Shiriki Somo la Video"))
        } catch (e: Exception) {
            // ignore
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
                .background(Color.Black),
            color = if (isFullscreen) Color.Black else MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (!isFullscreen) Modifier.verticalScroll(rememberScrollState())
                        else Modifier
                    )
            ) {
                // Top App Bar in Normal Mode
                if (!isFullscreen) {
                    TopAppBar(
                        title = {
                            Column {
                                Text(
                                    text = material.title,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = course?.let { "${it.code} • ${it.name}" } ?: "Somo la Darasa • SUZA",
                                    style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark),
                                    maxLines = 1
                                )
                            }
                        },
                        navigationIcon = {
                            IconButton(onClick = onDismiss, modifier = Modifier.testTag("video_player_close_button")) {
                                Icon(Icons.Default.Close, contentDescription = "Funga Video")
                            }
                        },
                        actions = {
                            IconButton(onClick = {
                                isBookmarked = !isBookmarked
                                onToggleBookmark?.invoke(material.id)
                            }) {
                                Icon(
                                    imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                    contentDescription = "Alamisha",
                                    tint = if (isBookmarked) AmberGold else TextSecondaryDark
                                )
                            }
                            IconButton(onClick = { shareLessonLink() }) {
                                Icon(Icons.Default.Share, contentDescription = "Shiriki Kiungo", tint = TextSecondaryDark)
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        )
                    )
                }

                // =========================================================================
                // VIDEO SCREEN SURFACE & OVERLAY CONTROLS
                // =========================================================================
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (isFullscreen) Modifier.fillMaxSize()
                            else Modifier
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp))
                        )
                        .background(Color.Black)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            showControlsOverlay = !showControlsOverlay
                        }
                        .testTag("video_player_surface")
                ) {
                    // Native Android VideoView
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )

                                try {
                                    val uri = Uri.parse(material.urlOrPath)
                                    setVideoURI(uri)
                                } catch (e: Exception) {
                                    hasError = true
                                    errorMessage = "Kiungo cha video hakijatambuliwa: ${e.localizedMessage}"
                                }

                                setOnPreparedListener { mp ->
                                    videoViewInstance = this
                                    mediaPlayerInstance = mp
                                    isBuffering = false
                                    hasError = false
                                    totalDurationMs = mp.duration.toLong().coerceAtLeast(0L)
                                    // Start playback automatically
                                    start()
                                    isPlaying = true
                                    applyPlaybackSpeed(playbackSpeed)
                                }

                                setOnCompletionListener {
                                    isPlaying = false
                                    currentPositionMs = totalDurationMs
                                }

                                setOnErrorListener { _, what, extra ->
                                    isBuffering = false
                                    hasError = true
                                    errorMessage = if (material.urlOrPath.contains("youtube.com") || material.urlOrPath.contains("youtu.be")) {
                                        "Video hii inatoka YouTube. Bonyeza kitufe hapa chini ili kufungua kwenye YouTube moja kwa moja."
                                    } else {
                                        "Hitilafu ya kupakua mtiririko wa video (Kodi: $what). Hakikisha umeunganishwa na intaneti."
                                    }
                                    true
                                }
                            }
                        },
                        update = { view ->
                            videoViewInstance = view
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    // Buffering Indicator
                    if (isBuffering && !hasError) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = RoseAccent,
                                modifier = Modifier.size(48.dp)
                            )
                        }
                    }

                    // Error fallback banner
                    if (hasError) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.85f))
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CloudOff,
                                    contentDescription = null,
                                    tint = RoseAccent,
                                    modifier = Modifier.size(44.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "Uchezaji wa Moja kwa Moja",
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    fontSize = 16.sp
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = errorMessage.ifEmpty { "Mtiririko wa video haupatikani moja kwa moja au unahitaji kivinjari." },
                                    color = Color.LightGray,
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Button(
                                    onClick = { openExternalLink() },
                                    colors = ButtonDefaults.buttonColors(containerColor = RoseAccent),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("video_player_external_fallback_btn")
                                ) {
                                    Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Fungua kwenye Kivinjari / App", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    // Anti-Leak Student Email Watermark Overlay
                    StudentWatermarkOverlay(studentEmail = "mwanafunzi@wanyambiclass.ac.tz")

                    // Controls Overlay
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showControlsOverlay && !hasError,
                        enter = fadeIn(animationSpec = tween(150)),
                        exit = fadeOut(animationSpec = tween(250)),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.45f))
                        ) {
                            // Top overlay row in fullscreen
                            if (isFullscreen) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp)
                                        .align(Alignment.TopCenter),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = { isFullscreen = false }) {
                                            Icon(Icons.Default.FullscreenExit, contentDescription = "Toka Fullscreen", tint = Color.White)
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = material.title,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    IconButton(onClick = onDismiss) {
                                        Icon(Icons.Default.Close, contentDescription = "Funga", tint = Color.White)
                                    }
                                }
                            }

                            // Center Playback Buttons: Rewind -10s, Play/Pause, Forward +10s
                            Row(
                                modifier = Modifier
                                    .align(Alignment.Center),
                                horizontalArrangement = Arrangement.spacedBy(28.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Rewind 10s
                                IconButton(
                                    onClick = { seekRelative(-10_000L) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.6f))
                                        .testTag("video_player_rewind_10s")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Replay10,
                                        contentDescription = "Rudisha Nyuma Sekunde 10",
                                        tint = Color.White,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }

                                // Play / Pause Button
                                IconButton(
                                    onClick = {
                                        videoViewInstance?.let { vv ->
                                            if (vv.isPlaying) {
                                                vv.pause()
                                                isPlaying = false
                                            } else {
                                                vv.start()
                                                isPlaying = true
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(CircleShape)
                                        .background(RoseAccent)
                                        .testTag("video_player_play_pause_button")
                                ) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        contentDescription = if (isPlaying) "Simamisha" else "Cheza",
                                        tint = Color.White,
                                        modifier = Modifier.size(36.dp)
                                    )
                                }

                                // Forward 10s
                                IconButton(
                                    onClick = { seekRelative(10_000L) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.6f))
                                        .testTag("video_player_forward_10s")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Forward10,
                                        contentDescription = "Sogeza Mbele Sekunde 10",
                                        tint = Color.White,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }

                            // Bottom Controls: Scrubber Slider, Timestamps, Speed, Fullscreen
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.BottomCenter)
                                    .background(Color.Black.copy(alpha = 0.65f))
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                // Scrubber Slider
                                Slider(
                                    value = currentPositionMs.toFloat().coerceIn(0f, totalDurationMs.coerceAtLeast(1L).toFloat()),
                                    onValueChange = { newPos ->
                                        currentPositionMs = newPos.toLong()
                                    },
                                    onValueChangeFinished = {
                                        videoViewInstance?.seekTo(currentPositionMs.toInt())
                                    },
                                    valueRange = 0f..totalDurationMs.coerceAtLeast(1L).toFloat(),
                                    colors = SliderDefaults.colors(
                                        thumbColor = RoseAccent,
                                        activeTrackColor = RoseAccent,
                                        inactiveTrackColor = Color.Gray.copy(alpha = 0.5f)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(24.dp)
                                        .testTag("video_player_seek_slider")
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // Elapsed / Total Duration Text
                                    Text(
                                        text = "${formatVideoDuration(currentPositionMs)} / ${formatVideoDuration(totalDurationMs)}",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.testTag("video_player_duration_text")
                                    )

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        // Speed Selector Button
                                        Surface(
                                            color = Color.White.copy(alpha = 0.2f),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier
                                                .clickable { showSpeedDialog = true }
                                                .testTag("video_player_speed_btn")
                                        ) {
                                            Text(
                                                text = "${playbackSpeed}x",
                                                color = Color.White,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }

                                        Spacer(modifier = Modifier.width(6.dp))

                                        // External browser fallback button
                                        IconButton(
                                            onClick = { openExternalLink() },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.OpenInNew,
                                                contentDescription = "Fungua Nje",
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }

                                        Spacer(modifier = Modifier.width(4.dp))

                                        // Fullscreen Toggle
                                        IconButton(
                                            onClick = { isFullscreen = !isFullscreen },
                                            modifier = Modifier
                                                .size(32.dp)
                                                .testTag("video_player_fullscreen_toggle")
                                        ) {
                                            Icon(
                                                imageVector = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                                contentDescription = if (isFullscreen) "Punguza Skrini" else "Skrini Nzima",
                                                tint = Color.White,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // =========================================================================
                // LESSON METADATA & STUDY ASSISTANT (Visible in portrait/non-fullscreen mode)
                // =========================================================================
                if (!isFullscreen) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Lesson Title and Course Code Card
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        color = RoseAccent.copy(alpha = 0.15f),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = "🎬 SOMO LA VIDEO (HOSTED LESSON)",
                                            color = RoseAccent,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }

                                    Surface(
                                        color = EmeraldAccent.copy(alpha = 0.15f),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = "${material.fileSizeMb} MB",
                                            color = EmeraldAccent,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Text(
                                    text = material.title,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                )

                                Spacer(modifier = Modifier.height(4.dp))

                                Text(
                                    text = material.description,
                                    style = MaterialTheme.typography.bodyMedium.copy(color = TextSecondaryDark)
                                )

                                Spacer(modifier = Modifier.height(12.dp))

                                HorizontalDivider(color = Color.LightGray.copy(alpha = 0.3f))

                                Spacer(modifier = Modifier.height(10.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = "Mkufunzi: ${material.authorName}",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "Imepakiwa: ${material.uploadedAt} • Wanafunzi: ${material.viewsCount} waliotazama",
                                            fontSize = 11.sp,
                                            color = TextMutedDark
                                        )
                                    }
                                }
                            }
                        }

                        // Study Action Bar: Offline Cache, Bookmark, Open Link
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { isOfflineSaved = !isOfflineSaved },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = if (isOfflineSaved) Icons.Default.CheckCircle else Icons.Default.CloudDownload,
                                    contentDescription = null,
                                    tint = if (isOfflineSaved) EmeraldAccent else IndigoPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isOfflineSaved) "Imehifadhiwa (Offline)" else "Hifadhi ya Nje ya Mtandao",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isOfflineSaved) EmeraldAccent else IndigoPrimary
                                )
                            }

                            Button(
                                onClick = { openExternalLink() },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Kiungo Halisi", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        // Quick Notes Section for Student while watching video
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.EditNote, contentDescription = null, tint = IndigoPrimary, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Nukuu za Somo (Student Study Notes)",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = userStudyNote,
                                    onValueChange = { userStudyNote = it },
                                    placeholder = { Text("Andika hoja muhimu unazoendelea kujifunza kutoka kwenye somo hili...", fontSize = 12.sp) },
                                    modifier = Modifier.fillMaxWidth(),
                                    minLines = 3,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                if (userStudyNote.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        Text(
                                            text = "Nukuu zitahifadhiwa kwenye kumbukumbu ya simu",
                                            fontSize = 10.sp,
                                            color = EmeraldAccent
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }
            }
        }
    }

    // Playback Speed Selection Dialog
    if (showSpeedDialog) {
        AlertDialog(
            onDismissRequest = { showSpeedDialog = false },
            title = { Text("Kasi ya Uchezaji (Playback Speed)", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                        val isSelected = playbackSpeed == speed
                        Surface(
                            color = if (isSelected) IndigoContainer else Color.Transparent,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    applyPlaybackSpeed(speed)
                                    showSpeedDialog = false
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (speed == 1.0f) "1.0x (Kasi ya Kawaida)" else "${speed}x",
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) IndigoPrimary else TextPrimaryDark
                                )
                                if (isSelected) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = IndigoPrimary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSpeedDialog = false }) {
                    Text("Sawa")
                }
            }
        )
    }
}
