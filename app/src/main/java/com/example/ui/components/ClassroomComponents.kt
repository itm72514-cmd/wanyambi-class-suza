package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.model.CourseSubject
import com.example.data.model.MaterialItem
import com.example.data.model.MaterialType
import com.example.data.model.UserRole
import com.example.data.repository.MediaStorageManager
import com.example.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun EmptyStateCard(title: String, message: String) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceVariantLight),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.Inbox,
                contentDescription = null,
                tint = TextMutedDark,
                modifier = Modifier.size(32.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = TextPrimaryDark)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = TextSecondaryDark,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                ),
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

@Composable
fun ResourceStatBadge(
    icon: ImageVector,
    label: String,
    tint: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .background(tint.copy(alpha = 0.1f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 3.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(color = tint, fontWeight = FontWeight.SemiBold)
        )
    }
}

@Composable
fun MaterialCard(
    material: MaterialItem,
    canDelete: Boolean,
    onDelete: () -> Unit,
    onBookmark: () -> Unit,
    onPlayVideo: ((MaterialItem) -> Unit)? = null,
    onOpenDocument: ((MaterialItem) -> Unit)? = null,
    onDownload: ((MaterialItem) -> Unit)? = null,
    onDeleteDownload: ((MaterialItem) -> Unit)? = null,
    onSaveToPhone: ((MaterialItem) -> Unit)? = null
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceLight),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("material_card_${material.id}")
            .then(
                if ((material.type == MaterialType.VIDEO || material.type == MaterialType.AUDIO) && onPlayVideo != null) {
                    Modifier.clickable { onPlayVideo(material) }
                } else if (onOpenDocument != null) {
                    Modifier.clickable { onOpenDocument(material) }
                } else Modifier
            )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Type badge & File size
                val (badgeColor, badgeText, badgeIcon) = when (material.type) {
                    MaterialType.VIDEO -> Triple(RoseAccent, "VIDEO", Icons.Default.PlayCircle)
                    MaterialType.AUDIO -> Triple(IndigoAccent, "SAUTI / AUDIO", Icons.Default.GraphicEq)
                    MaterialType.PHOTO -> Triple(AmberGold, "PICHA", Icons.Default.Image)
                    MaterialType.NOTES -> Triple(EmeraldAccent, "NOTHI", Icons.Default.MenuBook)
                    MaterialType.DOCUMENT -> Triple(IndigoPrimary, "PDF / NYARAKA", Icons.Default.Description)
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        color = badgeColor.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(badgeIcon, contentDescription = null, tint = badgeColor, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = badgeColor
                                )
                            )
                        }
                    }

                    // File size badge
                    Surface(
                        color = SurfaceVariantLight,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "${java.lang.String.format(java.util.Locale.US, "%.1f", material.fileSizeMb)} MB",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = TextSecondaryDark,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBookmark, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = if (material.isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                            contentDescription = "Hifadhi",
                            tint = if (material.isBookmarked) AmberGold else TextMutedDark,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    if (canDelete) {
                        IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Futa nyenzo",
                                tint = RoseAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = material.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    color = TextPrimaryDark
                )
            )

            if (material.description.isNotBlank()) {
                Text(
                    text = material.description,
                    style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark),
                    maxLines = 2,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }

            // Offline status badge or Download progress indicator
            if (material.downloadProgress != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(EmeraldContainer.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        .padding(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Inapakua kwa matumizi ya bila mtandao...",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, color = EmeraldAccent)
                        )
                        Text(
                            text = "${(material.downloadProgress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, color = EmeraldAccent)
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { material.downloadProgress },
                        color = EmeraldAccent,
                        trackColor = Color.White.copy(alpha = 0.6f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                }
            } else if (material.isDownloaded || material.localCachePath != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    color = EmeraldContainer,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = EmeraldAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Imehifadhiwa Kwenye Simu (Offline Ready)",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = EmeraldAccent,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                )
                            )
                        }

                        if (onDeleteDownload != null) {
                            IconButton(
                                onClick = { onDeleteDownload(material) },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteSweep,
                                    contentDescription = "Ondoa kwenye hifadhi ya ndani",
                                    tint = TextMutedDark,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            } else if (material.isSyncPending) {
                Surface(
                    color = AmberContainer,
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.padding(top = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudQueue,
                            contentDescription = null,
                            tint = AmberGold,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Inasubiri Mtandao (Offline Room Cache)",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = AmberGold,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Author and date row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(
                            if (material.authorRole.isAdmin) AmberGold else EmeraldAccent
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = material.authorName.take(1),
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = material.authorName,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimaryDark
                    )
                )

                if (material.authorRole.isAdmin) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Surface(
                        color = AmberContainer,
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = if (material.authorRole == UserRole.SUPER_ADMIN) "Super Admin" else "Admin",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = AmberGold,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp
                            ),
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = material.uploadedAt,
                    style = MaterialTheme.typography.labelSmall.copy(color = TextMutedDark)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Action Buttons: [Pakua Offline] + [Hifadhi Simuni (Downloads)] + [Fungua / Tazama]
            val canOfferOfflineDownload = !material.isDownloaded && material.localCachePath == null &&
                material.downloadProgress == null && onDownload != null
            val canOfferPublicSave = onSaveToPhone != null && !MediaStorageManager.isWebStreamingPageUrl(material.urlOrPath)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (canOfferOfflineDownload) {
                    FilledTonalButton(
                        onClick = { onDownload!!(material) },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("material_download_btn_${material.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudDownload,
                            contentDescription = "Pakua Offline",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Offline",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (canOfferPublicSave) {
                    OutlinedButton(
                        onClick = { onSaveToPhone!!(material) },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .then(if (canOfferOfflineDownload) Modifier else Modifier.weight(0.95f))
                            .testTag("material_save_downloads_btn_${material.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = "Hifadhi kwenye Downloads za simu",
                            tint = IndigoPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Simuni",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = IndigoPrimary
                        )
                    }
                }

                // Primary View / Open button
                val isMediaPlayable = material.type == MaterialType.VIDEO || material.type == MaterialType.AUDIO
                val primaryBtnColor = when (material.type) {
                    MaterialType.VIDEO -> RoseAccent
                    MaterialType.AUDIO -> IndigoAccent
                    else -> IndigoPrimary
                }
                Button(
                    onClick = {
                        if (isMediaPlayable) {
                            onPlayVideo?.invoke(material)
                        } else {
                            onOpenDocument?.invoke(material)
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = primaryBtnColor),
                    modifier = Modifier
                        .weight(1.25f)
                        .testTag("material_open_btn_${material.id}")
                ) {
                    Icon(
                        imageVector = when (material.type) {
                            MaterialType.VIDEO -> Icons.Default.PlayArrow
                            MaterialType.AUDIO -> Icons.Default.GraphicEq
                            else -> Icons.Default.OpenInNew
                        },
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = when (material.type) {
                            MaterialType.VIDEO -> "Tazama"
                            MaterialType.AUDIO -> "Sikiliza"
                            MaterialType.PHOTO -> "Tazama"
                            MaterialType.NOTES -> "Soma"
                            MaterialType.DOCUMENT -> "Fungua"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

/**
 * Interactive dialog for viewing real PDF documents (via PdfRenderer), Photos (via Coil),
 * Lecture Notes text, and launching external Android viewers via FileProvider or Browser.
 */
@Composable
fun MaterialContentViewerDialog(
    material: MaterialItem,
    courseCode: String? = null,
    onDismiss: () -> Unit,
    onDownload: (MaterialItem) -> Unit,
    onToggleBookmark: (String) -> Unit,
    localReadableFile: File? = null,
    isPreparingFile: Boolean = false,
    onPrepareAndOpenExternal: ((MaterialItem) -> Unit)? = null,
    onSaveToPhone: ((MaterialItem) -> Unit)? = null
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val isCloudUrl = material.urlOrPath.startsWith(MediaStorageManager.FIRESTORE_CLOUD_PREFIX)
    val resolvedCloudFile by produceState<File?>(
        initialValue = null,
        key1 = material.id,
        key2 = material.urlOrPath,
        key3 = localReadableFile?.absolutePath
    ) {
        value = if (localReadableFile == null && isCloudUrl) {
            MediaStorageManager.resolveCloudUriToLocalFile(
                context = context,
                cloudUrl = material.urlOrPath,
                fileNameHint = material.fileName.ifBlank { "${material.id}_file" }
            )
        } else null
    }
    val effectiveLocalFile = localReadableFile ?: resolvedCloudFile

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    val icon = when (material.type) {
                        MaterialType.VIDEO -> Icons.Default.PlayCircle
                        MaterialType.AUDIO -> Icons.Default.GraphicEq
                        MaterialType.PHOTO -> Icons.Default.Image
                        MaterialType.NOTES -> Icons.Default.MenuBook
                        MaterialType.DOCUMENT -> Icons.Default.Description
                    }
                    val tint = when (material.type) {
                        MaterialType.VIDEO -> RoseAccent
                        MaterialType.AUDIO -> IndigoAccent
                        MaterialType.PHOTO -> AmberGold
                        MaterialType.NOTES -> EmeraldAccent
                        MaterialType.DOCUMENT -> IndigoPrimary
                    }
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(26.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = courseCode ?: material.courseId,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, color = tint)
                        )
                        Text(
                            text = material.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 2
                        )
                    }
                }
                IconButton(onClick = { onToggleBookmark(material.id) }) {
                    Icon(
                        imageVector = if (material.isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        contentDescription = "Hifadhi alama",
                        tint = if (material.isBookmarked) AmberGold else TextMutedDark
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Funga")
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (material.isDownloaded || material.localCachePath != null || localReadableFile != null) {
                    Surface(
                        color = EmeraldContainer,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.OfflinePin, contentDescription = null, tint = EmeraldAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Faili lipo tayari kwenye simu yako (Inafanya kazi hata bila mtandao)",
                                style = MaterialTheme.typography.labelSmall.copy(color = EmeraldAccent, fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }

                // File metadata details
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceVariantLight),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Aina ya Faili:", style = MaterialTheme.typography.labelSmall.copy(color = TextMutedDark))
                            Text(
                                text = material.mimeType.ifBlank { material.type.name },
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        if (material.fileName.isNotBlank()) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Jina la Faili:", style = MaterialTheme.typography.labelSmall.copy(color = TextMutedDark))
                                Text(
                                    text = material.fileName,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1
                                )
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Ukubwa wa Faili:", style = MaterialTheme.typography.labelSmall.copy(color = TextMutedDark))
                            Text(
                                text = "${java.lang.String.format(java.util.Locale.US, "%.2f", material.fileSizeMb)} MB",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Mwandishi:", style = MaterialTheme.typography.labelSmall.copy(color = TextMutedDark))
                            Text("${material.authorName} (${material.authorRole.name})", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Tarehe ya Kupakiwa:", style = MaterialTheme.typography.labelSmall.copy(color = TextMutedDark))
                            Text(material.uploadedAt, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                        }
                    }
                }

                if (material.description.isNotBlank()) {
                    Text(
                        text = material.description,
                        style = MaterialTheme.typography.bodyMedium.copy(color = TextPrimaryDark)
                    )
                }

                if (isPreparingFile || (isCloudUrl && effectiveLocalFile == null)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = IndigoPrimary)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Inaandaa faili kwa kusoma...", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                } else when {
                    material.type == MaterialType.PHOTO -> {
                        val imageModel: Any? = effectiveLocalFile ?: material.urlOrPath.takeIf { it.isNotBlank() && !isCloudUrl }
                        if (imageModel != null) {
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = AcademicNavy),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                AsyncImage(
                                    model = imageModel,
                                    contentDescription = material.title,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 180.dp, max = 300.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                            }
                        } else {
                            Text(
                                text = "Hakuna kiungo cha picha kilichoambatanishwa.",
                                style = MaterialTheme.typography.bodySmall.copy(color = RoseAccent)
                            )
                        }
                    }

                    MediaStorageManager.isPdfMaterial(material) && effectiveLocalFile != null && effectiveLocalFile.exists() -> {
                        InlinePdfPageViewer(pdfFile = effectiveLocalFile)
                    }

                    material.contentText.isNotBlank() -> {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = IndigoContainer.copy(alpha = 0.45f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = "Maudhui ya Nothi",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, color = IndigoPrimary)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = material.contentText,
                                    style = MaterialTheme.typography.bodyMedium.copy(color = TextPrimaryDark)
                                )
                            }
                        }
                    }

                    effectiveLocalFile != null && effectiveLocalFile.exists() &&
                        (effectiveLocalFile.extension.equals("txt", true) || effectiveLocalFile.extension.equals("md", true)) -> {
                        val fileText by remember(effectiveLocalFile) {
                            mutableStateOf(runCatching { effectiveLocalFile.readText() }.getOrDefault(""))
                        }
                        Card(
                            colors = CardDefaults.cardColors(containerColor = IndigoContainer.copy(alpha = 0.45f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = fileText.ifBlank { "Faili hii ya maandishi ni tupu." },
                                style = MaterialTheme.typography.bodyMedium.copy(color = TextPrimaryDark),
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }

                    else -> {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = IndigoContainer.copy(alpha = 0.35f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.InsertDriveFile, contentDescription = null, tint = IndigoPrimary)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (effectiveLocalFile != null) "Faili ipo tayari kufunguliwa" else "Nyenzo Mtandaoni",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = IndigoPrimary)
                                    )
                                }
                                Text(
                                    text = if (effectiveLocalFile != null) {
                                        "Bonyeza 'Fungua na App ya Simu' hapa chini kusoma faili hii kwenye Word, WPS, PowerPoint au PDF Viewer yako."
                                    } else {
                                        "Bonyeza 'Pakua Faili' kuhifadhi moja kwa moja ndani ya app, au 'Fungua Mtandaoni' kufungua kiungo hiki."
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                                )
                            }
                        }
                    }
                }

                // Export to phone public Downloads button
                if (onSaveToPhone != null && !MediaStorageManager.isWebStreamingPageUrl(material.urlOrPath)) {
                    Button(
                        onClick = { onSaveToPhone(material) },
                        colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Hifadhi Kwenye Downloads ya Simu", fontWeight = FontWeight.Bold)
                    }
                }

                // External / App opener action button inside body for easy access
                if (effectiveLocalFile != null && effectiveLocalFile.exists()) {
                    OutlinedButton(
                        onClick = {
                            val mime = material.mimeType.ifBlank {
                                MediaStorageManager.inferMimeType(effectiveLocalFile.name, material.type)
                            }
                            MediaStorageManager.openFileWithExternalApp(context, effectiveLocalFile, mime)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Fungua na App Nyingine ya Simu", fontWeight = FontWeight.SemiBold)
                    }
                } else if (material.urlOrPath.startsWith("http://", true) || material.urlOrPath.startsWith("https://", true)) {
                    OutlinedButton(
                        onClick = {
                            if (onPrepareAndOpenExternal != null) {
                                onPrepareAndOpenExternal(material)
                            } else {
                                MediaStorageManager.openUrlInBrowser(context, material.urlOrPath)
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Fungua Kiungo Mtandaoni", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        },
        confirmButton = {
            if (!material.isDownloaded && material.localCachePath == null) {
                Button(
                    onClick = {
                        onDownload(material)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent)
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Pakua Faili", fontWeight = FontWeight.Bold)
                }
            } else {
                FilledTonalButton(
                    onClick = {
                        if (effectiveLocalFile != null && effectiveLocalFile.exists()) {
                            val mime = material.mimeType.ifBlank {
                                MediaStorageManager.inferMimeType(effectiveLocalFile.name, material.type)
                            }
                            MediaStorageManager.openFileWithExternalApp(context, effectiveLocalFile, mime)
                        } else if (onPrepareAndOpenExternal != null) {
                            onPrepareAndOpenExternal(material)
                        } else {
                            onDismiss()
                        }
                    }
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Fungua Faili", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Funga")
            }
        }
    )
}

@Composable
private fun InlinePdfPageViewer(pdfFile: File) {
    var currentPage by remember(pdfFile) { mutableIntStateOf(0) }
    var pageCount by remember(pdfFile) { mutableIntStateOf(0) }
    var renderedBitmap by remember(pdfFile) { mutableStateOf<Bitmap?>(null) }
    var renderError by remember(pdfFile) { mutableStateOf<String?>(null) }

    LaunchedEffect(pdfFile, currentPage) {
        withContext(Dispatchers.IO) {
            runCatching {
                ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        pageCount = renderer.pageCount
                        if (pageCount > 0) {
                            val safeIndex = currentPage.coerceIn(0, pageCount - 1)
                            renderer.openPage(safeIndex).use { page ->
                                val scale = 2
                                val width = (page.width * scale).coerceAtLeast(1)
                                val height = (page.height * scale).coerceAtLeast(1)
                                val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                                bmp.eraseColor(android.graphics.Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                renderedBitmap = bmp
                            }
                        }
                    }
                }
            }.onFailure { err ->
                renderError = err.message ?: "Imeshindikana kusoma ukurasa wa PDF"
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (renderError != null) {
            Text(
                text = "Kuna tatizo la kusoma PDF moja kwa moja ($renderError). Tumia kitufe cha 'Fungua na App Nyingine ya Simu' hapa chini.",
                style = MaterialTheme.typography.bodySmall.copy(color = RoseAccent)
            )
        } else if (renderedBitmap != null) {
            Card(
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Image(
                    bitmap = renderedBitmap!!.asImageBitmap(),
                    contentDescription = "Ukurasa wa PDF ${currentPage + 1}",
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (pageCount > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = { if (currentPage > 0) currentPage-- },
                        enabled = currentPage > 0
                    ) {
                        Icon(Icons.Default.ChevronLeft, contentDescription = null)
                        Text("Nyuma")
                    }
                    Text(
                        text = "Ukurasa ${currentPage + 1} / $pageCount",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    FilledTonalButton(
                        onClick = { if (currentPage < pageCount - 1) currentPage++ },
                        enabled = currentPage < pageCount - 1
                    ) {
                        Text("Mbele")
                        Icon(Icons.Default.ChevronRight, contentDescription = null)
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = IndigoPrimary)
            }
        }
    }
}

@Composable
fun AddCourseDialog(
    semesterId: String,
    onDismiss: () -> Unit,
    onAdd: (code: String, name: String, lecturer: String, credits: Int, desc: String) -> Unit
) {
    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var lecturer by remember { mutableStateOf("") }
    var creditsText by remember { mutableStateOf("3") }
    var desc by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.PostAdd, contentDescription = null, tint = IndigoPrimary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Ongeza Somo Jipya ($semesterId)", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.uppercase() },
                    label = { Text("Kodi ya Somo (mf. CS 207)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("add_course_code_input")
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Jina Kamili la Somo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("add_course_name_input")
                )
                OutlinedTextField(
                    value = lecturer,
                    onValueChange = { lecturer = it },
                    label = { Text("Mhadhiri / Mkufunzi") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("add_course_lecturer_input")
                )
                OutlinedTextField(
                    value = creditsText,
                    onValueChange = { creditsText = it },
                    label = { Text("Idadi ya Credits (1 - 6)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("add_course_credits_input")
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Maelezo Mafupi ya Somo") },
                    modifier = Modifier.fillMaxWidth().testTag("add_course_desc_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (code.isNotBlank() && name.isNotBlank()) {
                        val cr = creditsText.toIntOrNull() ?: 3
                        onAdd(code.trim(), name.trim(), lecturer.trim().ifBlank { "Mhadhiri" }, cr, desc.trim())
                    }
                },
                enabled = code.isNotBlank() && name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                modifier = Modifier.testTag("submit_add_course_button")
            ) {
                Text("Hifadhi Somo", fontWeight = FontWeight.Bold)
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
fun EditCourseDialog(
    course: CourseSubject,
    onDismiss: () -> Unit,
    onSave: (code: String, name: String, lecturer: String, credits: Int, desc: String) -> Unit,
    onDelete: () -> Unit
) {
    var code by remember { mutableStateOf(course.code) }
    var name by remember { mutableStateOf(course.name) }
    var lecturer by remember { mutableStateOf(course.lecturer) }
    var creditsText by remember { mutableStateOf(course.credits.toString()) }
    var desc by remember { mutableStateOf(course.description) }
    var showConfirmDelete by remember { mutableStateOf(false) }

    if (showConfirmDelete) {
        AlertDialog(
            onDismissRequest = { showConfirmDelete = false },
            title = { Text("Thibitisha Kufuta Somo") },
            text = { Text("Una uhakika unataka kufuta somo la ${course.code}: ${course.name}? Hatua hii itaondoa somo hili kwenye orodha.") },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmDelete = false
                        onDelete()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RoseAccent)
                ) {
                    Text("Ndio, Futa", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDelete = false }) {
                    Text("Ghairi")
                }
            }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.EditNote, contentDescription = null, tint = IndigoPrimary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Rekebisha Somo (${course.code})", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.uppercase() },
                    label = { Text("Kodi ya Somo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_course_code_input")
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Jina Kamili la Somo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_course_name_input")
                )
                OutlinedTextField(
                    value = lecturer,
                    onValueChange = { lecturer = it },
                    label = { Text("Mhadhiri / Mkufunzi") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_course_lecturer_input")
                )
                OutlinedTextField(
                    value = creditsText,
                    onValueChange = { creditsText = it },
                    label = { Text("Idadi ya Credits (1 - 6)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_course_credits_input")
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Maelezo Mafupi ya Somo") },
                    modifier = Modifier.fillMaxWidth().testTag("edit_course_desc_input")
                )

                Spacer(modifier = Modifier.height(4.dp))

                OutlinedButton(
                    onClick = { showConfirmDelete = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = RoseAccent),
                    modifier = Modifier.fillMaxWidth().testTag("edit_course_delete_button")
                ) {
                    Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Futa Somo Hili Kabisa", color = RoseAccent)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (code.isNotBlank() && name.isNotBlank()) {
                        val cr = creditsText.toIntOrNull() ?: course.credits
                        onSave(code.trim(), name.trim(), lecturer.trim().ifBlank { course.lecturer }, cr, desc.trim())
                    }
                },
                enabled = code.isNotBlank() && name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                modifier = Modifier.testTag("submit_edit_course_button")
            ) {
                Text("Hifadhi Mabadiliko", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Ghairi")
            }
        }
    )
}
