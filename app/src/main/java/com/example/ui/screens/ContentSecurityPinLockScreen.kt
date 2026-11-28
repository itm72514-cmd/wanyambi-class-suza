package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.UserRole
import com.example.ui.ClassroomViewModel
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Protective PIN or Passcode Lock Screen:
 * Authenticates users before granting access to private course content,
 * faculty-only documents (marking schemes, grade sheets), or private class discussions.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContentSecurityPinLockScreen(
    resourceTitle: String,
    resourceDescription: String,
    resourceIcon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Default.Lock,
    viewModel: ClassroomViewModel,
    onAuthorized: () -> Unit,
    onDismissOrBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentUser by viewModel.currentUser.collectAsState()
    val coroutineScope = rememberCoroutineScope()

    var enteredPin by remember { mutableStateOf("") }
    var isPasscodeMode by remember { mutableStateOf(false) } // False = 4-digit PIN, True = alphanumeric passcode
    var alphanumericInput by remember { mutableStateOf("") }
    var isPinVisible by remember { mutableStateOf(false) }

    var errorMessage by remember { mutableStateOf<String?>(null) }
    var failedAttempts by remember { mutableIntStateOf(0) }
    var lockoutSecondsRemaining by remember {
        mutableIntStateOf(viewModel.getGateLockoutSeconds("private_pin").toInt())
    }
    var showHelpDialog by remember { mutableStateOf(false) }

    // Lockout countdown timer
    LaunchedEffect(lockoutSecondsRemaining) {
        if (lockoutSecondsRemaining > 0) {
            delay(1000L)
            lockoutSecondsRemaining -= 1
        }
    }

    BackHandler {
        onDismissOrBack()
    }

    fun submitPin(pinToVerify: String) {
        val currentLock = viewModel.getGateLockoutSeconds("private_pin").toInt()
        if (currentLock > 0 || lockoutSecondsRemaining > 0) {
            lockoutSecondsRemaining = maxOf(currentLock, lockoutSecondsRemaining)
            errorMessage = "PIN imefungiwa kwa usalama. Subiri sekunde $lockoutSecondsRemaining kabla ya kujaribu tena."
            return
        }

        val trimmed = pinToVerify.trim()
        val isMatch = viewModel.validatePrivateContentPin(trimmed)

        if (isMatch) {
            errorMessage = null
            failedAttempts = 0
            lockoutSecondsRemaining = 0
            onAuthorized()
        } else {
            failedAttempts += 1
            enteredPin = ""
            alphanumericInput = ""

            val persistentLock = viewModel.getGateLockoutSeconds("private_pin").toInt()
            if (persistentLock > 0) {
                lockoutSecondsRemaining = persistentLock
                errorMessage = "PIN si sahihi mara nyingi! Subiri sekunde $persistentLock kabla ya kujaribu tena."
            } else if (failedAttempts >= 3) {
                lockoutSecondsRemaining = 30
                errorMessage = "PIN si sahihi mara 3! Subiri sekunde 30 kabla ya kujaribu tena."
            } else {
                val attemptsLeft = 3 - failedAttempts
                errorMessage = "PIN si sahihi! Majaribio $attemptsLeft yamebaki."
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Ulinzi wa Maudhui ya Ndani",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onDismissOrBack,
                        modifier = Modifier.testTag("pin_lock_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Rudi Nyuma"
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showHelpDialog = true },
                        modifier = Modifier.testTag("pin_lock_help_button")
                    ) {
                        Icon(Icons.Default.HelpOutline, contentDescription = "Msaada wa PIN", tint = IndigoPrimary)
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
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hero Shield & Lock Icon
            Box(
                modifier = Modifier
                    .size(80.dp)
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
                        .size(68.dp)
                        .clip(CircleShape)
                        .background(SurfaceLight),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = resourceIcon,
                        contentDescription = null,
                        tint = IndigoPrimary,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }

            // Title & Resource Card
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Weka PIN ya Ulinzi",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        color = TextPrimaryDark
                    )
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Maudhui haya yamefungwa ili kulinda faragha ya darasa na taarifa za ndani.",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = TextSecondaryDark,
                        textAlign = TextAlign.Center
                    )
                )
            }

            // Target Protected Resource Pill Card
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = IndigoContainer.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(IndigoPrimary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = resourceTitle,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = IndigoPrimary
                            )
                        )
                        Text(
                            text = resourceDescription,
                            style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark),
                            maxLines = 2
                        )
                    }
                }
            }

            // Error & Lockout Notification
            AnimatedVisibility(visible = errorMessage != null) {
                Surface(
                    color = RoseContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = RoseAccent, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = errorMessage ?: "",
                            style = MaterialTheme.typography.bodySmall.copy(color = RoseAccent, fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            }

            // Mode Selector: 4-Digit PIN vs Alphanumeric Passcode
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                FilterChip(
                    selected = !isPasscodeMode,
                    onClick = {
                        isPasscodeMode = false
                        errorMessage = null
                    },
                    label = { Text("PIN ya Nambari (4 Digits)") },
                    leadingIcon = { Icon(Icons.Default.Pin, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("pin_mode_tab")
                )
                Spacer(modifier = Modifier.width(8.dp))
                FilterChip(
                    selected = isPasscodeMode,
                    onClick = {
                        isPasscodeMode = true
                        errorMessage = null
                    },
                    label = { Text("Passcode ya Maneno") },
                    leadingIcon = { Icon(Icons.Default.Password, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("passcode_mode_tab")
                )
            }

            if (!isPasscodeMode) {
                // --- 4-Digit PIN Input with Visual Dots ---
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // PIN Dots Row
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 8.dp)
                    ) {
                        for (i in 0 until 4) {
                            val isFilled = i < enteredPin.length
                            val digitChar = if (isFilled) enteredPin[i] else null

                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isFilled) IndigoPrimary else Color.Transparent
                                    )
                                    .border(
                                        2.dp,
                                        if (isFilled) IndigoPrimary else TextMutedDark,
                                        CircleShape
                                    )
                                    .testTag("pin_dot_$i"),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isFilled && isPinVisible && digitChar != null) {
                                    Text(
                                        text = digitChar.toString(),
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        // Toggle visibility button
                        IconButton(
                            onClick = { isPinVisible = !isPinVisible },
                            modifier = Modifier
                                .size(32.dp)
                                .testTag("toggle_pin_visibility")
                        ) {
                            Icon(
                                imageVector = if (isPinVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Onyesha au Ficha PIN",
                                tint = TextSecondaryDark,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    // Keypad Numpad Grid (1 to 9, Biometric/Clear, 0, Backspace)
                    KeypadNumpad(
                        enabled = lockoutSecondsRemaining == 0,
                        onDigitClick = { digit ->
                            if (enteredPin.length < 4) {
                                enteredPin += digit
                                errorMessage = null
                                if (enteredPin.length == 4) {
                                    submitPin(enteredPin)
                                }
                            }
                        },
                        onBackspaceClick = {
                            if (enteredPin.isNotEmpty()) {
                                enteredPin = enteredPin.dropLast(1)
                                errorMessage = null
                            }
                        },
                        onBiometricOrClearClick = {
                            enteredPin = ""
                            errorMessage = null
                        }
                    )
                }
            } else {
                // --- Alphanumeric Passcode Input Field ---
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = alphanumericInput,
                        onValueChange = {
                            alphanumericInput = it
                            errorMessage = null
                        },
                        label = { Text("Weka Kodi au Passcode ya Ulinzi") },
                        placeholder = { Text("Weka nenosiri au PIN ya maudhui") },
                        singleLine = true,
                        trailingIcon = {
                            if (alphanumericInput.isNotEmpty()) {
                                IconButton(onClick = { alphanumericInput = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Futa")
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("alphanumeric_passcode_input")
                    )

                    Button(
                        onClick = { submitPin(alphanumericInput) },
                        enabled = alphanumericInput.isNotBlank() && lockoutSecondsRemaining == 0,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("submit_passcode_button")
                    ) {
                        Icon(Icons.Default.LockOpen, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Thibitisha na Fungua", fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Quick bypass indicator if Super Admin / Admin is logged in
            if (currentUser?.role?.isAdmin == true) {
                Surface(
                    color = AmberContainer.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            viewModel.unlockPrivateContentAsAdmin()
                            onAuthorized()
                        }
                        .testTag("admin_bypass_button")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = AmberGold)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Bypass ya Admin Mkuu",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = AmberGold)
                            )
                            Text(
                                text = "Umeingia kama Msimamizi. Bonyeza hapa kufungua moja kwa moja.",
                                style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark)
                            )
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = AmberGold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }

    if (showHelpDialog) {
        AlertDialog(
            onDismissRequest = { showHelpDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Security, contentDescription = null, tint = IndigoPrimary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Msaada wa PIN ya Ulinzi")
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Kifungio hiki cha PIN kinalinda maudhui ya ndani ya masomo (marking schemes, grade sheets) na vyumba vya majadiliano ya siri ya darasa.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "• Ikiwa umesahau PIN au huna idhini, wasiliana na Msimamizi Mkuu au Class Representative (CR).",
                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                    )
                }
            },
            confirmButton = {
                Button(onClick = { showHelpDialog = false }) {
                    Text("Nimeelewa")
                }
            }
        )
    }
}

@Composable
private fun KeypadNumpad(
    enabled: Boolean,
    onDigitClick: (String) -> Unit,
    onBackspaceClick: () -> Unit,
    onBiometricOrClearClick: () -> Unit
) {
    val digits = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf("CLR", "0", "DEL")
    )

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth()
    ) {
        digits.forEach { row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                row.forEach { key ->
                    when (key) {
                        "CLR" -> {
                            // Clear All PIN Input Key
                            Surface(
                                shape = CircleShape,
                                color = SurfaceLight,
                                border = androidx.compose.foundation.BorderStroke(1.dp, IndigoPrimary.copy(alpha = 0.3f)),
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = enabled) { onBiometricOrClearClick() }
                                    .testTag("numpad_key_clear"),
                                shadowElevation = 1.dp
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Clear,
                                        contentDescription = "Futa zote",
                                        tint = IndigoPrimary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                        }
                        "DEL" -> {
                            // Backspace Key
                            Surface(
                                shape = CircleShape,
                                color = SurfaceLight,
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = enabled) { onBackspaceClick() }
                                    .testTag("numpad_key_backspace"),
                                shadowElevation = 1.dp
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Backspace,
                                        contentDescription = "Futa tarakimu",
                                        tint = TextSecondaryDark,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                        else -> {
                            // Digit Key 0-9
                            Surface(
                                shape = CircleShape,
                                color = SurfaceLight,
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = enabled) { onDigitClick(key) }
                                    .testTag("numpad_key_$key"),
                                shadowElevation = 2.dp
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = key,
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimaryDark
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
