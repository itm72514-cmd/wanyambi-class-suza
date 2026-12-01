package com.example.data.service

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.NotificationCategory
import com.example.data.model.PushNotificationPayload
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Singleton manager coordinating FCM push notification tokens,
 * real-time dispatching to students, and local in-app notification history.
 */
object FcmNotificationManager {

    private val _fcmToken = MutableStateFlow("fcm_token_initial_loading...")
    val fcmToken: StateFlow<String> = _fcmToken.asStateFlow()

    private val _notifications = MutableStateFlow<List<PushNotificationPayload>>(emptyList())
    val notifications: StateFlow<List<PushNotificationPayload>> = _notifications.asStateFlow()

    private val _unreadCount = MutableStateFlow(0)
    val unreadCount: StateFlow<Int> = _unreadCount.asStateFlow()

    private var prefsContext: Context? = null
    private const val PREFS_NAME = "wanyambi_fcm_notif_prefs"
    private const val KEY_DELETED_IDS = "deleted_notif_ids"

    private var pushEnabled: Boolean = true
    private var allowNewMaterials: Boolean = true
    private var allowMeetings: Boolean = true
    private var allowGroupChats: Boolean = true

    init {
        // Pre-seed initial notifications with realistic ages so users & admins can test cleanup
        seedSampleNotifications()
    }

    fun bindContext(context: Context) {
        prefsContext = context.applicationContext
        val deletedIds = getPersistedDeletedIds()
        if (deletedIds.isNotEmpty()) {
            _notifications.value = _notifications.value.filterNot { it.id in deletedIds }
            updateUnreadCount()
        }
    }

    fun updateUserNotificationPreferences(
        pushNotificationsEnabled: Boolean,
        notifyNewMaterials: Boolean,
        notifyUpcomingMeetings: Boolean,
        notifyGroupChats: Boolean
    ) {
        pushEnabled = pushNotificationsEnabled
        allowNewMaterials = notifyNewMaterials
        allowMeetings = notifyUpcomingMeetings
        allowGroupChats = notifyGroupChats
    }

    private fun shouldNotifyCategory(category: NotificationCategory): Boolean {
        if (!pushEnabled) return false
        return when (category) {
            NotificationCategory.NEW_MATERIAL -> allowNewMaterials
            NotificationCategory.UPCOMING_MEETING -> allowMeetings
            NotificationCategory.GROUP_CHAT -> allowGroupChats
            NotificationCategory.ANNOUNCEMENT, NotificationCategory.GENERAL -> true
        }
    }

    private fun getPersistedDeletedIds(): Set<String> {
        val ctx = prefsContext ?: return emptySet()
        return runCatching {
            ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getStringSet(KEY_DELETED_IDS, emptySet())
                ?.toSet() ?: emptySet()
        }.getOrDefault(emptySet())
    }

    private fun persistDeletedIds(ids: Collection<String>) {
        if (ids.isEmpty()) return
        val ctx = prefsContext ?: return
        runCatching {
            val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val updated = (prefs.getStringSet(KEY_DELETED_IDS, emptySet()) ?: emptySet()) + ids
            prefs.edit().putStringSet(KEY_DELETED_IDS, updated).apply()
        }
    }

    private fun seedSampleNotifications() {
        val now = System.currentTimeMillis()
        val dayMs = 24L * 60L * 60L * 1000L
        val samples = listOf(
            PushNotificationPayload(
                id = "notif_seed_1",
                title = "Nyenzo Mpya ya Somo (AHP 101)",
                body = "Idara ya Mifugo imepakia mwongozo wa Anatomia ya Mifugo kwenye Muhula wa 1 (Y1S1).",
                category = NotificationCategory.NEW_MATERIAL,
                targetId = "AHP101",
                targetSemesterId = "Y1S1",
                timestamp = "Siku 2 zilizopita",
                isRead = false,
                senderName = "Idara ya Mifugo",
                createdAtEpochMs = now - (2L * dayMs)
            ),
            PushNotificationPayload(
                id = "notif_seed_2",
                title = "Mkutano wa Majadiliano Umeratibiwa!",
                body = "Kipindi cha Utambuzi wa Magonjwa ya Mifugo (Clinical Pathology) kimewekwa kwenye ratiba.",
                category = NotificationCategory.UPCOMING_MEETING,
                targetId = "meet_01",
                targetSemesterId = "Y1S1",
                timestamp = "Siku 5 zilizopita",
                isRead = true,
                senderName = "Dkt. Mwambingu",
                createdAtEpochMs = now - (5L * dayMs)
            ),
            PushNotificationPayload(
                id = "notif_seed_3",
                title = "Tangazo la Zamani: Ratiba ya Maabara",
                body = "Msimamizi Mkuu: Taarifa ya awali ya maabara iliyopita.",
                category = NotificationCategory.ANNOUNCEMENT,
                targetId = "ann_old",
                timestamp = "Siku 10 zilizopita",
                isRead = true,
                senderName = "Msimamizi Mkuu",
                createdAtEpochMs = now - (10L * dayMs)
            )
        )
        _notifications.value = samples
        updateUnreadCount()
    }

