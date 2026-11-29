package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.ui.ClassroomViewModel
import com.example.ui.navigation.AcademicBreadcrumbBar
import com.example.ui.navigation.AcademicDestination
import com.example.ui.components.*
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SemesterExplorerScreen(
    viewModel: ClassroomViewModel,
    onOpenUpload: (courseId: String?, semesterId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val years by viewModel.years.collectAsState()
    val semesters by viewModel.semesters.collectAsState()
    val courses by viewModel.courses.collectAsState()
    val materials by viewModel.materials.collectAsState()
    val currentUser by viewModel.currentUser.collectAsState()

    // Navigation Destination State across the 3-Year, 6-Semester hierarchy
    var navigationDestination by remember {
        mutableStateOf<AcademicDestination>(AcademicDestination.YearsOverview)
    }

    var showAddCourseDialog by remember { mutableStateOf(false) }
    var editingCourse by remember { mutableStateOf<CourseSubject?>(null) }
    var targetSemesterForAddCourse by remember { mutableStateOf("Y1S1") }

    // Access-control denied dialog state for students tapping restricted materials
    var restrictedDialogMaterial by remember { mutableStateOf<MaterialItem?>(null) }

    // Security Gate prompt for locked semesters
    var pendingSecuritySemester by remember { mutableStateOf<SemesterInfo?>(null) }

    // View Mode: Hierarchy Tree vs 6-Semesters Grid vs Material Directory
    var isGridView by remember { mutableStateOf(false) }
    var isDirectoryView by remember { mutableStateOf(false) }
    var showPinLockForRestrictedItem by remember { mutableStateOf<MaterialItem?>(null) }

    val sortedYears = remember(years) { years.sortedBy { it.yearNumber } }
    val sortedSemesters = remember(semesters) {
        semesters.sortedWith(compareBy({ it.yearNumber }, { it.semesterNumber }))
    }
    val sortedCourses = remember(courses) { courses.sortedBy { it.code } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BackgroundLight)
    ) {
        // Clean 2-Row Academic Explorer Header: Mode Switcher + Full-Width Breadcrumb
        Surface(
            color = SurfaceLight,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Row 1: Segmented View Switcher (Ngazi | Gridi 6 | Maktaba)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SurfaceVariantLight)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val isHierarchyActive = !isGridView && !isDirectoryView
                    Surface(
                        color = if (isHierarchyActive) IndigoPrimary else Color.Transparent,
                        shape = RoundedCornerShape(9.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 40.dp)
                            .clickable {
                                isGridView = false
                                isDirectoryView = false
                            }
                            .testTag("toggle_hierarchy_view_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountTree,
                                contentDescription = null,
                                tint = if (isHierarchyActive) Color.White else IndigoPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Ngazi",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = if (isHierarchyActive) Color.White else TextPrimaryDark
                                ),
                                maxLines = 1
                            )
                        }
                    }

                    Surface(
                        color = if (isGridView) IndigoPrimary else Color.Transparent,
                        shape = RoundedCornerShape(9.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 40.dp)
                            .clickable {
                                isGridView = true
                                isDirectoryView = false
                            }
                            .testTag("toggle_grid_view_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.GridView,
                                contentDescription = null,
                                tint = if (isGridView) Color.White else IndigoPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Gridi 6",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = if (isGridView) Color.White else TextPrimaryDark
                                ),
                                maxLines = 1
                            )
                        }
                    }

                    Surface(
                        color = if (isDirectoryView) EmeraldAccent else Color.Transparent,
                        shape = RoundedCornerShape(9.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 40.dp)
                            .clickable {
                                isDirectoryView = true
                                isGridView = false
                            }
                            .testTag("toggle_directory_view_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.FolderSpecial,
                                contentDescription = null,
                                tint = if (isDirectoryView) Color.White else EmeraldAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Maktaba",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = if (isDirectoryView) Color.White else TextPrimaryDark
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }

                // Row 2: Uncrushed Full-Width Breadcrumb Bar in Ngazi mode
                if (!isGridView && !isDirectoryView) {
                    AcademicBreadcrumbBar(
                        currentDestination = navigationDestination,
                        semesters = sortedSemesters,
                        courses = sortedCourses,
                        onNavigateToYears = {
                            navigationDestination = AcademicDestination.YearsOverview
                        },
                        onNavigateToYear = { year ->
                            navigationDestination = AcademicDestination.YearSemesters(year)
                        },
                        onNavigateToSemester = { year, semId ->
                            navigationDestination = AcademicDestination.SemesterCourses(year, semId)
                        }
                    )
                }
            }
        }

        // Navigation Hierarchy Content Views or 6-Semester Grid View or Directory View
        Box(modifier = Modifier.weight(1f)) {
            if (isDirectoryView) {
                CourseMaterialDirectoryView(
                    viewModel = viewModel,
                    onOpenUpload = onOpenUpload
                )
            } else if (isGridView) {
                SemesterGridManagementScreen(
                    viewModel = viewModel,
                    onSemesterSelected = { semId ->
                        val sem = semesters.find { it.id == semId }
                        if (sem != null) {
                            if (viewModel.isSemesterUnlocked(semId)) {
                                viewModel.selectSemester(semId)
                                navigationDestination = AcademicDestination.SemesterCourses(sem.yearNumber, semId)
                                isGridView = false
                            } else {
                                pendingSecuritySemester = sem
                            }
                        }
                    }
                )
            } else {
                when (val dest = navigationDestination) {
                    // LEVEL 1: 3-Year Academic Hierarchy Root
                    is AcademicDestination.YearsOverview -> {
                    YearsOverviewView(
                        years = sortedYears,
                        semesters = sortedSemesters,
                        courses = sortedCourses,
                        materials = materials,
                        onSelectYear = { year ->
                            viewModel.selectYear(year)
                            navigationDestination = AcademicDestination.YearSemesters(year)
                        }
                    )
                }

                // LEVEL 2: Year Semesters (2 Semesters per Year)
                is AcademicDestination.YearSemesters -> {
                    BackHandler {
                        navigationDestination = AcademicDestination.YearsOverview
                    }
                    YearSemestersView(
                        yearNumber = dest.yearNumber,
                        semesters = sortedSemesters.filter { it.yearNumber == dest.yearNumber },
                        courses = sortedCourses,
                        materials = materials,
                        onBack = { navigationDestination = AcademicDestination.YearsOverview },
                        onSelectSemester = { semId ->
                            val sem = sortedSemesters.find { it.id == semId }
                            if (sem != null) {
                                if (viewModel.isSemesterUnlocked(semId)) {
                                    viewModel.selectSemester(semId)
                                    navigationDestination = AcademicDestination.SemesterCourses(dest.yearNumber, semId)
                                } else {
                                    pendingSecuritySemester = sem
                                }
                            }
                        }
                    )
                }

                // LEVEL 3: Semester Courses (Subjects within selected Semester)
                is AcademicDestination.SemesterCourses -> {
                    BackHandler {
                        navigationDestination = AcademicDestination.YearSemesters(dest.yearNumber)
                    }
                    SemesterCoursesView(
                        yearNumber = dest.yearNumber,
                        semesterId = dest.semesterId,
                        semesterInfo = sortedSemesters.find { it.id == dest.semesterId },
                        courses = sortedCourses.filter { it.semesterId == dest.semesterId },
                        materials = materials.filter { it.semesterId == dest.semesterId },
                        currentUser = currentUser,
                        onBack = { navigationDestination = AcademicDestination.YearSemesters(dest.yearNumber) },
                        onSelectCourse = { courseId ->
                            viewModel.selectCourse(courseId)
                            navigationDestination = AcademicDestination.CourseContentView(dest.yearNumber, dest.semesterId, courseId)
                        },
                        onAddCourseClick = {
                            targetSemesterForAddCourse = dest.semesterId
                            showAddCourseDialog = true
                        },
                        onEditCourseClick = { course ->
                            editingCourse = course
                        },
                        onUploadClick = {
                            onOpenUpload(null, dest.semesterId)
                        }
                    )
                }

                // LEVEL 4: Access-Controlled Subject Content View (Students vs Admins)
                is AcademicDestination.CourseContentView -> {
                    BackHandler {
                        navigationDestination = AcademicDestination.SemesterCourses(dest.yearNumber, dest.semesterId)
                    }
                    val course = courses.find { it.id == dest.courseId }
                    if (course != null) {
                        AccessControlledCourseContentView(
                            yearNumber = dest.yearNumber,
                            semesterId = dest.semesterId,
                            course = course,
                            materials = materials.filter { it.courseId == course.id },
                            currentUser = currentUser,
                            onBack = { navigationDestination = AcademicDestination.SemesterCourses(dest.yearNumber, dest.semesterId) },
                            onUpload = { onOpenUpload(course.id, dest.semesterId) },
                            onDeleteMaterial = { viewModel.deleteMaterial(it) },
                            onToggleBookmark = { viewModel.toggleBookmark(it) },
                            onAccessRestrictedItem = { restrictedDialogMaterial = it },
                            onDownloadMaterial = { viewModel.downloadMaterial(it) },
                            onRemoveDownloadedMaterial = { viewModel.removeDownloadedMaterial(it) },
                            onSaveToPhone = { viewModel.saveMaterialToPhoneDownloads(it) },
                            onPrepareMaterialFile = { mat, cb -> viewModel.prepareMaterialFile(mat, cb) }
                        )
                    } else {
                        // Fallback if course not found
                        LaunchedEffect(Unit) {
                            navigationDestination = AcademicDestination.SemesterCourses(dest.yearNumber, dest.semesterId)
                        }
                    }
                    }
                }
            }
        }
    }

    // Add Course Dialog for Admins
    if (showAddCourseDialog) {
        AddCourseDialog(
            semesterId = targetSemesterForAddCourse,
            onDismiss = { showAddCourseDialog = false },
            onAdd = { code, name, lecturer, credits, desc ->
                viewModel.addCourseSubject(targetSemesterForAddCourse, code, name, lecturer, credits, desc)
                showAddCourseDialog = false
            }
        )
    }

    // Edit Course Dialog for Admins
    if (editingCourse != null) {
        val courseToEdit = editingCourse!!
        EditCourseDialog(
            course = courseToEdit,
            onDismiss = { editingCourse = null },
            onSave = { code, name, lecturer, credits, desc ->
                viewModel.updateCourseSubject(
                    courseId = courseToEdit.id,
                    semesterId = courseToEdit.semesterId,
                    code = code,
                    name = name,
                    lecturer = lecturer,
                    credits = credits,
                    desc = desc
                )
                editingCourse = null
            },
            onDelete = {
                viewModel.deleteCourseSubject(courseToEdit.id)
                editingCourse = null
            }
        )
    }

    // Access Denied Modal for Students attempting to open Faculty-Restricted items
    if (restrictedDialogMaterial != null) {
        val restrictedItem = restrictedDialogMaterial!!
        AlertDialog(
            onDismissRequest = { restrictedDialogMaterial = null },
            icon = {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = AmberGold,
                    modifier = Modifier.size(36.dp)
                )
            },
            title = {
                Text(
                    text = "Ufikiaji Umezuiliwa (Access Restricted)",
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        color = AmberContainer,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Haki za Usimamizi Zinahitajika (Admin & Faculty Only)",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = AmberGold
                            ),
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                    Text(
                        text = "Nyenzo hii: '${restrictedItem.title}' ni ya siri ya walimu na Admin (kama vile marking scheme au faili za alama za ndani).",
                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                    )
                    Text(
                        text = "Kama mwanafunzi, unaweza kutumia nyenzo zote za masomo zilizopo kwenye sehemu ya 'Nyenzo za Umma'.",
                        style = MaterialTheme.typography.bodySmall.copy(color = TextMutedDark)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val item = restrictedDialogMaterial
                        restrictedDialogMaterial = null
                        showPinLockForRestrictedItem = item
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AmberGold)
                ) {
                    Icon(Icons.Default.Pin, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Weka PIN ya Ulinzi", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { restrictedDialogMaterial = null }) {
                    Text("Ghairi")
                }
            }
        )
    }

    // Protective PIN Lock Screen for accessing private restricted content
    if (showPinLockForRestrictedItem != null) {
        val targetMaterial = showPinLockForRestrictedItem!!
        ContentSecurityPinLockScreen(
            resourceTitle = targetMaterial.title,
            resourceDescription = targetMaterial.description,
            resourceIcon = Icons.Default.Lock,
            viewModel = viewModel,
            onAuthorized = {
                showPinLockForRestrictedItem = null
            },
            onDismissOrBack = {
                showPinLockForRestrictedItem = null
            }
        )
    }

    // Security Gate Dialog when student attempts to access locked semester
    if (pendingSecuritySemester != null) {
        val targetSem = pendingSecuritySemester!!
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { pendingSecuritySemester = null },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(modifier = Modifier.fillMaxSize()) {
                SemesterSecurityGateScreen(
                    title = "Kodi ya Usalama ya ${targetSem.name}",
                    subtitle = "Muhula huu umelindwa. Weka kodi ya darasa au kodi ya muhula ili kupata masomo na nyenzo.",
                    targetIdentifier = targetSem.id,
                    targetName = "${targetSem.name} (${targetSem.code})",
                    viewModel = viewModel,
                    onAuthorized = {
                        val authorizedSem = targetSem
                        pendingSecuritySemester = null
                        navigationDestination = AcademicDestination.SemesterCourses(authorizedSem.yearNumber, authorizedSem.id)
                        isGridView = false
                    },
                    onDismissOrBack = {
                        pendingSecuritySemester = null
                    }
                )
            }
        }
    }
}

