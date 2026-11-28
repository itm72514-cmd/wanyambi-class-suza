package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.data.model.NotificationCategory
import com.example.data.model.PushNotificationPayload
import com.example.data.model.UserRole
import com.example.ui.ClassroomViewModel
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.*
import androidx.compose.ui.text.style.TextOverflow

/**
 * Interactive Notification Center displaying incoming Firebase Cloud Messaging (FCM)
 * push notifications regarding new study materials, upcoming meetings, and urgent alerts.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationCenterDialog(
    viewModel: ClassroomViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val notifications by viewModel.fcmNotifications.collectAsState()
    val announcements by viewModel.announcements.collectAsState()
    val unreadCount by viewModel.unreadNotificationsCount.collectAsState()
    val fcmToken by viewModel.fcmToken.collectAsState()
    val currentUser by viewModel.currentUser.collectAsState()
    val canManageClassNotices = currentUser?.role?.isAdmin == true || currentUser?.role == UserRole.CR

    var selectedCategoryFilter by remember { mutableStateOf<NotificationCategory?>(null) }
    var selectedCleanupDays by remember { mutableIntStateOf(7) }
    var showConfirmClearAllNotifs by remember { mutableStateOf(false) }
    var showConfirmClearAllAnnouncements by remember { mutableStateOf(false) }

    // Android 13+ Runtime Notification Permission Handler
    var hasNotificationPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasNotificationPermission = isGranted
        if (isGranted) {
            viewModel.showNotification("Ruhusa ya arifa za FCM imekubaliwa kikamilifu!", false)
        }
    }

    val filteredNotifications = notifications.filter { notif ->
        selectedCategoryFilter == null || notif.category == selectedCategoryFilter
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = IndigoPrimary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Kituo cha Arifa (FCM)",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = if (unreadCount > 0) "$unreadCount hazijasomwa" else "Arifa zote zimesomwa",
                                    style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark)
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Rudi")
                        }
                    },
                    actions = {
                        if (notifications.isNotEmpty()) {
                            TextButton(
                                onClick = { viewModel.markAllNotificationsRead() },
                                modifier = Modifier.testTag("notif_mark_all_read_btn")
                            ) {
                                Text("Soma Zote", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            IconButton(
                                onClick = { showConfirmClearAllNotifs = true },
                                modifier = Modifier.testTag("notif_clear_all_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteSweep,
                                    contentDescription = "Futa arifa zote",
                                    tint = RoseAccent
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = SurfaceLight)
                )
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .background(BackgroundLight)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Permission Request Banner (if on Android 13+ and not yet granted)
                if (!hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    item {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = AmberContainer),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.NotificationsNone, contentDescription = null, tint = AmberGold)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "Washa Arifa za Push (FCM)",
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF78350F)
                                            )
                                        )
                                        Text(
                                            text = "Ruhusu arifa ili upate taarifa mara moja nyenzo mpya au mkutano unapowekwa.",
                                            style = MaterialTheme.typography.bodySmall.copy(color = Color(0xFF92400E))
                                        )
                                    }
                                }

                                Button(
                                    onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                    colors = ButtonDefaults.buttonColors(containerColor = AmberGold),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.testTag("enable_fcm_notifications_button")
                                ) {
                                    Text("Washa", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                // FCM Token Card
                item {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = SurfaceLight),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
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
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(EmeraldAccent),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.CloudDone, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Firebase Cloud Messaging (FCM)",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                }

                                Surface(color = EmeraldContainer, shape = RoundedCornerShape(6.dp)) {
                                    Text(
                                        text = "IMEUNGANISHWA",
                                        color = EmeraldAccent,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Token ya Kifaa hiki: ${fcmToken.take(24)}...",
                                style = MaterialTheme.typography.labelSmall.copy(color = TextMutedDark, fontSize = 10.sp)
                            )
                        }
                    }
                }

                // Category Filter Chips
                item {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            FilterChip(
                                selected = selectedCategoryFilter == null,
                                onClick = { selectedCategoryFilter = null },
                                label = { Text("Zote (${notifications.size})") }
                            )
                        }
                        item {
                            FilterChip(
                                selected = selectedCategoryFilter == NotificationCategory.NEW_MATERIAL,
                                onClick = { selectedCategoryFilter = NotificationCategory.NEW_MATERIAL },
                                label = { Text("Nyenzo Mpya") },
                                leadingIcon = { Icon(Icons.Default.VideoLibrary, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            )
                        }
                        item {
                            FilterChip(
                                selected = selectedCategoryFilter == NotificationCategory.UPCOMING_MEETING,
                                onClick = { selectedCategoryFilter = NotificationCategory.UPCOMING_MEETING },
                                label = { Text("Mikutano") },
                                leadingIcon = { Icon(Icons.Default.Groups, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            )
                        }
                        item {
                            FilterChip(
                                selected = selectedCategoryFilter == NotificationCategory.GROUP_CHAT,
                                onClick = { selectedCategoryFilter = NotificationCategory.GROUP_CHAT },
                                label = { Text("Majadiliano (Group Chat)") },
                                leadingIcon = { Icon(Icons.Default.Forum, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            )
                        }
                        item {
                            FilterChip(
                                selected = selectedCategoryFilter == NotificationCategory.ANNOUNCEMENT,
                                onClick = { selectedCategoryFilter = NotificationCategory.ANNOUNCEMENT },
                                label = { Text("Matangazo") },
                                leadingIcon = { Icon(Icons.Default.Campaign, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            )
                        }
                    }
                }

                // Admin & User Notification Cleanup Controls
                if (canManageClassNotices || notifications.isNotEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (canManageClassNotices) RoseContainer.copy(alpha = 0.35f) else SurfaceLight
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = if (canManageClassNotices) Icons.Default.AdminPanelSettings else Icons.Default.CleaningServices,
                                            contentDescription = null,
                                            tint = if (canManageClassNotices) RoseAccent else IndigoPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (canManageClassNotices) "Udhibiti wa Arifa & Matangazo ya Zamani" else "Safisha Arifa Zako",
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = FontWeight.Bold,
                                                color = TextPrimaryDark
                                            )
                                        )
                                    }
                                    if (canManageClassNotices) {
                                        Surface(color = RoseAccent, shape = RoundedCornerShape(6.dp)) {
                                            Text(
                                                text = "ADMIN",
                                                color = Color.White,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }

                                // Age threshold selector chips
                                Text(
                                    text = "Chagua muda wa arifa za zamani za kufuta:",
                                    style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark)
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(listOf(1, 3, 7, 14, 30)) { days ->
                                        FilterChip(
                                            selected = selectedCleanupDays == days,
                                            onClick = { selectedCleanupDays = days },
                                            label = { Text("Siku $days+", fontSize = 11.sp) }
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { viewModel.deleteReadNotifications() },
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("notif_delete_read_btn")
                                    ) {
                                        Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Futa Zilizosomwa", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Button(
                                        onClick = { viewModel.deleteOldNotifications(selectedCleanupDays) },
                                        colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("notif_delete_old_btn")
                                    ) {
                                        Icon(Icons.Default.AutoDelete, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Futa za Siku $selectedCleanupDays+", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }

                                if (canManageClassNotices) {
                                    HorizontalDivider(color = Color.Black.copy(alpha = 0.08f))
                                    Text(
                                        text = "Matangazo ya Darasa kwenye Wingu (${announcements.size} yapo sasa):",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            color = TextSecondaryDark
                                        )
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = { viewModel.deleteOldAnnouncements(selectedCleanupDays) },
                                            colors = ButtonDefaults.buttonColors(containerColor = AmberGold),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("admin_delete_old_announcements_btn")
                                        ) {
                                            Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Matangazo Siku $selectedCleanupDays+", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        OutlinedButton(
                                            onClick = { showConfirmClearAllAnnouncements = true },
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = RoseAccent),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("admin_clear_all_announcements_btn")
                                        ) {
                                            Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Futa Matangazo Yote", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Notification Items
                if (filteredNotifications.isEmpty()) {
                    item {
                        EmptyStateCard(
                            title = "Hakuna arifa kwa sasa",
                            message = "Arifa mpya za masomo au mikutano zitaonekana hapa mara tu zitakapotumwa kupitia FCM."
                        )
                    }
                } else {
                    items(filteredNotifications, key = { it.id }) { payload ->
                        NotificationCard(
                            payload = payload,
                            onClick = {
                                if (!payload.isRead) {
                                    viewModel.markNotificationRead(payload.id)
                                }
                            },
                            onDelete = {
                                viewModel.deleteNotification(payload.id)
                            }
                        )
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }

    if (showConfirmClearAllNotifs) {
        AlertDialog(
            onDismissRequest = { showConfirmClearAllNotifs = false },
            title = { Text("Futa Arifa Zote?", fontWeight = FontWeight.Bold) },
            text = { Text("Arifa zote kwenye kituo hiki zitaondolewa. Hatua hii haiwezi kurudishwa.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAllNotifications()
                        showConfirmClearAllNotifs = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RoseAccent)
                ) {
                    Text("Futa Zote")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmClearAllNotifs = false }) { Text("Ghairi") }
            }
        )
    }

    if (showConfirmClearAllAnnouncements) {
        AlertDialog(
            onDismissRequest = { showConfirmClearAllAnnouncements = false },
            title = { Text("Safisha Matangazo Yote ya Darasa?", fontWeight = FontWeight.Bold) },
            text = { Text("Matangazo yote (${announcements.size}) yatafutwa kwenye Firestore kwa wanafunzi wote darasani.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAllAnnouncements()
                        showConfirmClearAllAnnouncements = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RoseAccent)
                ) {
                    Text("Ndio, Futa Yote")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmClearAllAnnouncements = false }) { Text("Ghairi") }
            }
        )
    }
}

@Composable
fun NotificationCard(
    payload: PushNotificationPayload,
    onClick: () -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val (iconColor, iconVector) = when (payload.category) {
        NotificationCategory.NEW_MATERIAL -> Pair(EmeraldAccent, Icons.Default.MenuBook)
        NotificationCategory.UPCOMING_MEETING -> Pair(IndigoPrimary, Icons.Default.VideoCall)
        NotificationCategory.GROUP_CHAT -> Pair(IndigoAccent, Icons.Default.Forum)
        NotificationCategory.ANNOUNCEMENT -> Pair(AmberGold, Icons.Default.Campaign)
        NotificationCategory.GENERAL -> Pair(IndigoPrimary, Icons.Default.Notifications)
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (!payload.isRead) SurfaceLight else BackgroundLight
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (!payload.isRead) 2.dp else 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("notification_card_${payload.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(iconColor.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(iconVector, contentDescription = null, tint = iconColor, modifier = Modifier.size(22.dp))
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = payload.title,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = if (!payload.isRead) FontWeight.Bold else FontWeight.SemiBold,
                            color = TextPrimaryDark
                        ),
                        modifier = Modifier.weight(1f)
                    )

                    if (!payload.isRead) {
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 6.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(IndigoPrimary)
                        )
                    }

                    if (onDelete != null) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("delete_notification_btn_${payload.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Futa arifa hii",
                                tint = RoseAccent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = payload.body,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = if (!payload.isRead) TextPrimaryDark else TextSecondaryDark
                    )
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Kutoka: ${payload.senderName ?: "Mfumo"}",
                        style = MaterialTheme.typography.labelSmall.copy(color = TextMutedDark, fontSize = 9.sp)
                    )
                    Text(
                        text = payload.timestamp,
                        style = MaterialTheme.typography.labelSmall.copy(color = TextMutedDark, fontSize = 9.sp)
                    )
                }
            }
        }
    }
}
