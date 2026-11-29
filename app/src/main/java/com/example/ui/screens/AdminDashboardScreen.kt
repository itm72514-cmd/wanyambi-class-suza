package com.example.ui.screens

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.ui.ClassroomViewModel
import com.example.ui.components.*
import com.example.ui.theme.*

@Composable
fun AdminDashboardScreen(
    viewModel: ClassroomViewModel,
    modifier: Modifier = Modifier
) {
    val currentCode by viewModel.classAccessCode.collectAsState()
    val students by viewModel.students.collectAsState()
    val materials by viewModel.materials.collectAsState()
    val auditLogs by viewModel.auditLogs.collectAsState()
    val currentUser by viewModel.currentUser.collectAsState()

    var showPasscodeDialog by remember { mutableStateOf(false) }
    var showAddStudentDialog by remember { mutableStateOf(false) }
    var showPostNoticeDialog by remember { mutableStateOf(false) }
    var showGridManagementDialog by remember { mutableStateOf(false) }
    var showAssignCoAdminDialog by remember { mutableStateOf(false) }
    var showCourseManagementDialog by remember { mutableStateOf(false) }
    var showPinSecurityDialog by remember { mutableStateOf(false) }
    var showProtectedSettingsDialog by remember { mutableStateOf(false) }
    var showScheduleMeetingDialog by remember { mutableStateOf(false) }
    var selectedFilter by remember { mutableStateOf<StudentStatus?>(null) }

    val isSuperAdmin = currentUser?.role?.isSuperAdmin == true || currentUser?.role == UserRole.SUPER_ADMIN
    val coAdmins = students.filter { it.role == UserRole.CO_ADMIN }
    val eligibleForCoAdmin = students.filter { it.status == StudentStatus.ACTIVE && it.role != UserRole.CO_ADMIN && it.role != UserRole.SUPER_ADMIN }

    val activeCount = students.count { it.status == StudentStatus.ACTIVE }
    val pendingCount = students.count { it.status == StudentStatus.PENDING }
    val blockedCount = students.count { it.status == StudentStatus.BLOCKED }

    val filteredStudents = if (selectedFilter == null) students else students.filter { it.status == selectedFilter }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(BackgroundLight)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Admin Banner
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = AcademicNavy),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(AmberGold),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = Color.White)
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = if (isSuperAdmin) "Dashibodi ya Msimamizi Mkuu" else "Dashibodi ya Msimamizi Mwenza",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                )
                                Text(
                                    text = if (isSuperAdmin) "Udhibiti Kamili (Super Admin) wa Darasa & Wasimamizi" else "Mamlaka ya Uendeshaji wa Darasa (Co-Admin)",
                                    style = MaterialTheme.typography.bodySmall.copy(color = Color(0xFF94A3B8))
                                )
                            }
                        }

                        Surface(
                            color = if (isSuperAdmin) AmberGold else IndigoPrimary,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = if (isSuperAdmin) "SUPER ADMIN" else "CO-ADMIN",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                ),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Overview Metrics Grid
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AdminStatCard(title = "Wanafunzi", value = "${students.size}", subtitle = "$activeCount Hai", modifier = Modifier.weight(1f))
                        AdminStatCard(title = "Wanasubiri", value = "$pendingCount", subtitle = "Wapya", modifier = Modifier.weight(1f), highlight = pendingCount > 0)
                        AdminStatCard(title = "Nyenzo", value = "${materials.size}", subtitle = "Masomo 6", modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        // Class Passcode Manager Card
        item {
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Key, contentDescription = null, tint = AmberGold)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Kodi Rasmi ya Darasa (Class Code)",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = "Wanafunzi wote wanahitaji kodi hii ili kuingia",
                                    style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Surface(
                        color = AmberContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "KODI INAYOFANYA KAZI:",
                                    style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark)
                                )
                                Text(
                                    text = currentCode,
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = AmberGold,
                                        letterSpacing = 2.sp
                                    )
                                )
                            }

                            Button(
                                onClick = { showPasscodeDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = AmberGold),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.testTag("admin_change_code_button")
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Badilisha", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // Quick Actions Row (Add Student, Broadcast Notice)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { showAddStudentDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_add_student_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent)
                ) {
                    Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Sajili Mwanafunzi", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }

                Button(
                    onClick = { showPostNoticeDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_broadcast_notice_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
                ) {
                    Icon(Icons.Default.Campaign, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Tuma Tangazo", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }

            OutlinedButton(
                onClick = { showGridManagementDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .testTag("admin_manage_grid_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.GridView, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Dhibiti Gridi ya Mihula 6 (Toggle & Edit)", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { showCourseManagementDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_manage_courses_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
                ) {
                    Icon(Icons.Default.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Usimamizi wa Masomo", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }

                Button(
                    onClick = { showPinSecurityDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_protected_settings_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AmberGold)
                ) {
                    Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(18.dp), tint = Color.White)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Mipangilio ya PIN", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.White)
                }
            }

            OutlinedButton(
                onClick = { showScheduleMeetingDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .testTag("admin_schedule_meeting_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.VideoCall, contentDescription = null, modifier = Modifier.size(18.dp), tint = IndigoPrimary)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Ratiba Mkutano Mpya (Post Meeting & Link)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = IndigoPrimary)
            }
        }

        // Co-Admins Management Section (Wasimamizi Wenza - Idadi 2)
        item {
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.SupervisorAccount, contentDescription = null, tint = IndigoPrimary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Wasimamizi Wenza (Co-Admins)",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = "Idadi inayoruhusiwa: 2 pekee (${coAdmins.size}/2 wameteuliwa)",
                                    style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                                )
                            }
                        }

                        if (isSuperAdmin && coAdmins.size < 2) {
                            Button(
                                onClick = { showAssignCoAdminDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.PersonAddAlt1, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Teua Mwenza", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    if (!isSuperAdmin) {
                        Surface(
                            color = IndigoContainer,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Info, contentDescription = null, tint = IndigoPrimary, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Kama Msimamizi Mwenza, una mamlaka ya kusajili wanafunzi, kuhariri ratiba na kutuma matangazo. Huna uwezo wa kumwondoa Msimamizi Mkuu au kubadilisha wasimamizi wengine.",
                                    style = MaterialTheme.typography.labelSmall.copy(color = IndigoPrimary)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    if (coAdmins.isEmpty()) {
                        Surface(
                            color = BackgroundLight,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Bado hakuna Msimamizi Mwenza aliyeteuliwa. Msimamizi Mkuu anaweza kuteua hadi wanafunzi 2 wenye sifa.",
                                style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark),
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else {
                        coAdmins.forEach { coAdmin ->
                            Surface(
                                color = BackgroundLight,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .background(IndigoPrimary),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = coAdmin.name.take(1),
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Text(
                                                text = coAdmin.name,
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                                            )
                                            Text(
                                                text = "${coAdmin.regNumber} • Co-Admin",
                                                style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark)
                                            )
                                        }
                                    }

                                    if (isSuperAdmin) {
                                        OutlinedButton(
                                            onClick = { viewModel.removeCoAdmin(coAdmin.id) },
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = RoseAccent),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text("Ondoa", fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Student Roster Management Header & Filter Chips
        item {
            Text(
                text = "Orodha ya Wanafunzi Darasani (${filteredStudents.size})",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = TextPrimaryDark
                )
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedFilter == null,
                    onClick = { selectedFilter = null },
                    label = { Text("Wote (${students.size})") }
                )
                FilterChip(
                    selected = selectedFilter == StudentStatus.ACTIVE,
                    onClick = { selectedFilter = StudentStatus.ACTIVE },
                    label = { Text("Hai ($activeCount)") }
                )
                FilterChip(
                    selected = selectedFilter == StudentStatus.PENDING,
                    onClick = { selectedFilter = StudentStatus.PENDING },
                    label = { Text("Wanasubiri ($pendingCount)") }
                )
                FilterChip(
                    selected = selectedFilter == StudentStatus.BLOCKED,
                    onClick = { selectedFilter = StudentStatus.BLOCKED },
                    label = { Text("Waliozuiwa ($blockedCount)") }
                )
            }
        }

        // Student Cards
        if (filteredStudents.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "Hakuna wanafunzi kwenye kundi hili",
                    message = "Badilisha filter au sajili mwanafunzi mpya darasani."
                )
            }
        } else {
            items(filteredStudents) { student ->
                StudentAdminCard(
                    student = student,
                    isSuperAdmin = isSuperAdmin,
                    coAdminsCount = coAdmins.size,
                    onApprove = { viewModel.updateStudentStatus(student.id, StudentStatus.ACTIVE) },
                    onBlock = { viewModel.updateStudentStatus(student.id, StudentStatus.BLOCKED) },
                    onUnblock = { viewModel.updateStudentStatus(student.id, StudentStatus.ACTIVE) },
                    onToggleCR = { viewModel.toggleStudentCR(student.id) },
                    onAssignCoAdmin = { viewModel.assignCoAdmin(student.id) },
                    onRemoveCoAdmin = { viewModel.removeCoAdmin(student.id) },
                    onRemove = { viewModel.removeStudent(student.id) },
                    onResetDevice = { viewModel.resetStudentDeviceBinding(student.id) }
                )
            }
        }

        // Security Audit Logs
        item {
            Spacer(modifier = Modifier.height(10.dp))
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Shield, contentDescription = null, tint = IndigoPrimary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Kumbukumbu za Ulinzi (Audit Logs)",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    auditLogs.take(5).forEach { log ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(EmeraldLight)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = log.details,
                                    style = MaterialTheme.typography.bodySmall.copy(color = TextPrimaryDark)
                                )
                                Text(
                                    text = "${log.actor} • ${log.timestamp}",
                                    style = MaterialTheme.typography.labelSmall.copy(color = TextMutedDark, fontSize = 9.sp)
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showPasscodeDialog) {
        ChangePasscodeDialog(
            currentCode = currentCode,
            onDismiss = { showPasscodeDialog = false },
            onSave = { newCode ->
                viewModel.updateClassPasscode(newCode)
                showPasscodeDialog = false
            }
        )
    }

    if (showAddStudentDialog) {
        AddStudentDialog(
            onDismiss = { showAddStudentDialog = false },
            onAdd = { name, email, regNo, year ->
                viewModel.addStudent(name, email, regNo, year)
                showAddStudentDialog = false
            }
        )
    }

    val context = androidx.compose.ui.platform.LocalContext.current

    if (showPostNoticeDialog) {
        BroadcastNoticeDialog(
            onDismiss = { showPostNoticeDialog = false },
            onPost = { title, content, isUrgent ->
                viewModel.postAnnouncement(title, content, isUrgent, context = context)
                showPostNoticeDialog = false
            }
        )
    }

    if (showGridManagementDialog) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { showGridManagementDialog = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(modifier = Modifier.fillMaxSize()) {
                SemesterGridManagementScreen(
                    viewModel = viewModel,
                    showTopBar = true,
                    onSemesterSelected = { showGridManagementDialog = false }
                )
            }
        }
    }

    if (showAssignCoAdminDialog) {
        AssignCoAdminDialog(
            eligibleStudents = eligibleForCoAdmin,
            onDismiss = { showAssignCoAdminDialog = false },
            onAssign = { studentId ->
                viewModel.assignCoAdmin(studentId)
                showAssignCoAdminDialog = false
            }
        )
    }

    if (showCourseManagementDialog) {
        AdminCourseManagementDialog(
            viewModel = viewModel,
            onDismiss = { showCourseManagementDialog = false }
        )
    }

    if (showPinSecurityDialog) {
        SuperAdminPinVerificationDialog(
            viewModel = viewModel,
            onDismiss = { showPinSecurityDialog = false },
            onPinVerified = {
                showPinSecurityDialog = false
                showProtectedSettingsDialog = true
            }
        )
    }

    if (showProtectedSettingsDialog) {
        SuperAdminProtectedSettingsDialog(
            viewModel = viewModel,
            onDismiss = { showProtectedSettingsDialog = false }
        )
    }

    if (showScheduleMeetingDialog) {
        val courses by viewModel.courses.collectAsState()
        val context = androidx.compose.ui.platform.LocalContext.current
        AdminScheduleMeetingDialog(
            courses = courses,
            onDismiss = { showScheduleMeetingDialog = false },
            onConfirm = { title, desc, date, time, duration, platform, link, courseCode, requireHostApproval ->
                viewModel.scheduleMeeting(
                    title = title,
                    description = desc,
                    date = date,
                    time = time,
                    duration = duration,
                    platform = platform,
                    link = link,
                    courseCode = courseCode,
                    context = context,
                    requireHostApproval = requireHostApproval
                )
                showScheduleMeetingDialog = false
            }
        )
    }
}

@Composable
fun AdminStatCard(title: String, value: String, subtitle: String, modifier: Modifier = Modifier, highlight: Boolean = false) {
    Surface(
        color = if (highlight) AmberGold else AcademicNavyLight,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = value, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, color = Color.White))
            Text(text = title, style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFE2E8F0), fontWeight = FontWeight.Medium))
            Text(text = subtitle, style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFCBD5E1), fontSize = 9.sp))
        }
    }
}