/* =========================================================================================
 * LEVEL 1: YEARS OVERVIEW SCREEN (3 Academic Years)
 * ========================================================================================= */
@Composable
fun YearsOverviewView(
    years: List<AcademicYear>,
    semesters: List<SemesterInfo>,
    courses: List<CourseSubject>,
    materials: List<MaterialItem>,
    onSelectYear: (Int) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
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
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(IndigoPrimary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.School, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Masomo ya Miaka 3",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                )
                                Text(
                                    text = "Chagua Mwaka kufungua Semester 6",
                                    style = MaterialTheme.typography.bodySmall.copy(color = Color(0xFFCBD5E1), fontSize = 11.sp)
                                )
                            }
                        }

                        Surface(
                            color = EmeraldAccent,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = "6 SEMESTERS",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                ),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        items(years) { yr ->
            val yearSemesters = semesters.filter { it.yearNumber == yr.yearNumber }
            val yearCourses = courses.filter { c -> yearSemesters.any { it.id == c.semesterId } }
            val yearMaterials = materials.filter { m -> yearSemesters.any { it.id == m.semesterId } }

            AcademicYearCard(
                year = yr,
                semestersCount = yearSemesters.size,
                coursesCount = yearCourses.size,
                materialsCount = yearMaterials.size,
                onExplore = { onSelectYear(yr.yearNumber) }
            )
        }
    }
}

