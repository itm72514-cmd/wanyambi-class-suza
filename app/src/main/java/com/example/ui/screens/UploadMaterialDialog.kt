package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CourseSubject
import com.example.data.model.MaterialType
import com.example.data.model.SemesterInfo
import com.example.data.repository.MediaStorageManager
import com.example.data.repository.PickedFileInfo
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UploadMaterialDialog(
    initialCourseId: String?,
    initialSemesterId: String,
    semesters: List<SemesterInfo>,
    courses: List<CourseSubject>,
    isAdmin: Boolean = false,
    onDismiss: () -> Unit,
    onUpload: (courseId: String, semesterId: String, title: String, desc: String, type: MaterialType, urlOrPath: String, isFacultyOnly: Boolean) -> Unit,
    onUploadDeviceFile: ((courseId: String, semesterId: String, title: String, desc: String, type: MaterialType, fileUri: Uri, isFacultyOnly: Boolean) -> Unit)? = null
) {
    val context = LocalContext.current
    var selectedSemesterId by remember { mutableStateOf(initialSemesterId) }
    var selectedCourseId by remember {
        mutableStateOf(initialCourseId ?: courses.firstOrNull { it.semesterId == initialSemesterId }?.id ?: "")
    }

    var selectedType by remember { mutableStateOf(MaterialType.VIDEO) }
    var useDevicePicker by remember { mutableStateOf(true) }
    var pickedFile by remember { mutableStateOf<PickedFileInfo?>(null) }

    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var urlOrPath by remember { mutableStateOf("") }
    var isFacultyOnly by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    var expandedSemester by remember { mutableStateOf(false) }
    var expandedCourse by remember { mutableStateOf(false) }

    val semesterCourses = courses.filter { it.semesterId == selectedSemesterId }
    val currentSelectedCourse = courses.find { it.id == selectedCourseId }
    val currentSelectedSemester = semesters.find { it.id == selectedSemesterId }

    fun handlePickedUri(uri: Uri?) {
        if (uri == null) return
        val info = MediaStorageManager.inspectUri(context, uri, selectedType)
        pickedFile = info
        selectedType = info.detectedType
        if (title.isBlank()) {
            title = info.fileName.substringBeforeLast('.').replace('_', ' ')
        }
        validationError = null
    }

    val openDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { handlePickedUri(it) }

    val visualMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { handlePickedUri(it) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CloudUpload, contentDescription = null, tint = EmeraldAccent)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Pakia Maudhui ya Darasa", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Aina ya Nyenzo:",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedType == MaterialType.VIDEO,
                        onClick = { selectedType = MaterialType.VIDEO },
                        label = { Text("Video") },
                        leadingIcon = { Icon(Icons.Default.PlayCircle, contentDescription = null, tint = RoseAccent, modifier = Modifier.size(16.dp)) }
                    )
                    FilterChip(
                        selected = selectedType == MaterialType.AUDIO,
                        onClick = { selectedType = MaterialType.AUDIO },
                        label = { Text("Sauti") },
                        leadingIcon = { Icon(Icons.Default.GraphicEq, contentDescription = null, tint = Color(0xFF0D9488), modifier = Modifier.size(16.dp)) }
                    )
                    FilterChip(
                        selected = selectedType == MaterialType.PHOTO,
                        onClick = { selectedType = MaterialType.PHOTO },
                        label = { Text("Picha") },
                        leadingIcon = { Icon(Icons.Default.Image, contentDescription = null, tint = IndigoPrimary, modifier = Modifier.size(16.dp)) }
                    )
                    FilterChip(
                        selected = selectedType == MaterialType.DOCUMENT,
                        onClick = { selectedType = MaterialType.DOCUMENT },
                        label = { Text("PDF/Doc") },
                        leadingIcon = { Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = IndigoPrimary, modifier = Modifier.size(16.dp)) }
                    )
                    FilterChip(
                        selected = selectedType == MaterialType.NOTES,
                        onClick = { selectedType = MaterialType.NOTES },
                        label = { Text("Nothi") },
                        leadingIcon = { Icon(Icons.Default.Description, contentDescription = null, tint = EmeraldAccent, modifier = Modifier.size(16.dp)) }
                    )
                }

                // Semester Dropdown
                ExposedDropdownMenuBox(
                    expanded = expandedSemester,
                    onExpandedChange = { expandedSemester = it }
                ) {
                    OutlinedTextField(
                        value = "${currentSelectedSemester?.titleSwahili ?: selectedSemesterId} (Mwaka ${currentSelectedSemester?.yearNumber ?: 1})",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Chagua Muhula") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedSemester) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )

                    ExposedDropdownMenu(
                        expanded = expandedSemester,
                        onDismissRequest = { expandedSemester = false }
                    ) {
                        semesters.forEach { sem ->
                            DropdownMenuItem(
                                text = { Text("${sem.titleSwahili} (${sem.titleEnglish}) - Mwaka ${sem.yearNumber}") },
                                onClick = {
                                    selectedSemesterId = sem.id
                                    selectedCourseId = courses.firstOrNull { it.semesterId == sem.id }?.id ?: ""
                                    expandedSemester = false
                                }
                            )
                        }
                    }
                }

                // Course Dropdown
                ExposedDropdownMenuBox(
                    expanded = expandedCourse,
                    onExpandedChange = { expandedCourse = it }
                ) {
                    OutlinedTextField(
                        value = if (currentSelectedCourse != null) "${currentSelectedCourse.code} - ${currentSelectedCourse.name}" else "Chagua Somo",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Chagua Somo Husika") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedCourse) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )

                    ExposedDropdownMenu(
                        expanded = expandedCourse,
                        onDismissRequest = { expandedCourse = false }
                    ) {
                        semesterCourses.forEach { c ->
                            DropdownMenuItem(
                                text = { Text("${c.code}: ${c.name}") },
                                onClick = {
                                    selectedCourseId = c.id
                                    expandedCourse = false
                                }
                            )
                        }
                    }
                }

                // Mode Switch: Device File vs Internet URL
                if (onUploadDeviceFile != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        FilterChip(
                            selected = useDevicePicker,
                            onClick = { useDevicePicker = true; validationError = null },
                            label = { Text("Faili ya Simu", fontSize = 12.sp) },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = !useDevicePicker,
                            onClick = { useDevicePicker = false; validationError = null },
                            label = { Text("Kiungo (URL)", fontSize = 12.sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (useDevicePicker && onUploadDeviceFile != null) {
                    OutlinedCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                when (selectedType) {
                                    MaterialType.PHOTO -> visualMediaLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    MaterialType.VIDEO -> visualMediaLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                                    MaterialType.AUDIO -> openDocLauncher.launch(arrayOf("audio/*"))
                                    MaterialType.DOCUMENT, MaterialType.NOTES -> openDocLauncher.launch(arrayOf("application/pdf", "*/*"))
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (pickedFile != null) Icons.Default.CheckCircle else Icons.Default.FolderOpen,
                                contentDescription = null,
                                tint = if (pickedFile != null) EmeraldAccent else IndigoPrimary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pickedFile?.fileName ?: "Bonyeza kuchagua faili kutoka simuni",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp
                                )
                                if (pickedFile != null) {
                                    Text(
                                        text = "${pickedFile!!.sizeMb} MB • ${pickedFile!!.mimeType}",
                                        fontSize = 11.sp,
                                        color = EmeraldAccent
                                    )
                                }
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = urlOrPath,
                        onValueChange = { urlOrPath = it; validationError = null },
                        label = { Text("Kiungo cha Mtandao (https://...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Material Title
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; validationError = null },
                    label = { Text("Kichwa cha Nyenzo *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("upload_title_input")
                )

                // Description
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Maelezo Mafupi") },
                    modifier = Modifier.fillMaxWidth()
                )

                if (isAdmin) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = isFacultyOnly,
                            onCheckedChange = { isFacultyOnly = it }
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Column {
                            Text(
                                text = "Nyenzo ya Siri (Admin & Wakufunzi)",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = "Wanafunzi wa kawaida hawawezi kuifungua",
                                style = MaterialTheme.typography.bodySmall.copy(color = TextMutedDark)
                            )
                        }
                    }
                }

                if (validationError != null) {
                    Text(
                        text = validationError ?: "",
                        color = RoseAccent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isBlank() || selectedCourseId.isBlank()) {
                        validationError = "Jaza kichwa na chagua somo."
                        return@Button
                    }
                    val desc = description.trim().ifBlank { "Nyenzo ya masomo kwa darasa." }
                    val facultyFlag = if (isAdmin) isFacultyOnly else false

                    if (useDevicePicker && onUploadDeviceFile != null) {
                        val file = pickedFile
                        if (file == null) {
                            validationError = "Chagua faili kutoka kwenye simu yako kwanza."
                            return@Button
                        }
                        onUploadDeviceFile(
                            selectedCourseId,
                            selectedSemesterId,
                            title.trim(),
                            desc,
                            selectedType,
                            file.uri,
                            facultyFlag
                        )
                    } else {
                        val url = urlOrPath.trim()
                        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
                            validationError = "Weka kiungo halali kinachoanza na https:// au http://"
                            return@Button
                        }
                        onUpload(
                            selectedCourseId,
                            selectedSemesterId,
                            title.trim(),
                            desc,
                            selectedType,
                            url,
                            facultyFlag
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent),
                enabled = title.isNotBlank() && selectedCourseId.isNotBlank(),
                modifier = Modifier.testTag("upload_confirm_button")
            ) {
                Text("Pakia Sasa", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Ghairi")
            }
        }
    )
}
