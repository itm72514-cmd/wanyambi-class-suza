package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ClassroomDatabase
import com.example.data.local.dao.AcademicHierarchyDao
import com.example.data.local.entity.*
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
class RoomAcademicDatabaseTest {

    private lateinit var db: ClassroomDatabase
    private lateinit var dao: AcademicHierarchyDao

    @Before
    fun createDb() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, ClassroomDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.academicHierarchyDao()
    }

    @After
    fun closeDb() {
        db.close()
    }

    @Test
    fun testInsertAndQueryThreeYearsAndSixSemesters() = runBlocking {
        // Insert 3 Academic Years
        val years = listOf(
            AcademicYearEntity(1, "Mwaka wa Kwanza", "Year 1"),
            AcademicYearEntity(2, "Mwaka wa Pili", "Year 2"),
            AcademicYearEntity(3, "Mwaka wa Tatu", "Year 3")
        )
        dao.insertYears(years)

        val retrievedYears = dao.getAllYears().first()
        assertEquals(3, retrievedYears.size)

        // Insert 6 Semesters
        val semesters = listOf(
            SemesterEntity("Y1S1", 1, 1, "Muhula wa 1", "Semester 1", "Misingi ya CS"),
            SemesterEntity("Y1S2", 1, 2, "Muhula wa 2", "Semester 2", "Database Systems"),
            SemesterEntity("Y2S1", 2, 1, "Muhula wa 1", "Semester 1", "Networks & OS"),
            SemesterEntity("Y2S2", 2, 2, "Muhula wa 2", "Semester 2", "Mobile Dev"),
            SemesterEntity("Y3S1", 3, 1, "Muhula wa 1", "Semester 1", "AI & Security"),
            SemesterEntity("Y3S2", 3, 2, "Muhula wa 2", "Semester 2", "Capstone Project")
        )
        dao.insertSemesters(semesters)

        val retrievedSemesters = dao.getAllSemesters().first()
        assertEquals(6, retrievedSemesters.size)

        val year1Semesters = dao.getSemestersForYear(1).first()
        assertEquals(2, year1Semesters.size)
    }

    @Test
    fun testSemesterWithSubjectsRelationalQuery() = runBlocking {
        dao.insertYears(listOf(AcademicYearEntity(1, "Mwaka wa 1", "Year 1")))
        dao.insertSemesters(listOf(SemesterEntity("Y1S1", 1, 1, "Muhula wa 1", "Semester 1", "Desc")))

        dao.insertSubjects(
            listOf(
                SubjectEntity("CS101", "Y1S1", "CS 101", "Python", "Dkt. Mwangi", 4, "Intro to Python"),
                SubjectEntity("CS102", "Y1S1", "CS 102", "Web Basics", "Bi. Neema", 3, "HTML/CSS")
            )
        )

        val semesterWithSubjects = dao.getSemesterWithSubjects("Y1S1").first()
        assertNotNull(semesterWithSubjects)
        assertEquals("Y1S1", semesterWithSubjects?.semester?.semesterId)
        assertEquals(2, semesterWithSubjects?.subjects?.size)
    }

    @Test
    fun testAccessControlledMaterialsQueries() = runBlocking {
        dao.insertYears(listOf(AcademicYearEntity(1, "Mwaka wa 1", "Year 1")))
        dao.insertSemesters(listOf(SemesterEntity("Y1S1", 1, 1, "Muhula 1", "Sem 1", "Desc")))
        dao.insertSubject(SubjectEntity("CS101", "Y1S1", "CS 101", "Python", "Dkt. Mwangi", 4, "Desc"))

        // Insert 1 public video, 1 public note, and 1 faculty-restricted marking scheme
        val publicVideo = StudyMaterialEntity(
            materialId = "mat_v1",
            subjectId = "CS101",
            semesterId = "Y1S1",
            title = "Video ya Loops",
            description = "Tutorial",
            type = "VIDEO",
            urlOrPath = "http://video.url",
            authorName = "Admin",
            authorRole = "ADMIN",
            uploadedAt = "2026-11-01",
            isFacultyOnly = false
        )
        val restrictedMarkingScheme = StudyMaterialEntity(
            materialId = "mat_m1_restricted",
            subjectId = "CS101",
            semesterId = "Y1S1",
            title = "Marking Scheme ya Siri",
            description = "Faculty only exam key",
            type = "DOCUMENT",
            urlOrPath = "marking_scheme.pdf",
            authorName = "Admin",
            authorRole = "ADMIN",
            uploadedAt = "2026-11-01",
            isFacultyOnly = true
        )
        dao.insertMaterials(listOf(publicVideo, restrictedMarkingScheme))

        // Public materials query should return only 1 item
        val publicList = dao.getPublicMaterialsForSubject("CS101").first()
        assertEquals(1, publicList.size)
        assertEquals("Video ya Loops", publicList.first().title)

        // Faculty-restricted materials query should return only the 1 restricted item
        val restrictedList = dao.getFacultyRestrictedMaterialsForSubject("CS101").first()
        assertEquals(1, restrictedList.size)
        assertEquals("Marking Scheme ya Siri", restrictedList.first().title)
    }

    @Test
    fun testSynchronizationFlagAndOnlineOfflineStateTransitions() = runBlocking {
        dao.insertYears(listOf(AcademicYearEntity(1, "Mwaka wa 1", "Year 1")))
        dao.insertSemesters(listOf(SemesterEntity("Y1S1", 1, 1, "Muhula 1", "Sem 1", "Desc")))
        dao.insertSubject(SubjectEntity("CS101", "Y1S1", "CS 101", "Python", "Dkt. Mwangi", 4, "Desc"))

        val repository = com.example.data.repository.RoomAcademicRepository(dao)

        // 1. Move to Offline Mode
        repository.setOfflineMode(true)
        assertTrue(repository.isOfflineMode.value)
        assertTrue(repository.syncState.value.isOffline)

        // 2. Add study material while offline -> must have synchronization flag set (isSyncPending = true)
        val offlineMaterial = com.example.data.model.MaterialItem(
            id = "mat_offline_1",
            courseId = "CS101",
            semesterId = "Y1S1",
            title = "Nyenzo ya Offline",
            description = "Nothi zilizopakiwa bila intaneti",
            type = com.example.data.model.MaterialType.NOTES,
            urlOrPath = "notes_offline.pdf",
            authorName = "Amina Ally",
            authorRole = com.example.data.model.UserRole.STUDENT,
            uploadedAt = "2026-11-02 12:00"
        )
        repository.addStudyMaterial(offlineMaterial)

        // Verify pending sync flag in Room DAO
        val pendingCount = dao.getPendingSyncCount().first()
        assertEquals(1, pendingCount)

        val pendingMaterials = dao.getPendingSyncMaterialsList()
        assertEquals(1, pendingMaterials.size)
        assertTrue(pendingMaterials.first().isSyncPending)
        assertEquals("PENDING_SYNC", pendingMaterials.first().syncStatus)

        // 3. Move from Offline back to Online -> should automatically trigger synchronization and clear the flag
        repository.setOfflineMode(false)
        assertFalse(repository.isOfflineMode.value)
        assertFalse(repository.syncState.value.isOffline)

        // Verify that synchronization flag was cleared in Room cache
        val syncedMaterials = dao.getAllMaterials().first()
        val syncedItem = syncedMaterials.find { it.materialId == "mat_offline_1" }
        assertNotNull(syncedItem)
        assertFalse(syncedItem!!.isSyncPending)
        assertEquals("SYNCED", syncedItem.syncStatus)

        val finalPendingCount = dao.getPendingSyncCount().first()
        assertEquals(0, finalPendingCount)
    }

    @Test
    fun testAddUpdateAndDeleteSubjectInRoom() = runBlocking {
        dao.insertYears(listOf(AcademicYearEntity(1, "Mwaka wa 1", "Year 1")))
        dao.insertSemesters(listOf(SemesterEntity("Y1S1", 1, 1, "Muhula 1", "Sem 1", "Desc")))

        val initialSubject = SubjectEntity(
            subjectId = "CS999",
            semesterId = "Y1S1",
            code = "CS 999",
            name = "Advanced Machine Learning",
            lecturer = "Prof. Juma",
            credits = 4,
            description = "AI concepts and logic"
        )
        dao.insertSubject(initialSubject)

        val retrieved = dao.getAllSubjects().first()
        assertTrue(retrieved.any { it.subjectId == "CS999" && it.name == "Advanced Machine Learning" })

        // Update subject
        val updatedSubject = initialSubject.copy(
            name = "Deep Learning & Neural Nets",
            lecturer = "Prof. Lyimo",
            credits = 5
        )
        dao.updateSubject(updatedSubject)

        val afterUpdate = dao.getAllSubjects().first().find { it.subjectId == "CS999" }
        assertNotNull(afterUpdate)
        assertEquals("Deep Learning & Neural Nets", afterUpdate?.name)
        assertEquals("Prof. Lyimo", afterUpdate?.lecturer)
        assertEquals(5, afterUpdate?.credits)

        // Delete subject
        dao.deleteSubjectById("CS999")
        val afterDelete = dao.getAllSubjects().first()
        assertFalse(afterDelete.any { it.subjectId == "CS999" })
    }

    @Test
    fun testClassroomRepositoryCourseSubjectManagementAndPin() {
        val repo = com.example.data.repository.ClassroomRepository()

        // Test add course subject
        repo.addCourseSubject("Y2S1", "CS 209", "Cloud Architectures", "Eng. Daudi", 4, "Cloud systems")
        val added = repo.courses.value.find { it.code == "CS 209" }
        assertNotNull(added)
        assertEquals("Cloud Architectures", added?.name)

        // Test update course subject
        repo.updateCourseSubject(added!!.id, "Y2S1", "CS 209", "Cloud Architectures & Docker", "Eng. Daudi", 4, "Microservices")
        val updated = repo.courses.value.find { it.id == added.id }
        assertEquals("Cloud Architectures & Docker", updated?.name)

        // Test delete course subject
        repo.deleteCourseSubject(added.id)
        assertNull(repo.courses.value.find { it.id == added.id })

        // Test Admin PIN update
        repo.updateAdminPin("4321")
        assertEquals("4321", repo.adminPin.value)
    }

    @Test
    fun testUpsertPreservesChildrenAndConcurrentSeedingAvoidsForeignKeyCrash() = runBlocking {
        val classroomRepo = com.example.data.repository.ClassroomRepository()
        val roomRepo = com.example.data.repository.RoomAcademicRepository(dao)

        // Fire concurrent seeding calls on IO workers
        coroutineScope {
            val jobs = (1..6).map {
                async(kotlinx.coroutines.Dispatchers.IO) {
                    roomRepo.seedDatabaseIfEmpty(
                        years = classroomRepo.years.value,
                        semesters = classroomRepo.semesters.value,
                        courses = classroomRepo.courses.value,
                        materials = classroomRepo.materials.value
                    )
                }
            }
            jobs.forEach { it.await() }
        }

        // Re-upserting parent years and semesters must NOT cascade-delete child subjects
        dao.insertYears(listOf(AcademicYearEntity(1, "Mwaka wa Kwanza (Updated)", "Year 1")))
        dao.insertSemesters(listOf(SemesterEntity("Y1S1", 1, 1, "Muhula wa 1", "Semester 1", "Updated desc")))

        val allSubjects = dao.getAllSubjects().first()
        assertEquals(20, allSubjects.size)
        assertTrue(allSubjects.any { it.subjectId == "AHP101" })
    }
}

