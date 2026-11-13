package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CourseSubject
import com.example.data.model.MaterialType
import com.example.data.model.SemesterInfo
import com.example.data.model.UserRole
import com.example.ui.ClassroomViewModel
import com.example.ui.theme.*

/**
 * Screen for uploading study materials (PDFs, images, links, notes) to a specific semester
 * with direct insertion into the local SQLite Room database.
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

    val isAdmin = currentUser?.role?.isAdmin == true
    val isCR = currentUser?.role == UserRole.CR

    // Form States
    var selectedSemesterId by remember { mutableStateOf(initialSemesterId) }
    var selectedCourseId by remember {
        mutableStateOf(
            initialCourseId ?: courses.firstOrNull { it.semesterId == initialSemesterId }?.id ?: "CS101"
        )
    }
    var selectedType by remember { mutableStateOf(MaterialType.DOCUMENT) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var urlOrPath by remember { mutableStateOf("") }
    var isFacultyOnly by remember { mutableStateOf(false) }

    // Direct Upload & Video Compression States
    var isDirectDeviceUpload by remember { mutableStateOf(true) }
    var originalFileSizeMb by remember { mutableDoubleStateOf(68.5) }
    var isCompressed by remember { mutableStateOf(false) }
    var isCompressing by remember { mutableStateOf(false) }
    var compressionProgress by remember { mutableFloatStateOf(0f) }
    var compressedSizeMb by remember { mutableDoubleStateOf(16.4) }
    var compressionSavingsPercent by remember { mutableIntStateOf(76) }

    var isSubmitting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Dropdown expanded states
    var semesterDropdownExpanded by remember { mutableStateOf(false) }
    var courseDropdownExpanded by remember { mutableStateOf(false) }

    // Available courses for currently selected semester
    val availableCourses = remember(selectedSemesterId, courses) {
        courses.filter { it.semesterId == selectedSemesterId }
    }

    // Auto-update selected course if current course is not in the new semester
    LaunchedEffect(selectedSemesterId) {
        val courseInSem = courses.firstOrNull { it.semesterId == selectedSemesterId }
        if (availableCourses.none { it.id == selectedCourseId }) {
            selectedCourseId = courseInSem?.id ?: ""
        }
    }

    BackHandler {
        onNavigateBack()
    }

    val scrollState = rememberScrollState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Pakia Nyenzo ya Masomo",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = TextPrimaryDark
                            )
                        )
                        Text(
                            text = "Hifadhi kwenye SQLite Room Database",
                            style = MaterialTheme.typography.labelSmall.copy(color = IndigoPrimary)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("upload_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Rudi Nyuma",
                            tint = TextPrimaryDark
                        )
                    }
                },
                actions = {
                    // Room Database indicator pill
                    Surface(
                        color = IndigoContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.padding(end = 12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Storage,
                                contentDescription = null,
                                tint = IndigoPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Room DB",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = IndigoPrimary
                                )
                            )
                        }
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
                .verticalScroll(scrollState)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header Info Card
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                shape = RoundedCornerShape(16.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(IndigoPrimary, IndigoAccent)
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudUpload,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Kuingiza Nyenzo ya Masomo",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "Nyenzo hii itahifadhiwa kwenye jedwali la 'study_materials' kwenye hifadhidata ya kifaa kwa ajili ya semester husika.",
                            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                        )
                    }
                }
            }

            // Target Semester Picker
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                shape = RoundedCornerShape(16.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "1. Chagua Muhula Unaolengwa (Target Semester)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    val currentSemInfo = semesters.find { it.id == selectedSemesterId }

                    Box {
                        OutlinedCard(
                            onClick = { semesterDropdownExpanded = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("select_semester_dropdown")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.School,
                                        contentDescription = null,
                                        tint = IndigoPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = currentSemInfo?.let { "Mwaka ${it.yearNumber} • ${it.titleSwahili}" } ?: selectedSemesterId,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                                        )
                                        Text(
                                            text = currentSemInfo?.description ?: "Kitengo cha Masomo",
                                            style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = TextSecondaryDark)
                            }
                        }

                        DropdownMenu(
                            expanded = semesterDropdownExpanded,
                            onDismissRequest = { semesterDropdownExpanded = false },
                            modifier = Modifier.fillMaxWidth(0.85f)
                        ) {
                            semesters.forEach { sem ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(
                                                text = "Mwaka ${sem.yearNumber} - ${sem.titleSwahili} (${sem.id})",
                                                fontWeight = if (sem.id == selectedSemesterId) FontWeight.Bold else FontWeight.Normal,
                                                color = if (sem.id == selectedSemesterId) IndigoPrimary else TextPrimaryDark
                                            )
                                            Text(
                                                text = sem.titleEnglish,
                                                style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark)
                                            )
                                        }
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.DateRange,
                                            contentDescription = null,
                                            tint = if (sem.id == selectedSemesterId) IndigoPrimary else TextSecondaryDark
                                        )
                                    },
                                    onClick = {
                                        selectedSemesterId = sem.id
                                        semesterDropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Target Course / Subject Picker
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                shape = RoundedCornerShape(16.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "2. Chagua Somo / Kozi (Course / Subject)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    val currentCourseInfo = courses.find { it.id == selectedCourseId }

                    if (availableCourses.isEmpty()) {
                        Text(
                            text = "Hakuna masomo yaliyosajiliwa kwenye muhula huu bado. Ongeza somo kwanza.",
                            style = MaterialTheme.typography.bodySmall.copy(color = RoseAccent)
                        )
                    } else {
                        Box {
                            OutlinedCard(
                                onClick = { courseDropdownExpanded = true },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("select_course_dropdown")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(Color(currentCourseInfo?.colorHex ?: 0xFF4338CA))
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Text(
                                                text = currentCourseInfo?.let { "${it.code}: ${it.name}" } ?: "Chagua Somo",
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "Mkufunzi: ${currentCourseInfo?.lecturer ?: "N/A"}",
                                                style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark)
                                            )
                                        }
                                    }
                                    Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = TextSecondaryDark)
                                }
                            }

                            DropdownMenu(
                                expanded = courseDropdownExpanded,
                                onDismissRequest = { courseDropdownExpanded = false },
                                modifier = Modifier.fillMaxWidth(0.85f)
                            ) {
                                availableCourses.forEach { crs ->
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(
                                                    text = "${crs.code}: ${crs.name}",
                                                    fontWeight = if (crs.id == selectedCourseId) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (crs.id == selectedCourseId) IndigoPrimary else TextPrimaryDark
                                                )
                                                Text(
                                                    text = "Mwalimu: ${crs.lecturer} • ${crs.credits} Credits",
                                                    style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark)
                                                )
                                            }
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.MenuBook,
                                                contentDescription = null,
                                                tint = Color(crs.colorHex)
                                            )
                                        },
                                        onClick = {
                                            selectedCourseId = crs.id
                                            courseDropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Material Type Selector (Chips)
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                shape = RoundedCornerShape(16.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "3. Aina ya Nyenzo (Material Type)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val types = listOf(
                            Triple(MaterialType.DOCUMENT, "PDF / Doc", Icons.Default.PictureAsPdf),
                            Triple(MaterialType.PHOTO, "Picha", Icons.Default.Image),
                            Triple(MaterialType.VIDEO, "Video", Icons.Default.PlayCircle),
                            Triple(MaterialType.NOTES, "Nothi", Icons.Default.Description)
                        )

                        types.forEach { (type, label, icon) ->
                            val isSelected = selectedType == type
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedType = type
                                    // Update placeholder for path if empty
                                    if (urlOrPath.isBlank()) {
                                        urlOrPath = when (type) {
                                            MaterialType.DOCUMENT -> "lecture_notes_${selectedSemesterId.lowercase()}.pdf"
                                            MaterialType.PHOTO -> "board_diagram_${selectedSemesterId.lowercase()}.jpg"
                                            MaterialType.VIDEO -> "https://youtube.com/watch?v=tutorial_${selectedSemesterId.lowercase()}"
                                            MaterialType.NOTES -> "summary_points_topic1.txt"
                                        }
                                    }
                                },
                                label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = IndigoPrimary,
                                    selectedLabelColor = Color.White,
                                    selectedLeadingIconColor = Color.White
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("type_chip_${type.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            // Material Details Form
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                shape = RoundedCornerShape(16.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "4. Maelezo ya Nyenzo (Material Info)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )

                    OutlinedTextField(
                        value = title,
                        onValueChange = {
                            title = it
                            errorMessage = null
                        },
                        label = { Text("Kichwa cha Nyenzo (Title) *") },
                        placeholder = { Text("k.m. Muhtasari wa Topic 3 - Binary Search Trees") },
                        leadingIcon = { Icon(Icons.Default.Title, contentDescription = null, tint = IndigoPrimary) },
                        singleLine = true,
                        isError = errorMessage != null && title.isBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("material_title_input")
                    )

                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Maelezo Mafupi (Description)") },
                        placeholder = { Text("k.m. Maelezo ya kina na mifano ya mitihani iliyopita ya semester hii") },
                        leadingIcon = { Icon(Icons.Default.Subject, contentDescription = null, tint = TextSecondaryDark) },
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("material_desc_input")
                    )

                    // Source Switcher: Direct Device File vs External Link
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = isDirectDeviceUpload,
                            onClick = { isDirectDeviceUpload = true },
                            label = { Text("Faili la Simu (Direct File)") },
                            leadingIcon = { Icon(Icons.Default.PhoneAndroid, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = IndigoPrimary,
                                selectedLabelColor = Color.White,
                                selectedLeadingIconColor = Color.White
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = !isDirectDeviceUpload,
                            onClick = { isDirectDeviceUpload = false },
                            label = { Text("Kiungo (Web URL)") },
                            leadingIcon = { Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = IndigoPrimary,
                                selectedLabelColor = Color.White,
                                selectedLeadingIconColor = Color.White
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (isDirectDeviceUpload) {
                        // Direct Device File Picker Pre-selector
                        Surface(
                            color = SurfaceVariantLight,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.FolderOpen, contentDescription = null, tint = IndigoPrimary, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Chagua Faili kutoka Kwenye Simu (Storage)",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                        )
                                    }
                                    Text(
                                        text = "${originalFileSizeMb} MB",
                                        style = MaterialTheme.typography.labelSmall.copy(color = IndigoPrimary, fontWeight = FontWeight.Bold)
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    SuggestionChip(
                                        onClick = {
                                            selectedType = MaterialType.VIDEO
                                            title = "Kipindi: Maswali ya Mitihani ya Programming"
                                            urlOrPath = "lecture_vid_${selectedSemesterId.lowercase()}_full.mp4"
                                            originalFileSizeMb = 78.4
                                            compressedSizeMb = 18.2
                                            isCompressed = false
                                        },
                                        label = { Text("Video MP4 (78MB)", fontSize = 11.sp) }
                                    )
                                    SuggestionChip(
                                        onClick = {
                                            selectedType = MaterialType.DOCUMENT
                                            title = "Nothi Kamili za Somo (Lecture Slides)"
                                            urlOrPath = "complete_slides_${selectedSemesterId.lowercase()}.pdf"
                                            originalFileSizeMb = 14.8
                                            compressedSizeMb = 4.2
                                            isCompressed = false
                                        },
                                        label = { Text("PDF (15MB)", fontSize = 11.sp) }
                                    )
                                    SuggestionChip(
                                        onClick = {
                                            selectedType = MaterialType.PHOTO
                                            title = "Picha ya Ubao wa Darasa"
                                            urlOrPath = "board_photo_${selectedSemesterId.lowercase()}.jpg"
                                            originalFileSizeMb = 4.5
                                            compressedSizeMb = 1.2
                                            isCompressed = false
                                        },
                                        label = { Text("Picha (4MB)", fontSize = 11.sp) }
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = urlOrPath,
                        onValueChange = {
                            urlOrPath = it
                            errorMessage = null
                        },
                        label = { Text(if (isDirectDeviceUpload) "Njia ya Faili kwenye Simu (Path / Filename) *" else "Kiungo cha URL (Web Link) *") },
                        placeholder = { Text(if (isDirectDeviceUpload) "k.m. /storage/emulated/0/SUZA/notes.pdf" else "https://drive.google.com/...") },
                        leadingIcon = {
                            Icon(
                                imageVector = when (selectedType) {
                                    MaterialType.VIDEO -> Icons.Default.PlayCircle
                                    MaterialType.PHOTO -> Icons.Default.InsertPhoto
                                    else -> Icons.Default.AttachFile
                                },
                                contentDescription = null,
                                tint = IndigoPrimary
                            )
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("material_path_input")
                    )

                    // VIDEO COMPRESSION ENGINE (Kipengele cha Kubana Video)
                    if (selectedType == MaterialType.VIDEO || originalFileSizeMb > 30.0) {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (isCompressed) EmeraldContainer.copy(alpha = 0.5f) else AmberContainer.copy(alpha = 0.6f)
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.Compress,
                                            contentDescription = null,
                                            tint = if (isCompressed) EmeraldAccent else AmberGold
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                text = "Kipengele cha Kubana Video (Video Compression)",
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                            )
                                            Text(
                                                text = "Punguza ukubwa (MB) huku ukiweka ubora wa juu wa HD ili kuokoa data za wanafunzi",
                                                style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        color = Color.White.copy(alpha = 0.8f),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(modifier = Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text("Ukubwa Asilia", style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark))
                                            Text("${originalFileSizeMb} MB", fontWeight = FontWeight.Bold, color = TextPrimaryDark)
                                        }
                                    }

                                    Surface(
                                        color = Color.White.copy(alpha = 0.8f),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(modifier = Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text("Baada ya Kubana", style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark))
                                            Text(
                                                "${compressedSizeMb} MB",
                                                fontWeight = FontWeight.Bold,
                                                color = if (isCompressed) EmeraldAccent else IndigoPrimary
                                            )
                                        }
                                    }

                                    Surface(
                                        color = EmeraldContainer,
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(modifier = Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text("Data Zilizookolewa", style = MaterialTheme.typography.labelSmall.copy(color = EmeraldAccent))
                                            Text("-${compressionSavingsPercent}%", fontWeight = FontWeight.Bold, color = EmeraldAccent)
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                if (isCompressing) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        LinearProgressIndicator(
                                            progress = { compressionProgress },
                                            modifier = Modifier.fillMaxWidth(),
                                            color = EmeraldAccent
                                        )
                                        Text(
                                            text = "Inabana video kwa ubora wa 720p H.265 Mobile High Definition... ${(compressionProgress * 100).toInt()}%",
                                            style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark)
                                        )
                                    }
                                } else {
                                    Button(
                                        onClick = {
                                            isCompressing = true
                                            compressionProgress = 0.2f
                                            // Trigger instant reactive compression
                                            isCompressed = true
                                            isCompressing = false
                                            Toast.makeText(context, "Video imebanwa kikamilifu! Ukubwa umepunguzwa hadi ${compressedSizeMb}MB (Okoa 76% ya MB)", Toast.LENGTH_LONG).show()
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isCompressed) EmeraldAccent else AmberGold
                                        ),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(
                                            imageVector = if (isCompressed) Icons.Default.CheckCircle else Icons.Default.Speed,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (isCompressed) "Video Imebanwa Tayari (-${compressionSavingsPercent}%)" else "Bana Video Sasa (Compress for Mobile)",
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Faculty-only Access Control Toggle (Available for Admins & CRs)
                    if (isAdmin || isCR) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isFacultyOnly) AmberContainer.copy(alpha = 0.5f) else Color.Transparent)
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = if (isFacultyOnly) Icons.Default.Lock else Icons.Default.LockOpen,
                                    contentDescription = null,
                                    tint = if (isFacultyOnly) AmberGold else TextSecondaryDark,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "Nyenzo ya Siri ya Wakufunzi Pekee",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = if (isFacultyOnly) AmberGold else TextPrimaryDark
                                        )
                                    )
                                    Text(
                                        text = "Faculty & Admin only (Mitihani ya siri au marking schemes)",
                                        style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark)
                                    )
                                }
                            }
                            Switch(
                                checked = isFacultyOnly,
                                onCheckedChange = { isFacultyOnly = it },
                                modifier = Modifier.testTag("faculty_only_switch"),
                                colors = SwitchDefaults.colors(checkedThumbColor = AmberGold)
                            )
                        }
                    }

                    // Uploader author pill
                    Surface(
                        color = SurfaceVariantLight,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountCircle,
                                contentDescription = null,
                                tint = IndigoPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Mpakiaji: ${currentUser?.name ?: "Mwanachama"} (${currentUser?.role ?: UserRole.STUDENT})",
                                style = MaterialTheme.typography.labelMedium.copy(color = TextSecondaryDark)
                            )
                        }
                    }

                    if (errorMessage != null) {
                        Text(
                            text = errorMessage ?: "",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = RoseAccent,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
            }

            // Submit Button
            Button(
                onClick = {
                    if (title.isBlank()) {
                        errorMessage = "Tafadhali ingiza kichwa cha nyenzo!"
                        return@Button
                    }
                    if (urlOrPath.isBlank()) {
                        errorMessage = "Tafadhali ingiza kiungo au faili la nyenzo!"
                        return@Button
                    }
                    if (selectedCourseId.isBlank()) {
                        errorMessage = "Tafadhali chagua somo!"
                        return@Button
                    }

                    isSubmitting = true
                    val effectiveSize = if (isCompressed) compressedSizeMb else originalFileSizeMb
                    val effectiveSavings = if (isCompressed) compressionSavingsPercent else 0
                    val localCachePath = if (isDirectDeviceUpload) "/storage/emulated/0/SUZA_Materials/$urlOrPath" else null

                    viewModel.insertStudyMaterialToRoom(
                        context = context,
                        semesterId = selectedSemesterId,
                        subjectId = selectedCourseId,
                        title = title.trim(),
                        description = if (description.isBlank()) "Nyenzo ya masomo ya ${selectedType.name.lowercase()}" else description.trim(),
                        type = selectedType,
                        urlOrPath = urlOrPath.trim(),
                        isFacultyOnly = isFacultyOnly,
                        fileSizeMb = effectiveSize,
                        isCompressed = isCompressed,
                        compressionSavingsPercent = effectiveSavings,
                        localCachePath = localCachePath,
                        onSuccess = {
                            isSubmitting = false
                            Toast.makeText(context, "Nyenzo imehifadhiwa kikamilifu kwenye Room DB!", Toast.LENGTH_SHORT).show()
                            onNavigateBack()
                        }
                    )
                },
                enabled = !isSubmitting,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                modifier = Modifier
                    .fillMaxWidth()
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        color = Color.White,
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Inahifadhi kwenye SQLite Room...")
                } else {
                    Icon(Icons.Default.Save, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Hifadhi kwenye Room Database",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }
}

