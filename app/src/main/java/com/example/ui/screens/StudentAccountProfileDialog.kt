package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.*
import com.example.data.repository.MediaStorageManager
import com.example.ui.ClassroomViewModel
import com.example.ui.components.MaterialContentViewerDialog
import com.example.ui.theme.*
import java.io.File

/**
 * Comprehensive Student Account & Profile Screen:
 * - Student identification with SUZA Registration number, Verified Badge, and Role
 * - Academic metrics (GPA, Year & Semester, Completed Credits, Enrolled Subjects)
 * - Institutional contact info and Device-lock binding status
 * - Customizable Bio & Study Specialization interests
 * - Firebase Cloud Messaging (FCM) push notification preferences & live test dispatcher
 * - Profile editing and saved materials / upcoming meetings overview
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudentAccountProfileDialog(
    viewModel: ClassroomViewModel,
    onDismiss: () -> Unit,
    onOpenNotificationCenter: () -> Unit
) {
    val context = LocalContext.current
    val currentUser by viewModel.currentUser.collectAsState()
    val studentProfile by viewModel.studentProfile.collectAsState()
    val fcmToken by viewModel.fcmToken.collectAsState()
    val materials by viewModel.materials.collectAsState()
    val courses by viewModel.courses.collectAsState()
    val meetings by viewModel.meetings.collectAsState()
    val isUploading by viewModel.isUploading.collectAsState()
    val uploadProgress by viewModel.uploadProgress.collectAsState()

    var showEditProfileDialog by remember { mutableStateOf(false) }
    var selectedProfileTab by remember { mutableIntStateOf(0) } // 0 = Wasifu & Masomo, 1 = Arifa za FCM, 2 = Vitu Vilivyohifadhiwa
    var playingVideoMaterial by remember { mutableStateOf<MaterialItem?>(null) }
    var viewingDocumentMaterial by remember { mutableStateOf<MaterialItem?>(null) }
    var preparedLocalFile by remember { mutableStateOf<File?>(null) }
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

    val bookmarkedMaterials = materials.filter { it.isBookmarked }
    val upcomingMeetings = meetings.filter { !it.isCompleted }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = "Wasifu wa Mwanafunzi (Student Profile)",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "Akaunti Rasmi ya Mwanafunzi • SUZA",
                                style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark)
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss, modifier = Modifier.testTag("student_profile_back_btn")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Rudi")
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { showEditProfileDialog = true },
                            modifier = Modifier.testTag("edit_profile_action_btn")
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = "Hariri Wasifu", tint = IndigoPrimary)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = SurfaceLight)
                )
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .background(BackgroundLight)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Spacer(modifier = Modifier.height(6.dp))
                }

                // =========================================================================
                // 1. STUDENT IDENTITY HERO CARD
                // =========================================================================
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("student_identity_hero_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            // Avatar with verified badge and photo edit overlay
                            var showAvatarPickerDialog by remember { mutableStateOf(false) }

                            Box(
                                contentAlignment = Alignment.BottomEnd,
                                modifier = Modifier.clickable { showAvatarPickerDialog = true }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(88.dp)
                                        .clip(CircleShape)
                                        .background(Color(studentProfile.avatarColorHex))
                                        .border(3.dp, IndigoPrimary.copy(alpha = 0.3f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val photoUri = studentProfile.profilePhotoUri
                                    val resolvedPhotoModel by produceState<Any?>(
                                        initialValue = photoUri?.takeIf {
                                            it.startsWith("http", true) || it.startsWith("content://", true) || it.startsWith("file://", true)
                                        },
                                        key1 = photoUri
                                    ) {
                                        value = when {
                                            photoUri.isNullOrBlank() -> null
                                            photoUri.startsWith(com.example.data.repository.MediaStorageManager.FIRESTORE_CLOUD_PREFIX) ->
                                                com.example.data.repository.MediaStorageManager.resolveCloudUriToLocalFile(
                                                    context,
                                                    photoUri,
                                                    "avatar_${studentProfile.id}.jpg"
                                                )
                                            photoUri.startsWith("http", true) ||
                                                photoUri.startsWith("content://", true) ||
                                                photoUri.startsWith("file://", true) -> photoUri
                                            else -> null
                                        }
                                    }
                                    if (resolvedPhotoModel != null) {
                                        coil.compose.AsyncImage(
                                            model = resolvedPhotoModel,
                                            contentDescription = "Picha ya Wasifu",
                                            modifier = Modifier.fillMaxSize().clip(CircleShape),
                                            contentScale = androidx.compose.ui.layout.ContentScale.Crop
                                        )
                                    } else {
                                        Text(
                                            text = studentProfile.name.split(" ").mapNotNull { it.firstOrNull()?.toString() }.take(2).joinToString("").ifEmpty { "AH" },
                                            color = Color.White,
                                            fontSize = 28.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                // Camera Edit Badge
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(IndigoPrimary)
                                        .border(2.dp, Color.White, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CameraAlt,
                                        contentDescription = "Badilisha Picha ya Wasifu",
                                        tint = Color.White,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            TextButton(
                                onClick = { showAvatarPickerDialog = true },
                                modifier = Modifier.height(30.dp)
                            ) {
                                Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(14.dp), tint = IndigoPrimary)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Badilisha Picha ya Wasifu", fontSize = 12.sp, color = IndigoPrimary, fontWeight = FontWeight.SemiBold)
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            Text(
                                text = studentProfile.name,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(6.dp))

                            // SUZA Reg & Role Row
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    color = IndigoContainer,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Icon(Icons.Default.School, contentDescription = null, tint = IndigoPrimary, modifier = Modifier.size(13.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = studentProfile.regNumber,
                                            color = IndigoPrimary,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp
                                        )
                                    }
                                }

                                Surface(
                                    color = when (currentUser?.role) {
                                        UserRole.SUPER_ADMIN -> AmberContainer
                                        UserRole.CO_ADMIN -> IndigoContainer
                                        UserRole.CR -> IndigoAccent.copy(alpha = 0.15f)
                                        else -> EmeraldContainer
                                    },
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = when (currentUser?.role) {
                                            UserRole.SUPER_ADMIN -> "Super Admin (Mwenye Mamlaka Kamili)"
                                            UserRole.CO_ADMIN -> "Co-Admin / Mwalimu"
                                            UserRole.CR -> "Class Rep (CR)"
                                            else -> "Mwanafunzi Binafsi"
                                        },
                                        color = when (currentUser?.role) {
                                            UserRole.SUPER_ADMIN -> AmberGold
                                            UserRole.CO_ADMIN -> IndigoPrimary
                                            UserRole.CR -> IndigoAccent
                                            else -> EmeraldAccent
                                        },
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            // Personal Password Protection Badge
                            Surface(
                                color = EmeraldContainer.copy(alpha = 0.6f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.padding(horizontal = 8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Default.Lock, contentDescription = null, tint = EmeraldAccent, modifier = Modifier.size(12.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Nenosiri Binafsi limelindwa • Akaunti Hii Imefungwa kwako tu",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = EmeraldAccent
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Text(
                                text = studentProfile.bio,
                                style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            )

                            // Avatar Picker Dialog
                            if (showAvatarPickerDialog) {
                                ProfileAvatarSelectionDialog(
                                    currentAvatarUri = studentProfile.profilePhotoUri,
                                    isUploading = isUploading,
                                    uploadProgress = uploadProgress ?: 0f,
                                    onPickGalleryPhoto = { uri ->
                                        viewModel.uploadProfilePhotoFromUri(context, uri) { success, _ ->
                                            if (success) showAvatarPickerDialog = false
                                        }
                                    },
                                    onSelectAvatar = { newUri ->
                                        viewModel.updateProfilePhoto(newUri)
                                        showAvatarPickerDialog = false
                                    },
                                    onDismiss = { showAvatarPickerDialog = false }
                                )
                            }
                        }
                    }
                }

                // =========================================================================
                // 2. PROFILE SECTION TABS
                // =========================================================================
                item {
                    TabRow(
                        selectedTabIndex = selectedProfileTab,
                        containerColor = SurfaceLight,
                        contentColor = IndigoPrimary,
                        modifier = Modifier.clip(RoundedCornerShape(12.dp))
                    ) {
                        Tab(
                            selected = selectedProfileTab == 0,
                            onClick = { selectedProfileTab = 0 },
                            text = { Text("Wasifu & Masomo", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                        )
                        Tab(
                            selected = selectedProfileTab == 1,
                            onClick = { selectedProfileTab = 1 },
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Arifa za Push (FCM)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        )
                        Tab(
                            selected = selectedProfileTab == 2,
                            onClick = { selectedProfileTab = 2 },
                            text = { Text("Vilivyohifadhiwa", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                        )
                    }
                }

                // =========================================================================
                // TAB 0: ACADEMIC DETAILS & CONTACT INFO
                // =========================================================================
                if (selectedProfileTab == 0) {
                    // Academic Progress
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Maendeleo ya Masomo (Academic Progress)",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Surface(color = IndigoContainer, shape = RoundedCornerShape(6.dp)) {
                                        Text(
                                            text = studentProfile.currentSemester,
                                            color = IndigoPrimary,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = studentProfile.programName,
                                    style = MaterialTheme.typography.bodyMedium.copy(color = TextSecondaryDark)
                                )

                                Spacer(modifier = Modifier.height(14.dp))

                                // Metrics Grid
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    ProfileStatCard(
                                        label = "Wastani (GPA)",
                                        value = studentProfile.gpa,
                                        icon = Icons.Default.Grade,
                                        tint = AmberGold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    ProfileStatCard(
                                        label = "Mikopo (Credits)",
                                        value = "${studentProfile.completedCredits} / 120",
                                        icon = Icons.Default.CheckCircle,
                                        tint = EmeraldAccent,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    ProfileStatCard(
                                        label = "Muhula wa Sasa",
                                        value = "Mwaka ${studentProfile.academicYear}",
                                        icon = Icons.Default.CalendarToday,
                                        tint = IndigoPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    ProfileStatCard(
                                        label = "Masomo Muhula Huu",
                                        value = "${studentProfile.enrolledCoursesCount} Masomo",
                                        icon = Icons.Default.MenuBook,
                                        tint = Color(0xFF8B5CF6),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    // Specialization & Study Interests
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = "Utaalamu & Lengo la Kujifunza",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Utaalamu: ${studentProfile.specialization}",
                                    style = MaterialTheme.typography.bodyMedium.copy(color = TextPrimaryDark, fontWeight = FontWeight.SemiBold)
                                )

                                Spacer(modifier = Modifier.height(10.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf("Veterinary Surgery", "Epidemiology", "Animal Nutrition", "Livestock Production").forEach { tag ->
                                        Surface(
                                            color = IndigoPrimary.copy(alpha = 0.1f),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = tag,
                                                color = IndigoPrimary,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Contact & Security Binding Card
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = "Mawasiliano & Usalama wa Kifaa",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Spacer(modifier = Modifier.height(12.dp))

                                ContactRowItem(
                                    icon = Icons.Default.Email,
                                    label = "Barua Pepe ya Chuo",
                                    value = studentProfile.email
                                )

                                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = Color.LightGray.copy(alpha = 0.3f))

                                ContactRowItem(
                                    icon = Icons.Default.Phone,
                                    label = "Namba ya Simu",
                                    value = studentProfile.phone
                                )

                                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = Color.LightGray.copy(alpha = 0.3f))

                                ContactRowItem(
                                    icon = Icons.Default.PhoneAndroid,
                                    label = "Kifaa Kilichofungwa (Single Device Lock)",
                                    value = studentProfile.deviceId
                                )
                            }
                        }
                    }
                }

                // =========================================================================
                // TAB 1: FIREBASE CLOUD MESSAGING & PUSH NOTIFICATIONS
                // =========================================================================
                if (selectedProfileTab == 1) {
                    // FCM Status Card
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = IndigoContainer),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.CloudDone, contentDescription = null, tint = IndigoPrimary, modifier = Modifier.size(24.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Firebase Cloud Messaging (FCM)",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = IndigoPrimary)
                                        )
                                    }

                                    Surface(color = EmeraldContainer, shape = RoundedCornerShape(6.dp)) {
                                        Text(
                                            text = "IMEUNGANISHWA",
                                            color = EmeraldAccent,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 9.sp,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Text(
                                    text = "Huduma ya FCM inakuwezesha kupata arifa za mara moja (Instant Push Notifications) pale nyenzo mpya ya somo inapopakiwa, mkutano wa darasa unaporatibiwa, au majadiliano ya kikundi yanapofanyika.",
                                    style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                                )

                                Spacer(modifier = Modifier.height(10.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "FCM Token: ${fcmToken.take(20)}...",
                                        fontSize = 11.sp,
                                        color = TextMutedDark
                                    )

                                    TextButton(
                                        onClick = {
                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            val clip = ClipData.newPlainText("FCM Token", fcmToken)
                                            clipboard.setPrimaryClip(clip)
                                            viewModel.showNotification("FCM Device Token imenakiliwa!", false)
                                        }
                                    ) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Nakili Token", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    // Push Notification Category Toggles
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = "Uchaguzi wa Arifa za Kupokea (Notification Preferences)",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Spacer(modifier = Modifier.height(12.dp))

                                // Master Push Switch
                                NotificationToggleRow(
                                    title = "Washa Arifa Zote za Push",
                                    subtitle = "Pokea arifa zote za mfumo kwenye simu yako",
                                    isChecked = studentProfile.pushNotificationsEnabled,
                                    onCheckedChange = { isChecked ->
                                        viewModel.updateStudentProfile(studentProfile.copy(pushNotificationsEnabled = isChecked))
                                    }
                                )

                                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = Color.LightGray.copy(alpha = 0.3f))

                                // 1. New Material Notifications
                                NotificationToggleRow(
                                    title = "Nyenzo Mpya za Masomo (New Study Materials)",
                                    subtitle = "Arifa mara video mpya, PDF, au nothi za somo zinapopakiwa",
                                    isChecked = studentProfile.notifyNewMaterials && studentProfile.pushNotificationsEnabled,
                                    enabled = studentProfile.pushNotificationsEnabled,
                                    onCheckedChange = { isChecked ->
                                        viewModel.updateStudentProfile(studentProfile.copy(notifyNewMaterials = isChecked))
                                    }
                                )

                                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = Color.LightGray.copy(alpha = 0.3f))

                                // 2. Scheduled Meetings Notifications
                                NotificationToggleRow(
                                    title = "Mikutano ya Darasa (Scheduled Class Meetings)",
                                    subtitle = "Arifa za vipindi vya Google Meet na Zoom kabla ya kuanza",
                                    isChecked = studentProfile.notifyUpcomingMeetings && studentProfile.pushNotificationsEnabled,
                                    enabled = studentProfile.pushNotificationsEnabled,
                                    onCheckedChange = { isChecked ->
                                        viewModel.updateStudentProfile(studentProfile.copy(notifyUpcomingMeetings = isChecked))
                                    }
                                )

                                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = Color.LightGray.copy(alpha = 0.3f))

                                // 3. Group Chat Notifications
                                NotificationToggleRow(
                                    title = "Majadiliano ya Kikundi (Upcoming Group Chats)",
                                    subtitle = "Arifa za jumbe mpya na maswali kwenye chumba cha majadiliano",
                                    isChecked = studentProfile.notifyGroupChats && studentProfile.pushNotificationsEnabled,
                                    enabled = studentProfile.pushNotificationsEnabled,
                                    onCheckedChange = { isChecked ->
                                        viewModel.updateStudentProfile(studentProfile.copy(notifyGroupChats = isChecked))
                                    }
                                )
                            }
                        }
                    }

                    // Test FCM Dispatch Buttons
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = "Jaribu Arifa za FCM (Test Push Notifications)",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Bofya kitufe chochote hapa chini ili kupokea arifa ya majaribio ya FCM mara moja kwenye simu yako:",
                                    style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                                )

                                Spacer(modifier = Modifier.height(12.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { viewModel.sendTestPushNotification(context, NotificationCategory.NEW_MATERIAL) },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent),
                                        modifier = Modifier.weight(1f).testTag("test_notif_material_btn")
                                    ) {
                                        Icon(Icons.Default.VideoLibrary, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Nyenzo Mpya", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }

                                    Button(
                                        onClick = { viewModel.sendTestPushNotification(context, NotificationCategory.UPCOMING_MEETING) },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                                        modifier = Modifier.weight(1f).testTag("test_notif_meeting_btn")
                                    ) {
                                        Icon(Icons.Default.VideoCall, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Mkutano", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Button(
                                    onClick = { viewModel.sendTestPushNotification(context, NotificationCategory.GROUP_CHAT) },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6)),
                                    modifier = Modifier.fillMaxWidth().testTag("test_notif_chat_btn")
                                ) {
                                    Icon(Icons.Default.Forum, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Jaribu Arifa ya Majadiliano (Group Chat)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // =========================================================================
                // TAB 2: BOOKMARKED MATERIALS & SCHEDULED MEETINGS
                // =========================================================================
                if (selectedProfileTab == 2) {
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Nyenzo Zilizohifadhiwa (Bookmarks)",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Surface(color = AmberContainer, shape = RoundedCornerShape(6.dp)) {
                                        Text(
                                            text = "${bookmarkedMaterials.size} Nyenzo",
                                            color = AmberGold,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                if (bookmarkedMaterials.isEmpty()) {
                                    Text(
                                        text = "Hujafungua au kuhifadhi nyenzo yoyote bado. Bonyeza alama ya bookmark kwenye masomo ili kuhifadhi.",
                                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                                    )
                                } else {
                                    bookmarkedMaterials.take(4).forEach { mat ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable {
                                                    if (mat.type == MaterialType.VIDEO || mat.type == MaterialType.AUDIO) {
                                                        playingVideoMaterial = mat
                                                    } else {
                                                        viewingDocumentMaterial = mat
                                                    }
                                                }
                                                .padding(vertical = 6.dp, horizontal = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = when (mat.type) {
                                                    MaterialType.VIDEO -> Icons.Default.PlayCircle
                                                    MaterialType.AUDIO -> Icons.Default.GraphicEq
                                                    MaterialType.PHOTO -> Icons.Default.Image
                                                    else -> Icons.Default.Description
                                                },
                                                contentDescription = null,
                                                tint = IndigoPrimary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(text = mat.title, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1)
                                                Text(text = "${mat.courseId} • ${mat.authorName}", fontSize = 10.sp, color = TextMutedDark)
                                            }
                                            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = TextMutedDark, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Mikutano Yako Ijayo",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Surface(color = IndigoContainer, shape = RoundedCornerShape(6.dp)) {
                                        Text(
                                            text = "${upcomingMeetings.size} Mikutano",
                                            color = IndigoPrimary,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                if (upcomingMeetings.isEmpty()) {
                                    Text(
                                        text = "Hakuna mikutano iliyoratibiwa kwa sasa.",
                                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                                    )
                                } else {
                                    upcomingMeetings.take(3).forEach { mt ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable(enabled = mt.meetLink.isNotBlank()) {
                                                    MediaStorageManager.openUrlInBrowser(context, mt.meetLink)
                                                }
                                                .padding(vertical = 6.dp, horizontal = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Default.VideoCall, contentDescription = null, tint = IndigoPrimary, modifier = Modifier.size(20.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(text = mt.title, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1)
                                                Text(text = "${mt.dateDisplay} saa ${mt.timeDisplay} • ${mt.platform}", fontSize = 10.sp, color = TextMutedDark)
                                            }
                                            if (mt.meetLink.isNotBlank()) {
                                                Icon(Icons.Default.OpenInNew, contentDescription = null, tint = IndigoPrimary, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }

    // =========================================================================
    // EDIT STUDENT PROFILE MODAL
    // =========================================================================
    if (showEditProfileDialog) {
        var editName by remember { mutableStateOf(studentProfile.name) }
        var editPhone by remember { mutableStateOf(studentProfile.phone) }
        var editBio by remember { mutableStateOf(studentProfile.bio) }
        var editSpecialization by remember { mutableStateOf(studentProfile.specialization) }

        var editNewPassword by remember { mutableStateOf("") }
        var editConfirmPassword by remember { mutableStateOf("") }
        var showPassword by remember { mutableStateOf(false) }
        var passwordErrorMessage by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showEditProfileDialog = false },
            title = {
                Text(
                    text = "Hariri Wasifu & Nenosiri Binafsi",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = editName,
                        onValueChange = { editName = it },
                        label = { Text("Jina Kamili la Mwanafunzi") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("edit_profile_name_input")
                    )

                    OutlinedTextField(
                        value = editPhone,
                        onValueChange = { editPhone = it },
                        label = { Text("Namba ya Simu (WhatsApp / Calls)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("edit_profile_phone_input")
                    )

                    OutlinedTextField(
                        value = editSpecialization,
                        onValueChange = { editSpecialization = it },
                        label = { Text("Utaalamu unaopendelea (Specialization)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("edit_profile_spec_input")
                    )

                    OutlinedTextField(
                        value = editBio,
                        onValueChange = { editBio = it },
                        label = { Text("Kuhusu Wewe (Bio)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("edit_profile_bio_input")
                    )

                    HorizontalDivider(color = Color.LightGray.copy(alpha = 0.4f))

                    Text(
                        text = "🔒 Badilisha Nenosiri Binafsi la Kuingilia:",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = IndigoPrimary)
                    )

                    OutlinedTextField(
                        value = editNewPassword,
                        onValueChange = {
                            editNewPassword = it
                            passwordErrorMessage = null
                        },
                        label = { Text("Nenosiri Jipya (Acha tupu kama hutaki kubadili)") },
                        singleLine = true,
                        visualTransformation = if (showPassword) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = null
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("edit_profile_new_password_input")
                    )

                    if (editNewPassword.isNotBlank()) {
                        OutlinedTextField(
                            value = editConfirmPassword,
                            onValueChange = {
                                editConfirmPassword = it
                                passwordErrorMessage = null
                            },
                            label = { Text("Thibitisha Nenosiri Jipya") },
                            singleLine = true,
                            visualTransformation = if (showPassword) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth().testTag("edit_profile_confirm_password_input")
                        )
                    }

                    passwordErrorMessage?.let { err ->
                        Text(
                            text = err,
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (editNewPassword.isNotBlank()) {
                            if (editNewPassword.length < 8) {
                                passwordErrorMessage = "Nenosiri lazima liwe na angalau herufi 8."
                                return@Button
                            }
                            if (editNewPassword != editConfirmPassword) {
                                passwordErrorMessage = "Manenosiri hayafanani! Tafadhali thibitisha vizuri."
                                return@Button
                            }
                            viewModel.updatePersonalPassword(editNewPassword)
                        }

                        val updated = studentProfile.copy(
                            name = editName.trim().ifEmpty { studentProfile.name },
                            phone = editPhone.trim().ifEmpty { studentProfile.phone },
                            bio = editBio.trim().ifEmpty { studentProfile.bio },
                            specialization = editSpecialization.trim().ifEmpty { studentProfile.specialization }
                        )
                        viewModel.updateStudentProfile(updated)
                        showEditProfileDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                    modifier = Modifier.testTag("save_profile_btn")
                ) {
                    Text("Hifadhi Mabadiliko", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditProfileDialog = false }) {
                    Text("Ghairi")
                }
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
            localReadableFile = preparedLocalFile,
            isPreparingFile = isPreparingFile,
            onPrepareAndOpenExternal = { mat ->
                viewModel.prepareMaterialFile(mat) { res ->
                    val file = res.getOrNull()
                    if (file != null && file.exists()) {
                        val mime = mat.mimeType.ifBlank {
                            MediaStorageManager.inferMimeType(file.name, mat.type)
                        }
                        MediaStorageManager.openFileWithExternalApp(context, file, mime)
                    } else if (mat.urlOrPath.startsWith("http", true)) {
                        MediaStorageManager.openUrlInBrowser(context, mat.urlOrPath)
                    }
                }
            }
        )
    }
}

/**
 * Avatar & Profile Photo Selection Dialog
 * Allows students and admins to pick a real photo from phone gallery, choose an avatar preset, or provide an image URL.
 */