@Composable
fun AcademicYearCard(
    year: AcademicYear,
    semestersCount: Int,
    coursesCount: Int,
    materialsCount: Int,
    onExplore: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceLight),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onExplore)
            .testTag("year_card_${year.yearNumber}")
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
                            .size(42.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                when (year.yearNumber) {
                                    1 -> IndigoPrimary
                                    2 -> EmeraldAccent
                                    else -> AmberGold
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Y${year.yearNumber}",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column {
                        Text(
                            text = year.titleSwahili,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = TextPrimaryDark)
                        )
                        Text(
                            text = "${year.titleEnglish} • 2 Semesters",
                            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                        )
                    }
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = IndigoPrimary
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = SurfaceVariantLight)
            Spacer(modifier = Modifier.height(8.dp))

            @OptIn(ExperimentalLayoutApi::class)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FlowRow(
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ResourceStatBadge(Icons.Default.DateRange, "$semestersCount Semesters", IndigoPrimary)
                    ResourceStatBadge(Icons.Default.MenuBook, "$coursesCount Masomo", EmeraldAccent)
                    ResourceStatBadge(Icons.Default.Folder, "$materialsCount Nyenzo", AmberGold)
                }

                Text(
                    text = "Gundua >",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = IndigoPrimary,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }
    }
}

