package com.example.ui.screens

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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.CourseSubject
import com.example.data.model.MaterialType
import com.example.data.model.SemesterInfo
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
    onUpload: (courseId: String, semesterId: String, title: String, desc: String, type: MaterialType, urlOrPath: String, isFacultyOnly: Boolean) -> Unit
) {
    var selectedSemesterId by remember { mutableStateOf(initialSemesterId) }
    var selectedCourseId by remember {
        mutableStateOf(initialCourseId ?: courses.firstOrNull { it.semesterId == initialSemesterId }?.id ?: "")
    }

    var selectedType by remember { mutableStateOf(MaterialType.VIDEO) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var urlOrPath by remember { mutableStateOf("") }
    var isFacultyOnly by remember { mutableStateOf(false) }

    var expandedSemester by remember { mutableStateOf(false) }
    var expandedCourse by remember { mutableStateOf(false) }

    val semesterCourses = courses.filter { it.semesterId == selectedSemesterId }
    val currentSelectedCourse = courses.find { it.id == selectedCourseId }
    val currentSelectedSemester = semesters.find { it.id == selectedSemesterId }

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
                // Category Selector (Video, Picha, Nothi)
                Text(
                    text = "Aina ya Nyenzo (Category):",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedType == MaterialType.VIDEO,
                        onClick = {
                            selectedType = MaterialType.VIDEO
                            if (urlOrPath.isBlank()) urlOrPath = "https://youtube.com/watch?v=sample_lecture"
                        },
                        label = { Text("Video") },
                        leadingIcon = { Icon(Icons.Default.PlayCircle, contentDescription = null, tint = RoseAccent) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = selectedType == MaterialType.PHOTO,
                        onClick = {
                            selectedType = MaterialType.PHOTO
                            if (urlOrPath.isBlank()) urlOrPath = "whiteboard_notes_diagram.jpg"
                        },
                        label = { Text("Picha") },
                        leadingIcon = { Icon(Icons.Default.Image, contentDescription = null, tint = IndigoPrimary) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = selectedType == MaterialType.NOTES || selectedType == MaterialType.DOCUMENT,
                        onClick = {
                            selectedType = MaterialType.NOTES
                            if (urlOrPath.isBlank()) urlOrPath = "lecture_notes_summary.pdf"
                        },
                        label = { Text("Nothi") },
                        leadingIcon = { Icon(Icons.Default.Description, contentDescription = null, tint = EmeraldAccent) },
                        modifier = Modifier.weight(1f)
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
                        label = { Text("Chagua Semester") },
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

                // Material Title
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Kichwa cha Nyenzo / Video") },
                    placeholder = { Text("Mfano: Video ya Misingi ya Arrays") },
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
                    placeholder = { Text("Eleza ni topic gani na faida ya nothi hizi") },
                    modifier = Modifier.fillMaxWidth()
                )

                // URL / File path
                OutlinedTextField(
                    value = urlOrPath,
                    onValueChange = { urlOrPath = it },
                    label = { Text(if (selectedType == MaterialType.VIDEO) "Kiungo cha Video (YouTube/Drive Link)" else "Jina la Faili / Kiungo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Faculty-only toggle for Admins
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
                                text = "Nyenzo ya Siri (Admin & Faculty Only)",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = "Wanafunzi hawawezi kuifungua (mfano: marking scheme au alama za mitihani)",
                                style = MaterialTheme.typography.bodySmall.copy(color = TextMutedDark)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isNotBlank() && selectedCourseId.isNotBlank()) {
                        onUpload(
                            selectedCourseId,
                            selectedSemesterId,
                            title.trim(),
                            description.trim().ifBlank { "Nyenzo ya masomo kwa ajili ya darasa." },
                            selectedType,
                            urlOrPath.trim().ifBlank { "resource_file" },
                            if (isAdmin) isFacultyOnly else false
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
