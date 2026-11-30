package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.ui.ClassroomViewModel
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class MeetingChronologicalFilter(val label: String) {
    ALL("Mikutano Yote"),
    UPCOMING("Inayokuja"),
    LIVE("Moja kwa Moja (Live)"),
    TODAY("Leo"),
    PAST("Iliyopita")
}

data class ChronologicalMeetingSections(
    val liveMeetings: List<ClassMeeting>,
    val todayMeetings: List<ClassMeeting>,
    val tomorrowMeetings: List<ClassMeeting>,
    val upcomingFutureMeetings: List<ClassMeeting>,
    val pastMeetings: List<ClassMeeting>
)

fun partitionChronologicalMeetings(meetings: List<ClassMeeting>): ChronologicalMeetingSections {
    val distinctMeetings = meetings.distinctBy {
        it.id.ifBlank { "${it.title}_${it.scheduledDateEpochMs}" }
    }
    val live = mutableListOf<ClassMeeting>()
    val today = mutableListOf<ClassMeeting>()
    val tomorrow = mutableListOf<ClassMeeting>()
    val future = mutableListOf<ClassMeeting>()
    val past = mutableListOf<ClassMeeting>()

    for (meeting in distinctMeetings) {
        when {
            meeting.isLive -> live.add(meeting)
            meeting.isCompleted || meeting.dateDisplay.contains("Jana", ignoreCase = true) -> past.add(meeting)
            meeting.dateDisplay.contains("Leo", ignoreCase = true) -> today.add(meeting)
            meeting.dateDisplay.contains("Kesho", ignoreCase = true) -> tomorrow.add(meeting)
            else -> future.add(meeting)
        }
    }

    return ChronologicalMeetingSections(
        liveMeetings = live,
        todayMeetings = today,
        tomorrowMeetings = tomorrow,
        upcomingFutureMeetings = future,
        pastMeetings = past
    )
}