@Composable
fun StudentAdminCard(
    student: StudentMember,
    isSuperAdmin: Boolean,
    coAdminsCount: Int,
    onApprove: () -> Unit,
    onBlock: () -> Unit,
    onUnblock: () -> Unit,
    onToggleCR: () -> Unit,
    onAssignCoAdmin: () -> Unit,
    onRemoveCoAdmin: () -> Unit,
    onRemove: () -> Unit,
    onResetDevice: (() -> Unit)? = null
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceLight),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                student.role == UserRole.SUPER_ADMIN -> AmberGold
                                student.role == UserRole.CO_ADMIN -> IndigoPrimary
                                student.status == StudentStatus.ACTIVE -> EmeraldAccent
                                student.status == StudentStatus.PENDING -> AmberGold
                                else -> RoseAccent
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = student.name.take(1),
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = student.name,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        if (student.role == UserRole.SUPER_ADMIN) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(color = AmberGold, shape = RoundedCornerShape(4.dp)) {
                                Text(
                                    text = "Super Admin",
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        } else if (student.role == UserRole.CO_ADMIN) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(color = IndigoPrimary, shape = RoundedCornerShape(4.dp)) {
                                Text(
                                    text = "Co-Admin",
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        } else if (student.role == UserRole.CR) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(color = EmeraldAccent, shape = RoundedCornerShape(4.dp)) {
                                Text(
                                    text = "Class Rep",
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = "${student.regNumber} • Mwaka wa ${student.year}",
                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                    )
                    Text(
                        text = "Kifaa: ${student.deviceId}",
                        style = MaterialTheme.typography.labelSmall.copy(color = TextMutedDark, fontSize = 9.sp)
                    )
                }

                // Status chip
                val (chipColor, chipText) = when (student.status) {
                    StudentStatus.ACTIVE -> Pair(EmeraldContainer, "HAI")
                    StudentStatus.PENDING -> Pair(AmberContainer, "PENDING")
                    StudentStatus.BLOCKED -> Pair(RoseContainer, "BLOCKED")
                }
                Surface(color = chipColor, shape = RoundedCornerShape(8.dp)) {
                    Text(
                        text = chipText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = when (student.status) {
                                StudentStatus.ACTIVE -> EmeraldAccent
                                StudentStatus.PENDING -> AmberGold
                                StudentStatus.BLOCKED -> RoseAccent
                            }
                        ),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = SurfaceVariantLight)
            Spacer(modifier = Modifier.height(8.dp))

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (student.status == StudentStatus.PENDING) {
                    Button(
                        onClick = onApprove,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Idhinisha", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                } else if (student.status == StudentStatus.BLOCKED) {
                    Button(
                        onClick = onUnblock,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Fungulia", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    OutlinedButton(
                        onClick = onToggleCR,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = if (student.role == UserRole.CR) "Ondoa CR" else "Mpe CR",
                            fontSize = 11.sp
                        )
                    }

                    if (isSuperAdmin && student.role != UserRole.SUPER_ADMIN) {
                        if (student.role == UserRole.CO_ADMIN) {
                            OutlinedButton(
                                onClick = onRemoveCoAdmin,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = RoseAccent),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Ondoa Co-Admin", fontSize = 10.sp)
                            }
                        } else if (coAdminsCount < 2) {
                            OutlinedButton(
                                onClick = onAssignCoAdmin,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = IndigoPrimary),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Mpe Co-Admin", fontSize = 10.sp)
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = onBlock,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = RoseAccent),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Simamisha", fontSize = 11.sp)
                    }
                }

                // Reset locked device ID so student can log in on a new phone
                if (onResetDevice != null && student.deviceId.isNotBlank() && student.role != UserRole.SUPER_ADMIN) {
                    IconButton(onClick = onResetDevice) {
                        Icon(
                            imageVector = Icons.Default.PhonelinkErase,
                            contentDescription = "Ondoa kifaa kilichofungwa",
                            tint = IndigoPrimary
                        )
                    }
                }

                // Super Admin can never be removed; Co-Admins can only be removed by Super Admin
                val canRemoveStudent = student.role != UserRole.SUPER_ADMIN && (isSuperAdmin || student.role != UserRole.CO_ADMIN)
                if (canRemoveStudent) {
                    IconButton(onClick = onRemove) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Ondoa mwanafunzi kabisa",
                            tint = RoseAccent
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AssignCoAdminDialog(
    eligibleStudents: List<StudentMember>,
    onDismiss: () -> Unit,
    onAssign: (String) -> Unit
) {
    var selectedStudentId by remember { mutableStateOf(eligibleStudents.firstOrNull()?.id ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.SupervisorAccount, contentDescription = null, tint = IndigoPrimary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Teua Msimamizi Mwenza", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Chagua mwanafunzi hai wa kumkabidhi mamlaka ya Msimamizi Mwenza (Co-Admin). Kikomo ni wasimamizi wenza 2 pekee.",
                    style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                )
                Spacer(modifier = Modifier.height(12.dp))
                if (eligibleStudents.isEmpty()) {
                    Text(
                        text = "Hakuna wanafunzi wengine hai wanaoweza kuteuliwa kwa sasa.",
                        style = MaterialTheme.typography.bodyMedium.copy(color = RoseAccent)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 240.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(eligibleStudents) { st ->
                            Surface(
                                color = if (selectedStudentId == st.id) IndigoContainer else SurfaceLight,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedStudentId = st.id }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = selectedStudentId == st.id,
                                        onClick = { selectedStudentId = st.id }
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(text = st.name, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                        Text(text = "${st.regNumber} • Mwaka wa ${st.year}", style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (selectedStudentId.isNotBlank()) {
                        onAssign(selectedStudentId)
                    }
                },
                enabled = selectedStudentId.isNotBlank() && eligibleStudents.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
            ) {
                Text("Mpe Cheo cha Co-Admin", fontWeight = FontWeight.Bold)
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
fun ChangePasscodeDialog(
    currentCode: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var newCode by remember { mutableStateOf(currentCode) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Badilisha Kodi ya Darasa") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Wanafunzi wote watakaotaka kuingia au kujisajili watahitaji kutumia kodi hii mpya.",
                    style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                )
                OutlinedTextField(
                    value = newCode,
                    onValueChange = { newCode = it.uppercase() },
                    label = { Text("Kodi Mpya ya Darasa") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        val randomPasscode = "DARASA" + (1000..9999).random()
                        newCode = randomPasscode
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Zalisha Kodi ya Nasibu (Auto-generate)")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (newCode.isNotBlank()) onSave(newCode.trim())
                },
                enabled = newCode.isNotBlank()
            ) {
                Text("Hifadhi Kodi")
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
fun AddStudentDialog(
    onDismiss: () -> Unit,
    onAdd: (name: String, email: String, regNo: String, year: Int) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var regNo by remember { mutableStateOf("") }
    var yearText by remember { mutableStateOf("1") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sajili Mwanafunzi Darasani") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Jina Kamili la Mwanafunzi") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Barua Pepe (Email)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = regNo,
                    onValueChange = { regNo = it },
                    label = { Text("Namba ya Usajili (mfano: BCS/2026/101)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = yearText,
                    onValueChange = { yearText = it },
                    label = { Text("Mwaka wa Masomo (1, 2, au 3)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        val yr = yearText.toIntOrNull() ?: 1
                        onAdd(name.trim(), email.trim(), regNo.trim().ifBlank { "BCS/2026/${(100..999).random()}" }, yr)
                    }
                },
                enabled = name.isNotBlank()
            ) {
                Text("Sajili")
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
fun BroadcastNoticeDialog(
    onDismiss: () -> Unit,
    onPost: (title: String, content: String, isUrgent: Boolean) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var isUrgent by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tuma Tangazo la Darasa") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Kichwa cha Tangazo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Ujumbe wa Tangazo") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = isUrgent,
                        onCheckedChange = { isUrgent = it }
                    )
                    Text("Tangazo la Dharura (Urgent Alert)", style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isNotBlank() && content.isNotBlank()) {
                        onPost(title.trim(), content.trim(), isUrgent)
                    }
                },
                enabled = title.isNotBlank() && content.isNotBlank()
            ) {
                Text("Tangaza")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Ghairi")
            }
        }
    )
}
