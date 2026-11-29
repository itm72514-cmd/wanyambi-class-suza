package com.example.ui.screens

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.ui.ClassroomViewModel
import com.example.ui.components.ResourceStatBadge
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SemesterGridManagementScreen(
    viewModel: ClassroomViewModel,
    onSemesterSelected: (semesterId: String) -> Unit = {},
    showTopBar: Boolean = false,
    modifier: Modifier = Modifier
) {
    val semesters by viewModel.semesters.collectAsState()
    val courses by viewModel.courses.collectAsState()
    val materials by viewModel.materials.collectAsState()
    val currentUser by viewModel.currentUser.collectAsState()

    val isAdmin = currentUser?.role?.isAdmin == true

    var editingSemester by remember { mutableStateOf<SemesterInfo?>(null) }
    var filterMode by remember { mutableIntStateOf(0) } // 0 = Zote, 1 = Zinazoonekana, 2 = Zilizofichwa

    val sortedSemesters = remember(semesters) {
        semesters.sortedWith(compareBy({ it.yearNumber }, { it.semesterNumber }))
    }

    val visibleCount = sortedSemesters.count { it.isVisible }
    val hiddenCount = sortedSemesters.count { !it.isVisible }

    val filteredSemesters = when (filterMode) {
        1 -> sortedSemesters.filter { it.isVisible }
        2 -> sortedSemesters.filter { !it.isVisible }
        else -> sortedSemesters
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            if (showTopBar) {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(IndigoPrimary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.GridView, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Mihula 6 ya Masomo",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = if (isAdmin) "Usimamizi wa Kuonekana & Marekebisho" else "Mwonekano Rasmi wa Mihula",
                                    style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark)
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = SurfaceLight)
                )
            }
        }
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 158.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(BackgroundLight)
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 20.dp)
        ) {
            // Header summary item
            item(span = { GridItemSpan(maxLineSpan) }) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = if (isAdmin) AcademicNavy else IndigoContainer),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (isAdmin) Icons.Default.Tune else Icons.Default.School,
                                    contentDescription = null,
                                    tint = if (isAdmin) AmberGold else IndigoPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isAdmin) "Jopo la Usimamizi wa Mihula 6" else "Mihula ya Miaka 3",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = if (isAdmin) Color.White else TextPrimaryDark
                                    )
                                )
                            }

                            Surface(
                                color = if (isAdmin) AmberGold else EmeraldAccent,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = "$visibleCount/6 HAI",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    ),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = if (isAdmin)
                                "Washa/zima uonekanaji au bofya 'Rekebisha' kubadili maelezo."
                            else
                                "Mihula yote 6 ya miaka mitatu iliyoidhinishwa.",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 11.sp,
                                color = if (isAdmin) Color(0xFFCBD5E1) else TextSecondaryDark
                            )
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        // Filter Chips
                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = filterMode == 0,
                                onClick = { filterMode = 0 },
                                label = { Text("Zote (6)") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = if (isAdmin) AmberGold else IndigoPrimary,
                                    selectedLabelColor = Color.White
                                )
                            )
                            FilterChip(
                                selected = filterMode == 1,
                                onClick = { filterMode = 1 },
                                label = { Text("Zinazoonekana ($visibleCount)") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = EmeraldAccent,
                                    selectedLabelColor = Color.White
                                )
                            )
                            if (isAdmin && hiddenCount > 0) {
                                FilterChip(
                                    selected = filterMode == 2,
                                    onClick = { filterMode = 2 },
                                    label = { Text("Zilizofichwa ($hiddenCount)") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = RoseAccent,
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // The 6 Semesters Grid Cards
            items(filteredSemesters) { semester ->
                val semCourses = courses.filter { it.semesterId == semester.id }
                val semMaterials = materials.filter { it.semesterId == semester.id }

                SemesterGridItemCard(
                    semester = semester,
                    coursesCount = semCourses.size,
                    materialsCount = semMaterials.size,
                    isAdmin = isAdmin,
                    onToggleVisibility = { viewModel.toggleSemesterVisibility(semester.id) },
                    onEditClick = { editingSemester = semester },
                    onClick = { onSemesterSelected(semester.id) }
                )
            }
        }
    }

    // Admin Edit Semester Dialog
    if (editingSemester != null) {
        val target = editingSemester!!
        EditSemesterDialog(
            semester = target,
            onDismiss = { editingSemester = null },
            onSave = { titleSwahili, titleEnglish, description ->
                viewModel.updateSemesterDetails(target.id, titleSwahili, titleEnglish, description)
                editingSemester = null
            }
        )
    }
}

