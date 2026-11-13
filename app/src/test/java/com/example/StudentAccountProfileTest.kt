package com.example

import com.example.data.model.NotificationCategory
import com.example.data.model.StudentProfile
import com.example.data.repository.ClassroomRepository
import com.example.data.service.FcmNotificationManager
import com.example.ui.ClassroomViewModel
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
class StudentAccountProfileTest {

    private lateinit var repository: ClassroomRepository
    private lateinit var viewModel: ClassroomViewModel

    @Before
    fun setUp() {
        repository = ClassroomRepository()
        viewModel = ClassroomViewModel(repository)
        FcmNotificationManager.clearAll()
    }

    @Test
    fun testStudentProfileInitialState() {
        val profile = viewModel.studentProfile.value
        assertNotNull(profile)
        assertEquals("AHP/22/001", profile.regNumber)
        assertEquals("Mwanafunzi wa Wanyambi", profile.name)
        assertEquals("mwanafunzi@wanyambiclass.ac.tz", profile.email)
        assertEquals(1, profile.academicYear)
        assertEquals("Y1S1", profile.currentSemester)
        assertTrue(profile.pushNotificationsEnabled)
        assertTrue(profile.notifyNewMaterials)
        assertTrue(profile.notifyUpcomingMeetings)
        assertTrue(profile.notifyGroupChats)
    }

    @Test
    fun testUpdateStudentProfileUpdatesStateAndCurrentUser() {
        val updated = viewModel.studentProfile.value.copy(
            name = "Fatma Khamis",
            phone = "+255 777 999 111",
            bio = "Mwanafunzi anayeongoza darasa la Wanyambi Class",
            specialization = "Veterinary Surgery & Nutrition"
        )

        viewModel.updateStudentProfile(updated)

        val currentProfile = viewModel.studentProfile.value
        assertEquals("Fatma Khamis", currentProfile.name)
        assertEquals("+255 777 999 111", currentProfile.phone)
        assertEquals("Mwanafunzi anayeongoza darasa la Wanyambi Class", currentProfile.bio)
        assertEquals("Veterinary Surgery & Nutrition", currentProfile.specialization)
    }

    @Test
    fun testNotificationPreferenceToggles() {
        val initial = viewModel.studentProfile.value
        assertTrue(initial.pushNotificationsEnabled)

        // Toggle master off
        viewModel.updateStudentProfile(initial.copy(pushNotificationsEnabled = false))
        assertFalse(viewModel.studentProfile.value.pushNotificationsEnabled)

        // Toggle group chat notifications off
        viewModel.updateStudentProfile(initial.copy(notifyGroupChats = false))
        assertFalse(viewModel.studentProfile.value.notifyGroupChats)
    }

    @Test
    fun testDispatchAllThreeRequiredFcmNotificationTypes() {
        assertEquals(0, FcmNotificationManager.unreadCount.value)

        // 1. New Material Notification
        FcmNotificationManager.dispatchNewMaterialNotification(
            context = null,
            courseCode = "CS204",
            courseName = "Mobile Application Development",
            materialTitle = "Jetpack Compose Guide",
            materialType = "VIDEO",
            semesterId = "Y2S2",
            senderName = "Lecturer"
        )

        // 2. Scheduled Class Meeting Notification
        FcmNotificationManager.dispatchUpcomingMeetingNotification(
            context = null,
            meetingTitle = "Q&A Discussion",
            scheduledTime = "Leo saa 11:30 Jioni",
            hostName = "CR Peter",
            meetLink = "https://meet.google.com/test-meet"
        )

        // 3. Upcoming Group Chat Notification
        FcmNotificationManager.dispatchGroupChatNotification(
            context = null,
            senderName = "Juma Said",
            messageText = "Hello everyone, where is the lab report template?",
            roomName = "Mazungumzo ya Darasa",
            targetRoomId = "room_main"
        )

        val notifications = FcmNotificationManager.notifications.value
        assertEquals(3, notifications.size)
        assertEquals(3, FcmNotificationManager.unreadCount.value)

        assertTrue(notifications.any { it.category == NotificationCategory.NEW_MATERIAL })
        assertTrue(notifications.any { it.category == NotificationCategory.UPCOMING_MEETING })
        assertTrue(notifications.any { it.category == NotificationCategory.GROUP_CHAT })
    }
}