/* =========================================================================================
 * LEVEL 2: YEAR SEMESTERS SCREEN (2 Semesters per Year)
 * ========================================================================================= */
@Composable
fun YearSemestersView(
    yearNumber: Int,
    semesters: List<SemesterInfo>,
    courses: List<CourseSubject>,
    materials: List<MaterialItem>,
    onBack: () -> Unit,
    onSelectSemester: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Rudi Nyuma")
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column {
                    Text(
                        text = "Mwaka wa $yearNumber (Year $yearNumber)",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = TextPrimaryDark)
                    )
                    Text(
                        text = "Chagua Semester ya kwanza au ya pili:",
                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                    )
                }
            }
        }

        items(semesters) { sem ->
            val semCourses = courses.filter { it.semesterId == sem.id }
            val semMaterials = materials.filter { it.semesterId == sem.id }
            val videoCount = semMaterials.count { it.type == MaterialType.VIDEO }
            val photoCount = semMaterials.count { it.type == MaterialType.PHOTO }
            val docCount = semMaterials.count { it.type == MaterialType.NOTES || it.type == MaterialType.DOCUMENT }

            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectSemester(sem.id) }
                    .testTag("sem_card_${sem.id}")
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = IndigoContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "MUHULA WA ${sem.semesterNumber}",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = IndigoPrimary
                                ),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }

                        Surface(
                            color = EmeraldContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "${semCourses.size} MASOMO",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldAccent
                                ),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "${sem.titleSwahili} (${sem.titleEnglish})",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = TextPrimaryDark)
                    )

                    Text(
                        text = sem.description,
                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark),
                        modifier = Modifier.padding(top = 4.dp)
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = SurfaceVariantLight)
                    Spacer(modifier = Modifier.height(8.dp))

                    @OptIn(ExperimentalLayoutApi::class)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FlowRow(
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ResourceStatBadge(Icons.Default.PlayCircle, "$videoCount Video", RoseAccent)
                            ResourceStatBadge(Icons.Default.Image, "$photoCount Picha", IndigoAccent)
                            ResourceStatBadge(Icons.Default.Description, "$docCount Nothi", EmeraldAccent)
                        }

                        Button(
                            onClick = { onSelectSemester(sem.id) },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
                        ) {
                            Text("Fungua Masomo", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

/* =========================================================================================
 * LEVEL 3: SEMESTER COURSES SCREEN (Subjects inside chosen Semester)
 * ========================================================================================= */
@Composable
fun SemesterCoursesView(
    yearNumber: Int,
    semesterId: String,
    semesterInfo: SemesterInfo?,
    courses: List<CourseSubject>,
    materials: List<MaterialItem>,
    currentUser: CurrentUser?,
    onBack: () -> Unit,
    onSelectCourse: (String) -> Unit,
    onAddCourseClick: () -> Unit,
    onEditCourseClick: (CourseSubject) -> Unit,
    onUploadClick: () -> Unit
) {
    val isAdmin = currentUser?.role?.isAdmin == true

    Scaffold(
        floatingActionButton = {
            if (isAdmin || currentUser?.role == UserRole.CR) {
                ExtendedFloatingActionButton(
                    onClick = onUploadClick,
                    containerColor = EmeraldAccent,
                    contentColor = Color.White,
                    icon = { Icon(Icons.Default.CloudUpload, contentDescription = null) },
                    text = { Text("Pakia Nyenzo", fontWeight = FontWeight.Bold) },
                    modifier = Modifier.testTag("sem_upload_fab")
                )
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Rudi kwenye Mihula")
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${semesterInfo?.titleSwahili ?: semesterId} - Mwaka wa $yearNumber",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = TextPrimaryDark)
                        )
                        Text(
                            text = "${courses.size} Masomo Yaliyopo • Chagua Somo kuona Nyenzo",
                            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                        )
                    }

                    if (isAdmin) {
                        FilledTonalButton(
                            onClick = onAddCourseClick,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.testTag("add_course_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Somo Jipya", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (courses.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "Hakuna masomo yaliyosajiliwa bado",
                        message = "Admin anaweza kuongeza masomo mapya kwenye muhula huu kwa kubonyeza kitufe cha 'Somo Jipya'."
                    )
                }
            } else {
                items(courses) { course ->
                    val courseMaterials = materials.filter { it.courseId == course.id }
                    val videoCount = courseMaterials.count { it.type == MaterialType.VIDEO }
                    val photoCount = courseMaterials.count { it.type == MaterialType.PHOTO }
                    val docCount = courseMaterials.count { (it.type == MaterialType.NOTES || it.type == MaterialType.DOCUMENT) && !it.isFacultyOnly }
                    val restrictedCount = courseMaterials.count { it.isFacultyOnly }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectCourse(course.id) }
                            .testTag("course_item_${course.id}"),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = Color(course.colorHex).copy(alpha = 0.15f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = course.code,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = Color(course.colorHex)
                                        ),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "${course.credits} Credits",
                                        style = MaterialTheme.typography.labelSmall.copy(color = TextMutedDark)
                                    )

                                    if (isAdmin) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Surface(
                                            color = IndigoContainer,
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.clickable { onEditCourseClick(course) }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    Icons.Default.Edit,
                                                    contentDescription = "Rekebisha Somo",
                                                    tint = IndigoPrimary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = "Hariri",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = IndigoPrimary
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Text(
                                text = course.name,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = TextPrimaryDark)
                            )

                            Text(
                                text = "Mhadhiri: ${course.lecturer}",
                                style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark),
                                modifier = Modifier.padding(top = 2.dp)
                            )

                            Spacer(modifier = Modifier.height(12.dp))
                            HorizontalDivider(color = SurfaceVariantLight)
                            Spacer(modifier = Modifier.height(10.dp))

                            @OptIn(ExperimentalLayoutApi::class)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FlowRow(
                                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    ResourceStatBadge(Icons.Default.PlayCircle, "$videoCount Video", RoseAccent)
                                    ResourceStatBadge(Icons.Default.Image, "$photoCount Picha", IndigoAccent)
                                    ResourceStatBadge(Icons.Default.Description, "$docCount Nothi", EmeraldAccent)
                                    if (restrictedCount > 0) {
                                        ResourceStatBadge(Icons.Default.Lock, "$restrictedCount Siri", AmberGold)
                                    }
                                }

                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    tint = TextMutedDark,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(56.dp))
            }
        }
    }
}