@Composable
fun ChronologicalMeetingsView(
    viewModel: ClassroomViewModel,
    modifier: Modifier = Modifier
) {
    val meetings by viewModel.meetings.collectAsState()
    val currentUser by viewModel.currentUser.collectAsState()
    val courses by viewModel.courses.collectAsState()
    val context = LocalContext.current

    var selectedFilter by remember { mutableStateOf(MeetingChronologicalFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCourseFilter by remember { mutableStateOf<String?>(null) }
    var showScheduleDialog by remember { mutableStateOf(false) }
    var selectedMeetingForTranscription by remember { mutableStateOf<ClassMeeting?>(null) }
    var selectedMeetingForInAppRoom by remember { mutableStateOf<ClassMeeting?>(null) }

    val isAdminOrCr = currentUser?.role?.isAdmin == true || currentUser?.role == UserRole.CR

    // Chronologically sorted meetings list
    val sortedMeetings = remember(meetings) {
        meetings.sortedBy { it.scheduledDateEpochMs }
    }

    // Filtered meetings
    val filteredMeetings = remember(sortedMeetings, selectedFilter, searchQuery, selectedCourseFilter) {
        val now = System.currentTimeMillis()
        val calendarToday = Calendar.getInstance()
        val todayYear = calendarToday.get(Calendar.YEAR)
        val todayDay = calendarToday.get(Calendar.DAY_OF_YEAR)

        sortedMeetings.filter { meeting ->
            val matchSearch = searchQuery.isBlank() ||
                    meeting.title.contains(searchQuery, ignoreCase = true) ||
                    meeting.description.contains(searchQuery, ignoreCase = true) ||
                    meeting.hostName.contains(searchQuery, ignoreCase = true) ||
                    (meeting.courseCode?.contains(searchQuery, ignoreCase = true) == true)

            val matchCourse = selectedCourseFilter == null ||
                    meeting.courseCode == null ||
                    meeting.courseCode.contains(selectedCourseFilter ?: "", ignoreCase = true)

            val meetingCal = Calendar.getInstance().apply { timeInMillis = meeting.scheduledDateEpochMs }
            val isMeetingToday = meetingCal.get(Calendar.YEAR) == todayYear && meetingCal.get(Calendar.DAY_OF_YEAR) == todayDay

            val matchCategory = when (selectedFilter) {
                MeetingChronologicalFilter.ALL -> true
                MeetingChronologicalFilter.LIVE -> meeting.isLive
                MeetingChronologicalFilter.TODAY -> isMeetingToday || meeting.dateDisplay.contains("Leo", ignoreCase = true)
                MeetingChronologicalFilter.UPCOMING -> !meeting.isCompleted && (!meeting.isLive || isMeetingToday)
                MeetingChronologicalFilter.PAST -> meeting.isCompleted || (meeting.scheduledDateEpochMs < now && !meeting.isLive && !isMeetingToday)
            }

            matchSearch && matchCourse && matchCategory
        }
    }

    // Mutually exclusive section group splits for chronological timeline (prevents duplicate LazyColumn keys)
    val sections = remember(filteredMeetings) {
        partitionChronologicalMeetings(filteredMeetings)
    }
    val liveMeetings = sections.liveMeetings
    val todayMeetings = sections.todayMeetings
    val tomorrowMeetings = sections.tomorrowMeetings
    val upcomingFutureMeetings = sections.upcomingFutureMeetings
    val pastMeetings = sections.pastMeetings

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Spacer(modifier = Modifier.height(12.dp))
                // Hero Header Card
                ChronologicalHeroCard(
                    totalCount = meetings.size,
                    liveCount = meetings.count { it.isLive },
                    upcomingCount = meetings.count { !it.isCompleted && !it.isLive },
                    isAdmin = isAdminOrCr,
                    onScheduleClick = { showScheduleDialog = true }
                )
            }

            // Search Bar & Filter Chips
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Tafuta mada ya mkutano, somo, au mwalimu...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextMutedDark) },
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
                        .testTag("meeting_search_input")
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Chronological filter chips row (scrollable so all 5 filters including PAST are accessible)
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(MeetingChronologicalFilter.values(), key = { "filter_${it.name}" }) { filter ->
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter },
                            label = { Text(filter.label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                            leadingIcon = if (filter == MeetingChronologicalFilter.LIVE) {
                                {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(RoseAccent)
                                    )
                                }
                            } else null,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = IndigoPrimary,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.testTag("meeting_filter_${filter.name.lowercase()}")
                        )
                    }
                }
            }

            // --- SECTION 1: Live Meetings (Highest Chronological Priority) ---
            if (liveMeetings.isNotEmpty()) {
                item {
                    SectionHeaderWithBadge(
                        title = "Inaendelea Sasa (Live Right Now)",
                        badgeText = "${liveMeetings.size} LIVE",
                        badgeColor = RoseAccent,
                        icon = Icons.Default.RadioButtonChecked
                    )
                }
                items(liveMeetings, key = { "live_${it.id}" }) { meeting ->
                    ChronologicalMeetingCard(
                        meeting = meeting,
                        isAdmin = isAdminOrCr,
                        onJoin = {
                            selectedMeetingForInAppRoom = meeting
                        },
                        onCopyLink = { copyToClipboard(context, meeting.meetLink) },
                        onAddToCalendar = { addMeetingToCalendar(context, meeting) },
                        onTranscribe = { selectedMeetingForTranscription = meeting },
                        onToggleLive = { viewModel.toggleMeetingLive(meeting.id, !meeting.isLive) },
                        onToggleCompleted = { viewModel.toggleMeetingCompleted(meeting.id, !meeting.isCompleted) },
                        onDelete = { viewModel.deleteMeeting(meeting.id) }
                    )
                }
            }

            // --- SECTION 2: Today's Chronological Meetings ---
            if (todayMeetings.isNotEmpty()) {
                item {
                    SectionHeaderWithBadge(
                        title = "Mikutano ya Leo (Today's Sessions)",
                        badgeText = "${todayMeetings.size} LEO",
                        badgeColor = AmberGold,
                        icon = Icons.Default.Today
                    )
                }
                items(todayMeetings, key = { "today_${it.id}" }) { meeting ->
                    ChronologicalMeetingCard(
                        meeting = meeting,
                        isAdmin = isAdminOrCr,
                        onJoin = {
                            selectedMeetingForInAppRoom = meeting
                        },
                        onCopyLink = { copyToClipboard(context, meeting.meetLink) },
                        onAddToCalendar = { addMeetingToCalendar(context, meeting) },
                        onTranscribe = { selectedMeetingForTranscription = meeting },
                        onToggleLive = { viewModel.toggleMeetingLive(meeting.id, !meeting.isLive) },
                        onToggleCompleted = { viewModel.toggleMeetingCompleted(meeting.id, !meeting.isCompleted) },
                        onDelete = { viewModel.deleteMeeting(meeting.id) }
                    )
                }
            }

            // --- SECTION 3: Tomorrow's Chronological Meetings ---
            if (tomorrowMeetings.isNotEmpty()) {
                item {
                    SectionHeaderWithBadge(
                        title = "Mikutano ya Kesho (Tomorrow)",
                        badgeText = "${tomorrowMeetings.size} KESHO",
                        badgeColor = IndigoPrimary,
                        icon = Icons.Default.Event
                    )
                }
                items(tomorrowMeetings, key = { "tomorrow_${it.id}" }) { meeting ->
                    ChronologicalMeetingCard(
                        meeting = meeting,
                        isAdmin = isAdminOrCr,
                        onJoin = {
                            selectedMeetingForInAppRoom = meeting
                        },
                        onCopyLink = { copyToClipboard(context, meeting.meetLink) },
                        onAddToCalendar = { addMeetingToCalendar(context, meeting) },
                        onTranscribe = { selectedMeetingForTranscription = meeting },
                        onToggleLive = { viewModel.toggleMeetingLive(meeting.id, !meeting.isLive) },
                        onToggleCompleted = { viewModel.toggleMeetingCompleted(meeting.id, !meeting.isCompleted) },
                        onDelete = { viewModel.deleteMeeting(meeting.id) }
                    )
                }
            }

            // --- SECTION 4: Future Upcoming Chronological Meetings ---
            if (upcomingFutureMeetings.isNotEmpty()) {
                item {
                    SectionHeaderWithBadge(
                        title = "Mikutano Ijayo (Upcoming Dates)",
                        badgeText = "${upcomingFutureMeetings.size}",
                        badgeColor = EmeraldAccent,
                        icon = Icons.Default.DateRange
                    )
                }
                items(upcomingFutureMeetings, key = { "future_${it.id}" }) { meeting ->
                    ChronologicalMeetingCard(
                        meeting = meeting,
                        isAdmin = isAdminOrCr,
                        onJoin = {
                            selectedMeetingForInAppRoom = meeting
                        },
                        onCopyLink = { copyToClipboard(context, meeting.meetLink) },
                        onAddToCalendar = { addMeetingToCalendar(context, meeting) },
                        onTranscribe = { selectedMeetingForTranscription = meeting },
                        onToggleLive = { viewModel.toggleMeetingLive(meeting.id, !meeting.isLive) },
                        onToggleCompleted = { viewModel.toggleMeetingCompleted(meeting.id, !meeting.isCompleted) },
                        onDelete = { viewModel.deleteMeeting(meeting.id) }
                    )
                }
            }

            // --- SECTION 5: Past Completed Archive ---
            if (pastMeetings.isNotEmpty() && (selectedFilter == MeetingChronologicalFilter.ALL || selectedFilter == MeetingChronologicalFilter.PAST)) {
                item {
                    SectionHeaderWithBadge(
                        title = "Mikutano Iliyopita (Past Archive)",
                        badgeText = "${pastMeetings.size} ILIPIKWA",
                        badgeColor = TextMutedDark,
                        icon = Icons.Default.History
                    )
                }
                items(pastMeetings, key = { "past_${it.id}" }) { meeting ->
                    ChronologicalMeetingCard(
                        meeting = meeting,
                        isAdmin = isAdminOrCr,
                        isArchived = true,
                        onJoin = {
                            selectedMeetingForInAppRoom = meeting
                        },
                        onCopyLink = { copyToClipboard(context, meeting.meetLink) },
                        onAddToCalendar = { addMeetingToCalendar(context, meeting) },
                        onTranscribe = { selectedMeetingForTranscription = meeting },
                        onToggleLive = { viewModel.toggleMeetingLive(meeting.id, !meeting.isLive) },
                        onToggleCompleted = { viewModel.toggleMeetingCompleted(meeting.id, !meeting.isCompleted) },
                        onDelete = { viewModel.deleteMeeting(meeting.id) }
                    )
                }
            }

            if (filteredMeetings.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Default.EventBusy, contentDescription = null, tint = TextMutedDark, modifier = Modifier.size(48.dp))
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Hakuna mikutano iliyopatikana",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "Mikutano mipya ikiratibiwa na mwalimu au kiongozi itaonekana hapa kwa mpangilio wa tarehe.",
                                style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark),
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(48.dp))
            }
        }

        // Floating Action Button for Admins & CRs
        if (isAdminOrCr) {
            FloatingActionButton(
                onClick = { showScheduleDialog = true },
                containerColor = IndigoPrimary,
                contentColor = Color.White,
                shape = CircleShape,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp)
                    .testTag("fab_schedule_meeting")
            ) {
                Icon(Icons.Default.AddComment, contentDescription = "Ratiba Mkutano")
            }
        }
    }

    // Admin Meeting Scheduler Dialog
    if (showScheduleDialog) {
        AdminScheduleMeetingDialog(
            courses = courses,
            onDismiss = { showScheduleDialog = false },
            onConfirm = { title, desc, date, time, duration, platform, link, courseCode, requireHostApproval ->
                viewModel.scheduleMeeting(
                    title = title,
                    description = desc,
                    date = date,
                    time = time,
                    duration = duration,
                    platform = platform,
                    link = link,
                    courseCode = courseCode,
                    context = context,
                    requireHostApproval = requireHostApproval
                )
                showScheduleDialog = false
            }
        )
    }

    if (selectedMeetingForTranscription != null) {
        MeetingTranscriptionDialog(
            meeting = selectedMeetingForTranscription!!,
            viewModel = viewModel,
            onDismiss = { selectedMeetingForTranscription = null }
        )
    }

    if (selectedMeetingForInAppRoom != null) {
        InAppLiveMeetingRoomDialog(
            meeting = selectedMeetingForInAppRoom!!,
            viewModel = viewModel,
            onDismiss = { selectedMeetingForInAppRoom = null }
        )
    }
}

