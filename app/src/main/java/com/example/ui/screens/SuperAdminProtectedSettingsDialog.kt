package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.example.BuildConfig
import com.example.data.model.StudentMember
import com.example.data.model.StudentStatus
import com.example.data.model.UserRole
import com.example.data.service.AppUpdateState
import com.example.ui.ClassroomViewModel
import com.example.ui.theme.*

/**
 * PIN-verification security gate dialog for accessing protected Super Admin controls.
 */
@Composable
fun SuperAdminPinVerificationDialog(
    viewModel: ClassroomViewModel,
    onDismiss: () -> Unit,
    onPinVerified: () -> Unit
) {
    var enteredPin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var passwordVisible by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(AmberContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Security,
                    contentDescription = null,
                    tint = AmberGold,
                    modifier = Modifier.size(28.dp)
                )
            }
        },
        title = {
            Text(
                text = "Uthibitisho wa PIN ya Super Admin",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Sehemu hii inalindwa kwa PIN maalum ya usalama ya Msimamizi Mkuu.",
                    style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                )

                OutlinedTextField(
                    value = enteredPin,
                    onValueChange = {
                        enteredPin = it
                        errorMessage = null
                    },
                    label = { Text("PIN ya Usalama (tarakimu 4)") },
                    singleLine = true,
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                contentDescription = if (passwordVisible) "Ficha PIN" else "Onyesha PIN"
                            )
                        }
                    },
                    isError = errorMessage != null,
                    supportingText = {
                        if (errorMessage != null) {
                            Text(text = errorMessage!!, color = RoseAccent)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("super_admin_pin_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (viewModel.verifyAdminPin(enteredPin)) {
                        onPinVerified()
                    } else {
                        errorMessage = "PIN uliyoingiza si sahihi."
                    }
                },
                enabled = enteredPin.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = AmberGold),
                modifier = Modifier.testTag("submit_super_admin_pin_button")
            ) {
                Text("Thibitisha & Fungua", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Ghairi")
            }
        }
    )
}

