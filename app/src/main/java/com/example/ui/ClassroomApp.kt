package com.example.ui

import androidx.compose.animation.*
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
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

    LaunchedEffect(notification) {
        notification?.let {
            snackbarHostState.showSnackbar(it.message)
            viewModel.clearNotification()
        }
    }

    // If user is not authenticated, show AuthScreen
    if (currentUser == null) {
        AuthScreen(viewModel = viewModel)
        return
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
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(IndigoPrimary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.School,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Wanyambi Class",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimaryDark
                                    )
                                )
                                Text(
                                    text = "Afya na Uzalishaji wa Wanyama (SUZA)",
                                    style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark)
                                )
                            }
                        }
                    },
                    actions = {
                        // Offline Caching & Sync Badge
                        Surface(
                            color = if (isOfflineMode) AmberContainer else EmeraldContainer,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .clickable { showOfflineCacheDialog = true }
                                .testTag("offline_status_badge")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = if (isOfflineMode) {
                                        if (pendingSyncCount > 0) Icons.Default.CloudQueue else Icons.Default.CloudOff
                                    } else {
                                        if (syncState.isSyncing) Icons.Default.Sync else Icons.Default.CloudDone
                                    },
                                    contentDescription = "Hali ya Mtandao",
                                    tint = if (isOfflineMode) AmberGold else EmeraldAccent,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isOfflineMode) {
                                        if (pendingSyncCount > 0) "Offline ($pendingSyncCount)" else "Nje ya Mtandao"
                                    } else {
                                        if (syncState.isSyncing) "Inasawazisha..." else "Mtandaoni"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = if (isOfflineMode) AmberGold else EmeraldAccent
                                    )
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
                        Surface(
                            color = IndigoPrimary.copy(alpha = 0.15f),
                            shape = CircleShape,
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .clickable { showStudentProfileDialog = true }
                                .testTag("student_profile_avatar_button")
                        ) {
                            Box(
                                modifier = Modifier.size(34.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = (currentUser?.name?.take(1) ?: "S").uppercase(),
                                    fontWeight = FontWeight.Bold,
                                    color = IndigoPrimary,
                                    fontSize = 14.sp
                                )
                            }
                        }

                        // Current Role Badge with secure password gate
                        Box {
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
                                        if (currentUser?.role?.isAdmin == true) {
                                            showRoleMenu = true
                                        } else {
                                            // Secure: Students cannot open admin role switcher without password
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
                                            UserRole.SUPER_ADMIN -> "Msimamizi Mkuu"
                                            UserRole.CO_ADMIN -> "Co-Admin"
                                            UserRole.ADMIN -> "Admin"
                                            UserRole.CR -> "Class Rep"
                                            else -> "Mwanafunzi (Wanyambi)"
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    )
                                    Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                }
                            }

                            DropdownMenu(
                                expanded = showRoleMenu,
                                onDismissRequest = { showRoleMenu = false }
                            ) {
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

                        IconButton(onClick = { viewModel.logout() }) {
                            Icon(Icons.Default.Logout, contentDescription = "Toka kwenye mfumo", tint = TextSecondaryDark)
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
                                .padding(horizontal = 14.dp, vertical = 6.dp),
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
                tonalElevation = 8.dp,
                windowInsets = WindowInsets.navigationBars
            ) {
                NavigationBarItem(
                    selected = currentScreen == 0,
                    onClick = { currentScreen = 0 },
                    icon = { Icon(Icons.Default.School, contentDescription = null) },
                    label = { Text("Masomo & Sem") },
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
                    label = { Text("Majadiliano") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = EmeraldAccent,
                        selectedTextColor = EmeraldAccent,
                        indicatorColor = EmeraldContainer
                    ),
                    modifier = Modifier.testTag("nav_discussion")
                )
                NavigationBarItem(
                    selected = currentScreen == 2,
                    onClick = { currentScreen = 2 },
                    icon = { Icon(Icons.Default.CalendarMonth, contentDescription = null) },
                    label = { Text("Ratiba & Notisi") },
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
                    label = { Text("Admin Panel") },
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
                                viewModel = viewModel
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
                        text = "Jopo la Usimamizi linahitaji akaunti yenye mamlaka ya Msimamizi Mkuu (Super Admin) au Msimamizi (Admin). Weka nenosiri lako la akaunti au PIN ya usalama ya Admin:",
                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                    )
                    OutlinedTextField(
                        value = adminPasswordInput,
                        onValueChange = {
                            adminPasswordInput = it
                            adminAuthError = null
                        },
                        label = { Text("Nenosiri la Akaunti au PIN ya Admin") },
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        singleLine = true,
                        isError = adminAuthError != null,
                        modifier = Modifier.fillMaxWidth().testTag("admin_auth_password_input")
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
                        val input = adminPasswordInput.trim()
                        if (currentUser?.role?.isAdmin == true) {
                            showAdminAuthModal = false
                            currentScreen = 3
                        } else if (input.isNotBlank() && viewModel.verifyAdminPin(input)) {
                            showAdminAuthModal = false
                            currentScreen = 3
                        } else {
                            adminAuthError = "Huna mamlaka ya usimamizi au nenosiri si sahihi."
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
}