/* =========================================================================================
 * LEVEL 4: ACCESS-CONTROLLED CONTENT VIEW (Students vs Admins)
 * ========================================================================================= */
@Composable
fun AccessControlledCourseContentView(
    yearNumber: Int,
    semesterId: String,
    course: CourseSubject,
    materials: List<MaterialItem>,
    currentUser: CurrentUser?,
    onBack: () -> Unit,
    onUpload: () -> Unit,
    onDeleteMaterial: (String) -> Unit,
    onToggleBookmark: (String) -> Unit,
    onAccessRestrictedItem: (MaterialItem) -> Unit,
    onDownloadMaterial: (String) -> Unit = {},
    onRemoveDownloadedMaterial: (String) -> Unit = {},
    onSaveToPhone: (MaterialItem) -> Unit = {},
    onPrepareMaterialFile: (MaterialItem, (Result<java.io.File>) -> Unit) -> Unit = { _, _ -> }
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Public Materials, 1 = Faculty & Admin Restricted
    var selectedFilter by remember { mutableStateOf<MaterialType?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var playingVideoMaterial by remember { mutableStateOf<MaterialItem?>(null) }
    var viewingDocumentMaterial by remember { mutableStateOf<MaterialItem?>(null) }
    var preparedLocalFile by remember { mutableStateOf<java.io.File?>(null) }
    var isPreparingFile by remember { mutableStateOf(false) }

    val isAdmin = currentUser?.role?.isAdmin == true
    val canUpload = isAdmin || currentUser?.role == UserRole.CR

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
            onPrepareMaterialFile(target) { res ->
                preparedLocalFile = res.getOrNull()
                isPreparingFile = false
            }
        } else {
            isPreparingFile = false
        }
    }

    val publicMaterials = materials.filter { !it.isFacultyOnly }
    val restrictedMaterials = materials.filter { it.isFacultyOnly }

    val currentList = if (selectedTab == 0) publicMaterials else restrictedMaterials

    val filteredMaterials = currentList.filter { item ->
        val matchesType = when (selectedFilter) {
            null -> true
            MaterialType.NOTES -> item.type == MaterialType.NOTES || item.type == MaterialType.DOCUMENT
            else -> item.type == selectedFilter
        }
        val matchesQuery = searchQuery.isBlank() ||
                item.title.contains(searchQuery, ignoreCase = true) ||
                item.description.contains(searchQuery, ignoreCase = true)
        matchesType && matchesQuery
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Compact course title bar (no nested Scaffold/TopAppBar)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Rudi Nyuma")
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${course.code}: ${course.name}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Mwaka $yearNumber • $semesterId • ${course.lecturer}",
                            style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (canUpload) {
                        Button(
                            onClick = onUpload,
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("open_full_upload_form_btn")
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Pakia", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Single compact role & offline download hint strip
            item {
                Surface(
                    color = if (isAdmin) IndigoContainer else SurfaceVariantLight,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("upload_and_samples_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isAdmin) Icons.Default.VerifiedUser else Icons.Default.DownloadForOffline,
                            contentDescription = null,
                            tint = if (isAdmin) IndigoPrimary else EmeraldAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = when {
                                currentUser?.role == UserRole.SUPER_ADMIN -> "Super Admin • Pakia au dhibiti nyenzo za somo hili"
                                isAdmin -> "Admin / Co-Admin • Pakia au futa nyenzo za somo hili"
                                currentUser?.role == UserRole.CR -> "Class Rep • Unaweza kupakia nyenzo mpya"
                                else -> "Mwanafunzi • Tumia 'Simuni' kuhifadhi video/nothi kwenye Downloads"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = if (isAdmin) IndigoPrimary else TextPrimaryDark
                            ),
                            maxLines = 2
                        )
                    }
                }
            }

            // Access-Controlled Tabs: [Nyenzo za Umma] vs [Nyenzo za Siri / Faculty Restricted]
            item {
                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = SurfaceVariantLight,
                    contentColor = IndigoPrimary,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp))
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Nyenzo za Umma (${publicMaterials.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        },
                        modifier = Modifier.testTag("tab_public_materials")
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Lock, contentDescription = null, tint = AmberGold, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Siri za Admin (${restrictedMaterials.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        },
                        modifier = Modifier.testTag("tab_restricted_materials")
                    )
                }
            }

            // Search bar
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Tafuta video, picha za ubao, au nyaraka...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
            }

            // Type filters (Only on public tab)
            if (selectedTab == 0) {
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item {
                            FilterChip(
                                selected = selectedFilter == null,
                                onClick = { selectedFilter = null },
                                label = { Text("Zote (${publicMaterials.size})") }
                            )
                        }
                        item {
                            FilterChip(
                                selected = selectedFilter == MaterialType.VIDEO,
                                onClick = { selectedFilter = MaterialType.VIDEO },
                                label = { Text("Video") },
                                leadingIcon = { Icon(Icons.Default.PlayCircle, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            )
                        }
                        item {
                            FilterChip(
                                selected = selectedFilter == MaterialType.AUDIO,
                                onClick = { selectedFilter = MaterialType.AUDIO },
                                label = { Text("Sauti") },
                                leadingIcon = { Icon(Icons.Default.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            )
                        }
                        item {
                            FilterChip(
                                selected = selectedFilter == MaterialType.PHOTO,
                                onClick = { selectedFilter = MaterialType.PHOTO },
                                label = { Text("Picha") },
                                leadingIcon = { Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            )
                        }
                        item {
                            FilterChip(
                                selected = selectedFilter == MaterialType.NOTES || selectedFilter == MaterialType.DOCUMENT,
                                onClick = { selectedFilter = MaterialType.NOTES },
                                label = { Text("Nyaraka & Nothi") },
                                leadingIcon = { Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            )
                        }
                    }
                }
            }

            // Empty state check
            if (filteredMaterials.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = if (selectedTab == 0) "Hakuna nyenzo za umma zilizopatikana" else "Hakuna nyenzo za siri zilizoorodheshwa",
                        message = if (selectedTab == 0)
                            if (canUpload) "Bonyeza 'Pakia Sasa' kupakia video, sauti, picha au nyaraka za somo hili." else "Bado hakuna nyenzo zilizopakiwa kwenye somo hili."
                        else
                            "Sehemu hii inatumika kwa ajili ya marking schemes na nyaraka za siri za wakufunzi."
                    )
                }
            } else {
                items(filteredMaterials) { material ->
                    if (material.isFacultyOnly && !isAdmin) {
                        // Restricted Card View for Students
                        RestrictedMaterialLockedCard(
                            material = material,
                            onTapLocked = { onAccessRestrictedItem(material) }
                        )
                    } else {
                        // Normal / Admin Unlocked Card with Download and Open actions
                        MaterialCard(
                            material = material,
                            canDelete = isAdmin || material.authorName == currentUser?.name,
                            onDelete = { onDeleteMaterial(material.id) },
                            onBookmark = { onToggleBookmark(material.id) },
                            onPlayVideo = { playingVideoMaterial = it },
                            onOpenDocument = { viewingDocumentMaterial = it },
                            onDownload = { onDownloadMaterial(material.id) },
                            onDeleteDownload = { onRemoveDownloadedMaterial(material.id) },
                            onSaveToPhone = { onSaveToPhone(it) }
                        )
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Video & Audio Player Dialog
    playingVideoMaterial?.let { videoMat ->
        val latestMat = materials.find { it.id == videoMat.id } ?: videoMat
        LessonVideoPlayerDialog(
            material = latestMat,
            course = course,
            onDismiss = { playingVideoMaterial = null },
            onToggleBookmark = { onToggleBookmark(it) },
            onDownload = { onDownloadMaterial(it) },
            onSaveToPhone = { onSaveToPhone(it) },
            userEmail = currentUser?.email.orEmpty(),
            localReadableFile = preparedLocalFile
        )
    }

    // Interactive Document, PDF, Notes & Photo Viewer Dialog
    viewingDocumentMaterial?.let { docMat ->
        val latestMat = materials.find { it.id == docMat.id } ?: docMat
        MaterialContentViewerDialog(
            material = latestMat,
            courseCode = course.code,
            onDismiss = { viewingDocumentMaterial = null },
            onDownload = { onDownloadMaterial(it.id) },
            onToggleBookmark = { onToggleBookmark(it) },
            onSaveToPhone = { onSaveToPhone(it) },
            localReadableFile = preparedLocalFile,
            isPreparingFile = isPreparingFile,
            onPrepareAndOpenExternal = { mat ->
                onPrepareMaterialFile(mat) { res ->
                    val file = res.getOrNull()
                    if (file != null && file.exists()) {
                        val mime = mat.mimeType.ifBlank {
                            com.example.data.repository.MediaStorageManager.inferMimeType(file.name, mat.type)
                        }
                        com.example.data.repository.MediaStorageManager.openFileWithExternalApp(context, file, mime)
                    } else if (mat.urlOrPath.startsWith("http", true)) {
                        com.example.data.repository.MediaStorageManager.openUrlInBrowser(context, mat.urlOrPath)
                    }
                }
            }
        )
    }
}

@Composable
fun RestrictedMaterialLockedCard(
    material: MaterialItem,
    onTapLocked: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceVariantLight),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onTapLocked)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(AmberGold),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Surface(
                    color = AmberContainer,
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        text = "IMEZUILIWA • ADMIN & WAKUFUNZI PEKEE",
                        color = AmberGold,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = material.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = TextPrimaryDark)
                )
                Text(
                    text = "Bonyeza hapa kuona maelekezo ya haki za ufikiaji",
                    style = MaterialTheme.typography.bodySmall.copy(color = TextMutedDark)
                )
            }

            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = "Taarifa",
                tint = AmberGold,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
