package com.example.data.model

/**
 * Categories of push notifications dispatched via FCM
 */
enum class NotificationCategory {
    NEW_MATERIAL,
    UPCOMING_MEETING,
    GROUP_CHAT,
    ANNOUNCEMENT,
    GENERAL
}

/**
 * Representation of an incoming or dispatched FCM push notification
 */
data class PushNotificationPayload(
    val id: String,
    val title: String,
    val body: String,
    val category: NotificationCategory,
    val targetId: String? = null,
    val targetSemesterId: String? = null,
    val timestamp: String,
    val isRead: Boolean = false,
    val senderName: String? = null,
    val createdAtEpochMs: Long = System.currentTimeMillis()
)