/**
 * Protected Super Admin Settings screen:
 * - Manage Co-Admin access levels (limit 2)
 * - View official roster of enrolled students with SUZA registration numbers
 * - Manage and update Master PIN
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SuperAdminProtectedSettingsDialog(
    viewModel: ClassroomViewModel,
    onDismiss: () -> Unit
) {
    val students by viewModel.students.collectAsState()
    val adminPin by viewModel.adminPin.collectAsState()
    val githubUpdateRepo by viewModel.githubUpdateRepo.collectAsState()
    val updateState by viewModel.updateState.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current

    var selectedTab by remember { mutableIntStateOf(0) }
    var studentSearchQuery by remember { mutableStateOf("") }
    var newPinText by remember { mutableStateOf("") }
    var showNewPinChars by remember { mutableStateOf(false) }
    var repoInput by remember(githubUpdateRepo) { mutableStateOf(githubUpdateRepo) }
    var showAssignCoAdminDialog by remember { mutableStateOf(false) }

    val coAdmins = students.filter { it.role == UserRole.CO_ADMIN }
    val eligibleForCoAdmin = students.filter {
        it.status == StudentStatus.ACTIVE &&
                it.role != UserRole.CO_ADMIN &&
                it.role != UserRole.SUPER_ADMIN
    }

    val filteredStudents = students.filter { st ->
        studentSearchQuery.isBlank() ||
                st.name.contains(studentSearchQuery, ignoreCase = true) ||
                st.regNumber.contains(studentSearchQuery, ignoreCase = true) ||
                st.email.contains(studentSearchQuery, ignoreCase = true)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(AmberGold),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Security, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Mipangilio Salama ya Super Admin",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = "Usimamizi wa Wasimamizi Wenza & Usajili wa SUZA",
                                    style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark)
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Rudi Nyuma")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = SurfaceLight)
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .background(BackgroundLight)
            ) {
                // Secondary Tab Navigation
                ScrollableTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = SurfaceLight,
                    contentColor = IndigoPrimary,
                    edgePadding = 8.dp
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Wasimamizi (${coAdmins.size}/2)", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("SUZA Reg (${students.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1) }
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = { Text("Usalama wa PIN", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1) }
                    )
                    Tab(
                        selected = selectedTab == 3,
                        onClick = { selectedTab = 3 },
                        text = { Text("Sasisho (GitHub)", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1) },
                        modifier = Modifier.testTag("super_admin_github_tab")
                    )
                }

                when (selectedTab) {
                    // TAB 0: CO-ADMIN MANAGEMENT
                    0 -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            item {
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = IndigoContainer)
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.SupervisorAccount, contentDescription = null, tint = IndigoPrimary)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "Sheria za Wasimamizi Wenza (Co-Admins)",
                                                fontWeight = FontWeight.Bold,
                                                color = IndigoPrimary,
                                                fontSize = 15.sp
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "• Msimamizi Mkuu (Super Admin) ana mamlaka ya kuteua hadi wanafunzi 2 wenye hadhi ya juu kuwa Wasimamizi Wenza.\n• Co-Admins wanaweza kusajili wanafunzi na kuratibu matangazo na vipindi, lakini hawawezi kumwondoa Super Admin wala kubadili PIN ya usalama.",
                                            style = MaterialTheme.typography.bodySmall.copy(color = TextPrimaryDark)
                                        )
                                    }
                                }
                            }

                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Wasimamizi Wenza Waliopo (${coAdmins.size} kati ya 2)",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                    )

                                    if (coAdmins.size < 2) {
                                        Button(
                                            onClick = { showAssignCoAdminDialog = true },
                                            colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.testTag("protected_assign_coadmin_btn")
                                        ) {
                                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Teua Co-Admin", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            if (coAdmins.isEmpty()) {
                                item {
                                    Surface(
                                        color = SurfaceLight,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "Hakuna Msimamizi Mwenza (Co-Admin) aliyeteuliwa bado. Bonyeza kitufe hapo juu kuteua mwanafunzi hai kutoka orodha ya SUZA.",
                                            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark),
                                            modifier = Modifier.padding(16.dp)
                                        )
                                    }
                                }
                            } else {
                                items(coAdmins) { coAdmin ->
                                    Card(
                                        shape = RoundedCornerShape(14.dp),
                                        colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(14.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(42.dp)
                                                        .clip(CircleShape)
                                                        .background(IndigoPrimary),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = coAdmin.name.take(1),
                                                        color = Color.White,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 16.sp
                                                    )
                                                }
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Column {
                                                    Text(
                                                        text = coAdmin.name,
                                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                                    )
                                                    Text(
                                                        text = "SUZA Reg: ${coAdmin.regNumber} • Mwaka wa ${coAdmin.year}",
                                                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                                                    )
                                                    Text(
                                                        text = "Kifaa: ${coAdmin.deviceId}",
                                                        style = MaterialTheme.typography.labelSmall.copy(color = TextMutedDark, fontSize = 9.sp)
                                                    )
                                                }
                                            }

                                            OutlinedButton(
                                                onClick = { viewModel.removeCoAdmin(coAdmin.id) },
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = RoseAccent),
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text("Ondoa Cheo", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // TAB 1: ENROLLED SUZA REGISTRATION NUMBERS
                    1 -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp)
                        ) {
                            OutlinedTextField(
                                value = studentSearchQuery,
                                onValueChange = { studentSearchQuery = it },
                                label = { Text("Tafuta kwa Namba ya Usajili (mfano BCS/22/045) au Jina") },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("protected_search_student_reg")
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            Text(
                                text = "Orodha Kamili ya Wanafunzi Waliosajiliwa (${filteredStudents.size})",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, color = TextPrimaryDark)
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(filteredStudents, key = { it.id }) { st ->
                                    Card(
                                        shape = RoundedCornerShape(12.dp),
                                        colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(
                                                        text = st.name,
                                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                                                    )
                                                    if (st.role == UserRole.SUPER_ADMIN) {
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
                                                    } else if (st.role == UserRole.CO_ADMIN) {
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
                                                    }
                                                }

                                                Surface(
                                                    color = Color(0xFFF1F5F9),
                                                    shape = RoundedCornerShape(6.dp),
                                                    modifier = Modifier.padding(vertical = 4.dp)
                                                ) {
                                                    Text(
                                                        text = "Reg No: ${st.regNumber}",
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 12.sp,
                                                        color = AcademicNavy,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }

                                                Text(
                                                    text = "Mwaka wa ${st.year} • Barua Pepe: ${st.email}",
                                                    style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                                                )
                                                Text(
                                                    text = "Kifaa Kilichofungwa: ${st.deviceId}",
                                                    style = MaterialTheme.typography.labelSmall.copy(color = TextMutedDark, fontSize = 9.sp)
                                                )
                                            }

                                            // Status pill & quick toggle
                                            Column(horizontalAlignment = Alignment.End) {
                                                val statusColor = when (st.status) {
                                                    StudentStatus.ACTIVE -> EmeraldAccent
                                                    StudentStatus.PENDING -> AmberGold
                                                    StudentStatus.BLOCKED -> RoseAccent
                                                }
                                                Surface(
                                                    color = statusColor.copy(alpha = 0.15f),
                                                    shape = RoundedCornerShape(8.dp)
                                                ) {
                                                    Text(
                                                        text = st.status.name,
                                                        color = statusColor,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 10.sp,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                    )
                                                }

                                                if (st.role != UserRole.SUPER_ADMIN) {
                                                    Spacer(modifier = Modifier.height(6.dp))
                                                    TextButton(
                                                        onClick = {
                                                            val nextStatus = if (st.status == StudentStatus.BLOCKED)
                                                                StudentStatus.ACTIVE
                                                            else
                                                                StudentStatus.BLOCKED
                                                            viewModel.updateStudentStatus(st.id, nextStatus)
                                                        },
                                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                                                    ) {
                                                        Text(
                                                            text = if (st.status == StudentStatus.BLOCKED) "Fungulia" else "Zuia",
                                                            fontSize = 11.sp,
                                                            color = if (st.status == StudentStatus.BLOCKED) EmeraldAccent else RoseAccent
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // TAB 2: PIN MANAGEMENT
                    2 -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = SurfaceLight)
                            ) {
                                Column(modifier = Modifier.padding(18.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Pin, contentDescription = null, tint = AmberGold)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "PIN ya Usalama ya Super Admin",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    Text(
                                        text = "PIN hii inalinda sehemu zote nyeti za kiutawala kama vile kuteua wasimamizi wenza na kuona orodha kamili ya namba za usajili za SUZA.",
                                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                                    )

                                    Spacer(modifier = Modifier.height(14.dp))

                                    Surface(
                                        color = AmberContainer,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(text = "Hali ya PIN:", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                            Text(
                                                text = if (adminPin.isNotBlank()) "•••• (PBKDF2-SHA256)" else "Imefungwa Salama",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp,
                                                color = AmberGold
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(16.dp))

                                    OutlinedTextField(
                                        value = newPinText,
                                        onValueChange = { newPinText = it },
                                        label = { Text("Weka PIN Mpya ya Usalama (tarakimu 4+)") },
                                        singleLine = true,
                                        visualTransformation = if (showNewPinChars) VisualTransformation.None else PasswordVisualTransformation(),
                                        trailingIcon = {
                                            IconButton(onClick = { showNewPinChars = !showNewPinChars }) {
                                                Icon(
                                                    imageVector = if (showNewPinChars) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                    contentDescription = "Onyesha au Ficha PIN"
                                                )
                                            }
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("protected_new_pin_input")
                                    )

                                    Spacer(modifier = Modifier.height(12.dp))

                                    Button(
                                        onClick = {
                                            if (newPinText.trim().length >= 4) {
                                                viewModel.updateAdminPin(newPinText.trim())
                                                newPinText = ""
                                            }
                                        },
                                        enabled = newPinText.trim().length >= 4,
                                        colors = ButtonDefaults.buttonColors(containerColor = AmberGold),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("protected_save_pin_button")
                                    ) {
                                        Text("Hifadhi PIN Mpya", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    // TAB 3: DIRECT GITHUB RELEASES UPDATE MANAGEMENT
                    3 -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = IndigoContainer)
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = IndigoPrimary)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Sasisho la Moja kwa Moja (GitHub Releases)",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = IndigoPrimary)
                                        )
                                    }
                                    Text(
                                        text = "Toleo la sasa kwenye simu: v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                    Text(
                                        text = "Weka anwani ya GitHub Repository yako ili wanafunzi wote wapate taarifa na kupakua matoleo mapya moja kwa moja kwa usalama wa HTTPS + SHA-256.",
                                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                                    )
                                }
                            }

                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = SurfaceLight)
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedTextField(
                                        value = repoInput,
                                        onValueChange = { repoInput = it },
                                        label = { Text("GitHub Repository (owner/repo)") },
                                        placeholder = { Text("mfano: jina-lako/wanyambi-class") },
                                        singleLine = true,
                                        leadingIcon = { Icon(Icons.Default.Code, contentDescription = null, tint = IndigoPrimary) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("github_repo_input")
                                    )

                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                        Button(
                                            onClick = { viewModel.updateGitHubRepo(repoInput) },
                                            enabled = repoInput.isNotBlank(),
                                            colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("save_github_repo_btn")
                                        ) {
                                            Text("Hifadhi Repo", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                        OutlinedButton(
                                            onClick = { viewModel.checkForAppUpdate(silentIfConfigured = false) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("admin_check_github_update_btn")
                                        ) {
                                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Kagua Update", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                    }

                                    when (val state = updateState) {
                                        is AppUpdateState.Checking -> {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text("Inakagua toleo jipya kwenye GitHub...", fontSize = 12.sp)
                                            }
                                        }
                                        is AppUpdateState.UpToDate -> {
                                            Surface(color = EmeraldContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                                Text(
                                                    text = "App iko toleo la hivi punde (v${state.currentVersion}) • Imekaguliwa ${state.checkedAt}",
                                                    color = EmeraldAccent,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.padding(10.dp)
                                                )
                                            }
                                        }
                                        is AppUpdateState.UpdateAvailable -> {
                                            Surface(color = AmberContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Text(
                                                        text = "Toleo Jipya: ${state.release.tagName} (${state.release.releaseTitle})",
                                                        fontWeight = FontWeight.Bold,
                                                        color = AmberGold
                                                    )
                                                    if (state.release.releaseNotes.isNotBlank()) {
                                                        Text(text = state.release.releaseNotes, fontSize = 12.sp)
                                                    }
                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        if (state.release.apkDownloadUrl != null) {
                                                            Button(
                                                                onClick = { viewModel.downloadAppUpdate(context) },
                                                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent)
                                                            ) {
                                                                Text("Pakua APK", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                                            }
                                                        }
                                                        OutlinedButton(
                                                            onClick = { viewModel.openUpdateReleaseInBrowser(context, state.release.releasePageUrl) }
                                                        ) {
                                                            Text("Fungua GitHub", fontSize = 12.sp)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        is AppUpdateState.Downloading -> {
                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text("Inapakua ${state.fileName} (${(state.progress * 100).toInt()}%)...", fontSize = 12.sp)
                                                LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
                                            }
                                        }
                                        is AppUpdateState.DownloadReady -> {
                                            Surface(color = EmeraldContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Text("Faili liko tayari: ${state.fileName}", fontWeight = FontWeight.Bold, color = EmeraldAccent)
                                                    Text(state.savedLocationMessage, fontSize = 11.sp)
                                                    Text(
                                                        text = if (state.sha256Verified == true) "SHA-256 Imethibitishwa ✓" else "SHA-256: ${state.sha256Hex.take(16)}...",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    Button(
                                                        onClick = { viewModel.openDownloadedUpdate(context) },
                                                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent)
                                                    ) {
                                                        Text("Sakinisha Sasa", fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                            }
                                        }
                                        is AppUpdateState.Error -> {
                                            Surface(color = RoseContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                                Text(
                                                    text = state.message,
                                                    color = RoseAccent,
                                                    fontSize = 12.sp,
                                                    modifier = Modifier.padding(10.dp)
                                                )
                                            }
                                        }
                                        AppUpdateState.Idle -> Unit
                                    }
                                }
                            }

                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = SurfaceVariantLight)
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Jinsi ya Kutoa Update Mpya Kutoka GitHub:",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                    Text(
                                        text = "1. Ongeza versionName na versionCode kwenye app/build.gradle.kts (mfano 1.1).\n" +
                                            "2. Weka GitHub Repository yako hapo juu na ubofye 'Hifadhi Repo'.\n" +
                                            "3. Kwenye kompyuta yako au GitHub, sukuma tag mpya (mfano: git tag v1.1 && git push origin v1.1).\n" +
                                            "4. GitHub Actions itajenga APK + SHA-256 moja kwa moja na kuichapisha kwenye Releases, na wanafunzi wataiona ndani ya app papo hapo!",
                                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                                    )
                                }
                            }
                        }
                    }
                }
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
}