@Composable
fun ProfileAvatarSelectionDialog(
    currentAvatarUri: String?,
    onSelectAvatar: (String) -> Unit,
    onDismiss: () -> Unit,
    isUploading: Boolean = false,
    uploadProgress: Float = 0f,
    onPickGalleryPhoto: ((Uri) -> Unit)? = null
) {
    var customUrl by remember { mutableStateOf(if (currentAvatarUri?.startsWith("http") == true) currentAvatarUri else "") }
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            onPickGalleryPhoto?.invoke(uri)
        }
    }

    val presetAvatars = listOf(
        Triple("avatar_amina", "Amina Ally", 0xFF4338CA),
        Triple("avatar_peter", "Peter Joseph", 0xFF0D9488),
        Triple("avatar_kelvin", "Kelvin Moses", 0xFF2563EB),
        Triple("avatar_grace", "Grace John", 0xFFE11D48),
        Triple("avatar_rashid", "Rashid Khamis", 0xFFD97706),
        Triple("avatar_superadmin", "Super Admin", 0xFFB45309),
        Triple("avatar_coadmin", "Mwalimu Admin", 0xFF6366F1),
        Triple("avatar_fatma", "Fatma Said", 0xFF059669)
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.PhotoCamera, contentDescription = null, tint = IndigoPrimary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Chagua Picha ya Wasifu", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (onPickGalleryPhoto != null) {
                    Button(
                        onClick = {
                            galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        enabled = !isUploading,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().testTag("pick_profile_photo_gallery_btn")
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isUploading) "Inapakia picha ${(uploadProgress * 100).toInt()}%..." else "Chagua Picha Kutoka Gallery ya Simu",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                    if (isUploading) {
                        LinearProgressIndicator(
                            progress = { uploadProgress },
                            color = EmeraldAccent,
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp))
                        )
                    }
                }

                Text(
                    text = "Au chagua avatar ya darasa:",
                    style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                )

                // Avatar Grid Presets
                androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                    columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(4),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(presetAvatars.size) { idx ->
                        val (id, label, colorHex) = presetAvatars[idx]
                        val isSelected = currentAvatarUri == id

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) IndigoContainer else Color.Transparent)
                                .clickable { onSelectAvatar(id) }
                                .padding(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(Color(colorHex))
                                    .border(if (isSelected) 2.dp else 0.dp, IndigoPrimary, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label.split(" ").mapNotNull { it.firstOrNull()?.toString() }.take(2).joinToString(""),
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = label.split(" ").firstOrNull() ?: "",
                                fontSize = 10.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) IndigoPrimary else TextPrimaryDark,
                                maxLines = 1
                            )
                        }
                    }
                }

                HorizontalDivider(color = Color.LightGray.copy(alpha = 0.3f))

                // Custom Image URL Input
                Text(
                    text = "Au weka kiungo (URL) ya picha yako:",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                )

                OutlinedTextField(
                    value = customUrl,
                    onValueChange = { customUrl = it },
                    placeholder = { Text("https://example.com/picha.jpg", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("custom_avatar_url_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (customUrl.isNotBlank()) {
                        onSelectAvatar(customUrl.trim())
                    }
                },
                enabled = customUrl.isNotBlank() && !isUploading,
                colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
            ) {
                Text("Tumia URL Hii", fontWeight = FontWeight.Bold)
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
private fun ProfileStatCard(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = tint.copy(alpha = 0.08f),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = value, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimaryDark)
            Text(text = label, fontSize = 10.sp, color = TextSecondaryDark)
        }
    }
}

@Composable
private fun ContactRowItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(IndigoContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = IndigoPrimary, modifier = Modifier.size(16.dp))
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column {
            Text(text = label, fontSize = 10.sp, color = TextMutedDark)
            Text(text = value, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = TextPrimaryDark)
        }
    }
}

@Composable
private fun NotificationToggleRow(
    title: String,
    subtitle: String,
    isChecked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!isChecked) },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = if (enabled) TextPrimaryDark else TextMutedDark
                )
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
            )
        }

        Switch(
            checked = isChecked,
            onCheckedChange = onCheckedChange,
            enabled = enabled
        )
    }
}
