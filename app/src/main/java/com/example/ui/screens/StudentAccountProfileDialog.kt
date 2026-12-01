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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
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
import com.example.BuildConfig
import com.example.data.model.*
import com.example.data.repository.MediaStorageManager
import com.example.data.security.AppSecurityGuard
import com.example.data.security.BiometricAuthHelper
import com.example.data.local.SecureStorageManager
import com.example.data.service.AppUpdateState
import com.example.ui.ClassroomViewModel
import com.example.ui.components.MaterialContentViewerDialog
import com.example.ui.theme.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
    val chatMessages by viewModel.chatMessages.collectAsState()
    val isUploading by viewModel.isUploading.collectAsState()
    val uploadProgress by viewModel.uploadProgress.collectAsState()
    val githubUpdateRepo by viewModel.githubUpdateRepo.collectAsState()
    val updateState by viewModel.updateState.collectAsState()
    val securityPosture by viewModel.securityPosture.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.refreshSecurityPosture(context)
    }

    val isAdminRole = currentUser?.role?.isAdmin == true || viewModel.isRealSuperAdmin.collectAsState().value
    val secureStorage = remember { SecureStorageManager.getInstance(context) }
    var biometricEnabled by remember { mutableStateOf(secureStorage.isBiometricEnrolled()) }
    var showBiometricPasswordDialog by remember { mutableStateOf(false) }
    var showInlineGitHubEditor by remember { mutableStateOf(false) }
    var inlineGitHubRepoInput by remember(githubUpdateRepo) { mutableStateOf(githubUpdateRepo) }
    var selectedProfileMeeting by remember { mutableStateOf<ClassMeeting?>(null) }

    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showChatPreviewModal by remember { mutableStateOf(false) }
    var showChangePasswordDialog by remember { mutableStateOf(false) }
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
                                text = "Akaunti & Wasifu Wangu",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = when (currentUser?.role) {
                                    UserRole.SUPER_ADMIN -> "Super Admin • SUZA"
                                    UserRole.CO_ADMIN, UserRole.ADMIN -> "Co-Admin • SUZA"
                                    UserRole.CR -> "Class Rep (CR) • SUZA"
                                    else -> "Mwanafunzi • SUZA"
                                },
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
                            onClick = onOpenNotificationCenter,
                            modifier = Modifier.testTag("profile_open_notifications_btn")
                        ) {
                            Icon(Icons.Default.Notifications, contentDescription = "Fungua Arifa", tint = IndigoPrimary)
                        }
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

                            Spacer(modifier = Modifier.height(12.dp))

                            // Live WhatsApp Chat Appearance Preview Pill
                            Surface(
                                color = EmeraldContainer.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { showChatPreviewModal = true }
                                    .testTag("chat_profile_preview_pill")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    UserProfileAvatar(
                                        name = studentProfile.name,
                                        role = currentUser?.role ?: UserRole.STUDENT,
                                        profilePhotoUri = studentProfile.profilePhotoUri,
                                        avatarId = studentProfile.avatarId,
                                        size = 34.dp,
                                        borderColor = EmeraldAccent.copy(alpha = 0.5f)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Muonekano Wako Kwenye Chat (WhatsApp Preview)",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                color = EmeraldAccent
                                            )
                                        )
                                        Text(
                                            text = "${studentProfile.name} • ${studentProfile.bio}",
                                            style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Default.ChevronRight,
                                        contentDescription = "Hakiki wasifu wako kwenye chat",
                                        tint = EmeraldAccent
                                    )
                                }
                            }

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
                                        tint = IndigoAccent,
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

                    // Real Activity Summary Card
                    item {
                        val myChatCount = chatMessages.count { msg ->
                            currentUser != null && (msg.senderId == currentUser?.id || msg.senderName == currentUser?.name)
                        }
                        val offlineDownloadedCount = materials.count { it.isDownloaded }

                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = "Takwimu Zako za Darasa",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    ProfileStatCard(
                                        label = "Jumbe Zako Chat",
                                        value = "$myChatCount Jumbe",
                                        icon = Icons.Default.Forum,
                                        tint = IndigoPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    ProfileStatCard(
                                        label = "Bookmarks",
                                        value = "${bookmarkedMaterials.size} Nyenzo",
                                        icon = Icons.Default.Bookmark,
                                        tint = AmberGold,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    ProfileStatCard(
                                        label = "Zilizopakuliwa Offline",
                                        value = "$offlineDownloadedCount Faili",
                                        icon = Icons.Default.DownloadDone,
                                        tint = EmeraldAccent,
                                        modifier = Modifier.weight(1f)
                                    )
                                    ProfileStatCard(
                                        label = "Jumla ya Masomo",
                                        value = "${courses.size} Masomo",
                                        icon = Icons.Default.LibraryBooks,
                                        tint = IndigoAccent,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    // Personal Account Privacy Controls Card
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Visibility, contentDescription = null, tint = IndigoPrimary, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Faragha ya Akaunti Binafsi (Kwenye Chat)",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))

                                NotificationToggleRow(
                                    title = "Onyesha Namba ya Simu Kwenye Chat",
                                    subtitle = "Wenzako wakigusa picha yako kwenye Mazungumzo waone namba yako",
                                    isChecked = studentProfile.showPhoneInProfile,
                                    onCheckedChange = { checked ->
                                        viewModel.updateStudentProfile(studentProfile.copy(showPhoneInProfile = checked))
                                    }
                                )

                                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = Color.LightGray.copy(alpha = 0.3f))

                                NotificationToggleRow(
                                    title = "Onyesha Barua Pepe Kwenye Chat",
                                    subtitle = "Ruhusu wanafunzi wenzako waone barua pepe yako ya chuo",
                                    isChecked = studentProfile.showEmailInProfile,
                                    onCheckedChange = { checked ->
                                        viewModel.updateStudentProfile(studentProfile.copy(showEmailInProfile = checked))
                                    }
                                )
                            }
                        }
                    }

                    // Account Security & Session Controls Card
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Usalama & Kipindi cha Akaunti",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )

                                val lifecycleOwner = LocalLifecycleOwner.current
                                var biometricCapability by remember {
                                    mutableStateOf(BiometricAuthHelper.checkCapability(context))
                                }
                                DisposableEffect(lifecycleOwner, context) {
                                    val observer = LifecycleEventObserver { _, event ->
                                        if (event == Lifecycle.Event.ON_RESUME) {
                                            biometricCapability = BiometricAuthHelper.checkCapability(context)
                                            biometricEnabled = secureStorage.isBiometricEnrolled()
                                        }
                                    }
                                    lifecycleOwner.lifecycle.addObserver(observer)
                                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                                }

                                NotificationToggleRow(
                                    title = "Kuingia kwa Alama ya Kidole (Fingerprint)",
                                    subtitle = when {
                                        biometricEnabled && biometricCapability.isAvailable ->
                                            "Imewashwa kwa ${secureStorage.getBiometricEnrolledEmail() ?: studentProfile.email}"
                                        biometricCapability.isAvailable ->
                                            "Wezesha ulinzi na uingiaji wa haraka bila kuandika nenosiri tena"
                                        else ->
                                            biometricCapability.statusMessage
                                    },
                                    isChecked = biometricEnabled && biometricCapability.isAvailable,
                                    onCheckedChange = { checked ->
                                        if (!biometricCapability.isAvailable) {
                                            if (biometricCapability.needsDeviceEnrollment) {
                                                val opened = BiometricAuthHelper.openDeviceBiometricSettings(context)
                                                if (!opened) {
                                                    viewModel.showNotification(biometricCapability.statusMessage, true)
                                                }
                                            } else {
                                                viewModel.showNotification(biometricCapability.statusMessage, true)
                                            }
                                            return@NotificationToggleRow
                                        }
                                        if (checked) {
                                            BiometricAuthHelper.authenticate(
                                                context = context,
                                                title = "Thibitisha Alama ya Kidole",
                                                subtitle = "Wanyambi Class - Hifadhi uingiaji wa haraka",
                                                onSuccess = {
                                                    viewModel.enrollBiometricFromSession { ok, msg ->
                                                        if (ok) {
                                                            biometricEnabled = true
                                                        } else if (msg == "NEEDS_PASSWORD") {
                                                            showBiometricPasswordDialog = true
                                                        } else {
                                                            biometricEnabled = false
                                                        }
                                                    }
                                                },
                                                onError = { err ->
                                                    biometricEnabled = false
                                                    viewModel.showNotification(err, true)
                                                }
                                            )
                                        } else {
                                            viewModel.disableBiometricLogin()
                                            biometricEnabled = false
                                        }
                                    }
                                )

                                if (!biometricCapability.isAvailable && biometricCapability.needsDeviceEnrollment) {
                                    OutlinedButton(
                                        onClick = {
                                            if (!BiometricAuthHelper.openDeviceBiometricSettings(context)) {
                                                viewModel.showNotification(biometricCapability.statusMessage, true)
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("profile_open_biometric_settings_btn")
                                    ) {
                                        Icon(Icons.Default.Fingerprint, contentDescription = null, modifier = Modifier.size(16.dp), tint = IndigoPrimary)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Weka Alama ya Kidole Kwenye Simu (Settings)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = IndigoPrimary)
                                    }
                                }

                                HorizontalDivider(color = Color.LightGray.copy(alpha = 0.3f))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Kitambulisho cha Kifaa (Device ID)",
                                            style = MaterialTheme.typography.labelSmall.copy(color = TextMutedDark)
                                        )
                                        Text(
                                            text = studentProfile.deviceId.ifBlank { "Haijasajiliwa" },
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            clipboard.setPrimaryClip(ClipData.newPlainText("Device ID", studentProfile.deviceId))
                                            viewModel.showNotification("Device ID imenakiliwa!", false)
                                        }
                                    ) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Nakili", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { showChangePasswordDialog = true },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("open_change_password_dialog_btn")
                                    ) {
                                        Icon(Icons.Default.VpnKey, contentDescription = null, modifier = Modifier.size(16.dp), tint = IndigoPrimary)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Badilisha Nenosiri", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = IndigoPrimary)
                                    }

                                    Button(
                                        onClick = {
                                            viewModel.logout()
                                            onDismiss()
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = RoseAccent),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("profile_logout_btn")
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Toka (Logout)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    // Security Posture & Direct GitHub Update Card
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = EmeraldAccent, modifier = Modifier.size(20.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Hali ya Usalama & Sasisho (GitHub)",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                        )
                                    }
                                    Surface(
                                        color = EmeraldContainer,
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = "v${BuildConfig.VERSION_NAME}",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = EmeraldAccent,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }

                                val posture = securityPosture
                                if (posture != null) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = buildString {
                                                append(if (posture.isTlsEnforced) "✓ HTTPS/TLS 1.2+ Lazima  " else "⚠ TLS Haipo  ")
                                                append(if (posture.isEncryptedStorageActive) "✓ AES-256 Keystore  " else "⚠ Keystore Bado  ")
                                                append(if (posture.isScreenCaptureProtected) "✓ Kinga ya Screenshot" else "• Hali ya Majaribio")
                                            },
                                            fontSize = 11.sp,
                                            color = TextSecondaryDark,
                                            lineHeight = 16.sp
                                        )
                                        posture.riskWarnings.forEach { warning ->
                                            Text(
                                                text = "Tahadhari: $warning",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = RoseAccent
                                            )
                                        }
                                    }
                                }

                                HorizontalDivider(color = Color.LightGray.copy(alpha = 0.25f))

                                if (githubUpdateRepo.isBlank()) {
                                    Text(
                                        text = if (isAdminRole) {
                                            "Unganisha repository ya GitHub hapa chini ili wanafunzi wote wapate sasisho moja kwa moja ndani ya app."
                                        } else {
                                            "Chanzo cha sasisho (GitHub) bado hakijaunganishwa na Super Admin."
                                        },
                                        fontSize = 12.sp,
                                        color = TextSecondaryDark
                                    )
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Chanzo cha GitHub: $githubUpdateRepo",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = IndigoPrimary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (isAdminRole) {
                                            TextButton(
                                                onClick = { showInlineGitHubEditor = !showInlineGitHubEditor },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = if (showInlineGitHubEditor) "Funga" else "Badili",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }

                                if (isAdminRole && (githubUpdateRepo.isBlank() || showInlineGitHubEditor)) {
                                    Surface(
                                        color = IndigoContainer.copy(alpha = 0.45f),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "Weka Repository ya GitHub (Super Admin)",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = IndigoPrimary
                                            )
                                            OutlinedTextField(
                                                value = inlineGitHubRepoInput,
                                                onValueChange = { inlineGitHubRepoInput = it },
                                                placeholder = { Text("k.m. jina-lako/wanyambi-class", fontSize = 12.sp) },
                                                singleLine = true,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("profile_github_repo_input")
                                            )
                                            Button(
                                                onClick = {
                                                    viewModel.updateGitHubRepo(inlineGitHubRepoInput) { ok, _ ->
                                                        if (ok) {
                                                            showInlineGitHubEditor = false
                                                            viewModel.checkForAppUpdate(silentIfConfigured = false)
                                                        }
                                                    }
                                                },
                                                enabled = inlineGitHubRepoInput.isNotBlank(),
                                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent),
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 48.dp)
                                                    .testTag("profile_save_github_repo_btn")
                                            ) {
                                                Icon(Icons.Default.CloudDone, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Hifadhi & Kagua Sasisho", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }

                                when (val st = updateState) {
                                    is AppUpdateState.Checking -> {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = IndigoPrimary)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Inakagua toleo jipya kutoka GitHub...", fontSize = 12.sp, color = IndigoPrimary)
                                        }
                                    }
                                    is AppUpdateState.UpToDate -> {
                                        Text(
                                            text = "App iko toleo la hivi punde (v${st.currentVersion}) • Imekaguliwa ${st.checkedAt}",
                                            fontSize = 12.sp,
                                            color = EmeraldAccent,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    is AppUpdateState.UpdateAvailable -> {
                                        Surface(
                                            color = IndigoContainer,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(
                                                    text = "Toleo jipya ${st.release.tagName} linapatikana!",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp,
                                                    color = IndigoPrimary
                                                )
                                                if (st.release.releaseNotes.isNotBlank()) {
                                                    Text(
                                                        text = st.release.releaseNotes,
                                                        fontSize = 11.sp,
                                                        color = TextSecondaryDark,
                                                        maxLines = 3,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    if (!st.release.apkDownloadUrl.isNullOrBlank()) {
                                                        Button(
                                                            onClick = { viewModel.downloadAppUpdate(context) },
                                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent),
                                                            shape = RoundedCornerShape(8.dp),
                                                            modifier = Modifier.weight(1f).testTag("profile_download_github_update_btn")
                                                        ) {
                                                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                                                            Spacer(modifier = Modifier.width(4.dp))
                                                            Text("Pakua APK", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                        }
                                                    }
                                                    OutlinedButton(
                                                        onClick = { viewModel.openUpdateReleaseInBrowser(context, st.release.releasePageUrl) },
                                                        shape = RoundedCornerShape(8.dp),
                                                        modifier = Modifier.weight(1f)
                                                    ) {
                                                        Text("Fungua GitHub", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    is AppUpdateState.Downloading -> {
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text("Inapakua ${st.fileName} (${(st.progress * 100).toInt()}%)...", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = IndigoPrimary)
                                            LinearProgressIndicator(
                                                progress = { st.progress },
                                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                                                color = EmeraldAccent
                                            )
                                        }
                                    }
                                    is AppUpdateState.DownloadReady -> {
                                        Surface(
                                            color = EmeraldContainer,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(
                                                    text = if (st.sha256Verified == true) "✓ APK Imethibitishwa (SHA-256 Sahihi)" else "APK Iko Tayari (${st.fileName})",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp,
                                                    color = EmeraldAccent
                                                )
                                                Text(text = st.savedLocationMessage, fontSize = 11.sp, color = TextSecondaryDark)
                                                Text(
                                                    text = "Hatua ya mwisho: Fungua Downloads / My Files → folda la WanyambiClass, kisha gusa faili la ${st.fileName} kusakinisha.",
                                                    fontSize = 11.sp,
                                                    color = TextPrimaryDark
                                                )
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Button(
                                                        onClick = { viewModel.openDownloadedUpdate(context) },
                                                        colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                                                        shape = RoundedCornerShape(8.dp),
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .heightIn(min = 48.dp)
                                                            .testTag("profile_install_github_update_btn")
                                                    ) {
                                                        Icon(Icons.Default.InstallMobile, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text("Fungua Downloads", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                    OutlinedButton(
                                                        onClick = { viewModel.openUpdateReleaseInBrowser(context, st.releasePageUrl) },
                                                        shape = RoundedCornerShape(8.dp),
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .heightIn(min = 48.dp)
                                                    ) {
                                                        Text("Fungua GitHub", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    is AppUpdateState.Error -> {
                                        Text(text = st.message, fontSize = 11.sp, color = RoseAccent)
                                    }
                                    is AppUpdateState.Idle -> Unit
                                }

                                OutlinedButton(
                                    onClick = { viewModel.checkForAppUpdate(silentIfConfigured = false) },
                                    enabled = updateState !is AppUpdateState.Checking && updateState !is AppUpdateState.Downloading,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("profile_check_github_update_btn")
                                ) {
                                    Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp), tint = IndigoPrimary)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Kagua Update (GitHub)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = IndigoPrimary)
                                }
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
                                        val isExternalMeeting = !mt.platform.contains("Classroom Live", ignoreCase = true) &&
                                            mt.meetLink.startsWith("https://", ignoreCase = true)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable {
                                                    if (isExternalMeeting) {
                                                        MediaStorageManager.openUrlInBrowser(context, mt.meetLink)
                                                    } else {
                                                        selectedProfileMeeting = mt
                                                    }
                                                }
                                                .padding(vertical = 8.dp, horizontal = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = if (mt.isLive) Icons.Default.Sensors else Icons.Default.VideoCall,
                                                contentDescription = null,
                                                tint = if (mt.isLive) RoseAccent else IndigoPrimary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(text = mt.title, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1)
                                                Text(text = "${mt.dateDisplay} saa ${mt.timeDisplay} • ${mt.platform}", fontSize = 10.sp, color = TextMutedDark)
                                            }
                                            Surface(
                                                color = if (mt.isLive) RoseContainer else IndigoContainer,
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = if (isExternalMeeting) "Fungua" else "Ingia",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (mt.isLive) RoseAccent else IndigoPrimary,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }
    }

    // =========================================================================
    // WHATSAPP PROFILE PREVIEW MODAL
    // =========================================================================
    if (showChatPreviewModal) {
        ChatMemberProfileDialog(
            member = ChatMemberPreviewInfo(
                id = currentUser?.id ?: studentProfile.id,
                name = studentProfile.name,
                role = currentUser?.role ?: UserRole.STUDENT,
                regNumber = studentProfile.regNumber,
                year = studentProfile.academicYear,
                bio = studentProfile.bio,
                specialization = studentProfile.specialization,
                email = studentProfile.email,
                phone = studentProfile.phone,
                avatarId = studentProfile.avatarId,
                profilePhotoUri = studentProfile.profilePhotoUri,
                isCurrentUser = true,
                showPhone = studentProfile.showPhoneInProfile,
                showEmail = studentProfile.showEmailInProfile
            ),
            onEditOwnProfile = { showEditProfileDialog = true },
            onDismiss = { showChatPreviewModal = false }
        )
    }

    // =========================================================================
    // VERIFIED PASSWORD CHANGE DIALOG
    // =========================================================================
    if (showChangePasswordDialog) {
        var oldPass by remember { mutableStateOf("") }
        var newPass by remember { mutableStateOf("") }
        var confirmPass by remember { mutableStateOf("") }
        var showPassChars by remember { mutableStateOf(false) }
        var isChanging by remember { mutableStateOf(false) }
        var errorMsg by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { if (!isChanging) showChangePasswordDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.LockReset, contentDescription = null, tint = IndigoPrimary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Badilisha Nenosiri Binafsi", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = "Ingiza nenosiri lako la sasa ili kuthibitisha umiliki wa akaunti kisha weka nenosiri jipya.",
                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                    )

                    OutlinedTextField(
                        value = oldPass,
                        onValueChange = { oldPass = it; errorMsg = null },
                        label = { Text("Nenosiri la Sasa") },
                        singleLine = true,
                        visualTransformation = if (showPassChars) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassChars = !showPassChars }) {
                                Icon(
                                    imageVector = if (showPassChars) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = "Onyesha nenosiri"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("change_pass_old_input")
                    )

                    OutlinedTextField(
                        value = newPass,
                        onValueChange = { newPass = it; errorMsg = null },
                        label = { Text("Nenosiri Jipya (herufi 6+)") },
                        singleLine = true,
                        visualTransformation = if (showPassChars) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth().testTag("change_pass_new_input")
                    )

                    OutlinedTextField(
                        value = confirmPass,
                        onValueChange = { confirmPass = it; errorMsg = null },
                        label = { Text("Thibitisha Nenosiri Jipya") },
                        singleLine = true,
                        visualTransformation = if (showPassChars) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth().testTag("change_pass_confirm_input")
                    )

                    errorMsg?.let { err ->
                        Text(
                            text = err,
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    val userEmail = studentProfile.email.ifBlank { currentUser?.email.orEmpty() }
                    if (userEmail.isNotBlank()) {
                        TextButton(
                            onClick = {
                                viewModel.sendPasswordReset(userEmail) { _ ->
                                    showChangePasswordDialog = false
                                }
                            },
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text("Umesahau? Tuma kiungo cha kubadili kwa Barua Pepe", fontSize = 11.sp, color = IndigoPrimary)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        when {
                            oldPass.isBlank() -> errorMsg = "Ingiza nenosiri lako la sasa."
                            newPass.length < 6 -> errorMsg = "Nenosiri jipya lazima liwe na angalau herufi 6."
                            newPass != confirmPass -> errorMsg = "Manenosiri mapya hayafanani."
                            else -> {
                                isChanging = true
                                viewModel.changePassword(oldPass, newPass) { ok, msg ->
                                    isChanging = false
                                    if (ok) {
                                        showChangePasswordDialog = false
                                    } else {
                                        errorMsg = msg
                                    }
                                }
                            }
                        }
                    },
                    enabled = !isChanging,
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                    modifier = Modifier.testTag("change_pass_submit_btn")
                ) {
                    if (isChanging) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    } else {
                        Text("Thibitisha & Badilisha", fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { if (!isChanging) showChangePasswordDialog = false }) {
                    Text("Ghairi")
                }
            }
        )
    }

    // =========================================================================
    // EDIT STUDENT PROFILE MODAL
    // =========================================================================
    if (showEditProfileDialog) {
        var editName by remember { mutableStateOf(studentProfile.name) }
        var editPhone by remember { mutableStateOf(studentProfile.phone) }
        var editBio by remember { mutableStateOf(studentProfile.bio) }
        var editSpecialization by remember { mutableStateOf(studentProfile.specialization) }
        var editSemester by remember { mutableStateOf(studentProfile.currentSemester) }
        var editShowPhone by remember { mutableStateOf(studentProfile.showPhoneInProfile) }
        var editShowEmail by remember { mutableStateOf(studentProfile.showEmailInProfile) }

        val semesterOptions = listOf("Y1S1", "Y1S2", "Y2S1", "Y2S2", "Y3S1", "Y3S2")

        AlertDialog(
            onDismissRequest = { showEditProfileDialog = false },
            title = {
                Text(
                    text = "Hariri Wasifu & Taarifa Binafsi",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    OutlinedTextField(
                        value = editName,
                        onValueChange = { editName = it },
                        label = { Text("Jina Kamili") },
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
                        label = { Text("Kuhusu Wewe (Bio ya Chat)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("edit_profile_bio_input")
                    )

                    Text(
                        text = "Muhula wa Masomo (Semester):",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, color = IndigoPrimary)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        semesterOptions.forEach { sem ->
                            FilterChip(
                                selected = editSemester == sem,
                                onClick = { editSemester = sem },
                                label = { Text(sem, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                            )
                        }
                    }

                    HorizontalDivider(color = Color.LightGray.copy(alpha = 0.4f))

                    NotificationToggleRow(
                        title = "Onyesha Namba Kwenye Chat",
                        subtitle = "Wenzako waone namba yako kwenye Mazungumzo",
                        isChecked = editShowPhone,
                        onCheckedChange = { editShowPhone = it }
                    )

                    NotificationToggleRow(
                        title = "Onyesha Barua Pepe Kwenye Chat",
                        subtitle = "Wenzako waone barua pepe yako ya chuo",
                        isChecked = editShowEmail,
                        onCheckedChange = { editShowEmail = it }
                    )

                    OutlinedButton(
                        onClick = {
                            showEditProfileDialog = false
                            showChangePasswordDialog = true
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.VpnKey, contentDescription = null, modifier = Modifier.size(16.dp), tint = IndigoPrimary)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Badilisha Nenosiri la Akaunti", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = IndigoPrimary)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val derivedYear = editSemester.removePrefix("Y").substringBefore("S").toIntOrNull()
                            ?: studentProfile.academicYear
                        val updatedCoursesCount = courses.count { it.semesterId == editSemester }
                            .takeIf { it > 0 } ?: studentProfile.enrolledCoursesCount

                        val updated = studentProfile.copy(
                            name = editName.trim().ifEmpty { studentProfile.name },
                            phone = editPhone.trim().ifEmpty { studentProfile.phone },
                            bio = editBio.trim().ifEmpty { studentProfile.bio },
                            specialization = editSpecialization.trim().ifEmpty { studentProfile.specialization },
                            currentSemester = editSemester,
                            academicYear = derivedYear,
                            enrolledCoursesCount = updatedCoursesCount,
                            showPhoneInProfile = editShowPhone,
                            showEmailInProfile = editShowEmail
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

    if (showBiometricPasswordDialog) {
        var passwordConfirm by remember { mutableStateOf("") }
        var showChars by remember { mutableStateOf(false) }
        var isVerifying by remember { mutableStateOf(false) }
        var errorText by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { if (!isVerifying) showBiometricPasswordDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Fingerprint, contentDescription = null, tint = IndigoPrimary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Thibitisha Nenosiri la Akaunti", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Ingiza nenosiri lako la kuingia mara moja ili lihifadhiwe kwa usalama (AES-256 Keystore) kwa ajili ya alama ya kidole.",
                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                    )
                    OutlinedTextField(
                        value = passwordConfirm,
                        onValueChange = { passwordConfirm = it; errorText = null },
                        label = { Text("Nenosiri Lako") },
                        singleLine = true,
                        visualTransformation = if (showChars) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showChars = !showChars }) {
                                Icon(
                                    imageVector = if (showChars) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = "Onyesha nenosiri"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("biometric_confirm_password_input")
                    )
                    errorText?.let { err ->
                        Text(text = err, color = RoseAccent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        isVerifying = true
                        viewModel.enrollBiometricFromSession(confirmPassword = passwordConfirm) { ok, msg ->
                            isVerifying = false
                            if (ok) {
                                biometricEnabled = true
                                showBiometricPasswordDialog = false
                            } else {
                                errorText = msg
                            }
                        }
                    },
                    enabled = passwordConfirm.isNotBlank() && !isVerifying,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent),
                    modifier = Modifier.testTag("biometric_confirm_password_btn")
                ) {
                    if (isVerifying) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    } else {
                        Text("Thibitisha & Washa", fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { if (!isVerifying) showBiometricPasswordDialog = false }) {
                    Text("Ghairi")
                }
            }
        )
    }

    selectedProfileMeeting?.let { mt ->
        InAppLiveMeetingRoomDialog(
            meeting = mt,
            viewModel = viewModel,
            onDismiss = { selectedProfileMeeting = null }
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
    var customUrl by remember { mutableStateOf(if (currentAvatarUri?.startsWith("https://", ignoreCase = true) == true) currentAvatarUri else "") }
    var urlError by remember { mutableStateOf<String?>(null) }
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            onPickGalleryPhoto?.invoke(uri)
        }
    }

    val presetAvatars = listOf(
        Triple("avatar_amina", "Amina Ally", 0xFF0F5C58),
        Triple("avatar_peter", "Peter Joseph", 0xFF157A74),
        Triple("avatar_kelvin", "Kelvin Moses", 0xFF2563EB),
        Triple("avatar_grace", "Grace John", 0xFFC81E4A),
        Triple("avatar_rashid", "Rashid Khamis", 0xFFB45309),
        Triple("avatar_superadmin", "Super Admin", 0xFFD97706),
        Triple("avatar_coadmin", "Mwalimu Admin", 0xFF1E40AF),
        Triple("avatar_fatma", "Fatma Said", 0xFF1B7F5C)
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

                // Custom Image URL Input (Strict HTTPS + SSRF validated)
                Text(
                    text = "Au weka kiungo salama (HTTPS) ya picha yako:",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                )

                OutlinedTextField(
                    value = customUrl,
                    onValueChange = {
                        customUrl = it
                        urlError = null
                    },
                    placeholder = { Text("https://example.com/picha.jpg", fontSize = 12.sp) },
                    isError = urlError != null,
                    supportingText = urlError?.let { err ->
                        { Text(err, color = RoseAccent, fontSize = 11.sp) }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("custom_avatar_url_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val result = AppSecurityGuard.validateHttpsUrl(customUrl)
                    result.fold(
                        onSuccess = { validHttpsUrl ->
                            urlError = null
                            onSelectAvatar(validHttpsUrl)
                        },
                        onFailure = { err ->
                            urlError = err.message ?: "Tumia kiungo halali cha HTTPS pekee."
                        }
                    )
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
