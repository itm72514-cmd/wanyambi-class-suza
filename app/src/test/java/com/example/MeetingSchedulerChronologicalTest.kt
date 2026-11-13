package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ClassroomDatabase
import com.example.data.local.dao.AcademicHierarchyDao
import com.example.data.local.entity.MeetingEntity
import com.example.data.local.entity.toClassMeeting
import com.example.data.local.entity.toEntity
import com.example.data.model.ClassMeeting
import com.example.data.model.UserRole
import com.example.data.repository.ClassroomRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MeetingSchedulerChronologicalTest {

    private lateinit var db: ClassroomDatabase
    private lateinit var dao: AcademicHierarchyDao
    private lateinit var repository: ClassroomRepository
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, ClassroomDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.academicHierarchyDao()
        repository = ClassroomRepository()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun testRoomMeetingEntityInsertionAndChronologicalQuery() = runBlocking {
        val now = System.currentTimeMillis()

        val meeting1 = MeetingEntity(
            meetingId = "meet_future_1",
            title = "Kesho Mkutano wa Android",
            description = "Kikao cha Jetpack Compose",
            scheduledTime = "Kesho saa 14:00 (Dakika 60)",
            duration = "Dakika 60",
            platform = "Zoom",
            meetLink = "https://zoom.us/j/123456",
            hostName = "Eng. Baraka",
            isLive = false,
            scheduledDateEpochMs = now + 86400000L, // Tomorrow (+24h)
            dateDisplay = "Kesho",
            timeDisplay = "14:00",
            courseCode = "CS 204",
            isCompleted = false
        )

        val meeting2 = MeetingEntity(
            meetingId = "meet_today_1",
            title = "Leo Mkutano wa Database",
            description = "Kikao cha SQL Foreign Keys",
            scheduledTime = "Leo saa 10:00 (Dakika 45)",
            duration = "Dakika 45",
            platform = "Google Meet",
            meetLink = "https://meet.google.com/abc-xyz",
            hostName = "Dkt. Mwangi",
            isLive = false,
            scheduledDateEpochMs = now + 3600000L, // Today (+1h)
            dateDisplay = "Leo",
            timeDisplay = "10:00",
            courseCode = "CS 105",
            isCompleted = false
        )

        val meeting3 = MeetingEntity(
            meetingId = "meet_next_week",
            title = "Wiki Ijayo Semina ya AI",
            description = "Neural Networks Introduction",
            scheduledTime = "Jumatatu saa 09:00 (Masaa 2)",
            duration = "Masaa 2",
            platform = "Microsoft Teams",
            meetLink = "https://teams.microsoft.com/l/meetup",
            hostName = "Prof. Lyimo",
            isLive = false,
            scheduledDateEpochMs = now + 604800000L, // 7 days later
            dateDisplay = "Jumatatu",
            timeDisplay = "09:00",
            courseCode = "CS 301",
            isCompleted = false
        )

        // Insert in arbitrary order
        dao.insertMeetings(listOf(meeting1, meeting3, meeting2))

        // Query - should be ordered chronologically by scheduledDateEpochMs ASC
        val results = dao.getAllMeetings().first()
        assertEquals(3, results.size)
        assertEquals("meet_today_1", results[0].meetingId)
        assertEquals("meet_future_1", results[1].meetingId)
        assertEquals("meet_next_week", results[2].meetingId)
        assertTrue(results[0].scheduledDateEpochMs < results[1].scheduledDateEpochMs)
        assertTrue(results[1].scheduledDateEpochMs < results[2].scheduledDateEpochMs)
    }

    @Test
    fun testScheduleMeetingMaintainsChronologicalSort() {
        val now = System.currentTimeMillis()

        // Admin schedules a meeting for 1 hour from now
        repository.scheduleMeeting(
            title = "Mkutano wa Haraka Leo",
            description = "Ufafanuzi wa Zoezi la 2",
            date = "Leo",
            time = "12:00",
            duration = "Dakika 30",
            platform = "Google Meet",
            link = "https://meet.google.com/urgent-test",
            courseCode = "CS 101",
            scheduledDateEpochMs = now + 3600000L,
            context = context
        )

        // Admin schedules a meeting for 2 days from now
        repository.scheduleMeeting(
            title = "Mkutano wa Baadaye",
            description = "Mapitio ya Ripoti",
            date = "Siku 2 Zijazo",
            time = "15:00",
            duration = "Dakika 60",
            platform = "Zoom",
            link = "https://zoom.us/j/future",
            courseCode = "CS 201",
            scheduledDateEpochMs = now + 172800000L,
            context = context
        )

        val meetings = repository.meetings.value
        assertTrue(meetings.any { it.title == "Mkutano wa Haraka Leo" })
        assertTrue(meetings.any { it.title == "Mkutano wa Baadaye" })

        // Verify meetings in repository are sorted chronologically
        for (i in 0 until meetings.size - 1) {
            assertTrue(
                "Meetings must be sorted in ascending chronological order",
                meetings[i].scheduledDateEpochMs <= meetings[i + 1].scheduledDateEpochMs
            )
        }
    }

    @Test
    fun testToggleMeetingLiveAndCompleted() {
        val meetingId = repository.meetings.value.first().id

        // Toggle Live status
        repository.toggleMeetingLive(meetingId, true)
        val liveMeeting = repository.meetings.value.find { it.id == meetingId }
        assertNotNull(liveMeeting)
        assertTrue(liveMeeting!!.isLive)

        // Toggle Completed status
        repository.toggleMeetingCompleted(meetingId, true)
        val completedMeeting = repository.meetings.value.find { it.id == meetingId }
        assertNotNull(completedMeeting)
        assertTrue(completedMeeting!!.isCompleted)
        assertFalse("Completed meeting must not remain live", completedMeeting.isLive)
    }

    @Test
    fun testDeleteMeeting() {
        val initialCount = repository.meetings.value.size
        val targetMeeting = repository.meetings.value.first()

        repository.deleteMeeting(targetMeeting.id)
        val updatedMeetings = repository.meetings.value
        assertEquals(initialCount - 1, updatedMeetings.size)
        assertNull(updatedMeetings.find { it.id == targetMeeting.id })
    }

    @Test
    fun testClassMeetingToEntityMapping() {
        val classMeeting = ClassMeeting(
            id = "meet_map_1",
            title = "Test Mapping",
            description = "Test Desc",
            scheduledTime = "Leo saa 10:00",
            duration = "Dakika 45",
            platform = "Classroom Live",
            meetLink = "https://example.com/live",
            hostName = "Admin Test",
            isLive = true,
            scheduledDateEpochMs = 123456789L,
            dateDisplay = "Leo",
            timeDisplay = "10:00",
            courseCode = "CS 101",
            isCompleted = false,
            createdByRole = UserRole.ADMIN
        )

        val entity = classMeeting.toEntity()
        assertEquals(classMeeting.id, entity.meetingId)
        assertEquals(classMeeting.title, entity.title)
        assertEquals(classMeeting.meetLink, entity.meetLink)
        assertEquals(classMeeting.scheduledDateEpochMs, entity.scheduledDateEpochMs)

        val mappedBack = entity.toClassMeeting()
        assertEquals(classMeeting.id, mappedBack.id)
        assertEquals(classMeeting.title, mappedBack.title)
        assertEquals(classMeeting.scheduledDateEpochMs, mappedBack.scheduledDateEpochMs)
        assertEquals(classMeeting.createdByRole, mappedBack.createdByRole)
    }
}
