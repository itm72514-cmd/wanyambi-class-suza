package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.MaterialType
import com.example.data.model.UserRole
import com.example.data.repository.MediaStorageManager
import com.example.data.repository.PickedFileInfo
import com.example.ui.ClassroomViewModel
import com.example.ui.theme.*

private enum class UploadSourceMode {
    DEVICE_FILE,
    INTERNET_URL,
    TEXT_NOTES
}

/**
 * Screen for uploading real study materials (Videos, Audio, Photos, PDF/DOCX Documents, and Text Notes)
 * from device storage to Firebase Storage + Cloud Firestore, or via verified Internet URLs.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudyMaterialUploadScreen(
    viewModel: ClassroomViewModel,
    initialSemesterId: String = "Y1S1",
    initialCourseId: String? = null,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val semesters by viewModel.semesters.collectAsState()
    val courses by viewModel.courses.collectAsState()
    val currentUser by viewModel.currentUser.collectAsState()
    val isUploading by viewModel.isUploading.collectAsState()
    val uploadProgress by viewModel.uploadProgress.collectAsState()

    val isAdmin = currentUser?.role?.isAdmin == true
    val isCR = currentUser?.role == UserRole.CR

    // Form States
    var selectedSemesterId by remember { mutableStateOf(initialSemesterId) }
    var selectedCourseId by remember {
        mutableStateOf(
            initialCourseId ?: courses.firstOrNull { it.semesterId == initialSemesterId }?.id ?: ""
        )
    }
    var selectedType by remember { mutableStateOf(MaterialType.DOCUMENT) }
    var sourceMode by remember { mutableStateOf(UploadSourceMode.DEVICE_FILE) }

    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var urlInput by remember { mutableStateOf("") }
    var notesBody by remember { mutableStateOf("") }
    var isFacultyOnly by remember { mutableStateOf(false) }
    var pickedFileInfo by remember { mutableStateOf<PickedFileInfo?>(null) }

    var errorMessage by remember { mutableStateOf<String?>(null) }

    var semesterDropdownExpanded by remember { mutableStateOf(false) }
    var courseDropdownExpanded by remember { mutableStateOf(false) }

    val availableCourses = remember(selectedSemesterId, courses) {
        courses.filter { it.semesterId == selectedSemesterId }
    }

    LaunchedEffect(selectedSemesterId, courses) {
        val courseInSem = courses.firstOrNull { it.semesterId == selectedSemesterId }
        if (availableCourses.none { it.id == selectedCourseId }) {
            selectedCourseId = courseInSem?.id ?: ""
        }
    }

    fun onUriSelected(uri: Uri?) {
        if (uri == null) return
        val info = MediaStorageManager.inspectUri(context, uri, selectedType)
        pickedFileInfo = info
        selectedType = info.detectedType
        if (title.isBlank()) {
            title = info.fileName.substringBeforeLast('.').replace('_', ' ').replace('-', ' ')
        }
        errorMessage = null
    }

    // Zero-permission Android system document & media pickers
    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        onUriSelected(uri)
    }

    val pickVisualMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        onUriSelected(uri)
    }

    fun launchPickerForCurrentType() {
        errorMessage = null
        when (selectedType) {
            MaterialType.PHOTO -> {
                pickVisualMediaLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            }
            MaterialType.VIDEO -> {
                pickVisualMediaLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                )
            }
            MaterialType.AUDIO -> {
                openDocumentLauncher.launch(arrayOf("audio/*"))
            }
            MaterialType.DOCUMENT, MaterialType.NOTES -> {
                openDocumentLauncher.launch(
                    arrayOf(
                        "application/pdf",
                        "application/msword",
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                        "application/vnd.ms-powerpoint",
                        "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                        "application/vnd.ms-excel",
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                        "text/plain",
                        "*/*"
                    )
                )
            }
        }
    }

    BackHandler(enabled = !isUploading) {
        onNavigateBack()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Pakia Nyenzo Halisi",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = TextPrimaryDark
                            )
                        )
                        Text(
                            text = "Wanyambi Cloud • Video, Sauti, Picha & Nyaraka",
                            style = MaterialTheme.typography.labelSmall.copy(color = IndigoPrimary)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = { if (!isUploading) onNavigateBack() },
                        enabled = !isUploading,
                        modifier = Modifier.testTag("upload_back_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Rudi Nyuma")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SurfaceLight)
            )
        }
    ) { innerPadding ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(SurfaceVariantLight)
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Compact Header Banner
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.linearGradient(listOf(IndigoPrimary, IndigoLight)))
                        .padding(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudUpload,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    isAdmin -> "Msimamizi / Co-Admin Upload"
                                    isCR -> "Class Representative (CR) Upload"
                                    else -> "Mchango wa Mwanafunzi"
                                },
                                style = MaterialTheme.typography.titleSmall.copy(
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            Text(
                                text = "Chagua faili moja kwa moja kutoka kwenye simu yako au weka kiungo halali cha mtandao ili wanafunzi wote wapate papo hapo.",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = Color.White.copy(alpha = 0.88f)
                                ),
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    }
                }
            }

            // Card 1: Semester & Course Selection
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "1. Chagua Muhula na Somo Husika",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = IndigoPrimary
                        )
                    )

                    val selectedSem = semesters.find { it.id == selectedSemesterId }
                    ExposedDropdownMenuBox(
                        expanded = semesterDropdownExpanded,
                        onExpandedChange = { if (!isUploading) semesterDropdownExpanded = it }
                    ) {
                        OutlinedTextField(
                            value = selectedSem?.let { "${it.id}: Mwaka ${it.yearNumber} - ${it.titleSwahili}" } ?: selectedSemesterId,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Muhula (Semester)") },
                            leadingIcon = { Icon(Icons.Default.School, contentDescription = null, tint = IndigoPrimary) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = semesterDropdownExpanded) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .testTag("upload_semester_dropdown")
                        )

                        ExposedDropdownMenu(
                            expanded = semesterDropdownExpanded,
                            onDismissRequest = { semesterDropdownExpanded = false }
                        ) {
                            semesters.forEach { sem ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(
                                                "${sem.id} • Mwaka ${sem.yearNumber} (${sem.titleSwahili})",
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                sem.description,
                                                style = MaterialTheme.typography.labelSmall.copy(color = TextMutedDark),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    },
                                    onClick = {
                                        selectedSemesterId = sem.id
                                        semesterDropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    val selectedCourse = courses.find { it.id == selectedCourseId }
                    ExposedDropdownMenuBox(
                        expanded = courseDropdownExpanded,
                        onExpandedChange = { if (!isUploading) courseDropdownExpanded = it }
                    ) {
                        OutlinedTextField(
                            value = selectedCourse?.let { "${it.code} - ${it.name}" } ?: "Chagua Somo...",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Somo (Course / Subject)") },
                            leadingIcon = { Icon(Icons.Default.MenuBook, contentDescription = null, tint = EmeraldAccent) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = courseDropdownExpanded) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .testTag("upload_course_dropdown")
                        )

                        ExposedDropdownMenu(
                            expanded = courseDropdownExpanded,
                            onDismissRequest = { courseDropdownExpanded = false }
                        ) {
                            if (availableCourses.isEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("Hakuna masomo katika muhula huu") },
                                    onClick = { courseDropdownExpanded = false }
                                )
                            } else {
                                availableCourses.forEach { course ->
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text("${course.code}: ${course.name}", fontWeight = FontWeight.SemiBold)
                                                Text(
                                                    "Mhadhiri: ${course.lecturer}",
                                                    style = MaterialTheme.typography.labelSmall.copy(color = TextMutedDark)
                                                )
                                            }
                                        },
                                        onClick = {
                                            selectedCourseId = course.id
                                            courseDropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Card 2: Material Type Selector (Document, Photo, Video, Audio, Notes)
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "2. Chagua Aina ya Nyenzo",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = IndigoPrimary
                        )
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MaterialTypeChip(
                            label = "Nyaraka / PDF",
                            icon = Icons.Default.PictureAsPdf,
                            accent = IndigoPrimary,
                            selected = selectedType == MaterialType.DOCUMENT,
                            onClick = {
                                selectedType = MaterialType.DOCUMENT
                                if (sourceMode == UploadSourceMode.TEXT_NOTES) sourceMode = UploadSourceMode.DEVICE_FILE
                            },
                            testTag = "type_chip_document"
                        )
                        MaterialTypeChip(
                            label = "Video",
                            icon = Icons.Default.Videocam,
                            accent = RoseAccent,
                            selected = selectedType == MaterialType.VIDEO,
                            onClick = {
                                selectedType = MaterialType.VIDEO
                                if (sourceMode == UploadSourceMode.TEXT_NOTES) sourceMode = UploadSourceMode.DEVICE_FILE
                            },
                            testTag = "type_chip_video"
                        )
                        MaterialTypeChip(
                            label = "Sauti / Audio",
                            icon = Icons.Default.GraphicEq,
                            accent = IndigoAccent,
                            selected = selectedType == MaterialType.AUDIO,
                            onClick = {
                                selectedType = MaterialType.AUDIO
                                if (sourceMode == UploadSourceMode.TEXT_NOTES) sourceMode = UploadSourceMode.DEVICE_FILE
                            },
                            testTag = "type_chip_audio"
                        )
                        MaterialTypeChip(
                            label = "Picha",
                            icon = Icons.Default.Image,
                            accent = AmberGold,
                            selected = selectedType == MaterialType.PHOTO,
                            onClick = {
                                selectedType = MaterialType.PHOTO
                                if (sourceMode == UploadSourceMode.TEXT_NOTES) sourceMode = UploadSourceMode.DEVICE_FILE
                            },
                            testTag = "type_chip_photo"
                        )
                        MaterialTypeChip(
                            label = "Nothi (Notes)",
                            icon = Icons.Default.EditNote,
                            accent = EmeraldAccent,
                            selected = selectedType == MaterialType.NOTES,
                            onClick = { selectedType = MaterialType.NOTES },
                            testTag = "type_chip_notes"
                        )
                    }
                }
            }

            // Card 3: Upload Source & Details
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "3. Chanzo cha Faili & Maelezo",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = IndigoPrimary
                        )
                    )

                    // Source Mode Selector
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = sourceMode == UploadSourceMode.DEVICE_FILE,
                            onClick = {
                                sourceMode = UploadSourceMode.DEVICE_FILE
                                errorMessage = null
                            },
                            label = { Text("Kutoka Simuni", fontSize = 12.sp) },
                            leadingIcon = { Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = sourceMode == UploadSourceMode.INTERNET_URL,
                            onClick = {
                                sourceMode = UploadSourceMode.INTERNET_URL
                                errorMessage = null
                            },
                            label = { Text("Kiungo (URL)", fontSize = 12.sp) },
                            leadingIcon = { Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.weight(1f)
                        )
                        if (selectedType == MaterialType.NOTES) {
                            FilterChip(
                                selected = sourceMode == UploadSourceMode.TEXT_NOTES,
                                onClick = {
                                    sourceMode = UploadSourceMode.TEXT_NOTES
                                    errorMessage = null
                                },
                                label = { Text("Andika", fontSize = 12.sp) },
                                leadingIcon = { Icon(Icons.Default.Notes, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    when (sourceMode) {
                        UploadSourceMode.DEVICE_FILE -> {
                            Surface(
                                color = IndigoContainer.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, IndigoPrimary.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                                    .clickable(enabled = !isUploading) { launchPickerForCurrentType() }
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (pickedFileInfo != null) Icons.Default.CheckCircle else Icons.Default.FolderOpen,
                                        contentDescription = null,
                                        tint = if (pickedFileInfo != null) EmeraldAccent else IndigoPrimary,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Text(
                                        text = pickedFileInfo?.fileName ?: when (selectedType) {
                                            MaterialType.VIDEO -> "Bonyeza kuchagua Video kutoka simuni (MP4, MKV...)"
                                            MaterialType.AUDIO -> "Bonyeza kuchagua Sauti kutoka simuni (MP3, M4A, WAV...)"
                                            MaterialType.PHOTO -> "Bonyeza kuchagua Picha kutoka kwenye Gallery"
                                            MaterialType.DOCUMENT, MaterialType.NOTES -> "Bonyeza kuchagua PDF, Word (DOCX), PPT au faili lolote"
                                        },
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = TextPrimaryDark
                                        )
                                    )
                                    if (pickedFileInfo != null) {
                                        val picked = pickedFileInfo!!
                                        val isLargeNonImage = !picked.mimeType.startsWith("image/", true) &&
                                            picked.sizeBytes > MediaStorageManager.MAX_FIRESTORE_CLOUD_BYTES
                                        Text(
                                            text = "Aina: ${picked.mimeType} • Ukubwa: ${picked.sizeMb} MB",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = if (isLargeNonImage) AmberGold else EmeraldAccent,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        )
                                        if (isLargeNonImage) {
                                            Surface(
                                                color = AmberContainer,
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(10.dp),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = "Faili hili ni kubwa (${picked.sizeMb} MB > 12 MB). Kama Firebase Storage haijawashwa kwenye project, weka video YouTube/Google Drive kisha bandika kiungo chake ili isikwame.",
                                                        style = MaterialTheme.typography.labelSmall.copy(color = TextPrimaryDark)
                                                    )
                                                    TextButton(
                                                        onClick = { sourceMode = UploadSourceMode.INTERNET_URL },
                                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                                    ) {
                                                        Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(14.dp))
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text("Tumia Kiungo (Drive / YouTube)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    Button(
                                        onClick = { launchPickerForCurrentType() },
                                        enabled = !isUploading,
                                        colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.testTag("pick_device_file_btn")
                                    ) {
                                        Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (pickedFileInfo == null) "Chagua Faili Kutoka Simuni" else "Badilisha Faili")
                                    }
                                    Text(
                                        text = "Picha, PDF, Nothi, Sauti na Video fupi (hadi 12 MB) zinapakiwa BURE moja kwa moja bila kuhitaji malipo yoyote.",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = TextSecondaryDark,
                                            fontSize = 10.sp
                                        ),
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                        UploadSourceMode.INTERNET_URL -> {
                            OutlinedTextField(
                                value = urlInput,
                                onValueChange = {
                                    urlInput = it
                                    errorMessage = null
                                },
                                label = { Text("Kiungo Kamili cha Mtandao (https://...) *") },
                                placeholder = {
                                    Text(
                                        when (selectedType) {
                                            MaterialType.VIDEO -> "https://.../lecture.mp4 au YouTube/Drive link"
                                            MaterialType.AUDIO -> "https://.../recording.mp3"
                                            MaterialType.PHOTO -> "https://.../diagram.jpg"
                                            MaterialType.DOCUMENT, MaterialType.NOTES -> "https://.../notes.pdf"
                                        }
                                    )
                                },
                                leadingIcon = { Icon(Icons.Default.Public, contentDescription = null, tint = IndigoPrimary) },
                                singleLine = true,
                                enabled = !isUploading,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("upload_url_input")
                            )
                        }
                        UploadSourceMode.TEXT_NOTES -> {
                            OutlinedTextField(
                                value = notesBody,
                                onValueChange = {
                                    notesBody = it
                                    errorMessage = null
                                },
                                label = { Text("Maudhui Kamili ya Nothi *") },
                                placeholder = { Text("Andika muhtasari au nothi kamili za somo hapa...") },
                                minLines = 5,
                                maxLines = 12,
                                enabled = !isUploading,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("upload_notes_body_input")
                            )
                        }
                    }

                    OutlinedTextField(
                        value = title,
                        onValueChange = {
                            title = it
                            errorMessage = null
                        },
                        label = { Text("Kichwa cha Nyenzo *") },
                        placeholder = { Text("Mfano: Anatomia ya Mifugo — Sehemu ya 1") },
                        leadingIcon = { Icon(Icons.Default.Title, contentDescription = null) },
                        singleLine = true,
                        enabled = !isUploading,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("upload_title_input")
                    )

                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Maelezo Mafupi (Hiari)") },
                        placeholder = { Text("Eleza kwa ufupi kile kilichomo ndani ya faili hii...") },
                        minLines = 2,
                        maxLines = 4,
                        enabled = !isUploading,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("upload_desc_input")
                    )

                    // Faculty-Only Access Control Toggle (Admin / Co-Admin only)
                    if (isAdmin) {
                        Surface(
                            color = AmberContainer.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, AmberGold.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = AmberGold)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Nyenzo ya Siri (Admin & Wakufunzi Pekee)",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Text(
                                        text = "Wanafunzi wa kawaida hawawezi kuiona wala kuifungua.",
                                        style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark)
                                    )
                                }
                                Switch(
                                    checked = isFacultyOnly,
                                    onCheckedChange = { isFacultyOnly = it },
                                    enabled = !isUploading,
                                    colors = SwitchDefaults.colors(checkedThumbColor = AmberGold)
                                )
                            }
                        }
                    }

                    // Live Firebase Storage Upload Progress Bar
                    AnimatedVisibility(visible = isUploading) {
                        val pct = ((uploadProgress ?: 0f) * 100).toInt()
                        Card(
                            colors = CardDefaults.cardColors(containerColor = EmeraldContainer),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Inapakia kwenye Wanyambi Cloud...",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, color = EmeraldAccent)
                                    )
                                    Text(
                                        text = "$pct%",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold, color = EmeraldAccent)
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { uploadProgress ?: 0f },
                                    color = EmeraldAccent,
                                    trackColor = SurfaceLight,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(CircleShape)
                                )
                            }
                        }
                    }

                    if (errorMessage != null) {
                        Surface(
                            color = RoseContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = RoseAccent)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = errorMessage ?: "",
                                    style = MaterialTheme.typography.bodySmall.copy(color = RoseAccent, fontWeight = FontWeight.SemiBold)
                                )
                            }
                        }
                    }
                }
            }

            // Submit Button
            Button(
                onClick = {
                    val trimmedTitle = title.trim()
                    val trimmedDesc = description.trim().ifBlank { "Nyenzo ya somo kwa darasa la Wanyambi." }
                    if (selectedCourseId.isBlank()) {
                        errorMessage = "Tafadhali chagua somo husika."
                        return@Button
                    }
                    if (trimmedTitle.isBlank()) {
                        errorMessage = "Tafadhali andika kichwa cha nyenzo."
                        return@Button
                    }

                    when (sourceMode) {
                        UploadSourceMode.DEVICE_FILE -> {
                            val picked = pickedFileInfo
                            if (picked == null) {
                                errorMessage = "Tafadhali chagua faili kutoka kwenye simu yako kwanza."
                                return@Button
                            }
                            viewModel.uploadDeviceMaterial(
                                context = context,
                                courseId = selectedCourseId,
                                semesterId = selectedSemesterId,
                                title = trimmedTitle,
                                description = trimmedDesc,
                                type = selectedType,
                                fileUri = picked.uri,
                                isFacultyOnly = if (isAdmin) isFacultyOnly else false
                            ) { success, msg ->
                                if (success) {
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                    onNavigateBack()
                                } else {
                                    errorMessage = msg
                                }
                            }
                        }
                        UploadSourceMode.INTERNET_URL -> {
                            val url = urlInput.trim()
                            if (!url.startsWith("http://", ignoreCase = true) &&
                                !url.startsWith("https://", ignoreCase = true)
                            ) {
                                errorMessage = "Weka kiungo halali kinachoanza na https:// au http://"
                                return@Button
                            }
                            val inferredName = url.substringBefore('?').substringAfterLast('/')
                            val inferredMime = MediaStorageManager.inferMimeType(inferredName, selectedType)
                            viewModel.uploadMaterial(
                                courseId = selectedCourseId,
                                semesterId = selectedSemesterId,
                                title = trimmedTitle,
                                description = trimmedDesc,
                                type = selectedType,
                                urlOrPath = url,
                                isFacultyOnly = if (isAdmin) isFacultyOnly else false,
                                context = context,
                                mimeType = inferredMime,
                                fileName = inferredName
                            )
                            onNavigateBack()
                        }
                        UploadSourceMode.TEXT_NOTES -> {
                            val body = notesBody.trim()
                            if (body.isBlank()) {
                                errorMessage = "Tafadhali andika maudhui ya nothi."
                                return@Button
                            }
                            val sizeMb = ((body.toByteArray().size.toDouble() / (1024.0 * 1024.0)) * 100.0).toLong() / 100.0
                            viewModel.uploadMaterial(
                                courseId = selectedCourseId,
                                semesterId = selectedSemesterId,
                                title = trimmedTitle,
                                description = trimmedDesc,
                                type = MaterialType.NOTES,
                                urlOrPath = "",
                                isFacultyOnly = if (isAdmin) isFacultyOnly else false,
                                context = context,
                                contentText = body,
                                fileSizeMb = sizeMb.coerceAtLeast(0.01),
                                mimeType = "text/plain",
                                fileName = "${MediaStorageManager.sanitizeStorageFileName(trimmedTitle)}.txt"
                            )
                            onNavigateBack()
                        }
                    }
                },
                enabled = !isUploading,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("submit_upload_button")
            ) {
                if (isUploading) {
                    CircularProgressIndicator(
                        color = Color.White,
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Inapakia kwenye Wingu...", fontWeight = FontWeight.Bold)
                } else {
                    Icon(Icons.Default.CloudDone, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Pakia na Usawazishe kwa Wote", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun MaterialTypeChip(
    label: String,
    icon: ImageVector,
    accent: Color,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium) },
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) Color.White else accent,
                modifier = Modifier.size(18.dp)
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = accent,
            selectedLabelColor = Color.White,
            selectedLeadingIconColor = Color.White
        ),
        modifier = Modifier.testTag(testTag)
    )
}