@Composable
fun SemesterGridItemCard(
    semester: SemesterInfo,
    coursesCount: Int,
    materialsCount: Int,
    isAdmin: Boolean,
    onToggleVisibility: () -> Unit,
    onEditClick: () -> Unit,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (semester.isVisible) SurfaceLight else Color(0xFFF1F5F9).copy(alpha = 0.85f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (semester.isVisible) 3.dp else 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("semester_grid_card_${semester.id}")
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Header: ID badge + Visibility badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = when (semester.yearNumber) {
                        1 -> IndigoPrimary
                        2 -> EmeraldAccent
                        else -> AmberGold
                    },
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = semester.id,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        ),
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }

                // Visibility Status Badge
                Surface(
                    color = if (semester.isVisible) EmeraldContainer else Color(0xFFFFE4E6),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (semester.isVisible) EmeraldAccent else RoseAccent)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (semester.isVisible) "HAI" else "IMEZIMWA",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = if (semester.isVisible) EmeraldAccent else RoseAccent,
                                fontSize = 8.sp
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Year & Title
            Text(
                text = "Mwaka wa ${semester.yearNumber}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = TextSecondaryDark
                )
            )

            Text(
                text = "${semester.titleSwahili}",
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    color = TextPrimaryDark
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = semester.titleEnglish,
                style = MaterialTheme.typography.labelSmall.copy(color = TextMutedDark),
                maxLines = 1
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = semester.description,
                style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark, fontSize = 11.sp),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = SurfaceVariantLight)
            Spacer(modifier = Modifier.height(8.dp))

            // Resource count badges
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ResourceStatBadge(Icons.Default.MenuBook, "$coursesCount Masomo", IndigoPrimary)
                ResourceStatBadge(Icons.Default.Folder, "$materialsCount Nyenzo", EmeraldAccent)
            }

            // Admin Control Actions (Toggle Visibility & Edit)
            if (isAdmin) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = SurfaceVariantLight)
                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Visibility Toggle Switch
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable(onClick = onToggleVisibility)
                    ) {
                        Switch(
                            checked = semester.isVisible,
                            onCheckedChange = { onToggleVisibility() },
                            modifier = Modifier
                                .scale(0.7f)
                                .testTag("toggle_visibility_${semester.id}"),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = EmeraldAccent,
                                uncheckedThumbColor = Color.White,
                                uncheckedTrackColor = Color(0xFFCBD5E1)
                            )
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = if (semester.isVisible) "Wazi" else "Ficha",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = if (semester.isVisible) EmeraldAccent else RoseAccent,
                                fontSize = 10.sp
                            )
                        )
                    }

                    // Edit button
                    IconButton(
                        onClick = onEditClick,
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("edit_semester_button_${semester.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Rekebisha Muhula",
                            tint = IndigoPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            } else if (!semester.isVisible) {
                // Notice for students if semester is in draft
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    color = Color(0xFFFFE4E6),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Inasubiri kufunguliwa na Admin",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = RoseAccent,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        modifier = Modifier.padding(4.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun EditSemesterDialog(
    semester: SemesterInfo,
    onDismiss: () -> Unit,
    onSave: (titleSwahili: String, titleEnglish: String, description: String) -> Unit
) {
    var titleSwahili by remember { mutableStateOf(semester.titleSwahili) }
    var titleEnglish by remember { mutableStateOf(semester.titleEnglish) }
    var description by remember { mutableStateOf(semester.description) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.EditCalendar, contentDescription = null, tint = IndigoPrimary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Rekebisha ${semester.id} (Mwaka ${semester.yearNumber})", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Badilisha maelezo na mada za muhula huu zitakazoonekana kwa wanafunzi wote:",
                    style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark)
                )

                OutlinedTextField(
                    value = titleSwahili,
                    onValueChange = { titleSwahili = it },
                    label = { Text("Jina la Kiswahili (mf. Muhula wa 1)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_title_swahili_input")
                )

                OutlinedTextField(
                    value = titleEnglish,
                    onValueChange = { titleEnglish = it },
                    label = { Text("Jina la Kiingereza (mf. Semester 1)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_title_english_input")
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Maelezo & Lengo Kuu la Muhula") },
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth().testTag("edit_description_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (titleSwahili.isNotBlank()) {
                        onSave(titleSwahili.trim(), titleEnglish.trim(), description.trim())
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                enabled = titleSwahili.isNotBlank(),
                modifier = Modifier.testTag("save_semester_edit_button")
            ) {
                Text("Hifadhi Marekebisho", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Ghairi")
            }
        }
    )
}
