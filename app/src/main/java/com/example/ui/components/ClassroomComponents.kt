package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CourseSubject
import com.example.data.model.MaterialItem
import com.example.data.model.MaterialType
import com.example.data.model.UserRole
import com.example.ui.theme.*

@Composable
fun EmptyStateCard(title: String, message: String) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceVariantLight),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.Inbox,
                contentDescription = null,
                tint = TextMutedDark,
                modifier = Modifier.size(40.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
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
    onDeleteDownload: ((MaterialItem) -> Unit)? = null
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceLight),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("material_card_${material.id}")
            .then(
                if (material.type == MaterialType.VIDEO && onPlayVideo != null) {
                    Modifier.clickable { onPlayVideo(material) }
                } else if (onOpenDocument != null) {
                    Modifier.clickable { onOpenDocument(material) }
                } else Modifier
            )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Type badge & File size
                val (badgeColor, badgeText, badgeIcon) = when (material.type) {
                    MaterialType.VIDEO -> Triple(RoseAccent, "VIDEO", Icons.Default.PlayCircle)
                    MaterialType.PHOTO -> Triple(Color(0xFF8B5CF6), "PICHA YA UBAO", Icons.Default.Image)
                    MaterialType.NOTES -> Triple(EmeraldAccent, "NOTHI ZA MUHULA", Icons.Default.MenuBook)
                    MaterialType.DOCUMENT -> Triple(IndigoPrimary, "DOCUMENT / EXAM", Icons.Default.Description)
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

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = material.title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = TextPrimaryDark
                )
            )

            Text(
                text = material.description,
                style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark),
                modifier = Modifier.padding(top = 4.dp)
            )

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
                            if (material.authorRole == UserRole.ADMIN) AmberGold else EmeraldAccent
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

                if (material.authorRole == UserRole.ADMIN) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Surface(
                        color = AmberContainer,
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = "Admin",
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

            Spacer(modifier = Modifier.height(12.dp))

            // Action Buttons: [Pakua Nyenzo (Download)] and [Fungua / Tazama (Open/Play)]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Download button (only if not yet downloaded and not downloading)
                if (!material.isDownloaded && material.localCachePath == null && material.downloadProgress == null && onDownload != null) {
                    FilledTonalButton(
                        onClick = { onDownload(material) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("material_download_btn_${material.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Pakua",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Primary View / Open button
                Button(
                    onClick = {
                        if (material.type == MaterialType.VIDEO) {
                            onPlayVideo?.invoke(material)
                        } else {
                            onOpenDocument?.invoke(material)
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (material.type == MaterialType.VIDEO) RoseAccent else IndigoPrimary
                    ),
                    modifier = Modifier
                        .weight(if (!material.isDownloaded && material.localCachePath == null && material.downloadProgress == null && onDownload != null) 1.2f else 1f)
                        .testTag("material_open_btn_${material.id}")
                ) {
                    Icon(
                        imageVector = if (material.type == MaterialType.VIDEO) Icons.Default.PlayArrow else Icons.Default.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (material.type == MaterialType.VIDEO) {
                            if (material.isDownloaded) "Tazama Video (Offline)" else "Tazama Video Sasa"
                        } else {
                            if (material.isDownloaded) "Fungua Nyenzo (Offline)" else "Fungua Nyenzo / PDF"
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
 * Interactive dialog for viewing PDF documents, lecture notes, exam past papers, and whiteboard diagrams.
 */
@Composable
fun MaterialContentViewerDialog(
    material: MaterialItem,
    courseCode: String? = null,
    onDismiss: () -> Unit,
    onDownload: (MaterialItem) -> Unit,
    onToggleBookmark: (String) -> Unit
) {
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
                        MaterialType.PHOTO -> Icons.Default.Image
                        MaterialType.NOTES -> Icons.Default.MenuBook
                        MaterialType.DOCUMENT -> Icons.Default.Description
                    }
                    val tint = when (material.type) {
                        MaterialType.VIDEO -> RoseAccent
                        MaterialType.PHOTO -> Color(0xFF8B5CF6)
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
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Funga")
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Offline ready banner
                if (material.isDownloaded || material.localCachePath != null) {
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
                                text = "Nyenzo hii imehifadhiwa ndani ya simu yako (Inafanya kazi bila bando)",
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
                            Text(material.type.name, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Ukubwa wa Faili:", style = MaterialTheme.typography.labelSmall.copy(color = TextMutedDark))
                            Text("${java.lang.String.format(java.util.Locale.US, "%.1f", material.fileSizeMb)} MB", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Mwandishi:", style = MaterialTheme.typography.labelSmall.copy(color = TextMutedDark))
                            Text("${material.authorName} (${material.authorRole})", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Tarehe ya Kupakiwa:", style = MaterialTheme.typography.labelSmall.copy(color = TextMutedDark))
                            Text(material.uploadedAt, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                        }
                    }
                }

                // Description
                Text(
                    text = material.description,
                    style = MaterialTheme.typography.bodyMedium.copy(color = TextPrimaryDark)
                )

                // Simulated Content Preview
                if (material.type == MaterialType.PHOTO) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(AcademicNavy),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.Draw, contentDescription = null, tint = AmberGold, modifier = Modifier.size(36.dp))
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Mchoro wa Ubao wa Darasa (Whiteboard High-Res)",
                                style = MaterialTheme.typography.labelMedium.copy(color = Color.White, fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "Faili: ${material.urlOrPath}",
                                style = MaterialTheme.typography.labelSmall.copy(color = AmberGold)
                            )
                        }
                    }
                } else {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = IndigoContainer.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Maudhui Yaliyopo Kwenye Nyenzo Hii (Key Topics):",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, color = IndigoPrimary)
                            )
                            Text("• Sehemu ya 1: Nadharia, Dhana Kuu na Muhtasari wa Mhadhiri", style = MaterialTheme.typography.bodySmall)
                            Text("• Sehemu ya 2: Mifano ya Vitendo ya Mahesabu / Code Snippets", style = MaterialTheme.typography.bodySmall)
                            Text("• Sehemu ya 3: Maswali ya Mapitio ya Mtihani wa NACTVET & Chuo", style = MaterialTheme.typography.bodySmall)
                        }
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
                    Text("Pakua Faili (${java.lang.String.format(java.util.Locale.US, "%.1f", material.fileSizeMb)} MB)", fontWeight = FontWeight.Bold)
                }
            } else {
                FilledTonalButton(onClick = onDismiss) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Faili Lipo Tayari", fontWeight = FontWeight.Bold)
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
