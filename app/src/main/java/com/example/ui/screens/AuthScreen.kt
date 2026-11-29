package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AuthResultType
import com.example.data.security.BiometricAuthHelper
import com.example.data.local.SecureStorageManager
import com.example.ui.ClassroomViewModel
import com.example.ui.theme.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthScreen(
    viewModel: ClassroomViewModel,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Ingia, 1 = Jisajili

    // Login State
    var loginEmail by remember { mutableStateOf("") }
    var loginPassword by remember { mutableStateOf("") }
    var showLoginPassword by remember { mutableStateOf(false) }
    var enableBiometricOnLogin by remember { mutableStateOf(false) }

    // Registration State
    var regFullName by remember { mutableStateOf("") }
    var regNumber by remember { mutableStateOf("") }
    var regEmail by remember { mutableStateOf("") }
    var regPassword by remember { mutableStateOf("") }
    var regConfirmPassword by remember { mutableStateOf("") }
    var showRegPassword by remember { mutableStateOf(false) }
    var regYear by remember { mutableIntStateOf(1) }
    var selectedAvatarId by remember { mutableStateOf("avatar_cow") }
    var dataPrivacyConsentGiven by remember { mutableStateOf(false) }

    // UI Feedback State
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }
    var showResendVerification by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var showForgotPasswordDialog by remember { mutableStateOf(false) }
    var forgotPasswordEmail by remember { mutableStateOf("") }
    var forgotPasswordFeedback by remember { mutableStateOf<String?>(null) }

    val deviceId by viewModel.deviceDeviceId.collectAsState()
    val focusManager = LocalFocusManager.current
    val scrollState = rememberScrollState()

    val loginFieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = TextPrimaryDark,
        unfocusedTextColor = TextPrimaryDark,
        focusedContainerColor = Color(0xFFF8FAFC),
        unfocusedContainerColor = Color(0xFFF8FAFC),
        focusedBorderColor = IndigoPrimary,
        unfocusedBorderColor = Color(0xFF94A3B8),
        focusedLabelColor = IndigoPrimary,
        unfocusedLabelColor = TextSecondaryDark,
        focusedPlaceholderColor = Color(0xFF64748B),
        unfocusedPlaceholderColor = Color(0xFF64748B),
        focusedTrailingIconColor = IndigoPrimary,
        unfocusedTrailingIconColor = TextSecondaryDark,
        cursorColor = IndigoPrimary
    )

    val registerFieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = TextPrimaryDark,
        unfocusedTextColor = TextPrimaryDark,
        focusedContainerColor = Color(0xFFF8FAFC),
        unfocusedContainerColor = Color(0xFFF8FAFC),
        focusedBorderColor = EmeraldAccent,
        unfocusedBorderColor = Color(0xFF94A3B8),
        focusedLabelColor = EmeraldAccent,
        unfocusedLabelColor = TextSecondaryDark,
        focusedPlaceholderColor = Color(0xFF64748B),
        unfocusedPlaceholderColor = Color(0xFF64748B),
        focusedTrailingIconColor = EmeraldAccent,
        unfocusedTrailingIconColor = TextSecondaryDark,
        cursorColor = EmeraldAccent
    )

    // Avatar Presets for Animal Health and Production
    val animalAvatars = listOf(
        Pair("avatar_cow", "Ng'ombe (Bovine)"),
        Pair("avatar_goat", "Mbuzi (Caprine)"),
        Pair("avatar_sheep", "Kondoo (Ovine)"),
        Pair("avatar_poultry", "Kuku (Avian)"),
        Pair("avatar_vet", "Daktari (Veterinary)"),
        Pair("avatar_horse", "Farasi (Equine)"),
        Pair("avatar_dog", "Mbwa (Canine)"),
        Pair("avatar_rabbit", "Sungura (Cuniculture)")
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        AcademicNavyDark,
                        AcademicNavy,
                        AcademicNavyLight
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            // App Brand Logo & Program Identity
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(EmeraldAccent, IndigoPrimary)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Pets,
                    contentDescription = "Nembo ya Wanyambi Class",
                    tint = Color.White,
                    modifier = Modifier.size(42.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Wanyambi Class",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    letterSpacing = 0.5.sp
                )
            )

            Text(
                text = "Afya na Uzalishaji wa Wanyama (Animal Health & Production)\nState University of Zanzibar (SUZA)",
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = Color(0xFFCBD5E1),
                    textAlign = TextAlign.Center,
                    lineHeight = 20.sp
                ),
                modifier = Modifier.padding(top = 4.dp, bottom = 14.dp)
            )

            // Hardware Device Binding Security Badge
            Surface(
                color = Color(0x33000000),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, Color(0x33FFFFFF)),
                modifier = Modifier.padding(bottom = 16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = "Ulinzi wa Kifaa",
                        tint = EmeraldLight,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Kifaa Kilicholindwa (Single Device Binding): ${deviceId.take(13)}...",
                        color = Color(0xFFE2E8F0),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Tab Selector: Ingia / Jisajili
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = Color(0x22FFFFFF),
                contentColor = Color.White,
                indicator = {},
                divider = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .padding(bottom = 16.dp)
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = {
                        selectedTab = 0
                        errorMessage = null
                        infoMessage = null
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selectedTab == 0) IndigoPrimary else Color.Transparent)
                        .padding(vertical = 10.dp)
                        .testTag("tab_login")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Ingia", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }

                Tab(
                    selected = selectedTab == 1,
                    onClick = {
                        selectedTab = 1
                        errorMessage = null
                        infoMessage = null
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selectedTab == 1) EmeraldAccent else Color.Transparent)
                        .padding(vertical = 10.dp)
                        .testTag("tab_register")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Jisajili", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
            }

            // Status / Error / Info Messages
            errorMessage?.let { err ->
                Surface(
                    color = RoseContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = RoseAccent, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = err,
                                color = RoseAccent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (showResendVerification && selectedTab == 0) {
                            TextButton(
                                onClick = {
                                    if (!isLoading) {
                                        isLoading = true
                                        viewModel.resendVerificationEmail(loginEmail.trim(), loginPassword.trim()) { ok, msg ->
                                            isLoading = false
                                            if (ok) {
                                                errorMessage = null
                                                showResendVerification = false
                                                infoMessage = msg
                                            } else {
                                                errorMessage = msg
                                            }
                                        }
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Icon(Icons.Default.MarkEmailRead, contentDescription = null, tint = IndigoPrimary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Tuma Tena Kiungo Kwenye Email (Resend)",
                                    color = IndigoPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            infoMessage?.let { info ->
                Surface(
                    color = EmeraldContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.CheckCircleOutline, contentDescription = null, tint = EmeraldAccent, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = info,
                            color = EmeraldAccent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // =========================================================================
            // TAB 0: LOGIN SCREEN (EMAIL & PASSWORD)
            // =========================================================================
            if (selectedTab == 0) {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                    elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = "Kuingia Kwenye Akaunti",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = TextPrimaryDark
                            )
                        )
                        Text(
                            text = "Tumia barua pepe na nenosiri lako kuingia kwenye darasa la Wanyambi Class.",
                            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                        )

                        // Email Field
                        OutlinedTextField(
                            value = loginEmail,
                            onValueChange = {
                                loginEmail = it
                                errorMessage = null
                            },
                            label = { Text("Barua Pepe (Email)") },
                            placeholder = { Text("k.m. mwanafunzi@wanyambiclass.ac.tz") },
                            leadingIcon = {
                                Icon(Icons.Default.Email, contentDescription = null, tint = IndigoPrimary)
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Next
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) }
                            ),
                            colors = loginFieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("login_email_input")
                        )

                        // Password Field
                        OutlinedTextField(
                            value = loginPassword,
                            onValueChange = {
                                loginPassword = it
                                errorMessage = null
                            },
                            label = { Text("Nenosiri (Password)") },
                            leadingIcon = {
                                Icon(Icons.Default.Lock, contentDescription = null, tint = IndigoPrimary)
                            },
                            trailingIcon = {
                                IconButton(onClick = { showLoginPassword = !showLoginPassword }) {
                                    Icon(
                                        imageVector = if (showLoginPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (showLoginPassword) "Ficha Nenosiri" else "Onyesha Nenosiri"
                                    )
                                }
                            },
                            singleLine = true,
                            visualTransformation = if (showLoginPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    focusManager.clearFocus()
                                    if (loginEmail.isNotBlank() && loginPassword.isNotBlank() && !isLoading) {
                                        isLoading = true
                                        errorMessage = null
                                        infoMessage = null
                                        showResendVerification = false
                                        viewModel.loginWithFirebase(
                                            email = loginEmail.trim(),
                                            passwordInput = loginPassword.trim(),
                                            rememberBiometric = enableBiometricOnLogin
                                        ) { result, msg ->
                                            isLoading = false
                                            when (result) {
                                                AuthResultType.SUCCESS -> errorMessage = null
                                                AuthResultType.ACCOUNT_PENDING -> infoMessage = msg
                                                AuthResultType.EMAIL_NOT_VERIFIED -> {
                                                    showResendVerification = true
                                                    errorMessage = msg
                                                }
                                                AuthResultType.DEVICE_NOT_ALLOWED,
                                                AuthResultType.ACCOUNT_BLOCKED,
                                                AuthResultType.FAILED -> errorMessage = msg
                                                else -> errorMessage = "Barua pepe au nenosiri si sahihi."
                                            }
                                        }
                                    }
                                }
                            ),
                            colors = loginFieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("login_password_input")
                        )

                        // Forgot Password Link
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Text(
                                text = "Umesahau Nenosiri?",
                                color = IndigoPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clickable {
                                        forgotPasswordEmail = loginEmail.trim()
                                        forgotPasswordFeedback = null
                                        showForgotPasswordDialog = true
                                    }
                                    .testTag("forgot_password_link")
                            )
                        }

                        val context = androidx.compose.ui.platform.LocalContext.current
                        val lifecycleOwner = LocalLifecycleOwner.current
                        val secureStorage = remember { SecureStorageManager.getInstance(context) }
                        var biometricCapability by remember {
                            mutableStateOf(BiometricAuthHelper.checkCapability(context))
                        }
                        DisposableEffect(lifecycleOwner, context) {
                            val observer = LifecycleEventObserver { _, event ->
                                if (event == Lifecycle.Event.ON_RESUME) {
                                    biometricCapability = BiometricAuthHelper.checkCapability(context)
                                }
                            }
                            lifecycleOwner.lifecycle.addObserver(observer)
                            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                        }
                        val hasBiometricHardware = biometricCapability.isAvailable
                        val isBiometricEnrolled = remember(selectedTab, errorMessage, infoMessage, biometricCapability) {
                            secureStorage.isBiometricEnrolled()
                        }
                        val enrolledEmail = remember(selectedTab, errorMessage, infoMessage, biometricCapability) {
                            secureStorage.getBiometricEnrolledEmail()
                        }

                        if (hasBiometricHardware) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { enableBiometricOnLogin = !enableBiometricOnLogin }
                            ) {
                                Checkbox(
                                    checked = enableBiometricOnLogin || isBiometricEnrolled,
                                    onCheckedChange = { enableBiometricOnLogin = it },
                                    colors = CheckboxDefaults.colors(checkedColor = IndigoPrimary),
                                    modifier = Modifier.testTag("remember_biometric_checkbox")
                                )
                                Text(
                                    text = if (isBiometricEnrolled) {
                                        "Alama ya kidole imewashwa kwa ($enrolledEmail)"
                                    } else {
                                        "Hifadhi Alama ya Kidole (Fingerprint) kwa kuingia haraka"
                                    },
                                    fontSize = 12.sp,
                                    color = TextPrimaryDark,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        // Login Submit Button
                        Button(
                            onClick = {
                                val email = loginEmail.trim()
                                val pass = loginPassword.trim()

                                if (email.isBlank() || pass.isBlank()) {
                                    errorMessage = "Barua pepe au nenosiri si sahihi."
                                    return@Button
                                }

                                isLoading = true
                                errorMessage = null
                                infoMessage = null
                                showResendVerification = false

                                viewModel.loginWithFirebase(
                                    email = email,
                                    passwordInput = pass,
                                    rememberBiometric = enableBiometricOnLogin
                                ) { result, msg ->
                                    isLoading = false
                                    when (result) {
                                        AuthResultType.SUCCESS -> {
                                            errorMessage = null
                                        }
                                        AuthResultType.ACCOUNT_PENDING -> {
                                            infoMessage = msg
                                        }
                                        AuthResultType.EMAIL_NOT_VERIFIED -> {
                                            showResendVerification = true
                                            errorMessage = msg
                                        }
                                        AuthResultType.DEVICE_NOT_ALLOWED,
                                        AuthResultType.ACCOUNT_BLOCKED,
                                        AuthResultType.FAILED -> {
                                            errorMessage = msg
                                        }
                                        else -> {
                                            errorMessage = "Barua pepe au nenosiri si sahihi."
                                        }
                                    }
                                }
                            },
                            enabled = !isLoading,
                            colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("login_submit_btn")
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp))
                            } else {
                                Icon(Icons.Default.Login, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Ingia Darasani", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            }
                        }

                        // Always show Fingerprint Login / Setup Section
                        Spacer(modifier = Modifier.height(2.dp))
                        OutlinedButton(
                            onClick = {
                                if (!hasBiometricHardware) {
                                    if (biometricCapability.needsDeviceEnrollment) {
                                        if (!BiometricAuthHelper.openDeviceBiometricSettings(context)) {
                                            errorMessage = biometricCapability.statusMessage
                                        }
                                    } else {
                                        errorMessage = biometricCapability.statusMessage
                                    }
                                    return@OutlinedButton
                                }
                                val enrolled = secureStorage.isBiometricEnrolled()
                                val typedEmail = loginEmail.trim()
                                val typedPass = loginPassword.trim()
                                if (!enrolled && (typedEmail.isBlank() || typedPass.isBlank())) {
                                    enableBiometricOnLogin = true
                                    errorMessage = "Ili kuwasha Fingerprint mara ya kwanza, weka Barua Pepe na Nenosiri hapo juu kisha gusa 'Ingia kwa Alama ya Kidole' au 'Ingia Darasani'."
                                    return@OutlinedButton
                                }

                                BiometricAuthHelper.authenticate(
                                    context = context,
                                    title = "Kuingia kwa Alama ya Kidole",
                                    subtitle = if (enrolled) "Wanyambi Class • $enrolledEmail" else "Wanyambi Class - Unganisha Fingerprint",
                                    description = "Thibitisha alama ya kidole kuingia kwenye darasa",
                                    onSuccess = {
                                        isLoading = true
                                        errorMessage = null
                                        infoMessage = null
                                        if (enrolled) {
                                            viewModel.loginWithBiometric { res, msg ->
                                                isLoading = false
                                                when (res) {
                                                    AuthResultType.SUCCESS -> errorMessage = null
                                                    AuthResultType.ACCOUNT_PENDING -> infoMessage = msg
                                                    AuthResultType.EMAIL_NOT_VERIFIED -> {
                                                        showResendVerification = true
                                                        errorMessage = msg
                                                    }
                                                    else -> errorMessage = msg
                                                }
                                            }
                                        } else {
                                            viewModel.loginWithFirebase(
                                                email = typedEmail,
                                                passwordInput = typedPass,
                                                rememberBiometric = true
                                            ) { res, msg ->
                                                isLoading = false
                                                if (res == AuthResultType.SUCCESS) {
                                                    errorMessage = null
                                                } else {
                                                    errorMessage = msg
                                                }
                                            }
                                        }
                                    },
                                    onError = { err ->
                                        errorMessage = err
                                    }
                                )
                            },
                            enabled = !isLoading,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = IndigoPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("biometric_login_btn")
                        ) {
                            Icon(Icons.Default.Fingerprint, contentDescription = null, tint = IndigoPrimary, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = when {
                                    isBiometricEnrolled && hasBiometricHardware ->
                                        "Ingia kwa Fingerprint ($enrolledEmail)"
                                    hasBiometricHardware ->
                                        "Ingia kwa Alama ya Kidole (Fingerprint)"
                                    biometricCapability.needsDeviceEnrollment ->
                                        "Weka Alama ya Kidole Kwenye Simu (Settings)"
                                    else ->
                                        "Alama ya Kidole (Fingerprint)"
                                },
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }

                        if (!hasBiometricHardware) {
                            Text(
                                text = biometricCapability.statusMessage,
                                fontSize = 11.sp,
                                color = TextSecondaryDark,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            // =========================================================================
            // TAB 1: REGISTRATION SCREEN (STUDENTS WITH DATA PRIVACY CONSENT)
            // =========================================================================
            if (selectedTab == 1) {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                    elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Usajili wa Mwanafunzi Mpya",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = TextPrimaryDark
                            )
                        )
                        Text(
                            text = "Akaunti zote mpya zinatakiwa kuwa na angalau herufi 8 kwenye nenosiri na zitathibitishwa na Admin kabla ya kuingia.",
                            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                        )

                        // Full Name
                        OutlinedTextField(
                            value = regFullName,
                            onValueChange = { regFullName = it; errorMessage = null },
                            label = { Text("Jina Kamili la Mwanafunzi") },
                            placeholder = { Text("k.m. Juma Ali Hassan") },
                            leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = EmeraldAccent) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = ImeAction.Next
                            ),
                            colors = registerFieldColors,
                            modifier = Modifier.fillMaxWidth().testTag("reg_name_input")
                        )

                        // Registration Number
                        OutlinedTextField(
                            value = regNumber,
                            onValueChange = { regNumber = it; errorMessage = null },
                            label = { Text("Nambari ya Usajili (Reg Number)") },
                            placeholder = { Text("k.m. AHP/22/012") },
                            leadingIcon = { Icon(Icons.Default.Badge, contentDescription = null, tint = EmeraldAccent) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Characters,
                                imeAction = ImeAction.Next
                            ),
                            colors = registerFieldColors,
                            modifier = Modifier.fillMaxWidth().testTag("reg_number_input")
                        )

                        // Email
                        OutlinedTextField(
                            value = regEmail,
                            onValueChange = { regEmail = it; errorMessage = null },
                            label = { Text("Barua Pepe (Email)") },
                            placeholder = { Text("k.m. juma@suza.ac.tz") },
                            leadingIcon = { Icon(Icons.Default.Email, contentDescription = null, tint = EmeraldAccent) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Next
                            ),
                            colors = registerFieldColors,
                            modifier = Modifier.fillMaxWidth().testTag("reg_email_input")
                        )

                        // Academic Year Selector (1, 2, 3)
                        Column {
                            Text(
                                text = "Mwaka wa Masomo:",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextPrimaryDark
                                )
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(1 to "Mwaka 1", 2 to "Mwaka 2", 3 to "Mwaka 3").forEach { (yr, label) ->
                                    val isSelected = regYear == yr
                                    Surface(
                                        color = if (isSelected) EmeraldContainer else SurfaceVariantLight,
                                        shape = RoundedCornerShape(10.dp),
                                        border = if (isSelected) BorderStroke(1.5.dp, EmeraldAccent) else null,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { regYear = yr }
                                    ) {
                                        Text(
                                            text = label,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSelected) EmeraldAccent else TextPrimaryDark,
                                            fontSize = 12.sp,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(vertical = 10.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Password (>= 8 characters)
                        OutlinedTextField(
                            value = regPassword,
                            onValueChange = { regPassword = it; errorMessage = null },
                            label = { Text("Nenosiri (Angalau herufi 8)") },
                            leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = EmeraldAccent) },
                            trailingIcon = {
                                IconButton(onClick = { showRegPassword = !showRegPassword }) {
                                    Icon(
                                        imageVector = if (showRegPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (showRegPassword) "Ficha Nenosiri" else "Onyesha Nenosiri"
                                    )
                                }
                            },
                            singleLine = true,
                            visualTransformation = if (showRegPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Next
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) }
                            ),
                            supportingText = {
                                val len = regPassword.length
                                Text(
                                    text = if (len < 8) "Urefu wa sasa: $len / 8 (inahitajika >= 8)" else "Nenosiri lina urefu sahihi",
                                    color = if (len >= 8) EmeraldAccent else RoseAccent,
                                    fontSize = 11.sp
                                )
                            },
                            colors = registerFieldColors,
                            modifier = Modifier.fillMaxWidth().testTag("reg_password_input")
                        )

                        // Confirm Password
                        OutlinedTextField(
                            value = regConfirmPassword,
                            onValueChange = { regConfirmPassword = it; errorMessage = null },
                            label = { Text("Thibitisha Nenosiri") },
                            leadingIcon = { Icon(Icons.Default.LockReset, contentDescription = null, tint = EmeraldAccent) },
                            trailingIcon = {
                                IconButton(onClick = { showRegPassword = !showRegPassword }) {
                                    Icon(
                                        imageVector = if (showRegPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (showRegPassword) "Ficha Nenosiri" else "Onyesha Nenosiri"
                                    )
                                }
                            },
                            singleLine = true,
                            visualTransformation = if (showRegPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = { focusManager.clearFocus() }
                            ),
                            supportingText = {
                                if (regConfirmPassword.isNotEmpty()) {
                                    val matches = regPassword.trim() == regConfirmPassword.trim()
                                    Text(
                                        text = if (matches) "Manenosiri yanafanana" else "Manenosiri bado hayafanani",
                                        color = if (matches) EmeraldAccent else RoseAccent,
                                        fontSize = 11.sp
                                    )
                                }
                            },
                            colors = registerFieldColors,
                            modifier = Modifier.fillMaxWidth().testTag("reg_confirm_password_input")
                        )

                        // Avatar Selection
                        Text(
                            text = "Chagua Picha ya Mnyama / Avatar:",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = TextPrimaryDark
                            )
                        )

                        LazyVerticalGrid(
                            columns = GridCells.Fixed(4),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(130.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(animalAvatars.size) { idx ->
                                val (id, label) = animalAvatars[idx]
                                val isSelected = selectedAvatarId == id

                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSelected) EmeraldContainer else SurfaceVariantLight)
                                        .border(if (isSelected) 2.dp else 0.dp, EmeraldAccent, RoundedCornerShape(8.dp))
                                        .clickable { selectedAvatarId = id }
                                        .padding(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Pets,
                                        contentDescription = label,
                                        tint = if (isSelected) EmeraldAccent else TextSecondaryDark,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Text(
                                        text = label.split(" ").firstOrNull() ?: "",
                                        fontSize = 10.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) EmeraldAccent else TextPrimaryDark,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        // Data Privacy Consent Checkbox (MANDATORY)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { dataPrivacyConsentGiven = !dataPrivacyConsentGiven }
                                .padding(vertical = 4.dp)
                        ) {
                            Checkbox(
                                checked = dataPrivacyConsentGiven,
                                onCheckedChange = { dataPrivacyConsentGiven = it },
                                colors = CheckboxDefaults.colors(checkedColor = EmeraldAccent),
                                modifier = Modifier.testTag("privacy_consent_checkbox")
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Ninakubali masharti ya faragha, matumizi sahihi ya nyenzo za masomo, na ufungamanishaji wa kifaa changu na darasa la Wanyambi Class.",
                                fontSize = 11.sp,
                                color = TextPrimaryDark,
                                lineHeight = 16.sp
                            )
                        }

                        // Inline error message near the submit button so user doesn't miss it when scrolled down
                        errorMessage?.let { err ->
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
                                        text = err,
                                        color = RoseAccent,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        // Register Submit Button
                        Button(
                            onClick = {
                                val name = regFullName.trim()
                                val email = regEmail.trim()
                                val reg = regNumber.trim()
                                val pass = regPassword.trim()
                                val confirm = regConfirmPassword.trim()

                                if (name.isBlank() || email.isBlank() || reg.isBlank()) {
                                    errorMessage = "Tafadhali jaza taarifa zote zinazohitajika."
                                    return@Button
                                }

                                if (pass.length < 8) {
                                    errorMessage = "Nenosiri lazima liwe na angalau herufi 8."
                                    return@Button
                                }

                                if (pass != confirm) {
                                    errorMessage = "Manenosiri hayafanani. Tafadhali hakiki vizuri."
                                    return@Button
                                }

                                if (!dataPrivacyConsentGiven) {
                                    errorMessage = "Ni lazima ukubali ridhaa ya faragha na usalama wa darasa."
                                    return@Button
                                }

                                isLoading = true
                                errorMessage = null
                                infoMessage = null

                                viewModel.registerStudentSecure(
                                    name = name,
                                    email = email,
                                    regNumber = reg,
                                    personalPassword = pass,
                                    year = regYear,
                                    avatarId = selectedAvatarId,
                                    consentGiven = true
                                ) { result, msg ->
                                    isLoading = false
                                    if (result == AuthResultType.ACCOUNT_PENDING || result == AuthResultType.SUCCESS) {
                                        infoMessage = msg
                                        selectedTab = 0 // Return to login tab
                                        loginEmail = email
                                        loginPassword = ""
                                    } else {
                                        errorMessage = msg
                                    }
                                }
                            },
                            enabled = !isLoading,
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("register_submit_btn")
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp))
                            } else {
                                Icon(Icons.Default.PersonAdd, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Kamilisha Usajili wa Mwanafunzi", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    // Modal: Umesahau Nenosiri? (Password Reset Dialog)
    if (showForgotPasswordDialog) {
        AlertDialog(
            onDismissRequest = { showForgotPasswordDialog = false },
            icon = {
                Icon(Icons.Default.LockReset, contentDescription = null, tint = IndigoPrimary, modifier = Modifier.size(36.dp))
            },
            title = {
                Text(
                    text = "Kurejesha Nenosiri",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Weka barua pepe yako uliyojisajili nayo. Tutaangalia kwenye mfumo na kutuma maelekezo ya kurejesha nenosiri lako:",
                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                    )

                    OutlinedTextField(
                        value = forgotPasswordEmail,
                        onValueChange = { forgotPasswordEmail = it },
                        label = { Text("Barua Pepe") },
                        placeholder = { Text("mwanafunzi@wanyambiclass.ac.tz") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        colors = loginFieldColors,
                        modifier = Modifier.fillMaxWidth().testTag("forgot_pass_email_input")
                    )

                    forgotPasswordFeedback?.let { feedback ->
                        Surface(
                            color = IndigoContainer,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = feedback,
                                color = IndigoPrimary,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val email = forgotPasswordEmail.trim()
                        if (email.isNotBlank()) {
                            viewModel.sendPasswordReset(email) { msg ->
                                forgotPasswordFeedback = msg
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
                ) {
                    Text("Tuma Maelekezo")
                }
            },
            dismissButton = {
                TextButton(onClick = { showForgotPasswordDialog = false }) {
                    Text("Funga")
                }
            }
        )
    }
}
