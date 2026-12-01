package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.core.content.ContextCompat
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.data.model.*
import com.example.data.service.AppUpdateState
import com.example.ui.screens.*
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClassroomApp(
    viewModel: ClassroomViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
        factory = ClassroomViewModel.provideFactory(androidx.compose.ui.platform.LocalContext.current)
    )
) {
    val currentUser by viewModel.currentUser.collectAsState()
    val notification by viewModel.notification.collectAsState()
    val announcements by viewModel.announcements.collectAsState()
    val semesters by viewModel.semesters.collectAsState()
    val courses by viewModel.courses.collectAsState()

    val isOfflineMode by viewModel.isOfflineMode.collectAsState()
    val lastSyncTime by viewModel.lastSyncTime.collectAsState()
    val syncState by viewModel.syncState.collectAsState()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsState()
    val unreadNotificationsCount by viewModel.unreadNotificationsCount.collectAsState()
    val isUploading by viewModel.isUploading.collectAsState()
    val uploadProgress by viewModel.uploadProgress.collectAsState()
    val studentProfile by viewModel.studentProfile.collectAsState()
    val githubUpdateRepo by viewModel.githubUpdateRepo.collectAsState()
    val updateState by viewModel.updateState.collectAsState()

    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) {
        viewModel.initDatabase(context)
    }

    val snackbarHostState = remember { SnackbarHostState() }

    var currentScreen by remember { mutableIntStateOf(0) } // 0 = Semesters, 1 = Discussion, 2 = Timetable, 3 = Admin
    var showUploadScreen by remember { mutableStateOf(false) }
    var showUploadDialog by remember { mutableStateOf(false) }
    var uploadCourseId by remember { mutableStateOf<String?>(null) }
    var uploadSemesterId by remember { mutableStateOf("Y1S1") }

    var showRoleMenu by remember { mutableStateOf(false) }
    var showAdminAuthModal by remember { mutableStateOf(false) }
    var adminPasswordInput by remember { mutableStateOf("") }
    var adminAuthError by remember { mutableStateOf<String?>(null) }
    var targetRoleToSwitch by remember { mutableStateOf<UserRole?>(null) }

    var showOfflineCacheDialog by remember { mutableStateOf(false) }
    var showNotificationCenter by remember { mutableStateOf(false) }
    var showStudentProfileDialog by remember { mutableStateOf(false) }
    var showAppUpdateDialog by remember { mutableStateOf(false) }

    LaunchedEffect(notification) {
        notification?.let {
            snackbarHostState.showSnackbar(it.message)
            viewModel.clearNotification()
        }
    }

    // Strict Session Gate: If user is missing or not authenticated, always render AuthScreen
    val activeUser = currentUser
    if (activeUser == null || !activeUser.isAuthenticated) {
        AuthScreen(viewModel = viewModel)
        return
    }

    var requestedNotifPermThisSession by remember { mutableStateOf(false) }
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(activeUser.id, githubUpdateRepo) {
        if (githubUpdateRepo.isNotBlank()) {
            viewModel.checkForAppUpdate(silentIfConfigured = true)
        }
    }

    LaunchedEffect(activeUser.id) {
        if (!requestedNotifPermThisSession && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestedNotifPermThisSession = true
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val urgentNotice = announcements.firstOrNull { it.isUrgent }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(IndigoPrimary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.School,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Wanyambi Class",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimaryDark
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "SUZA • Animal Health",
                                    style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark),
                                    maxLines = 1
                                )
                            }
                        }
                    },
                    actions = {
                        // Offline Caching & Sync Badge
                        Surface(
                            color = if (isOfflineMode) AmberContainer else EmeraldContainer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .clickable { showOfflineCacheDialog = true }
                                .testTag("offline_status_badge")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp)
                            ) {
                                Icon(
                                    imageVector = if (isOfflineMode) {
                                        if (pendingSyncCount > 0) Icons.Default.CloudQueue else Icons.Default.CloudOff
                                    } else {
                                        if (syncState.isSyncing) Icons.Default.Sync else Icons.Default.CloudDone
                                    },
                                    contentDescription = "Hali ya Mtandao",
                                    tint = if (isOfflineMode) AmberGold else EmeraldAccent,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = if (isOfflineMode) {
                                        if (pendingSyncCount > 0) "Offline ($pendingSyncCount)" else "Offline"
                                    } else {
                                        if (syncState.isSyncing) "Sync..." else "Online"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = if (isOfflineMode) AmberGold else EmeraldAccent
                                    ),
                                    maxLines = 1
                                )
                            }
                        }

                        // Notification Center Bell with Unread Badge
                        IconButton(
                            onClick = { showNotificationCenter = true },
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .testTag("fcm_notification_bell_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (unreadNotificationsCount > 0) {
                                        Badge(
                                            containerColor = RoseAccent,
                                            contentColor = Color.White
                                        ) {
                                            Text(text = "$unreadNotificationsCount")
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = if (unreadNotificationsCount > 0) Icons.Default.NotificationsActive else Icons.Default.NotificationsNone,
                                    contentDescription = "Arifa za Darasa",
                                    tint = if (unreadNotificationsCount > 0) IndigoPrimary else TextPrimaryDark
                                )
                            }
                        }

                        // Student Account & Profile Avatar
                        IconButton(
                            onClick = { showStudentProfileDialog = true },
                            modifier = Modifier
                                .padding(end = 2.dp)
                                .testTag("student_profile_avatar_button")
                        ) {
                            val user = currentUser
                            UserProfileAvatar(
                                name = studentProfile.name.ifBlank { user?.name ?: "Mwanafunzi" },
                                role = user?.role ?: UserRole.STUDENT,
                                profilePhotoUri = studentProfile.profilePhotoUri ?: user?.profilePhotoUri,
                                avatarId = studentProfile.avatarId.ifBlank { user?.avatarId ?: "avatar_cow" },
                                size = 34.dp,
                                borderColor = IndigoPrimary.copy(alpha = 0.4f)
                            )
                        }

                        // Current Role Badge with secure password gate
                        Box {
                            val isRealSuperAdmin by viewModel.isRealSuperAdmin.collectAsState()
                            Surface(
                                color = when (currentUser?.role) {
                                    UserRole.SUPER_ADMIN -> AmberGold
                                    UserRole.CO_ADMIN -> IndigoPrimary
                                    UserRole.ADMIN -> AmberGold
                                    UserRole.CR -> IndigoAccent
                                    else -> EmeraldAccent
                                },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .clickable {
                                        if (isRealSuperAdmin || currentUser?.role?.isAdmin == true) {
                                            showRoleMenu = true
                                        } else {
                                            // Secure: Students cannot switch roles or open admin controls
                                            targetRoleToSwitch = UserRole.SUPER_ADMIN
                                            adminPasswordInput = ""
                                            adminAuthError = null
                                            showAdminAuthModal = true
                                        }
                                    }
                                    .testTag("role_switcher_pill")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        imageVector = when (currentUser?.role) {
                                            UserRole.SUPER_ADMIN -> Icons.Default.Shield
                                            UserRole.CO_ADMIN -> Icons.Default.AdminPanelSettings
                                            UserRole.ADMIN -> Icons.Default.AdminPanelSettings
                                            UserRole.CR -> Icons.Default.Star
                                            else -> Icons.Default.Person
                                        },
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = when (currentUser?.role) {
                                            UserRole.SUPER_ADMIN -> "Super Admin"
                                            UserRole.CO_ADMIN -> "Co-Admin"
                                            UserRole.ADMIN -> "Admin"
                                            UserRole.CR -> "Class Rep"
                                            else -> "Mwanafunzi"
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        ),
                                        maxLines = 1
                                    )
                                    Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                }
                            }

                            DropdownMenu(
                                expanded = showRoleMenu,
                                onDismissRequest = { showRoleMenu = false }
                            ) {
                                if (isRealSuperAdmin) {
                                    DropdownMenuItem(
                                        text = { Text("Msimamizi Mkuu (Super Admin)") },
                                        leadingIcon = { Icon(Icons.Default.Shield, contentDescription = null, tint = AmberGold) },
                                        onClick = {
                                            viewModel.switchRole(UserRole.SUPER_ADMIN)
                                            showRoleMenu = false
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Msimamizi Mwenza (Co-Admin)") },
                                        leadingIcon = { Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = IndigoPrimary) },
                                        onClick = {
                                            viewModel.switchRole(UserRole.CO_ADMIN)
                                            showRoleMenu = false
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Class Rep (CR)") },
                                        leadingIcon = { Icon(Icons.Default.Star, contentDescription = null, tint = IndigoAccent) },
                                        onClick = {
                                            viewModel.switchRole(UserRole.CR)
                                            showRoleMenu = false
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Mwanafunzi wa SUZA") },
                                        leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = EmeraldAccent) },
                                        onClick = {
                                            viewModel.switchRole(UserRole.STUDENT)
                                            showRoleMenu = false
                                        }
                                    )
                                    HorizontalDivider()
                                }
                                DropdownMenuItem(
                                    text = { Text("Wasifu Wangu (Student Profile)") },
                                    leadingIcon = { Icon(Icons.Default.AccountCircle, contentDescription = null, tint = IndigoPrimary) },
                                    onClick = {
                                        showStudentProfileDialog = true
                                        showRoleMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Kituo cha Arifa (FCM)") },
                                    leadingIcon = { Icon(Icons.Default.Notifications, contentDescription = null, tint = IndigoPrimary) },
                                    onClick = {
                                        showNotificationCenter = true
                                        showRoleMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Sasisho la App (GitHub)") },
                                    leadingIcon = { Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = EmeraldAccent) },
                                    onClick = {
                                        showAppUpdateDialog = true
                                        showRoleMenu = false
                                    },
                                    modifier = Modifier.testTag("menu_github_update_item")
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Toka (Logout)", color = RoseAccent) },
                                    leadingIcon = { Icon(Icons.Default.ExitToApp, contentDescription = null, tint = RoseAccent) },
                                    onClick = {
                                        viewModel.logout()
                                        showRoleMenu = false
                                    }
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = SurfaceLight)
                )

                // Urgent Announcement Banner
                if (urgentNotice != null) {
                    Surface(
                        color = RoseContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.PriorityHigh, contentDescription = null, tint = RoseAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "DHARURA: ${urgentNotice.title} — ${urgentNotice.content}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = RoseAccent
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (currentUser?.role?.isAdmin == true || currentUser?.role == UserRole.CR) {
                                IconButton(
                                    onClick = { viewModel.toggleAnnouncementUrgency(urgentNotice.id, false) },
                                    modifier = Modifier
                                        .size(32.dp)
                                        .testTag("dismiss_urgent_banner_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Ondoa bango la dharura",
                                        tint = RoseAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Direct GitHub Release Update Banner
                val availableUpdate = updateState as? AppUpdateState.UpdateAvailable
                if (availableUpdate != null) {
                    Surface(
                        color = EmeraldContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAppUpdateDialog = true }
                            .testTag("github_update_available_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = EmeraldAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Toleo jipya ${availableUpdate.release.tagName} linapatikana (GitHub) — Gusa kusasisha",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldAccent
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = EmeraldAccent, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                // Live Upload Progress Banner across screens
                if (isUploading) {
                    val pct = ((uploadProgress ?: 0f) * 100).toInt()
                    Surface(
                        color = IndigoContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Inapakia faili kwenye wingu (Firebase Storage)...",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = IndigoPrimary
                                    )
                                )
                                Text(
                                    text = "$pct%",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = IndigoPrimary
                                    )
                                )
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            LinearProgressIndicator(
                                progress = { uploadProgress ?: 0f },
                                color = IndigoPrimary,
                                modifier = Modifier.fillMaxWidth().height(4.dp)
                            )
                        }
                    }
                }
            }
        },
        bottomBar = {
            NavigationBar(
                containerColor = SurfaceLight,
                tonalElevation = 4.dp,
                windowInsets = WindowInsets.navigationBars
            ) {
                NavigationBarItem(
                    selected = currentScreen == 0,
                    onClick = { currentScreen = 0 },
                    icon = { Icon(Icons.Default.School, contentDescription = null) },
                    label = { Text("Masomo", maxLines = 1) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = IndigoPrimary,
                        selectedTextColor = IndigoPrimary,
                        indicatorColor = IndigoContainer
                    ),
                    modifier = Modifier.testTag("nav_semesters")
                )
                NavigationBarItem(
                    selected = currentScreen == 1,
                    onClick = { currentScreen = 1 },
                    icon = { Icon(Icons.Default.Forum, contentDescription = null) },
                    label = { Text("Majadiliano", maxLines = 1) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = IndigoPrimary,
                        selectedTextColor = IndigoPrimary,
                        indicatorColor = IndigoContainer
                    ),
                    modifier = Modifier.testTag("nav_discussion")
                )
                NavigationBarItem(
                    selected = currentScreen == 2,
                    onClick = { currentScreen = 2 },
                    icon = { Icon(Icons.Default.CalendarMonth, contentDescription = null) },
                    label = { Text("Ratiba", maxLines = 1) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = IndigoPrimary,
                        selectedTextColor = IndigoPrimary,
                        indicatorColor = IndigoContainer
                    ),
                    modifier = Modifier.testTag("nav_timetable")
                )
                NavigationBarItem(
                    selected = currentScreen == 3,
                    onClick = {
                        if (currentUser?.role?.isAdmin == true) {
                            currentScreen = 3
                        } else {
                            // Gated: prompt for Admin password before entering Admin Panel
                            targetRoleToSwitch = UserRole.SUPER_ADMIN
                            adminPasswordInput = ""
                            adminAuthError = null
                            showAdminAuthModal = true
                        }
                    },
                    icon = { Icon(Icons.Default.AdminPanelSettings, contentDescription = null) },
                    label = { Text("Usimamizi", maxLines = 1) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = AmberGold,
                        selectedTextColor = AmberGold,
                        indicatorColor = AmberContainer
                    ),
                    modifier = Modifier.testTag("nav_admin")
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (showUploadScreen) {
                StudyMaterialUploadScreen(
                    viewModel = viewModel,
                    initialSemesterId = uploadSemesterId,
                    initialCourseId = uploadCourseId,
                    onNavigateBack = { showUploadScreen = false }
                )
            } else {
                when (currentScreen) {
                    0 -> {
                        SemesterExplorerScreen(
                            viewModel = viewModel,
                            onOpenUpload = { courseId, semesterId ->
                                uploadCourseId = courseId
                                uploadSemesterId = semesterId
                                showUploadScreen = true
                            }
                        )
                    }
                    1 -> {
                        val isDiscussionProtected by viewModel.isDiscussionProtectedWithPin.collectAsState()
                        val isDiscussionUnlocked by viewModel.isDiscussionUnlocked.collectAsState()

                        if (isDiscussionProtected && !isDiscussionUnlocked && currentUser?.role?.isAdmin != true) {
                            ContentSecurityPinLockScreen(
                                resourceTitle = "Mazungumzo ya Faragha ya Darasa",
                                resourceDescription = "Chumba hiki kimelindwa kwa PIN ili kulinda siri na maongezi ya wanafunzi wa SUZA.",
                                resourceIcon = Icons.Default.Forum,
                                viewModel = viewModel,
                                onAuthorized = {
                                    // Successfully authorized
                                },
                                onDismissOrBack = {
                                    currentScreen = 0
                                }
                            )
                        } else {
                            DiscussionAndMeetingsScreen(
                                viewModel = viewModel,
                                onOpenOwnProfile = { showStudentProfileDialog = true }
                            )
                        }
                    }
                    2 -> {
                        TimetableAndNoticesScreen(
                            viewModel = viewModel
                        )
                    }
                    3 -> {
                        if (currentUser?.role?.isAdmin == true) {
                            AdminDashboardScreen(viewModel = viewModel)
                        } else {
                            // Student restricted card with secure unlock prompt
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Default.Lock, contentDescription = null, tint = AmberGold, modifier = Modifier.size(54.dp))
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = "Usimamizi wa Admin Pekee",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = "Umeingia kama Mwanafunzi wa SUZA. Jopo hili limefungwa kwa nenosiri la Msimamizi Mkuu (Super Admin).",
                                    style = MaterialTheme.typography.bodyMedium.copy(color = TextSecondaryDark, textAlign = androidx.compose.ui.text.style.TextAlign.Center),
                                    modifier = Modifier.padding(top = 8.dp, bottom = 20.dp)
                                )
                                Button(
                                    onClick = {
                                        targetRoleToSwitch = UserRole.SUPER_ADMIN
                                        adminPasswordInput = ""
                                        adminAuthError = null
                                        showAdminAuthModal = true
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = AmberGold)
                                ) {
                                    Icon(Icons.Default.VpnKey, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Fungua kwa Nenosiri la Admin")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Modal: Admin Access Gate Validation Dialog
    if (showAdminAuthModal) {
        AlertDialog(
            onDismissRequest = { showAdminAuthModal = false },
            icon = { Icon(Icons.Default.Security, contentDescription = null, tint = AmberGold, modifier = Modifier.size(32.dp)) },
            title = {
                Text(
                    text = "Ulinzi wa Jopo la Usimamizi",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Jopo la Usimamizi linahitaji akaunti iliyoidhinishwa na seva yenye cheo cha Msimamizi Mkuu (Super Admin) au Msimamizi Mwenza (Co-Admin).",
                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                    )
                    if (adminAuthError != null) {
                        Text(
                            text = adminAuthError ?: "",
                            style = MaterialTheme.typography.bodySmall.copy(color = RoseAccent, fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (currentUser?.role?.isAdmin == true) {
                            showAdminAuthModal = false
                            currentScreen = 3
                        } else {
                            adminAuthError = "Akaunti yako haina mamlaka ya usimamizi. Wasiliana na Msimamizi Mkuu."
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AmberGold)
                ) {
                    Text("Thibitisha")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAdminAuthModal = false }) {
                    Text("Ghairi")
                }
            }
        )
    }

    // Modal: Offline Cache & Sync Management Dialog
    if (showOfflineCacheDialog) {
        AlertDialog(
            onDismissRequest = { showOfflineCacheDialog = false },
            icon = {
                Icon(
                    imageVector = if (isOfflineMode) Icons.Default.CloudOff else Icons.Default.Storage,
                    contentDescription = null,
                    tint = if (isOfflineMode) AmberGold else EmeraldAccent,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = {
                Text(
                    text = "Hifadhi ya Ndani (Local Caching)",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Mfumo unahifadhi data zote muhimu (masomo ya miaka 3, mihula 6, nyenzo, ratiba na matangazo) kwenye hifadhidata ya kifaa (SQLite Room Cache) ili uweze kusoma bila intaneti.",
                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                    )

                    Surface(
                        color = SurfaceVariantLight,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (isOfflineMode) Icons.Default.CloudOff else Icons.Default.CloudDone,
                                    contentDescription = null,
                                    tint = if (isOfflineMode) AmberGold else EmeraldAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Hali: ${if (isOfflineMode) "Nje ya Mtandao (Offline Cache)" else "Mtandaoni (Online Sync)"}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Hifadhidata: Room SQLite (classroom_hierarchy.db)",
                                style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark)
                            )
                            Text(
                                text = "Usawazishaji wa mwisho: $lastSyncTime",
                                style = MaterialTheme.typography.labelSmall.copy(color = TextMutedDark)
                            )
                            if (syncState.syncMessage.isNotBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = syncState.syncMessage,
                                    style = MaterialTheme.typography.labelSmall.copy(color = IndigoPrimary, fontWeight = FontWeight.Medium)
                                )
                            }
                        }
                    }

                    // Synchronization Flag Pending Items Alert
                    if (pendingSyncCount > 0) {
                        Surface(
                            color = AmberContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.CloudQueue, contentDescription = null, tint = AmberGold, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "Nyenzo $pendingSyncCount Zinasubiri Kusawazishwa",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = AmberGold
                                    )
                                    Text(
                                        text = "Alama ya usawazishaji (Sync Flag) imewashwa kwa nyenzo zilizopakiwa ukiwa offline.",
                                        fontSize = 11.sp,
                                        color = TextSecondaryDark
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Hali ya Nje ya Mtandao (Offline):",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = "Ukiwasha, mfumo unatumia Room Cache pekee bila kutuma maombi mtandaoni.",
                                style = MaterialTheme.typography.labelSmall.copy(color = TextMutedDark)
                            )
                        }
                        Switch(
                            checked = isOfflineMode,
                            onCheckedChange = { viewModel.toggleOfflineMode() },
                            colors = SwitchDefaults.colors(checkedThumbColor = AmberGold)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.syncOfflineData()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
                ) {
                    if (syncState.isSyncing) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Inasawazisha...")
                    } else {
                        Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (pendingSyncCount > 0) "Sawazisha Sasa ($pendingSyncCount)" else "Sawazisha Data")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showOfflineCacheDialog = false }) {
                    Text("Funga")
                }
            }
        )
    }

    if (showUploadDialog) {
        UploadMaterialDialog(
            initialCourseId = uploadCourseId,
            initialSemesterId = uploadSemesterId,
            semesters = semesters,
            courses = courses,
            isAdmin = currentUser?.role?.isAdmin == true,
            onDismiss = { showUploadDialog = false },
            onUpload = { courseId, semId, title, desc, type, url, isFacultyOnly ->
                viewModel.uploadMaterial(courseId, semId, title, desc, type, url, isFacultyOnly, context = context)
                showUploadDialog = false
            },
            onUploadDeviceFile = { courseId, semId, title, desc, type, fileUri, isFacultyOnly ->
                showUploadDialog = false
                viewModel.uploadDeviceMaterial(
                    context = context,
                    courseId = courseId,
                    semesterId = semId,
                    title = title,
                    description = desc,
                    type = type,
                    fileUri = fileUri,
                    isFacultyOnly = isFacultyOnly
                )
            }
        )
    }

    if (showNotificationCenter) {
        NotificationCenterDialog(
            viewModel = viewModel,
            onDismiss = { showNotificationCenter = false }
        )
    }

    if (showStudentProfileDialog) {
        StudentAccountProfileDialog(
            viewModel = viewModel,
            onDismiss = { showStudentProfileDialog = false },
            onOpenNotificationCenter = {
                showStudentProfileDialog = false
                showNotificationCenter = true
            }
        )
    }

    if (showAppUpdateDialog) {
        AppUpdateDialog(
            viewModel = viewModel,
            onDismiss = { showAppUpdateDialog = false }
        )
    }
}

@Composable
private fun AppUpdateDialog(
    viewModel: ClassroomViewModel,
    onDismiss: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val currentUser by viewModel.currentUser.collectAsState()
    val isRealSuperAdmin by viewModel.isRealSuperAdmin.collectAsState()
    val githubUpdateRepo by viewModel.githubUpdateRepo.collectAsState()
    val updateState by viewModel.updateState.collectAsState()
    val isAdminRole = currentUser?.role?.isAdmin == true || isRealSuperAdmin
    var showRepoEditor by remember { mutableStateOf(false) }
    var repoInput by remember(githubUpdateRepo) { mutableStateOf(githubUpdateRepo) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = EmeraldAccent)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Sasisho la App (GitHub)", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Toleo la Sasa: v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (githubUpdateRepo.isNotBlank()) "Chanzo Rasmi: https://github.com/$githubUpdateRepo" else "Chanzo cha GitHub hakijawekwa bado.",
                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark),
                        modifier = Modifier.weight(1f)
                    )
                    if (isAdminRole && githubUpdateRepo.isNotBlank()) {
                        TextButton(
                            onClick = { showRepoEditor = !showRepoEditor },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (showRepoEditor) "Funga" else "Badili",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                if (isAdminRole && (githubUpdateRepo.isBlank() || showRepoEditor)) {
                    Surface(
                        color = IndigoContainer.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Weka GitHub Repository (owner/repo)",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = IndigoPrimary
                            )
                            OutlinedTextField(
                                value = repoInput,
                                onValueChange = { repoInput = it },
                                placeholder = { Text("k.m. jina-lako/wanyambi-class", fontSize = 12.sp) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("dialog_github_repo_input")
                            )
                            Button(
                                onClick = {
                                    viewModel.updateGitHubRepo(repoInput) { ok, _ ->
                                        if (ok) {
                                            showRepoEditor = false
                                            viewModel.checkForAppUpdate(silentIfConfigured = false)
                                        }
                                    }
                                },
                                enabled = repoInput.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("dialog_save_github_repo_btn")
                            ) {
                                Text("Hifadhi & Kagua Sasisho", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                HorizontalDivider(color = Color.LightGray.copy(alpha = 0.25f))

                when (val st = updateState) {
                    is AppUpdateState.Idle -> {
                        Text(
                            text = "Bonyeza 'Kagua Sasisho' kuangalia kama kuna toleo jipya kwenye GitHub Releases.",
                            fontSize = 12.sp,
                            color = TextSecondaryDark
                        )
                    }
                    is AppUpdateState.Checking -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = IndigoPrimary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Inakagua GitHub Releases...", fontSize = 12.sp, color = IndigoPrimary)
                        }
                    }
                    is AppUpdateState.UpToDate -> {
                        Surface(color = EmeraldContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "✓ App yako iko toleo la hivi punde (v${st.currentVersion}). Imekaguliwa saa ${st.checkedAt}.",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = EmeraldAccent,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    is AppUpdateState.UpdateAvailable -> {
                        Surface(color = IndigoContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Toleo Jipya Linapatikana: ${st.release.tagName}",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = IndigoPrimary
                                )
                                if (st.release.releaseNotes.isNotBlank()) {
                                    Text(
                                        text = st.release.releaseNotes,
                                        fontSize = 11.sp,
                                        color = TextSecondaryDark,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = if (!st.release.expectedSha256.isNullOrBlank()) {
                                        "Uthibitisho wa SHA-256 upo tayari kulinda faili."
                                    } else {
                                        "Chanzo kimehakikiwa (HTTPS GitHub Release)."
                                    },
                                    fontSize = 10.sp,
                                    color = EmeraldAccent,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    is AppUpdateState.Downloading -> {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Inapakua ${st.fileName} (${(st.progress * 100).toInt()}%)...", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = IndigoPrimary)
                            LinearProgressIndicator(
                                progress = { st.progress },
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                                color = EmeraldAccent
                            )
                        }
                    }
                    is AppUpdateState.DownloadReady -> {
                        Surface(color = EmeraldContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = if (st.sha256Verified == true) "✓ APK Imepakuliwa & Kuthibitishwa (SHA-256)" else "✓ APK Imepakuliwa (${st.fileName})",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = EmeraldAccent
                                )
                                Text(text = st.savedLocationMessage, fontSize = 11.sp, color = TextSecondaryDark)
                                Text(text = "SHA-256: ${st.sha256Hex.take(16)}...", fontSize = 10.sp, color = TextMutedDark)
                            }
                        }
                    }
                    is AppUpdateState.Error -> {
                        Surface(color = RoseContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = st.message,
                                fontSize = 12.sp,
                                color = RoseAccent,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            when (val st = updateState) {
                is AppUpdateState.UpdateAvailable -> {
                    if (!st.release.apkDownloadUrl.isNullOrBlank()) {
                        Button(
                            onClick = { viewModel.downloadAppUpdate(context) },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent),
                            modifier = Modifier.testTag("dialog_download_update_btn")
                        ) {
                            Text("Pakua APK", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Button(
                            onClick = { viewModel.openUpdateReleaseInBrowser(context, st.release.releasePageUrl) },
                            colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
                        ) {
                            Text("Fungua GitHub", fontWeight = FontWeight.Bold)
                        }
                    }
                }
                is AppUpdateState.DownloadReady -> {
                    Button(
                        onClick = { viewModel.openDownloadedUpdate(context) },
                        colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                        modifier = Modifier.testTag("dialog_install_update_btn")
                    ) {
                        Text("Sakinisha Sasa", fontWeight = FontWeight.Bold)
                    }
                }
                else -> {
                    Button(
                        onClick = { viewModel.checkForAppUpdate(silentIfConfigured = false) },
                        enabled = updateState !is AppUpdateState.Checking && updateState !is AppUpdateState.Downloading,
                        colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                        modifier = Modifier.testTag("dialog_check_update_btn")
                    ) {
                        Text("Kagua Sasisho", fontWeight = FontWeight.Bold)
                    }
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

