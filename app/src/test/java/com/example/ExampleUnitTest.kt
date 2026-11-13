package com.example

import com.example.data.model.AuthResultType
import com.example.data.model.MaterialType
import com.example.data.model.StudentStatus
import com.example.data.model.UserRole
import com.example.data.repository.ClassroomRepository
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class ExampleUnitTest {

    private lateinit var repository: ClassroomRepository

    @Before
    fun setup() {
        repository = ClassroomRepository()
    }

    @Test
    fun testAcademicStructureHasThreeYearsAndSixSemesters() {
        val years = repository.years.value
        assertEquals(3, years.size)

        val semesters = repository.semesters.value
        assertEquals(6, semesters.size)

        // Check Year 1 has Sem 1 & Sem 2
        val y1Semesters = semesters.filter { it.yearNumber == 1 }
        assertEquals(2, y1Semesters.size)
        assertTrue(y1Semesters.any { it.id == "Y1S1" })
        assertTrue(y1Semesters.any { it.id == "Y1S2" })
    }

    @Test
    fun testStudentLoginRejectsEmptyCredentials() {
        val (emptyResult, msg) = repository.loginStudent("", "")
        assertEquals(AuthResultType.INVALID_CREDENTIALS, emptyResult)
        assertEquals("Barua pepe au nenosiri si sahihi.", msg)
    }

    @Test
    fun testAdminPasscodeUpdate() {
        repository.updateClassPasscode("NEWCODE888")
        assertEquals("NEWCODE888", repository.classAccessCode.value)
    }

    @Test
    fun testMaterialUploadAndModeration() {
        val initialCount = repository.materials.value.size
        repository.addMaterial(
            courseId = "AHP101",
            semesterId = "Y1S1",
            title = "Video ya Kujifunza",
            description = "Mafunzo ya ziada",
            type = MaterialType.VIDEO,
            urlOrPath = "https://example.com/video.mp4"
        )
        assertEquals(initialCount + 1, repository.materials.value.size)

        val uploaded = repository.materials.value.first()
        repository.deleteMaterial(uploaded.id)
        assertEquals(initialCount, repository.materials.value.size)
    }

    @Test
    fun testStudentRosterControl() {
        val initialCount = repository.students.value.size
        repository.addStudent("Baraka Juma", "baraka@darasa.ac.tz", "AHP/22/555", 2)
        assertEquals(initialCount + 1, repository.students.value.size)

        val newStudent = repository.students.value.first()
        repository.updateStudentStatus(newStudent.id, StudentStatus.BLOCKED)
        assertEquals(StudentStatus.BLOCKED, repository.students.value.first { it.id == newStudent.id }.status)

        repository.removeStudent(newStudent.id)
        assertEquals(initialCount, repository.students.value.size)
    }

    @Test
    fun testAccessControlledFacultyOnlyMaterials() {
        val facultyMaterials = repository.materials.value.filter { it.isFacultyOnly }
        assertTrue(facultyMaterials.isNotEmpty())
        assertTrue(facultyMaterials.any { it.title.contains("Marking Scheme") })
    }

    @Test
    fun testToggleSemesterVisibilityAndEditDetails() {
        val initialVisibility = repository.semesters.value.first { it.id == "Y1S1" }.isVisible
        repository.toggleSemesterVisibility("Y1S1")
        val updatedVisibility = repository.semesters.value.first { it.id == "Y1S1" }.isVisible
        assertEquals(!initialVisibility, updatedVisibility)

        repository.updateSemesterDetails("Y1S1", "Muhula wa 1 Ulioboreshwa", "Semester 1 Updated", "Maelezo mapya")
        val edited = repository.semesters.value.first { it.id == "Y1S1" }
        assertEquals("Muhula wa 1 Ulioboreshwa", edited.titleSwahili)
        assertEquals("Semester 1 Updated", edited.titleEnglish)
        assertEquals("Maelezo mapya", edited.description)
    }

    @Test
    fun testMeetingTranscriptCreationSerializationAndDeletion() {
        val initialCount = repository.transcripts.value.size

        val transcript = repository.saveMeetingTranscript(
            meetingId = "meet_animal_nutrition",
            meetingTitle = "AHP 112: Animal Nutrition Discussion",
            courseCode = "AHP 112",
            text = "Leo tumejadili mahitaji ya protini kwa ng'ombe wa maziwa Zanzibar na aina za majani ya malisho.",
            language = "sw-TZ",
            isSummary = false
        )

        assertNotNull(transcript.id)
        assertEquals("meet_animal_nutrition", transcript.meetingId)
        assertEquals("AHP 112", transcript.courseCode)
        assertEquals("sw-TZ", transcript.language)
        assertEquals(initialCount + 1, repository.transcripts.value.size)

        // Test serialization toMap and fromMap
        val map = transcript.toMap()
        assertEquals(transcript.id, map["id"])
        assertEquals(transcript.text, map["text"])
        assertEquals("sw-TZ", map["language"])

        val deserialized = com.example.data.model.MeetingTranscript.fromMap(transcript.id, map)
        assertEquals(transcript.id, deserialized.id)
        assertEquals(transcript.text, deserialized.text)
        assertEquals(transcript.authorName, deserialized.authorName)

        // Test deletion
        repository.deleteMeetingTranscript(transcript.id)
        assertEquals(initialCount, repository.transcripts.value.size)
        assertFalse(repository.transcripts.value.any { it.id == transcript.id })
    }
}
