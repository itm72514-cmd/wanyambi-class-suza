package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.ui.ClassroomViewModel
import com.example.ui.components.MaterialCard
import com.example.ui.components.MaterialContentViewerDialog
import com.example.ui.theme.*

enum class MaterialDirectoryCategory(val label: String, val type: MaterialType?, val isPrivateOnly: Boolean = false) {
    ALL("Zote", null),
    PDF_DOCUMENTS("PDFs & Nyaraka", MaterialType.DOCUMENT),
    VIDEOS("Video", MaterialType.VIDEO),
    AUDIOS("Sauti / Audio", MaterialType.AUDIO),
    PHOTOS("Picha", MaterialType.PHOTO),
    NOTES("Nothi za Somo", MaterialType.NOTES),
    PRIVATE_FACULTY("🔒 Siri (Faculty)", null, isPrivateOnly = true)
}

sealed interface DirectoryPath {
    object RootSemesters : DirectoryPath
    data class SemesterFolder(val semester: SemesterInfo) : DirectoryPath
    data class SubjectFolder(val semester: SemesterInfo, val subject: CourseSubject) : DirectoryPath
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CourseMaterialDirectoryView(
    viewModel: ClassroomViewModel,
    onOpenUpload: (courseId: String?, semesterId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val semesters by viewModel.semesters.collectAsState()
    val courses by viewModel.courses.collectAsState()
    val materials by viewModel.materials.collectAsState()
    val currentUser by viewModel.currentUser.collectAsState()
    val isPrivateUnlocked by viewModel.isPrivateContentUnlocked.collectAsState()

    // Primary View Mode: 0 = Maktaba Kuu ya Nyenzo (Library Catalog), 1 = Muundo wa Folda (Folder Tree)
    var selectedViewModeTab by remember { mutableIntStateOf(0) }

    // Library Catalog Filters
    var selectedSemesterFilter by remember { mutableStateOf("ALL") }
    var selectedCategoryFilter by remember { mutableStateOf(MaterialDirectoryCategory.ALL) }
    var showOnlyDownloaded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    // Folder Navigation State
    var currentPath by remember { mutableStateOf<DirectoryPath>(DirectoryPath.RootSemesters) }
    var isGridView by remember { mutableStateOf(true) }

    val context = androidx.compose.ui.platform.LocalContext.current
    var playingVideoMaterial by remember { mutableStateOf<MaterialItem?>(null) }
    var viewingDocumentMaterial by remember { mutableStateOf<MaterialItem?>(null) }
    var pendingPrivateMaterial by remember { mutableStateOf<MaterialItem?>(null) }
    var showPinLockForPrivateDirectory by remember { mutableStateOf(false) }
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
            viewModel.prepareMaterialFile(target) { res ->
                preparedLocalFile = res.getOrNull()
                isPreparingFile = false
            }
        } else {
            isPreparingFile = false
        }
    }

    BackHandler(enabled = selectedViewModeTab == 1 && currentPath !is DirectoryPath.RootSemesters) {
        currentPath = when (val path = currentPath) {
            is DirectoryPath.SubjectFolder -> DirectoryPath.SemesterFolder(path.semester)
            is DirectoryPath.SemesterFolder -> DirectoryPath.RootSemesters
            else -> DirectoryPath.RootSemesters
        }
    }

    if (showPinLockForPrivateDirectory || pendingPrivateMaterial != null) {
        val targetTitle = pendingPrivateMaterial?.title ?: "Maudhui ya Ndani ya Idara (Faculty Only)"
        val targetDesc = pendingPrivateMaterial?.description ?: "Nyaraka za siri za mitihani, marking schemes na jedwali za alama."

        ContentSecurityPinLockScreen(
            resourceTitle = targetTitle,
            resourceDescription = targetDesc,
            resourceIcon = Icons.Default.Lock,
            viewModel = viewModel,
            onAuthorized = {
                showPinLockForPrivateDirectory = false
                pendingPrivateMaterial = null
            },
            onDismissOrBack = {
                showPinLockForPrivateDirectory = false
                pendingPrivateMaterial = null
            }
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BackgroundLight)
    ) {
        // --- TOP TAB ROW: Library Catalog vs Folder Tree ---
        Surface(
            color = SurfaceLight,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                TabRow(
                    selectedTabIndex = selectedViewModeTab,
                    containerColor = SurfaceLight,
                    contentColor = IndigoPrimary
                ) {
                    Tab(
                        selected = selectedViewModeTab == 0,
                        onClick = { selectedViewModeTab = 0 },
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.LibraryBooks, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Maktaba ya Nyenzo", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        },
                        modifier = Modifier.testTag("tab_library_catalog")
                    )
                    Tab(
                        selected = selectedViewModeTab == 1,
                        onClick = { selectedViewModeTab = 1 },
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.FolderSpecial, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Folda za Mihula", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        },
                        modifier = Modifier.testTag("tab_folder_tree")
                    )
                }

                // Global Search & Upload Bar
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Tafuta nyenzo, somo, au mhadhiri...", fontSize = 12.sp) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextMutedDark, modifier = Modifier.size(18.dp)) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Default.Clear, contentDescription = "Futa", modifier = Modifier.size(16.dp))
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = BackgroundLight,
                                unfocusedContainerColor = BackgroundLight
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 52.dp)
                                .testTag("library_search_input")
                        )

