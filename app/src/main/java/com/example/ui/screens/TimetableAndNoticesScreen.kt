package com.example.ui.screens

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.ui.ClassroomViewModel
import com.example.ui.components.*
import com.example.ui.theme.*

@Composable
fun TimetableAndNoticesScreen(
    viewModel: ClassroomViewModel,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Ratiba, 1 = Matangazo, 2 = Vilivyohifadhiwa
    val timetable by viewModel.timetable.collectAsState()
    val announcements by viewModel.announcements.collectAsState()
    val materials by viewModel.materials.collectAsState()
    val currentUser by viewModel.currentUser.collectAsState()

    var selectedDay by remember { mutableStateOf("Jumatatu") }
    val days = listOf("Jumatatu", "Jumanne", "Jumatano", "Alhamisi", "Ijumaa")

    val context = androidx.compose.ui.platform.LocalContext.current
    val courses by viewModel.courses.collectAsState()
    val isAdmin = currentUser?.role?.isAdmin == true

    // Dialog States
    var editingSlot by remember { mutableStateOf<TimetableSlot?>(null) }
    var showAddSlotDialog by remember { mutableStateOf(false) }
    var showPostNoticeDialog by remember { mutableStateOf(false) }
    var playingVideoMaterial by remember { mutableStateOf<MaterialItem?>(null) }
    var viewingDocumentMaterial by remember { mutableStateOf<MaterialItem?>(null) }
    var preparedLocalFile by remember { mutableStateOf<java.io.File?>(null) }
    var isPreparingFile by remember { mutableStateOf(false) }

    val activeTargetMaterial = playingVideoMaterial ?: viewingDocumentMaterial
    LaunchedEffect(activeTargetMaterial?.id, activeTargetMaterial?.localCachePath, activeTargetMaterial?.isDownloaded) {
        val target = activeTargetMaterial
        preparedLocalFile = null
        if (target != null && (
                target.isDownloaded ||
                    target.localCachePath != null ||
                    target.contentText.isNotBlank() ||
                    target.urlOrPath.startsWith(com.example.data.repository.MediaStorageManager.FIRESTORE_CLOUD_PREFIX)
                )
        ) {
            isPreparingFile = true
            viewModel.prepareMaterialFile(target) { res ->
                preparedLocalFile = res.getOrNull()
                isPreparingFile = false
            }
        } else {
            isPreparingFile = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BackgroundLight)
    ) {
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = SurfaceLight,
            contentColor = IndigoPrimary
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Ratiba ya Masomo", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                icon = { Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier.testTag("tab_timetable")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Matangazo (${announcements.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                icon = { Icon(Icons.Default.Campaign, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier.testTag("tab_announcements")
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("Vilivyohifadhiwa", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                icon = { Icon(Icons.Default.Bookmark, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier.testTag("tab_bookmarks")
            )
        }

        when (selectedTab) {
            0 -> {
                // Timetable View
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Chagua Siku ya Masomo",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = TextSecondaryDark)
                            )
                            if (isAdmin) {
                                Button(
                                    onClick = { showAddSlotDialog = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Ongeza Kipindi", fontSize = 12.sp)
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(days) { day ->
                                FilterChip(
                                    selected = selectedDay == day,
                                    onClick = { selectedDay = day },
                                    label = { Text(day, fontWeight = FontWeight.SemiBold) }
                                )
                            }
                        }
                    }

                    val daySlots = timetable.filter { it.dayOfWeek == selectedDay }

                    if (daySlots.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "Hakuna vipindi siku ya $selectedDay",
                                message = "Siku hii haina vipindi vilivyoratibiwa kwa darasa hili."
                            )
                        }
                    } else {
                        items(daySlots) { slot ->
                            TimetableSlotCard(
                                slot = slot,
                                isAdmin = isAdmin,
                                onEdit = { editingSlot = slot },
                                onDelete = { viewModel.deleteTimetableSlot(slot.id) }
                            )
                        }
                    }
                }
            }
            1 -> {
                // Announcements View
                val canManageNotices = isAdmin || currentUser?.role == UserRole.CR
                var showConfirmClearNotices by remember { mutableStateOf(false) }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = AmberContainer),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = AmberGold)
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Text(
                                                text = "Ubao Rasmi wa Matangazo ya Darasa",
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = AmberGold)
                                            )
                                            Text(
                                                text = "Taarifa zote kutoka kwa Admin, Walimu na Viongozi wa Darasa.",
                                                style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                                            )
                                        }
                                    }
                                }
                                if (canManageNotices) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Button(
                                        onClick = { showPostNoticeDialog = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = AmberGold),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Default.Campaign, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Weka Tangazo Jipya la Darasa", fontWeight = FontWeight.Bold)
                                    }
                                    if (announcements.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = { viewModel.deleteOldAnnouncements(7) },
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("notices_delete_old_7d_btn")
                                            ) {
                                                Icon(Icons.Default.AutoDelete, contentDescription = null, modifier = Modifier.size(15.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Futa ya Siku 7+", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                            }
                                            OutlinedButton(
                                                onClick = { showConfirmClearNotices = true },
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = RoseAccent),
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("notices_clear_all_btn")
                                            ) {
                                                Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(15.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Futa Yote", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (announcements.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "Hakuna matangazo kwa sasa",
                                message = "Matangazo mapya ya darasa yataonekana hapa yakitumwa na uongozi."
                            )
                        }
                    } else {
                        items(announcements, key = { it.id }) { notice ->
                            AnnouncementItemCard(
                                announcement = notice,
                                canDelete = canManageNotices,
                                onToggleUrgent = { viewModel.toggleAnnouncementUrgency(notice.id, !notice.isUrgent) },
                                onDelete = { viewModel.deleteAnnouncement(notice.id) }
                            )
                        }
                    }
                }

                if (showConfirmClearNotices) {
                    AlertDialog(
                        onDismissRequest = { showConfirmClearNotices = false },
                        title = { Text("Futa Matangazo Yote?", fontWeight = FontWeight.Bold) },
                        text = { Text("Matangazo yote (${announcements.size}) yatafutwa kabisa kwa wanafunzi wote.") },
                        confirmButton = {
                            Button(
                                onClick = {
                                    viewModel.clearAllAnnouncements()
                                    showConfirmClearNotices = false
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = RoseAccent)
                            ) {
                                Text("Futa Yote")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showConfirmClearNotices = false }) { Text("Ghairi") }
                        }
                    )
                }
            }
            2 -> {
                // Bookmarked Materials
                val bookmarked = materials.filter { it.isBookmarked }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (bookmarked.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "Hujahifadhi nyenzo yoyote bado",
                                message = "Unapokuwa kwenye masomo au maudhui, bonyeza alama ya bookmark ili kuihifadhi hapa kwa ajili ya kuipata haraka."
                            )
                        }
                    } else {
                        items(bookmarked) { item ->
                            MaterialCard(
                                material = item,
                                canDelete = currentUser?.role?.isAdmin == true,
                                onDelete = { viewModel.deleteMaterial(item.id) },
                                onBookmark = { viewModel.toggleBookmark(item.id) },
                                onPlayVideo = { playingVideoMaterial = it },
                                onOpenDocument = { viewingDocumentMaterial = it },
                                onDownload = { viewModel.downloadMaterial(it.id) },
                                onDeleteDownload = { viewModel.removeDownloadedMaterial(it.id) },
                                onSaveToPhone = { viewModel.saveMaterialToPhoneDownloads(it) }
                            )
                        }
                    }
                }
            }
        }

        if (editingSlot != null) {
            EditTimetableSlotDialog(
                slot = editingSlot!!,
                onDismiss = { editingSlot = null },
                onSave = { updatedSlot ->
                    viewModel.updateTimetableSlot(updatedSlot)
                    editingSlot = null
                }
            )
        }

        if (showAddSlotDialog) {
            AddTimetableSlotDialog(
                defaultDay = selectedDay,
                onDismiss = { showAddSlotDialog = false },
                onAdd = { newSlot ->
                    viewModel.addTimetableSlot(newSlot)
                    showAddSlotDialog = false
                }
            )
        }

        if (showPostNoticeDialog) {
            BroadcastNoticeDialog(
                onDismiss = { showPostNoticeDialog = false },
                onPost = { title, content, isUrgent ->
                    viewModel.postAnnouncement(title, content, isUrgent)
                    showPostNoticeDialog = false
                }
            )
        }

        playingVideoMaterial?.let { videoMat ->
            val latestMat = materials.find { it.id == videoMat.id } ?: videoMat
            val course = courses.find { it.id == latestMat.courseId }
            LessonVideoPlayerDialog(
                material = latestMat,
                course = course,
                onDismiss = { playingVideoMaterial = null },
                onToggleBookmark = { viewModel.toggleBookmark(it) },
                onDownload = { viewModel.downloadMaterial(it) },
                onSaveToPhone = { viewModel.saveMaterialToPhoneDownloads(it) },
                userEmail = currentUser?.email.orEmpty(),
                localReadableFile = preparedLocalFile
            )
        }

        viewingDocumentMaterial?.let { docMat ->
            val latestMat = materials.find { it.id == docMat.id } ?: docMat
            val course = courses.find { it.id == latestMat.courseId }
            MaterialContentViewerDialog(
                material = latestMat,
                courseCode = course?.code ?: latestMat.courseId,
                onDismiss = { viewingDocumentMaterial = null },
                onDownload = { viewModel.downloadMaterial(it.id) },
                onToggleBookmark = { viewModel.toggleBookmark(it) },
                onSaveToPhone = { viewModel.saveMaterialToPhoneDownloads(it) },
                localReadableFile = preparedLocalFile,
                isPreparingFile = isPreparingFile,
                onPrepareAndOpenExternal = { mat ->
                    viewModel.prepareMaterialFile(mat) { res ->
                        val file = res.getOrNull()
                        if (file != null && file.exists()) {
                            val mime = mat.mimeType.ifBlank {
                                com.example.data.repository.MediaStorageManager.inferMimeType(file.name, mat.type)
                            }
                            com.example.data.repository.MediaStorageManager.openFileWithExternalApp(context, file, mime)
                        } else if (mat.urlOrPath.startsWith("http", true)) {
                            com.example.data.repository.MediaStorageManager.openUrlInBrowser(context, mat.urlOrPath)
                        }
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditTimetableSlotDialog(
    slot: TimetableSlot,
    onDismiss: () -> Unit,
    onSave: (TimetableSlot) -> Unit
) {
    var courseCode by remember { mutableStateOf(slot.courseCode) }
    var courseName by remember { mutableStateOf(slot.courseName) }
    var timeSlot by remember { mutableStateOf(slot.timeSlot) }
    var venue by remember { mutableStateOf(slot.venue) }
    var lecturer by remember { mutableStateOf(slot.lecturer) }
    var dayOfWeek by remember { mutableStateOf(slot.dayOfWeek) }

    val days = listOf("Jumatatu", "Jumanne", "Jumatano", "Alhamisi", "Ijumaa")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.EditCalendar, contentDescription = null, tint = IndigoPrimary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Hariri Kipindi cha Ratiba", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Siku ya Wiki:", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(days) { day ->
                        FilterChip(
                            selected = dayOfWeek == day,
                            onClick = { dayOfWeek = day },
                            label = { Text(day, fontSize = 11.sp) }
                        )
                    }
                }

                OutlinedTextField(
                    value = courseCode,
                    onValueChange = { courseCode = it },
                    label = { Text("Kodi ya Somo (Course Code)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = courseName,
                    onValueChange = { courseName = it },
                    label = { Text("Jina la Somo (Course Name)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = timeSlot,
                    onValueChange = { timeSlot = it },
                    label = { Text("Muda (mfano: 08:00 - 10:00)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = venue,
                    onValueChange = { venue = it },
                    label = { Text("Ukumbi au Maabara (Venue)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = lecturer,
                    onValueChange = { lecturer = it },
                    label = { Text("Mwalimu / Mkufunzi (Lecturer)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        slot.copy(
                            courseCode = courseCode.trim(),
                            courseName = courseName.trim(),
                            timeSlot = timeSlot.trim(),
                            venue = venue.trim(),
                            lecturer = lecturer.trim(),
                            dayOfWeek = dayOfWeek
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTimetableSlotDialog(
    defaultDay: String,
    onDismiss: () -> Unit,
    onAdd: (TimetableSlot) -> Unit
) {
    var courseCode by remember { mutableStateOf("") }
    var courseName by remember { mutableStateOf("") }
    var timeSlot by remember { mutableStateOf("08:00 - 10:00") }
    var venue by remember { mutableStateOf("Computer Lab 1") }
    var lecturer by remember { mutableStateOf("") }
    var dayOfWeek by remember { mutableStateOf(defaultDay) }

    val days = listOf("Jumatatu", "Jumanne", "Jumatano", "Alhamisi", "Ijumaa")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AddCircle, contentDescription = null, tint = IndigoPrimary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Ongeza Kipindi Kipya", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Siku ya Wiki:", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(days) { day ->
                        FilterChip(
                            selected = dayOfWeek == day,
                            onClick = { dayOfWeek = day },
                            label = { Text(day, fontSize = 11.sp) }
                        )
                    }
                }

                OutlinedTextField(
                    value = courseCode,
                    onValueChange = { courseCode = it },
                    label = { Text("Kodi ya Somo (mfano: CS 201)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = courseName,
                    onValueChange = { courseName = it },
                    label = { Text("Jina la Somo (mfano: Data Structures)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = timeSlot,
                    onValueChange = { timeSlot = it },
                    label = { Text("Muda wa Kipindi (mfano: 10:00 - 12:00)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = venue,
                    onValueChange = { venue = it },
                    label = { Text("Ukumbi au Maabara (Venue)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = lecturer,
                    onValueChange = { lecturer = it },
                    label = { Text("Mhadhiri (Lecturer)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (courseCode.isNotBlank() && courseName.isNotBlank()) {
                        val newSlot = TimetableSlot(
                            id = java.util.UUID.randomUUID().toString(),
                            dayOfWeek = dayOfWeek,
                            timeSlot = timeSlot.ifBlank { "08:00 - 10:00" },
                            courseCode = courseCode.trim().uppercase(),
                            courseName = courseName.trim(),
                            venue = venue.ifBlank { "SUZA Main Campus" },
                            lecturer = lecturer.ifBlank { "Mhadhiri" }
                        )
                        onAdd(newSlot)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                enabled = courseCode.isNotBlank() && courseName.isNotBlank()
            ) {
                Text("Ongeza Kipindi", fontWeight = FontWeight.Bold)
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
fun TimetableSlotCard(
    slot: TimetableSlot,
    isAdmin: Boolean = false,
    onEdit: () -> Unit = {},
    onDelete: () -> Unit = {}
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceLight),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = IndigoContainer,
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Default.AccessTime, contentDescription = null, tint = IndigoPrimary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = slot.timeSlot,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = IndigoPrimary
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(color = Color(0xFFE0E7FF), shape = RoundedCornerShape(4.dp)) {
                        Text(
                            text = slot.courseCode,
                            color = IndigoPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = slot.courseName,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = TextPrimaryDark)
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.LocationOn, contentDescription = null, tint = EmeraldAccent, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = slot.venue, style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark, fontWeight = FontWeight.Medium))

                    Spacer(modifier = Modifier.width(12.dp))
                    Icon(Icons.Default.Person, contentDescription = null, tint = TextMutedDark, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = slot.lecturer, style = MaterialTheme.typography.labelSmall.copy(color = TextMutedDark))
                }
            }

            if (isAdmin) {
                Spacer(modifier = Modifier.width(8.dp))
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Hariri Kipindi",
                            tint = IndigoPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Futa Kipindi",
                            tint = RoseAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AnnouncementItemCard(
    announcement: Announcement,
    canDelete: Boolean,
    onToggleUrgent: (() -> Unit)? = null,
    onDelete: () -> Unit
) {
    val ageDays = ((System.currentTimeMillis() - announcement.createdAtEpochMs).coerceAtLeast(0L) / (24L * 60L * 60L * 1000L)).toInt()
    val ageLabel = when {
        ageDays <= 0 -> announcement.date
        ageDays == 1 -> "Jana (Siku 1)"
        else -> "Siku $ageDays zilizopita"
    }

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
                if (announcement.isUrgent) {
                    Surface(
                        color = RoseContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Default.PriorityHigh, contentDescription = null, tint = RoseAccent, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "DHARURA / URGENT",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = RoseAccent
                                )
                            )
                        }
                    }
                } else {
                    Surface(
                        color = IndigoContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "TANGAZO",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = IndigoPrimary
                            ),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                if (canDelete) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (onToggleUrgent != null) {
                            IconButton(
                                onClick = onToggleUrgent,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = if (announcement.isUrgent) Icons.Default.NotificationsOff else Icons.Default.NotificationsActive,
                                    contentDescription = if (announcement.isUrgent) "Ondoa alama ya dharura" else "Weka kama dharura",
                                    tint = if (announcement.isUrgent) AmberGold else TextMutedDark,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("delete_announcement_btn_${announcement.id}")
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Futa tangazo", tint = RoseAccent, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = announcement.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = TextPrimaryDark)
            )

            Text(
                text = announcement.content,
                style = MaterialTheme.typography.bodyMedium.copy(color = TextSecondaryDark),
                modifier = Modifier.padding(top = 6.dp)
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Kutoka: ${announcement.author}",
                    style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark, fontWeight = FontWeight.SemiBold)
                )
                Text(
                    text = ageLabel,
                    style = MaterialTheme.typography.labelSmall.copy(color = TextMutedDark)
                )
            }
        }
    }
}
