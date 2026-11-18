package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.CourseSubject
import com.example.ui.ClassroomViewModel
import com.example.ui.components.AddCourseDialog
import com.example.ui.components.EditCourseDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.*

/**
 * Dedicated Course/Subject Management interface where the Admin
 * can view, filter, add new subjects across all 6 semesters,
 * edit existing subjects, or delete them.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminCourseManagementDialog(
    viewModel: ClassroomViewModel,
    onDismiss: () -> Unit
) {
    val courses by viewModel.courses.collectAsState()
    val semesters by viewModel.semesters.collectAsState()

    var selectedSemesterFilter by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var targetSemesterForAdd by remember { mutableStateOf("Y1S1") }
    var editingCourse by remember { mutableStateOf<CourseSubject?>(null) }

    val filteredCourses = courses.filter { course ->
        val matchesSemester = selectedSemesterFilter == null || course.semesterId == selectedSemesterFilter
        val matchesSearch = searchQuery.isBlank() ||
                course.code.contains(searchQuery, ignoreCase = true) ||
                course.name.contains(searchQuery, ignoreCase = true) ||
                course.lecturer.contains(searchQuery, ignoreCase = true)
        matchesSemester && matchesSearch
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = "Usimamizi wa Masomo (Courses)",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "Jumla: Masomo ${courses.size} kwenye Mihula 6",
                                style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark)
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Funga")
                        }
                    },
                    actions = {
                        Button(
                            onClick = {
                                targetSemesterForAdd = selectedSemesterFilter ?: "Y1S1"
                                showAddDialog = true
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .testTag("admin_dialog_add_course_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Somo Jipya", fontWeight = FontWeight.Bold, fontSize = 12.sp)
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
                // Search Field
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Tafuta somo kwa kodi, jina au mhadhiri...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "Futa")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = SurfaceLight,
                        unfocusedContainerColor = SurfaceLight
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .testTag("admin_course_search_input")
                )

                // Semester Filter Chips
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        FilterChip(
                            selected = selectedSemesterFilter == null,
                            onClick = { selectedSemesterFilter = null },
                            label = { Text("Mihula Yote (${courses.size})") }
                        )
                    }
                    items(semesters) { sem ->
                        val count = courses.count { it.semesterId == sem.id }
                        FilterChip(
                            selected = selectedSemesterFilter == sem.id,
                            onClick = { selectedSemesterFilter = sem.id },
                            label = { Text("${sem.id} ($count)") }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Course List
                if (filteredCourses.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp)
                    ) {
                        EmptyStateCard(
                            title = "Hakuna masomo yaliyopatikana",
                            message = if (searchQuery.isNotBlank())
                                "Hakuna somo linalolingana na '$searchQuery'. Jaribu kutafuta neno lingine."
                            else
                                "Muhula huu hauna masomo bado. Bonyeza 'Somo Jipya' juu kuongeza somo."
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredCourses, key = { it.id }) { course ->
                            CourseManagementCard(
                                course = course,
                                onEdit = { editingCourse = course },
                                onDelete = { viewModel.deleteCourseSubject(course.id) }
                            )
                        }

                        item {
                            Spacer(modifier = Modifier.height(12.dp))
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddCourseDialog(
            semesterId = targetSemesterForAdd,
            onDismiss = { showAddDialog = false },
            onAdd = { code, name, lecturer, credits, desc ->
                viewModel.addCourseSubject(targetSemesterForAdd, code, name, lecturer, credits, desc)
                showAddDialog = false
            }
        )
    }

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
}

@Composable
fun CourseManagementCard(
    course: CourseSubject,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceLight),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_course_card_${course.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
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
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        color = SurfaceVariantLight,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = course.semesterId,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = TextSecondaryDark
                            ),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Text(
                    text = "${course.credits} Credits",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = TextMutedDark
                    )
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = course.name,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = TextPrimaryDark
                )
            )

            Text(
                text = "Mhadhiri: ${course.lecturer}",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = FontWeight.Medium,
                    color = TextSecondaryDark
                ),
                modifier = Modifier.padding(top = 2.dp)
            )

            if (course.description.isNotBlank()) {
                Text(
                    text = course.description,
                    style = MaterialTheme.typography.bodySmall.copy(color = TextMutedDark),
                    maxLines = 2,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = SurfaceVariantLight)
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onDelete,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = RoseAccent),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("admin_delete_course_${course.id}")
                ) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Futa", fontSize = 11.sp)
                }

                Spacer(modifier = Modifier.width(8.dp))

                Button(
                    onClick = onEdit,
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("admin_edit_course_${course.id}")
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Hariri Somo", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