@Composable
private fun ChronologicalHeroCard(
    totalCount: Int,
    liveCount: Int,
    upcomingCount: Int,
    isAdmin: Boolean,
    onScheduleClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = IndigoContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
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
                        Icon(Icons.Default.VideoCameraFront, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Ratiba ya Mikutano (Schedule)",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = IndigoPrimary)
                        )
                        Text(
                            text = "Mpangilio wa tarehe na saa za mikutano",
                            style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark)
                        )
                    }
                }

                if (isAdmin) {
                    FilledTonalButton(
                        onClick = onScheduleClick,
                        colors = ButtonDefaults.filledTonalButtonColors(containerColor = IndigoPrimary, contentColor = Color.White),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("hero_schedule_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Ratiba", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Metrics row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricChip(label = "Jumla", count = totalCount, color = IndigoPrimary, modifier = Modifier.weight(1f))
                MetricChip(label = "Moja kwa Moja", count = liveCount, color = RoseAccent, modifier = Modifier.weight(1f))
                MetricChip(label = "Inayokuja", count = upcomingCount, color = EmeraldAccent, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun MetricChip(label: String, count: Int, color: Color, modifier: Modifier = Modifier) {
    Surface(
        color = SurfaceLight,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = "$count", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = color)
            Text(text = label, fontSize = 10.sp, color = TextSecondaryDark, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun SectionHeaderWithBadge(
    title: String,
    badgeText: String,
    badgeColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(imageVector = icon, contentDescription = null, tint = badgeColor, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = TextPrimaryDark)
            )
        }

        Surface(
            color = badgeColor.copy(alpha = 0.15f),
            shape = RoundedCornerShape(6.dp)
        ) {
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelSmall.copy(color = badgeColor, fontWeight = FontWeight.Bold),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
fun ChronologicalMeetingCard(
    meeting: ClassMeeting,
    isAdmin: Boolean,
    isArchived: Boolean = false,
    onJoin: () -> Unit,
    onCopyLink: () -> Unit,
    onAddToCalendar: () -> Unit,
    onTranscribe: (() -> Unit)? = null,
    onToggleLive: () -> Unit,
    onToggleCompleted: () -> Unit,
    onDelete: () -> Unit
) {
    var showAdminMenu by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val platformColor = when {
        meeting.platform.contains("Google", ignoreCase = true) -> Color(0xFF0F9D58) // Google Teal/Green
        meeting.platform.contains("Zoom", ignoreCase = true) -> Color(0xFF2D8CFF)   // Zoom Blue
        meeting.platform.contains("Teams", ignoreCase = true) -> Color(0xFF5059C9)  // Teams Purple
        else -> IndigoPrimary
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (meeting.isLive) RoseContainer.copy(alpha = 0.35f) else SurfaceLight
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (meeting.isLive) 4.dp else 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onJoin() }
            .then(
                if (meeting.isLive) Modifier.border(1.5.dp, RoseAccent, RoundedCornerShape(16.dp))
                else Modifier
            )
            .testTag("meeting_card_${meeting.id}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header Row: Date Badge, Platform & Admin More Menu
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Chronological Date & Time Pill
                    Surface(
                        color = if (meeting.isLive) RoseAccent else IndigoPrimary,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = if (meeting.isLive) Icons.Default.RadioButtonChecked else Icons.Default.Schedule,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "${meeting.dateDisplay} • ${meeting.timeDisplay}",
                                style = MaterialTheme.typography.labelSmall.copy(color = Color.White, fontWeight = FontWeight.Bold)
                            )
                        }
                    }

                    // Platform Tag
                    Surface(
                        color = platformColor.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = meeting.platform,
                            style = MaterialTheme.typography.labelSmall.copy(color = platformColor, fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    // Course Code if available
                    if (!meeting.courseCode.isNullOrBlank()) {
                        Surface(
                            color = SurfaceVariantLight,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = meeting.courseCode,
                                style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark, fontWeight = FontWeight.SemiBold),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                // Admin drop down menu
                if (isAdmin) {
                    Box {
                        IconButton(
                            onClick = { showAdminMenu = true },
                            modifier = Modifier
                                .size(28.dp)
                                .testTag("meeting_admin_menu_${meeting.id}")
                        ) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Chaguzi za Admin", tint = TextMutedDark)
                        }

                        DropdownMenu(
                            expanded = showAdminMenu,
                            onDismissRequest = { showAdminMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(if (meeting.isLive) "Sitisha Kikao cha Live" else "Anzisha Moja kwa Moja (Live)") },
                                leadingIcon = { Icon(Icons.Default.LiveTv, contentDescription = null, tint = RoseAccent) },
                                onClick = {
                                    showAdminMenu = false
                                    onToggleLive()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (meeting.isCompleted) "Rejesha kwenye Ratiba" else "Weka Alama: Kimekamilika") },
                                leadingIcon = { Icon(Icons.Default.CheckCircle, contentDescription = null, tint = EmeraldAccent) },
                                onClick = {
                                    showAdminMenu = false
                                    onToggleCompleted()
                                }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Futa Mkutano", color = RoseAccent) },
                                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = RoseAccent) },
                                onClick = {
                                    showAdminMenu = false
                                    showDeleteConfirm = true
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Meeting Title
            Text(
                text = meeting.title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = if (isArchived) TextSecondaryDark else TextPrimaryDark
                )
            )

            // Meeting Description
            if (meeting.description.isNotBlank()) {
                Text(
                    text = meeting.description,
                    style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryDark),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Duration & Host Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Timelapse, contentDescription = null, tint = TextMutedDark, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = meeting.duration,
                    style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark)
                )

                Spacer(modifier = Modifier.width(16.dp))
                Icon(Icons.Default.AccountCircle, contentDescription = null, tint = TextMutedDark, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Mwenyeji: ${meeting.hostName}",
                    style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Action Buttons Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val hasExternalHttps = !meeting.platform.contains("Classroom Live", ignoreCase = true) &&
                    meeting.meetLink.startsWith("https://", ignoreCase = true)
                // Primary Action: Join Meeting
                Button(
                    onClick = onJoin,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (meeting.isLive) RoseAccent else IndigoPrimary
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("meeting_join_button_${meeting.id}")
                ) {
                    Icon(
                        imageVector = if (meeting.isLive) Icons.Default.Sensors else Icons.Default.VideoCall,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (meeting.isLive) "Jiunge Live" else "Ingia Chumbani",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }

                // Quick Admin Live Toggle Button (Washa / Zima Mkutano)
                if (isAdmin) {
                    FilledTonalButton(
                        onClick = onToggleLive,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (meeting.isLive) RoseContainer else SurfaceVariantLight,
                            contentColor = if (meeting.isLive) RoseAccent else IndigoPrimary
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier
                            .weight(0.8f)
                            .testTag("meeting_quick_live_toggle_${meeting.id}")
                    ) {
                        Icon(
                            imageVector = if (meeting.isLive) Icons.Default.StopCircle else Icons.Default.PlayCircle,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(if (meeting.isLive) "Zima" else "Washa", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // Secondary Action: Copy Link
                OutlinedButton(
                    onClick = onCopyLink,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp),
                    modifier = Modifier
                        .weight(0.7f)
                        .testTag("meeting_copy_link_${meeting.id}")
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(2.dp))
                    Text("Nakili", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }

                // Add to Calendar
                IconButton(
                    onClick = onAddToCalendar,
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("meeting_add_calendar_${meeting.id}")
                ) {
                    Icon(Icons.Default.CalendarMonth, contentDescription = "Ongeza Kalenda", tint = IndigoPrimary, modifier = Modifier.size(18.dp))
                }

                // Transcribe discussion / meeting speech to Firestore
                if (onTranscribe != null) {
                    IconButton(
                        onClick = onTranscribe,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("meeting_transcribe_${meeting.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = "Rekodi & Nakili Mazungumzo",
                            tint = RoseAccent
                        )
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Futa Mkutano?") },
            text = { Text("Je, una uhakika unataka kufuta mkutano wa '${meeting.title}' kwenye ratiba ya wanafunzi?") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RoseAccent)
                ) {
                    Text("Futa Kabisa")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Ghairi")
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminScheduleMeetingDialog(
    courses: List<CourseSubject>,
    onDismiss: () -> Unit,
    onConfirm: (
        title: String,
        desc: String,
        date: String,
        time: String,
        duration: String,
        platform: String,
        link: String,
        courseCode: String?,
        requireHostApproval: Boolean
    ) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var selectedDate by remember { mutableStateOf("Leo") }
    var usePresetTime by remember { mutableStateOf(true) }
    var selectedTime by remember { mutableStateOf("16:30 Jioni") }
    var customTimeInput by remember { mutableStateOf("") }
    var selectedDuration by remember { mutableStateOf("Dakika 60") }
    var selectedPlatform by remember { mutableStateOf("Classroom Live (Ndani ya App)") }
    var meetLink by remember { mutableStateOf("wanyambi-live-room") }
    var selectedCourseCode by remember { mutableStateOf("Masomo Yote") }
    var requireHostApproval by remember { mutableStateOf(false) }

    val datePresets = listOf("Leo", "Kesho", "Siku 2 Zijazo", "Wiki Ijayo")
    val timePresets = listOf("08:30 Asubuhi", "10:00 Asubuhi", "12:00 Mchana", "14:00 Mchana", "16:30 Jioni", "19:00 Usiku")
    val platformPresets = listOf("Classroom Live (Ndani ya App)", "Google Meet", "Zoom", "Microsoft Teams")
    val durationPresets = listOf("Dakika 30", "Dakika 45", "Dakika 60", "Dakika 90", "Masaa 2")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AddComment, contentDescription = null, tint = IndigoPrimary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Ratiba Mkutano Mpya", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Mada ya Mkutano *") },
                    placeholder = { Text("k.m. Mazoezi ya Mifugo na Lishe") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_meeting_title_input")
                )

                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Agenda na Maelezo ya Kikao") },
                    placeholder = { Text("Agenda: Kupitia maswali na majibu...") },
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_meeting_desc_input")
                )

                // Date Selection Chips (Strict Selection)
                Text("Chagua Tarehe:", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    datePresets.forEach { preset ->
                        FilterChip(
                            selected = selectedDate == preset,
                            onClick = { selectedDate = preset },
                            label = { Text(preset, fontSize = 11.sp) },
                            modifier = Modifier.testTag("date_preset_$preset")
                        )
                    }
                }

                // Time Selection: Chips or Custom Time Input
                Text("Saa ya Kuanza (Chagua au Andika Maalum):", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = usePresetTime,
                        onClick = { usePresetTime = true },
                        label = { Text("Chagua Saa", fontSize = 11.sp) }
                    )
                    FilterChip(
                        selected = !usePresetTime,
                        onClick = { usePresetTime = false },
                        label = { Text("Andika Saa Maalum", fontSize = 11.sp) }
                    )
                }

                if (usePresetTime) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        timePresets.chunked(3).forEach { rowPresets ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                rowPresets.forEach { preset ->
                                    FilterChip(
                                        selected = selectedTime == preset,
                                        onClick = { selectedTime = preset },
                                        label = { Text(preset, fontSize = 11.sp) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = customTimeInput,
                        onValueChange = {
                            customTimeInput = it
                            if (it.isNotBlank()) selectedTime = it
                        },
                        label = { Text("Weka Saa Maalum (k.m. 15:45 Jioni)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("custom_meeting_time_input")
                    )
                }

                // Platform Selection
                Text("Jukwaa la Mkutano:", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    platformPresets.take(2).forEach { p ->
                        FilterChip(
                            selected = selectedPlatform == p,
                            onClick = {
                                selectedPlatform = p
                                meetLink = if (p.contains("Classroom Live")) {
                                    "wanyambi-live-room"
                                } else if (meetLink == "wanyambi-live-room") {
                                    ""
                                } else {
                                    meetLink
                                }
                            },
                            label = { Text(p, fontSize = 10.sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    platformPresets.drop(2).forEach { p ->
                        FilterChip(
                            selected = selectedPlatform == p,
                            onClick = {
                                selectedPlatform = p
                                if (meetLink == "wanyambi-live-room") meetLink = ""
                            },
                            label = { Text(p, fontSize = 10.sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Meeting Link Input (only if not Classroom Live)
                if (!selectedPlatform.contains("Classroom Live")) {
                    OutlinedTextField(
                        value = meetLink,
                        onValueChange = { meetLink = it },
                        label = { Text("Kiungo cha Kujiunga (HTTPS)") },
                        placeholder = { Text("Bandika kiungo halisi cha https://...") },
                        supportingText = {
                            Text(
                                "Ukiacha wazi, mkutano utafunguka moja kwa moja kwenye Chumba cha App.",
                                fontSize = 10.sp
                            )
                        },
                        leadingIcon = { Icon(Icons.Default.Link, contentDescription = null, tint = IndigoPrimary) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dialog_meeting_link_input")
                    )
                }

                // Course association
                Text("Somo Husika (Hiari):", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val quickCourseCodes = listOf("Masomo Yote", "AHP 101", "AHP 105", "AHP 204")
                    quickCourseCodes.forEach { code ->
                        FilterChip(
                            selected = selectedCourseCode == code,
                            onClick = { selectedCourseCode = code },
                            label = { Text(code, fontSize = 11.sp) }
                        )
                    }
                }

                // Host Waiting Room (Lobby) Toggle
                Surface(
                    color = IndigoContainer.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Idhinisha Kabla ya Kuingia (Lobby)",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "Admin akubali mshiriki mmoja au aruhusu wote",
                                fontSize = 10.sp,
                                color = TextSecondaryDark
                            )
                        }
                        Switch(
                            checked = requireHostApproval,
                            onCheckedChange = { requireHostApproval = it },
                            modifier = Modifier.testTag("dialog_meeting_lobby_switch")
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val finalTime = if (!usePresetTime && customTimeInput.isNotBlank()) customTimeInput.trim() else selectedTime
                    if (title.isNotBlank()) {
                        val finalLink = if (selectedPlatform.contains("Classroom Live")) "wanyambi-live-room" else meetLink.trim()
                        onConfirm(
                            title.trim(),
                            desc.trim(),
                            selectedDate,
                            finalTime,
                            selectedDuration,
                            selectedPlatform,
                            finalLink,
                            selectedCourseCode,
                            requireHostApproval
                        )
                    }
                },
                enabled = title.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                modifier = Modifier.testTag("dialog_schedule_confirm_button")
            ) {
                Text("Weka na Tuma Arifa")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Ghairi")
            }
        }
    )
}

private fun openMeetingUrl(context: Context, link: String) {
    try {
        val validUrl = if (!link.startsWith("http://") && !link.startsWith("https://")) {
            "https://$link"
        } else {
            link
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(validUrl)).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    } catch (e: Exception) {
        Toast.makeText(context, "Imeshindikana kufungua kiungo: $link", Toast.LENGTH_SHORT).show()
    }
}

private fun copyToClipboard(context: Context, link: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText("Meeting Link", link)
    clipboard.setPrimaryClip(clip)
    Toast.makeText(context, "Kiungo kimenakiliwa: $link", Toast.LENGTH_SHORT).show()
}

private fun addMeetingToCalendar(context: Context, meeting: ClassMeeting) {
    try {
        val intent = Intent(Intent.ACTION_INSERT)
            .setData(CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.Events.TITLE, meeting.title)
            .putExtra(CalendarContract.Events.DESCRIPTION, "${meeting.description}\n\nKiungo cha mkutano: ${meeting.meetLink}")
            .putExtra(CalendarContract.Events.EVENT_LOCATION, meeting.platform)
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, meeting.scheduledDateEpochMs)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, meeting.scheduledDateEpochMs + 3600000L)
            .apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
        context.startActivity(intent)
    } catch (e: Exception) {
        Toast.makeText(context, "Imeshindikana kufungua Kalenda ya simu", Toast.LENGTH_SHORT).show()
    }
}
