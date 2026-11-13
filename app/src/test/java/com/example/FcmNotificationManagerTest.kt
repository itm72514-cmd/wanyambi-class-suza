package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.NotificationCategory
import com.example.data.service.FcmNotificationManager
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FcmNotificationManagerTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        // Reset notifications to clean state
        FcmNotificationManager.clearAll()
    }

    @Test
    fun testDispatchNewMaterialNotification() {
        assertEquals(0, FcmNotificationManager.unreadCount.value)

        FcmNotificationManager.dispatchNewMaterialNotification(
            context = context,
            courseCode = "CS101",
            courseName = "Utangulizi wa Sayansi ya Kompyuta",
            materialTitle = "Lecture Notes Unit 1",
            materialType = "Nothi (PDF)",
            semesterId = "Y1S1",
            senderName = "Mhadhiri Mkuu"
        )

        val notifications = FcmNotificationManager.notifications.value
        assertEquals(1, notifications.size)
        val firstNotification = notifications.first()
        assertEquals(NotificationCategory.NEW_MATERIAL, firstNotification.category)
        assertTrue(firstNotification.title.contains("CS101"))
        assertTrue(firstNotification.body.contains("Lecture Notes Unit 1"))
        assertTrue(firstNotification.body.contains("Utangulizi wa Sayansi ya Kompyuta"))
        assertEquals("CS101", firstNotification.targetId)
        assertEquals("Y1S1", firstNotification.targetSemesterId)
        assertFalse(firstNotification.isRead)
        assertEquals(1, FcmNotificationManager.unreadCount.value)
    }

    @Test
    fun testDispatchUpcomingMeetingNotification() {
        FcmNotificationManager.dispatchUpcomingMeetingNotification(
            context = context,
            meetingTitle = "Semina ya Database Project",
            scheduledTime = "Kesho saa 04:00 Asubuhi",
            hostName = "John Doe (CR)",
            meetLink = "https://meet.google.com/abc-defg-hij"
        )

        val notifications = FcmNotificationManager.notifications.value
        assertEquals(1, notifications.size)
        val meetingNotif = notifications.first()
        assertEquals(NotificationCategory.UPCOMING_MEETING, meetingNotif.category)
        assertTrue(meetingNotif.title.contains("Mkutano wa Darasa"))
        assertTrue(meetingNotif.body.contains("Semina ya Database Project"))
        assertTrue(meetingNotif.body.contains("https://meet.google.com/abc-defg-hij"))
        assertEquals("https://meet.google.com/abc-defg-hij", meetingNotif.targetId)
        assertEquals("John Doe (CR)", meetingNotif.senderName)
    }

    @Test
    fun testDispatchUrgentAnnouncementNotification() {
        FcmNotificationManager.dispatchAnnouncementNotification(
            context = context,
            title = "Mabadiliko ya Chumba cha Mtihani",
            content = "Mtihani wa CS201 utafanyika Lab 3 badala ya LT1",
            isUrgent = true,
            author = "Dean of Studies"
        )

        val notifications = FcmNotificationManager.notifications.value
        assertEquals(1, notifications.size)
        val announcement = notifications.first()
        assertEquals(NotificationCategory.ANNOUNCEMENT, announcement.category)
        assertTrue(announcement.title.contains("ILANI YA DHARURA"))
        assertTrue(announcement.body.contains("Lab 3"))
        assertEquals("Dean of Studies", announcement.senderName)
    }

    @Test
    fun testMarkAsReadAndMarkAllAsRead() {
        FcmNotificationManager.dispatchNewMaterialNotification(
            context = context,
            courseCode = "CS301",
            courseName = "Software Engineering",
            materialTitle = "Sprint Guidelines",
            materialType = "Mwongozo",
            semesterId = "Y3S1",
            senderName = "Lecturer"
        )
        FcmNotificationManager.dispatchUpcomingMeetingNotification(
            context = context,
            meetingTitle = "Sprint Review",
            scheduledTime = "Ijumaa saa 10:00",
            hostName = "Lecturer",
            meetLink = "https://meet.google.com/xyz-uvw"
        )

        assertEquals(2, FcmNotificationManager.notifications.value.size)
        assertEquals(2, FcmNotificationManager.unreadCount.value)

        // Mark first notification as read
        val firstId = FcmNotificationManager.notifications.value.first().id
        FcmNotificationManager.markAsRead(firstId)
        assertEquals(1, FcmNotificationManager.unreadCount.value)
        assertTrue(FcmNotificationManager.notifications.value.first().isRead)

        // Mark all as read
        FcmNotificationManager.markAllAsRead()
        assertEquals(0, FcmNotificationManager.unreadCount.value)
        assertTrue(FcmNotificationManager.notifications.value.all { it.isRead })
    }

    @Test
    fun testSetDeviceToken() {
        val testToken = "TEST_FCM_DEVICE_REGISTRATION_TOKEN_98765"
        FcmNotificationManager.setDeviceToken(testToken)
        assertEquals(testToken, FcmNotificationManager.fcmToken.value)
    }

    @Test
    fun testDispatchGroupChatNotification() {
        assertEquals(0, FcmNotificationManager.unreadCount.value)

        FcmNotificationManager.dispatchGroupChatNotification(
            context = context,
            senderName = "Fatma Said (Student)",
            messageText = "Je, kuna assignments zozote zimetolewa leo?",
            roomName = "Mazungumzo ya Darasa",
            targetRoomId = "room_general"
        )

        val notifications = FcmNotificationManager.notifications.value
        assertEquals(1, notifications.size)
        val chatNotif = notifications.first()
        assertEquals(NotificationCategory.GROUP_CHAT, chatNotif.category)
        assertTrue(chatNotif.title.contains("Fatma Said"))
        assertTrue(chatNotif.body.contains("assignments zozote"))
        assertEquals("room_general", chatNotif.targetId)
        assertEquals("Fatma Said (Student)", chatNotif.senderName)
        assertEquals(1, FcmNotificationManager.unreadCount.value)
    }
}
