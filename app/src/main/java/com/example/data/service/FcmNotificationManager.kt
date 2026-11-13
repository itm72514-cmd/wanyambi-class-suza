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

    init {
        // Pre-seed initial sample notifications so students see notification center immediately
        seedSampleNotifications()
    }

    private fun seedSampleNotifications() {
        val samples = listOf(
            PushNotificationPayload(
                id = "notif_seed_1",
                title = "Nyenzo Mpya ya Somo (CS 204)",
                body = "Eng. Baraka amepakia Video mpya: 'Android Jetpack Compose Architecture' kwenye Muhula wa 2 (Y2S2).",
                category = NotificationCategory.NEW_MATERIAL,
                targetId = "CS204",
                targetSemesterId = "Y2S2",
                timestamp = "Leo saa 09:15",
                isRead = false,
                senderName = "Eng. Baraka"
            ),
            PushNotificationPayload(
                id = "notif_seed_2",
                title = "Mkutano wa Majadiliano Umeratibiwa!",
                body = "Mkutano: 'Maandalizi ya Jaribio la CS' umeratibiwa na Peter Joseph (CR) kuanza Leo saa 11:00 Jioni kupitia Google Meet.",
                category = NotificationCategory.UPCOMING_MEETING,
                targetId = "meet1",
                targetSemesterId = "Y1S1",
                timestamp = "Leo saa 08:30",
                isRead = false,
                senderName = "Peter Joseph (CR)"
            ),
            PushNotificationPayload(
                id = "notif_seed_3",
                title = "Tangazo Muhimu: Ratiba ya Mitihani",
                body = "Msimamizi Mkuu: Mitihani ya Muhula itaanza rasmi tarehe 15. Pakua nothi na past papers zote mapema.",
                category = NotificationCategory.ANNOUNCEMENT,
                targetId = "ann1",
                timestamp = "Jana",
                isRead = true,
                senderName = "Msimamizi Mkuu"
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
            } else {
                _fcmToken.value = "DEV_FCM_${UUID.randomUUID().toString().take(12).uppercase()}"
            }
        } catch (e: Throwable) {
            _fcmToken.value = "DEV_FCM_SIMULATED_${UUID.randomUUID().toString().take(8).uppercase()}"
        }
    }

    fun addReceivedNotification(payload: PushNotificationPayload) {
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
        senderName: String
    ) {
        val currentTime = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())
        val payload = PushNotificationPayload(
            id = "fcm_mat_${UUID.randomUUID().toString().take(8)}",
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
        meetLink: String
    ) {
        val currentTime = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())
        val payload = PushNotificationPayload(
            id = "fcm_meet_${UUID.randomUUID().toString().take(8)}",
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
        author: String
    ) {
        val currentTime = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())
        val alertTag = if (isUrgent) "🚨 ILANI YA DHARURA: " else "📢 Tangazo la Darasa: "
        val payload = PushNotificationPayload(
            id = "fcm_ann_${UUID.randomUUID().toString().take(8)}",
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
        targetRoomId: String = "general_discussion"
    ) {
        val currentTime = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())
        val payload = PushNotificationPayload(
            id = "fcm_chat_${UUID.randomUUID().toString().take(8)}",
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

        val notificationId = (System.currentTimeMillis() % 10000).toInt()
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

    fun clearAll() {
        _notifications.value = emptyList()
        updateUnreadCount()
    }

    private fun updateUnreadCount() {
        _unreadCount.value = _notifications.value.count { !it.isRead }
    }
}