                        if (canUpload) {
                            FilledTonalButton(
                                onClick = { onOpenUpload(null, "Y1S1") },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier.heightIn(min = 52.dp).testTag("library_upload_quick_btn")
                            ) {
                                Icon(Icons.Default.CloudUpload, contentDescription = "Pakia", modifier = Modifier.size(16.dp), tint = IndigoPrimary)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Pakia", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = IndigoPrimary)
                            }
                        }
                    }
                }
            }
        }

        // =========================================================================
        // VIEW MODE 0: MAKTABA YA NYENZO (STUDY MATERIAL LIBRARY CATALOG)
        // =========================================================================
        if (selectedViewModeTab == 0) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Semester Categorization Horizontal Filter Bar
                Surface(
                    color = SurfaceLight,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            item {
                                FilterChip(
                                    selected = selectedSemesterFilter == "ALL",
                                    onClick = { selectedSemesterFilter = "ALL" },
                                    label = { Text("Semesters Zote", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = IndigoPrimary,
                                        selectedLabelColor = Color.White
                                    ),
                                    modifier = Modifier.testTag("filter_sem_all")
                                )
                            }

                            val sortedSemesters = semesters.sortedWith(compareBy({ it.yearNumber }, { it.semesterNumber }))
                            items(sortedSemesters, key = { it.id }) { sem ->
                                FilterChip(
                                    selected = selectedSemesterFilter == sem.id,
                                    onClick = { selectedSemesterFilter = sem.id },
                                    label = { Text("${sem.id}: ${sem.titleEnglish}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = IndigoPrimary,
                                        selectedLabelColor = Color.White
                                    ),
                                    modifier = Modifier.testTag("filter_sem_${sem.id}")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        // Category & Downloaded Status Filter Chips
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
                        ) {
                            // Downloaded Filter Toggle
                            item {
                                FilterChip(
                                    selected = showOnlyDownloaded,
                                    onClick = { showOnlyDownloaded = !showOnlyDownloaded },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                            tint = if (showOnlyDownloaded) Color.White else EmeraldAccent
                                        )
                                    },
                                    label = { Text("Zilizopakuliwa (Offline)", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = EmeraldAccent,
                                        selectedLabelColor = Color.White
                                    ),
                                    modifier = Modifier.testTag("filter_offline_only")
                                )
                            }

                            items(MaterialDirectoryCategory.values()) { cat ->
                                FilterChip(
                                    selected = selectedCategoryFilter == cat,
                                    onClick = {
                                        if (cat == MaterialDirectoryCategory.PRIVATE_FACULTY && !isPrivateUnlocked && !isAdmin) {
                                            showPinLockForPrivateDirectory = true
                                        } else {
                                            selectedCategoryFilter = cat
                                        }
                                    },
                                    label = { Text(cat.label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = if (cat == MaterialDirectoryCategory.PRIVATE_FACULTY) RoseAccent else IndigoPrimary,
                                        selectedLabelColor = Color.White
                                    ),
                                    modifier = Modifier.testTag("filter_cat_${cat.name.lowercase()}")
                                )
                            }
                        }
                    }
                }

                // Filter Materials List
                val catalogMaterials = remember(materials, selectedSemesterFilter, selectedCategoryFilter, showOnlyDownloaded, searchQuery) {
                    materials.filter { mat ->
                        val matchSemester = selectedSemesterFilter == "ALL" || mat.semesterId == selectedSemesterFilter
                        val matchDownloaded = !showOnlyDownloaded || mat.isDownloaded
                        val matchCategory = when (selectedCategoryFilter) {
                            MaterialDirectoryCategory.ALL -> true
                            MaterialDirectoryCategory.PDF_DOCUMENTS -> mat.type == MaterialType.DOCUMENT
                            MaterialDirectoryCategory.VIDEOS -> mat.type == MaterialType.VIDEO
                            MaterialDirectoryCategory.AUDIOS -> mat.type == MaterialType.AUDIO
                            MaterialDirectoryCategory.PHOTOS -> mat.type == MaterialType.PHOTO
                            MaterialDirectoryCategory.NOTES -> mat.type == MaterialType.NOTES
                            MaterialDirectoryCategory.PRIVATE_FACULTY -> mat.isFacultyOnly
                        }
                        val matchSearch = searchQuery.isBlank() ||
                                mat.title.contains(searchQuery, ignoreCase = true) ||
                                mat.description.contains(searchQuery, ignoreCase = true) ||
                                mat.courseId.contains(searchQuery, ignoreCase = true) ||
                                mat.authorName.contains(searchQuery, ignoreCase = true)

                        matchSemester && matchDownloaded && matchCategory && matchSearch
                    }
                }

                val downloadedCount = materials.count { it.isDownloaded }

                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                    contentPadding = PaddingValues(top = 10.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        // Statistics & Status Card
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = IndigoContainer.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.DownloadDone, contentDescription = null, tint = IndigoPrimary, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "${catalogMaterials.size} Nyenzo Zimepatikana",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = IndigoPrimary
                                    )
                                }

                                Surface(
                                    color = EmeraldContainer,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = "$downloadedCount Zimehifadhiwa Offline",
                                        color = EmeraldAccent,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (catalogMaterials.isEmpty()) {
                        item {
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(Icons.Default.SearchOff, contentDescription = null, tint = TextMutedDark, modifier = Modifier.size(40.dp))
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "Hakuna Nyenzo Zilizopatikana",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                    Text(
                                        text = "Jaribu kubadili vichujio vya muhula au jina la utafutaji.",
                                        fontSize = 12.sp,
                                        color = TextSecondaryDark,
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        items(catalogMaterials, key = { it.id }) { item ->
                            MaterialCard(
                                material = item,
                                canDelete = isAdmin,
                                onDelete = { viewModel.deleteMaterial(item.id) },
                                onBookmark = { viewModel.toggleBookmark(item.id) },
                                onPlayVideo = { videoItem -> playingVideoMaterial = videoItem },
                                onOpenDocument = { docItem -> viewingDocumentMaterial = docItem },
                                onDownload = { downloadItem -> viewModel.downloadMaterial(downloadItem.id) },
                                onDeleteDownload = { deleteItem -> viewModel.removeDownloadedMaterial(deleteItem.id) },
                                onSaveToPhone = { saveItem -> viewModel.saveMaterialToPhoneDownloads(saveItem) }
                            )
                        }
                    }
                }
            }
        }

        // =========================================================================
        // VIEW MODE 1: MUUNDO WA FOLDA ZA MIHULA (FOLDER TREE DIRECTORY)
        // =========================================================================
        if (selectedViewModeTab == 1) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Breadcrumb Bar
                Surface(
                    color = SurfaceLight,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, tint = IndigoPrimary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Mihula",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (currentPath is DirectoryPath.RootSemesters) FontWeight.Bold else FontWeight.Normal,
                                    color = if (currentPath is DirectoryPath.RootSemesters) IndigoPrimary else TextSecondaryDark
                                ),
                                modifier = Modifier.clickable { currentPath = DirectoryPath.RootSemesters }
                            )

                            if (currentPath is DirectoryPath.SemesterFolder || currentPath is DirectoryPath.SubjectFolder) {
                                Text(text = " / ", color = TextMutedDark, fontSize = 12.sp)
                                val sem = if (currentPath is DirectoryPath.SemesterFolder) {
                                    (currentPath as DirectoryPath.SemesterFolder).semester
                                } else {
                                    (currentPath as DirectoryPath.SubjectFolder).semester
                                }
                                Text(
                                    text = sem.titleEnglish,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (currentPath is DirectoryPath.SemesterFolder) FontWeight.Bold else FontWeight.Normal,
                                        color = if (currentPath is DirectoryPath.SemesterFolder) IndigoPrimary else TextSecondaryDark
                                    ),
                                    modifier = Modifier.clickable { currentPath = DirectoryPath.SemesterFolder(sem) }
                                )
                            }

                            if (currentPath is DirectoryPath.SubjectFolder) {
                                val sub = (currentPath as DirectoryPath.SubjectFolder).subject
                                Text(text = " / ", color = TextMutedDark, fontSize = 12.sp)
                                Text(
                                    text = sub.code,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, color = IndigoPrimary),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        IconButton(
                            onClick = { isGridView = !isGridView },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = if (isGridView) Icons.Default.ViewList else Icons.Default.GridView,
                                contentDescription = "Badili Mwonekano",
                                tint = IndigoPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Folder Content
                Box(modifier = Modifier.weight(1f)) {
                    when (val path = currentPath) {
                        is DirectoryPath.RootSemesters -> {
                            SemesterFoldersView(
                                semesters = semesters,
                                materials = materials,
                                courses = courses,
                                searchQuery = searchQuery,
                                selectedCategory = selectedCategoryFilter,
                                isGridView = isGridView,
                                onOpenSemester = { currentPath = DirectoryPath.SemesterFolder(it) }
                            )
                        }

                        is DirectoryPath.SemesterFolder -> {
                            SubjectFoldersView(
                                semester = path.semester,
                                courses = courses.filter { it.semesterId == path.semester.id },
                                materials = materials.filter { it.semesterId == path.semester.id },
                                searchQuery = searchQuery,
                                selectedCategory = selectedCategoryFilter,
                                isGridView = isGridView,
                                onOpenSubject = { subject -> currentPath = DirectoryPath.SubjectFolder(path.semester, subject) },
                                onBack = { currentPath = DirectoryPath.RootSemesters }
                            )
                        }

                        is DirectoryPath.SubjectFolder -> {
                            SubjectMaterialsListingView(
                                semester = path.semester,
                                subject = path.subject,
                                materials = materials.filter { it.courseId == path.subject.id },
                                searchQuery = searchQuery,
                                selectedCategory = selectedCategoryFilter,
                                isPrivateUnlocked = isPrivateUnlocked || isAdmin,
                                canDelete = isAdmin,
                                canUpload = canUpload,
                                onDelete = { viewModel.deleteMaterial(it.id) },
                                onBookmark = { viewModel.toggleBookmark(it.id) },
                                onRequestUnlock = { material -> pendingPrivateMaterial = material },
                                onUploadNew = { onOpenUpload(path.subject.id, path.semester.id) },
                                onPlayVideo = { videoItem -> playingVideoMaterial = videoItem },
                                onOpenDocument = { docItem -> viewingDocumentMaterial = docItem },
                                onDownload = { downloadItem -> viewModel.downloadMaterial(downloadItem.id) },
                                onDeleteDownload = { deleteItem -> viewModel.removeDownloadedMaterial(deleteItem.id) },
                                onSaveToPhone = { saveItem -> viewModel.saveMaterialToPhoneDownloads(saveItem) }
                            )
                        }
                    }
                }
            }
        }
    }

    // Interactive Fullscreen/Dialog Video & Audio Player
    playingVideoMaterial?.let { videoMat ->
        val latestMat = materials.find { it.id == videoMat.id } ?: videoMat
        val course = courses.find { it.id == latestMat.courseId } ?: CourseSubject(
            id = latestMat.courseId,
            semesterId = latestMat.semesterId,
            code = latestMat.courseId,
            name = latestMat.title,
            lecturer = latestMat.authorName,
            description = latestMat.description
        )

        LessonVideoPlayerDialog(
            material = latestMat,
            course = course,
            onDismiss = { playingVideoMaterial = null },
            onToggleBookmark = { viewModel.toggleBookmark(latestMat.id) },
            onDownload = { viewModel.downloadMaterial(it) },
            onSaveToPhone = { viewModel.saveMaterialToPhoneDownloads(it) },
            userEmail = currentUser?.email.orEmpty(),
            localReadableFile = preparedLocalFile
        )
    }

    // Interactive Document, Photo, Notes & PDF Viewer
    viewingDocumentMaterial?.let { docMat ->
        val latestMat = materials.find { it.id == docMat.id } ?: docMat
        MaterialContentViewerDialog(
            material = latestMat,
            courseCode = latestMat.courseId,
            onDismiss = { viewingDocumentMaterial = null },
            onDownload = { item ->
                viewModel.downloadMaterial(item.id)
            },
            onToggleBookmark = { id ->
                viewModel.toggleBookmark(id)
            },
            onSaveToPhone = { item ->
                viewModel.saveMaterialToPhoneDownloads(item)
            },
            localReadableFile = preparedLocalFile,
            isPreparingFile = isPreparingFile,
            onPrepareAndOpenExternal = { mat ->
                viewModel.prepareMaterialFile(mat) { res ->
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
private fun SemesterFoldersView(
    semesters: List<SemesterInfo>,
    materials: List<MaterialItem>,
    courses: List<CourseSubject>,
    searchQuery: String,
    selectedCategory: MaterialDirectoryCategory,
    isGridView: Boolean,
    onOpenSemester: (SemesterInfo) -> Unit
) {
    val filteredSemesters = semesters.filter { sem ->
        searchQuery.isBlank() || sem.titleEnglish.contains(searchQuery, ignoreCase = true) ||
                sem.titleSwahili.contains(searchQuery, ignoreCase = true)
    }

    if (isGridView) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(filteredSemesters) { sem ->
                val semMaterials = materials.filter { it.semesterId == sem.id }
                val semCourses = courses.filter { it.semesterId == sem.id }
                val pdfCount = semMaterials.count { it.type == MaterialType.DOCUMENT || it.type == MaterialType.NOTES }
                val videoCount = semMaterials.count { it.type == MaterialType.VIDEO }
                val photoCount = semMaterials.count { it.type == MaterialType.PHOTO }

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenSemester(sem) }
                        .testTag("dir_semester_card_${sem.id}")
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(IndigoContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Folder, contentDescription = null, tint = IndigoPrimary, modifier = Modifier.size(22.dp))
                            }

                            Surface(
                                color = IndigoPrimary.copy(alpha = 0.1f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = sem.id,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = IndigoPrimary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = sem.titleEnglish,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )

                        Text(
                            text = "${semCourses.size} Masomo • ${semMaterials.size} Nyenzo",
                            style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark),
                            modifier = Modifier.padding(top = 2.dp)
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        // Material format pill tags
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = "📄 $pdfCount", fontSize = 10.sp, color = TextMutedDark)
                            Text(text = "🎬 $videoCount", fontSize = 10.sp, color = TextMutedDark)
                            Text(text = "🖼️ $photoCount", fontSize = 10.sp, color = TextMutedDark)
                        }
                    }
                }
            }
        }
    } else {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(filteredSemesters) { sem ->
                val semMaterials = materials.filter { it.semesterId == sem.id }
                val semCourses = courses.filter { it.semesterId == sem.id }

                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenSemester(sem) }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Folder, contentDescription = null, tint = IndigoPrimary, modifier = Modifier.size(32.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = "${sem.id}: ${sem.titleEnglish}", fontWeight = FontWeight.Bold)
                            Text(text = "${semCourses.size} Masomo • ${semMaterials.size} Faili", fontSize = 12.sp, color = TextSecondaryDark)
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = TextMutedDark)
                    }
                }
            }
        }
    }
}