    fun setDeviceToken(token: String) {
        _fcmToken.value = token
    }

    fun isEmulator(): Boolean {
        return (Build.FINGERPRINT.startsWith("generic")
                || Build.FINGERPRINT.startsWith("unknown")
                || Build.MODEL.contains("google_sdk")
                || Build.MODEL.contains("Emulator")
                || Build.MODEL.contains("Android SDK built for x86")
                || Build.MANUFACTURER.contains("Genymotion")
                || (Build.BRAND.startsWith("generic") && Build.DEVICE.startsWith("generic"))
                || "google_sdk" == Build.PRODUCT
                || Build.HARDWARE.contains("goldfish")
                || Build.HARDWARE.contains("ranchu"))
    }

    fun retrieveToken(context: Context) {
        if (isEmulator()) {
            if (_fcmToken.value.isBlank()) {
                val secureStorage = try {
                    com.example.data.local.SecureStorageManager.getInstance(context)
                } catch (e: Throwable) {
                    null
                }
                val deviceId = secureStorage?.getOrCreateDeviceId() ?: UUID.randomUUID().toString().take(12).uppercase()
                _fcmToken.value = "EMU_FCM_$deviceId"
            }
            return
        }

        try {
            val app = com.google.firebase.FirebaseApp.getInstance()
            val apiKey = app.options.apiKey
            if (apiKey.isNotBlank() && !apiKey.startsWith("AIzaSySampleKey")) {
                FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                    try {
                        if (task.isSuccessful && task.result != null) {
                            _fcmToken.value = task.result
                        } else {
                            _fcmToken.value = "DEV_FCM_${UUID.randomUUID().toString().take(12).uppercase()}"
                        }
                    } catch (t: Throwable) {
                        _fcmToken.value = "DEV_FCM_${UUID.randomUUID().toString().take(12).uppercase()}"
                    }
                }
                runCatching {
                    FirebaseMessaging.getInstance().subscribeToTopic("wanyambi_all_students")
                }
            } else {
                _fcmToken.value = "DEV_FCM_${UUID.randomUUID().toString().take(12).uppercase()}"
            }
        } catch (e: Throwable) {
            _fcmToken.value = "DEV_FCM_SIMULATED_${UUID.randomUUID().toString().take(8).uppercase()}"
        }
    }

    fun addReceivedNotification(payload: PushNotificationPayload) {
        if (payload.id in getPersistedDeletedIds()) return
        if (_notifications.value.any { it.id == payload.id }) return
        _notifications.value = listOf(payload) + _notifications.value
        updateUnreadCount()
    }

    /**
     * Dispatches a Push Notification to students when new course study materials are uploaded
     */
    fun dispatchNewMaterialNotification(
        context: Context?,
        courseCode: String,
        courseName: String,
        materialTitle: String,
        materialType: String,
        semesterId: String,
        senderName: String,
        customId: String? = null
    ) {
        val resolvedId = customId ?: "fcm_mat_${UUID.randomUUID().toString().take(8)}"
        if (customId != null && (_notifications.value.any { it.id == resolvedId } || resolvedId in getPersistedDeletedIds())) return
        val currentTime = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())
        val payload = PushNotificationPayload(
            id = resolvedId,
            title = "Nyenzo Mpya ya Somo ($courseCode)",
            body = "$senderName amepakia $materialType mpya: '$materialTitle' kwa ajili ya somo la $courseName ($semesterId).",
            category = NotificationCategory.NEW_MATERIAL,
            targetId = courseCode,
            targetSemesterId = semesterId,
            timestamp = currentTime,
            isRead = false,
            senderName = senderName
        )

        addReceivedNotification(payload)
        context?.let { triggerLocalPushNotification(it, payload) }
    }

    /**
     * Dispatches a Push Notification to students when an upcoming virtual meeting or session is scheduled
     */
    fun dispatchUpcomingMeetingNotification(
        context: Context?,
        meetingTitle: String,
        scheduledTime: String,
        hostName: String,
        meetLink: String,
        customId: String? = null
    ) {
        val resolvedId = customId ?: "fcm_meet_${UUID.randomUUID().toString().take(8)}"
        if (customId != null && (_notifications.value.any { it.id == resolvedId } || resolvedId in getPersistedDeletedIds())) return
        val currentTime = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())
        val payload = PushNotificationPayload(
            id = resolvedId,
            title = "Mkutano wa Darasa Umeratibiwa!",
            body = "'$meetingTitle' umeratibiwa na $hostName. Muda: $scheduledTime. Kiungo: $meetLink",
            category = NotificationCategory.UPCOMING_MEETING,
            targetId = meetLink,
            timestamp = currentTime,
            isRead = false,
            senderName = hostName
        )

        addReceivedNotification(payload)
        context?.let { triggerLocalPushNotification(it, payload) }
    }

    /**
     * Dispatches a Push Notification to students when an announcement is broadcasted
     */
    fun dispatchAnnouncementNotification(
        context: Context?,
        title: String,
        content: String,
        isUrgent: Boolean,
        author: String,
        customId: String? = null
    ) {
        val resolvedId = customId ?: "fcm_ann_${UUID.randomUUID().toString().take(8)}"
        if (customId != null && (_notifications.value.any { it.id == resolvedId } || resolvedId in getPersistedDeletedIds())) return
        val currentTime = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())
        val alertTag = if (isUrgent) "🚨 ILANI YA DHARURA: " else "📢 Tangazo la Darasa: "
        val payload = PushNotificationPayload(
            id = resolvedId,
            title = "$alertTag$title",
            body = "$author: $content",
            category = NotificationCategory.ANNOUNCEMENT,
            timestamp = currentTime,
            isRead = false,
            senderName = author
        )

        addReceivedNotification(payload)
        context?.let { triggerLocalPushNotification(it, payload) }
    }

    /**
     * Dispatches a Push Notification to students when an upcoming group chat message or discussion occurs
     */
    fun dispatchGroupChatNotification(
        context: Context?,
        senderName: String,
        messageText: String,
        roomName: String = "Mazungumzo ya Darasa",
        targetRoomId: String = "general_discussion",
        customId: String? = null
    ) {
        val resolvedId = customId ?: "fcm_chat_${UUID.randomUUID().toString().take(8)}"
        if (customId != null && (_notifications.value.any { it.id == resolvedId } || resolvedId in getPersistedDeletedIds())) return
        val currentTime = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())
        val payload = PushNotificationPayload(
            id = resolvedId,
            title = "💬 $senderName • $roomName",
            body = messageText,
            category = NotificationCategory.GROUP_CHAT,
            targetId = targetRoomId,
            timestamp = currentTime,
            isRead = false,
            senderName = senderName
        )

        addReceivedNotification(payload)
        context?.let { triggerLocalPushNotification(it, payload) }
    }

    private fun triggerLocalPushNotification(context: Context, payload: PushNotificationPayload) {
        if (!shouldNotifyCategory(payload.category)) return
        AppFirebaseMessagingService.createNotificationChannel(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("notification_id", payload.id)
            putExtra("notification_category", payload.category.name)
            putExtra("target_id", payload.targetId)
            putExtra("target_semester_id", payload.targetSemesterId)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            payload.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notificationBuilder = NotificationCompat.Builder(context, AppFirebaseMessagingService.CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(payload.title)
            .setContentText(payload.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(payload.body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        val notificationId = payload.id.hashCode()
        try {
            NotificationManagerCompat.from(context).notify(notificationId, notificationBuilder.build())
        } catch (e: SecurityException) {
            e.printStackTrace()
        }
    }

    fun markAsRead(notificationId: String) {
        _notifications.value = _notifications.value.map {
            if (it.id == notificationId) it.copy(isRead = true) else it
        }
        updateUnreadCount()
    }

    fun markAllAsRead() {
        _notifications.value = _notifications.value.map { it.copy(isRead = true) }
        updateUnreadCount()
    }

    fun deleteNotification(notificationId: String) {
        persistDeletedIds(listOf(notificationId))
        _notifications.value = _notifications.value.filterNot { it.id == notificationId }
        updateUnreadCount()
    }

    fun deleteReadNotifications(): Int {
        val toRemove = _notifications.value.filter { it.isRead }.map { it.id }
        if (toRemove.isEmpty()) return 0
        persistDeletedIds(toRemove)
        val removedSet = toRemove.toSet()
        _notifications.value = _notifications.value.filterNot { it.id in removedSet }
        updateUnreadCount()
        return toRemove.size
    }

    fun deleteOldNotifications(olderThanDays: Int): Int {
        val cutoffEpochMs = System.currentTimeMillis() - (olderThanDays.coerceAtLeast(0).toLong() * 24L * 60L * 60L * 1000L)
        val toRemove = _notifications.value.filter { it.createdAtEpochMs <= cutoffEpochMs }.map { it.id }
        if (toRemove.isEmpty()) return 0
        persistDeletedIds(toRemove)
        val removedSet = toRemove.toSet()
        _notifications.value = _notifications.value.filterNot { it.id in removedSet }
        updateUnreadCount()
        return toRemove.size
    }

    fun clearAll() {
        val allIds = _notifications.value.map { it.id }
        persistDeletedIds(allIds)
        _notifications.value = emptyList()
        updateUnreadCount()
    }

    private fun updateUnreadCount() {
        _unreadCount.value = _notifications.value.count { !it.isRead }
    }
}
