package com.example.data.service

import android.app.NotificationChannel
import android.app.NotificationManager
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
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Production Firebase Cloud Messaging (FCM) Service that receives
 * and processes real-time push notifications sent to students regarding:
 * 1. New Course Study Materials (Videos, Notes, Past Papers)
 * 2. Upcoming Virtual Meetings & Discussion Sessions
 * 3. Class Announcements & Timetable Updates
 */
class AppFirebaseMessagingService : FirebaseMessagingService() {

    companion object {
        const val CHANNEL_ID = "classroom_hub_fcm_channel"
        const val CHANNEL_NAME = "Taarifa za Masomo na Mikutano (Classroom Hub)"
        const val CHANNEL_DESC = "Arifa za nyenzo mpya za masomo, mikutano ya darasa, na matangazo muhimu"

        fun createNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val importance = NotificationManager.IMPORTANCE_HIGH
                val channel = NotificationChannel(CHANNEL_ID, CHANNEL_NAME, importance).apply {
                    description = CHANNEL_DESC
                    enableVibration(true)
                    enableLights(true)
                }
                val notificationManager =
                    context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                notificationManager?.createNotificationChannel(channel)
            }
        }
    }

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        // Store and sync new FCM device token
        FcmNotificationManager.setDeviceToken(token)
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)

        val title = remoteMessage.notification?.title
            ?: remoteMessage.data["title"]
            ?: "Taarifa Mpya ya Darasa"

        val body = remoteMessage.notification?.body
            ?: remoteMessage.data["body"]
            ?: "Kuna maudhui mapya yamepakiwa darasani."

        val categoryStr = remoteMessage.data["category"] ?: "GENERAL"
        val category = try {
            NotificationCategory.valueOf(categoryStr)
        } catch (e: Exception) {
            NotificationCategory.GENERAL
        }

        val targetId = remoteMessage.data["targetId"]
        val targetSemesterId = remoteMessage.data["targetSemesterId"]
        val currentTime = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())

        val payload = PushNotificationPayload(
            id = remoteMessage.messageId ?: UUID.randomUUID().toString(),
            title = title,
            body = body,
            category = category,
            targetId = targetId,
            targetSemesterId = targetSemesterId,
            timestamp = currentTime,
            isRead = false,
            senderName = remoteMessage.data["senderName"] ?: "Classroom System"
        )

        // Add to in-app notification center history
        FcmNotificationManager.addReceivedNotification(payload)

        // Show Android system push notification
        showSystemNotification(applicationContext, payload)
    }

    private fun showSystemNotification(context: Context, payload: PushNotificationPayload) {
        createNotificationChannel(context)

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

        val iconRes = R.mipmap.ic_launcher

        val notificationBuilder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(iconRes)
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
            // Handled if POST_NOTIFICATIONS is not yet granted
            e.printStackTrace()
        }
    }
}