@Composable
private fun SubjectFoldersView(
    semester: SemesterInfo,
    courses: List<CourseSubject>,
    materials: List<MaterialItem>,
    searchQuery: String,
    selectedCategory: MaterialDirectoryCategory,
    isGridView: Boolean,
    onOpenSubject: (CourseSubject) -> Unit,
    onBack: () -> Unit
) {
    val filteredCourses = courses.filter { course ->
        searchQuery.isBlank() || course.code.contains(searchQuery, ignoreCase = true) ||
                course.name.contains(searchQuery, ignoreCase = true) ||
                course.lecturer.contains(searchQuery, ignoreCase = true)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (isGridView) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filteredCourses) { course ->
                    val courseMaterials = materials.filter { it.courseId == course.id }
                    val pdfs = courseMaterials.count { it.type == MaterialType.DOCUMENT || it.type == MaterialType.NOTES }
                    val videos = courseMaterials.count { it.type == MaterialType.VIDEO }
                    val photos = courseMaterials.count { it.type == MaterialType.PHOTO }

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenSubject(course) }
                            .testTag("dir_subject_card_${course.id}")
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(course.colorHex)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.FolderShared, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Text(
                                text = course.code,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = IndigoPrimary)
                            )
                            Text(
                                text = course.name,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = course.lecturer,
                                style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark),
                                maxLines = 1,
                                modifier = Modifier.padding(top = 2.dp)
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(text = "📄 $pdfs", fontSize = 10.sp, color = TextMutedDark)
                                Text(text = "🎬 $videos", fontSize = 10.sp, color = TextMutedDark)
                                Text(text = "🖼️ $photos", fontSize = 10.sp, color = TextMutedDark)
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filteredCourses) { course ->
                    val courseMaterials = materials.filter { it.courseId == course.id }
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenSubject(course) }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color(course.colorHex)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(text = course.code.take(2), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = "${course.code}: ${course.name}", fontWeight = FontWeight.Bold)
                                Text(text = "${course.lecturer} • ${courseMaterials.size} Nyenzo", fontSize = 12.sp, color = TextSecondaryDark)
                            }
                            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = TextMutedDark)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SubjectMaterialsListingView(
    semester: SemesterInfo,
    subject: CourseSubject,
    materials: List<MaterialItem>,
    searchQuery: String,
    selectedCategory: MaterialDirectoryCategory,
    isPrivateUnlocked: Boolean,
    canDelete: Boolean = false,
    canUpload: Boolean = true,
    onDelete: (MaterialItem) -> Unit = {},
    onBookmark: (MaterialItem) -> Unit,
    onRequestUnlock: (MaterialItem) -> Unit,
    onUploadNew: () -> Unit,
    onPlayVideo: (MaterialItem) -> Unit,
    onOpenDocument: (MaterialItem) -> Unit,
    onDownload: (MaterialItem) -> Unit,
    onDeleteDownload: (MaterialItem) -> Unit,
    onSaveToPhone: (MaterialItem) -> Unit = {}
) {
    val filteredMaterials = materials.filter { item ->
        val matchSearch = searchQuery.isBlank() ||
                item.title.contains(searchQuery, ignoreCase = true) ||
                item.description.contains(searchQuery, ignoreCase = true)

        val matchCategory = when (selectedCategory) {
            MaterialDirectoryCategory.ALL -> true
            MaterialDirectoryCategory.PDF_DOCUMENTS -> item.type == MaterialType.DOCUMENT
            MaterialDirectoryCategory.VIDEOS -> item.type == MaterialType.VIDEO
            MaterialDirectoryCategory.AUDIOS -> item.type == MaterialType.AUDIO
            MaterialDirectoryCategory.PHOTOS -> item.type == MaterialType.PHOTO
            MaterialDirectoryCategory.NOTES -> item.type == MaterialType.NOTES
            MaterialDirectoryCategory.PRIVATE_FACULTY -> item.isFacultyOnly
        }

        matchSearch && matchCategory
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            // Subject Header Card
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = IndigoContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${subject.code} — ${subject.name}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = IndigoPrimary),
                            modifier = Modifier.weight(1f)
                        )
                        if (canUpload) {
                            IconButton(onClick = onUploadNew) {
                                Icon(Icons.Default.CloudUpload, contentDescription = "Pakia", tint = IndigoPrimary)
                            }
                        }
                    }
                    Text(
                        text = "Mhadhiri: ${subject.lecturer} • Mikopo: ${subject.credits} Credits",
                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                    )
                }
            }
        }

        items(filteredMaterials) { material ->
            val isRestricted = material.isFacultyOnly && !isPrivateUnlocked

            MaterialCard(
                material = material,
                canDelete = canDelete,
                onDelete = { onDelete(material) },
                onBookmark = { onBookmark(material) },
                onPlayVideo = { videoItem ->
                    if (isRestricted) onRequestUnlock(videoItem) else onPlayVideo(videoItem)
                },
                onOpenDocument = { docItem ->
                    if (isRestricted) onRequestUnlock(docItem) else onOpenDocument(docItem)
                },
                onDownload = { downloadItem ->
                    if (isRestricted) onRequestUnlock(downloadItem) else onDownload(downloadItem)
                },
                onDeleteDownload = { deleteItem -> onDeleteDownload(deleteItem) },
                onSaveToPhone = { saveItem ->
                    if (isRestricted) onRequestUnlock(saveItem) else onSaveToPhone(saveItem)
                }
            )
        }

        if (filteredMaterials.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Default.FolderZip, contentDescription = null, tint = TextMutedDark, modifier = Modifier.size(38.dp))
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(text = "Hakuna nyenzo zilizopatikana kwenye somo hili", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
