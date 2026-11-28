package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.UserRole
import com.example.ui.ClassroomViewModel
import com.example.ui.theme.*

/**
 * Security Code Validation Screen:
 * Prompts students to enter an authorization code before accessing specific semester
 * materials or discussions, with Admin bypass and "Omba Kodi kwa Admin" guidance.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SemesterSecurityGateScreen(
    title: String,
    subtitle: String,
    targetIdentifier: String, // e.g. "Y2S1" or "DISCUSSIONS"
    targetName: String,       // e.g. "Muhula wa 1 (Mwaka wa 2)" or "Majadiliano ya Kikundi"
    viewModel: ClassroomViewModel,
    onAuthorized: () -> Unit,
    onDismissOrBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentUser by viewModel.currentUser.collectAsState()
    val focusManager = LocalFocusManager.current

    var enteredCode by remember { mutableStateOf("") }
    var isPasswordVisible by remember { mutableStateOf(false) }
    var isError by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }
    var lockoutSecondsRemaining by remember {
        mutableLongStateOf(viewModel.getGateLockoutSeconds("gate_passcode"))
    }
    var showRequestCodeDialog by remember { mutableStateOf(false) }
    var requestSentSuccess by remember { mutableStateOf(false) }

    val isAdmin = currentUser?.role?.isAdmin == true
    val isCR = currentUser?.role == UserRole.CR

    LaunchedEffect(lockoutSecondsRemaining) {
        if (lockoutSecondsRemaining > 0L) {
            kotlinx.coroutines.delay(1000L)
            lockoutSecondsRemaining = (lockoutSecondsRemaining - 1L).coerceAtLeast(0L)
        }
    }

    BackHandler {
        onDismissOrBack()
    }

    fun validateCode() {
        val currentLock = viewModel.getGateLockoutSeconds("gate_passcode")
        if (currentLock > 0L) {
            lockoutSecondsRemaining = currentLock
            isError = true
            errorMessage = "Majaribio mengi yameshindwa. Subiri sekunde $currentLock kabla ya kujaribu tena."
            return
        }
        val codeToVerify = enteredCode.trim().uppercase()
        val isValid = if (targetIdentifier == "DISCUSSIONS") {
            viewModel.unlockDiscussion(codeToVerify)
        } else {
            viewModel.unlockSemester(targetIdentifier, codeToVerify)
        }

        if (isValid) {
            isError = false
            lockoutSecondsRemaining = 0L
            onAuthorized()
        } else {
            isError = true
            val newLock = viewModel.getGateLockoutSeconds("gate_passcode")
            lockoutSecondsRemaining = newLock
            errorMessage = if (newLock > 0L) {
                "Kodi si sahihi mara nyingi. Kwa usalama, subiri sekunde $newLock kabla ya kujaribu tena."
            } else {
                "Kodi uliyoingiza si sahihi. Wasiliana na Admin au CR kupata kodi ya muhula huu."
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Ulinzi wa Maudhui",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onDismissOrBack,
                        modifier = Modifier.testTag("gate_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Rudi Nyuma"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SurfaceLight)
            )
        },
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(BackgroundLight)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            // Glowing Lock / Shield Hero Icon
            Box(
                modifier = Modifier
                    .size(90.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(IndigoPrimary, AmberGold)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .background(SurfaceLight),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.VpnKey,
                        contentDescription = null,
                        tint = IndigoPrimary,
                        modifier = Modifier.size(40.dp)
                    )
                }
            }

            // Titles
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = TextPrimaryDark,
                        textAlign = TextAlign.Center
                    )
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = TextSecondaryDark,
                        textAlign = TextAlign.Center
                    )
                )
            }

            // Target Resource Card
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                shape = RoundedCornerShape(16.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(IndigoContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (targetIdentifier == "DISCUSSIONS") Icons.Default.Forum else Icons.Default.FolderSpecial,
                            contentDescription = null,
                            tint = IndigoPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = targetName,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "Hali: Imehifadhiwa kwa Kodi ya Usalama (Protected)",
                            style = MaterialTheme.typography.labelSmall.copy(color = AmberGold, fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            }

            // Input PIN / Code Box
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                shape = RoundedCornerShape(16.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = "Weka Kodi ya Idhini (Authorization Passcode)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )

                    OutlinedTextField(
                        value = enteredCode,
                        onValueChange = {
                            enteredCode = it.uppercase()
                            isError = false
                        },
                        label = { Text("Kodi ya Usalama (Passcode)") },
                        placeholder = { Text("Weka kodi ya muhula ($targetIdentifier)") },
                        singleLine = true,
                        isError = isError,
                        visualTransformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Characters,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                focusManager.clearFocus()
                                validateCode()
                            }
                        ),
                        leadingIcon = {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = IndigoPrimary)
                        },
                        trailingIcon = {
                            IconButton(onClick = { isPasswordVisible = !isPasswordVisible }) {
                                Icon(
                                    imageVector = if (isPasswordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (isPasswordVisible) "Ficha kodi" else "Onyesha kodi",
                                    tint = TextSecondaryDark
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("security_code_input")
                    )

                    AnimatedVisibility(visible = isError) {
                        Surface(
                            color = RoseContainer,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = RoseAccent, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = errorMessage,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = RoseAccent,
                                        fontWeight = FontWeight.Medium
                                    )
                                )
                            }
                        }
                    }

                    // Submit Unlock Button
                    Button(
                        onClick = {
                            focusManager.clearFocus()
                            validateCode()
                        },
                        enabled = lockoutSecondsRemaining == 0L,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("validate_security_code_button")
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (lockoutSecondsRemaining > 0L) "Subiri sekunde $lockoutSecondsRemaining..." else "Thibitisha na Ufungue",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }

            // Quick Request Code & Help Card
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceVariantLight),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.HelpOutline,
                            contentDescription = null,
                            tint = IndigoPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Huna kodi ya muhula au mjadala?",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }

                    Text(
                        text = "Kodi ya darasa inatolewa na Admin Mkuu au Mwakilishi wa Darasa (CR) wakati wa kufungua semester mpya.",
                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                    )

                    OutlinedButton(
                        onClick = { showRequestCodeDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = IndigoPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("request_code_button")
                    ) {
                        Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Omba Kodi kwa Admin (Request Passcode)")
                    }
                }
            }

            // Admin / CR Privileged Bypass Section
            if (isAdmin || isCR) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = AmberContainer.copy(alpha = 0.4f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = AmberGold)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Mamlaka ya Admin: Bypass Imewezeshwa",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = AmberGold
                                )
                            )
                        }
                        Text(
                            text = "Kama kiongozi au Admin, unaweza kufungua maudhui haya moja kwa moja bila kuhitaji kuweka kodi.",
                            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                        )
                        Button(
                            onClick = {
                                val unlocked = if (targetIdentifier == "DISCUSSIONS") {
                                    viewModel.unlockDiscussionAsStaff()
                                } else {
                                    viewModel.unlockSemesterAsStaff(targetIdentifier)
                                }
                                if (unlocked) onAuthorized()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AmberGold),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_bypass_button")
                        ) {
                            Icon(Icons.Default.LockOpen, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Fungua kama Admin (Direct Access)")
                        }
                    }
                }
            }
        }
    }

    // "Omba Kodi kwa Admin" Confirmation Dialog
    if (showRequestCodeDialog) {
        AlertDialog(
            onDismissRequest = {
                showRequestCodeDialog = false
                requestSentSuccess = false
            },
            icon = {
                Icon(
                    imageVector = Icons.Default.MarkEmailRead,
                    contentDescription = null,
                    tint = IndigoPrimary,
                    modifier = Modifier.size(36.dp)
                )
            },
            title = {
                Text(
                    text = "Omba Kodi ya Darasa",
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (requestSentSuccess) {
                        Text(
                            text = "Ombi lako la kufungua '$targetName' limetumwa kwa Admin Mkuu na CR. Kodi itatumwa kupitia matangazo au ujumbe rasmi kutoka kwa uongozi.",
                            style = MaterialTheme.typography.bodyMedium.copy(color = EmeraldAccent)
                        )
                    } else {
                        Text(
                            text = "Unataka kutuma ombi rasmi la kupatiwa kodi ya idhini kwa ajili ya kufungua '$targetName'?",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "Mwanafunzi: ${currentUser?.name ?: "N/A"} (${currentUser?.regNumber ?: "N/A"})",
                            style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark)
                        )
                    }
                }
            },
            confirmButton = {
                if (!requestSentSuccess) {
                    Button(
                        onClick = {
                            viewModel.showNotification("Ombi la kodi ya $targetName limetumwa kwa Admin kikamilifu!", false)
                            requestSentSuccess = true
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                        modifier = Modifier.testTag("confirm_request_code_button")
                    ) {
                        Text("Tuma Ombi Sasa")
                    }
                } else {
                    Button(
                        onClick = {
                            showRequestCodeDialog = false
                            requestSentSuccess = false
                        }
                    ) {
                        Text("Sawa")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showRequestCodeDialog = false
                    requestSentSuccess = false
                }) {
                    Text("Funga")
                }
            }
        )
    }
}
