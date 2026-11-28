package com.example.data.local.dao

import androidx.room.*
import com.example.data.local.entity.*
import kotlinx.coroutines.flow.Flow

@Dao
interface AcademicHierarchyDao {

    // --- Level 1: Academic Years ---
    @Query("SELECT * FROM academic_years ORDER BY yearNumber ASC")
    fun getAllYears(): Flow<List<AcademicYearEntity>>

    @Transaction
    @Query("SELECT * FROM academic_years WHERE yearNumber = :yearNumber")
    fun getYearWithSemesters(yearNumber: Int): Flow<YearWithSemesters?>

    @Upsert
    suspend fun insertYears(years: List<AcademicYearEntity>)

    // --- Level 2: 6 Semesters ---
    @Query("SELECT * FROM semesters ORDER BY yearNumber ASC, semesterNumber ASC")
    fun getAllSemesters(): Flow<List<SemesterEntity>>

    @Query("SELECT * FROM semesters WHERE yearNumber = :yearNumber ORDER BY semesterNumber ASC")
    fun getSemestersForYear(yearNumber: Int): Flow<List<SemesterEntity>>

    @Query("SELECT * FROM semesters WHERE semesterId = :semesterId")
    fun getSemesterById(semesterId: String): Flow<SemesterEntity?>

    @Transaction
    @Query("SELECT * FROM semesters WHERE semesterId = :semesterId")
    fun getSemesterWithSubjects(semesterId: String): Flow<SemesterWithSubjects?>

    @Upsert
    suspend fun insertSemesters(semesters: List<SemesterEntity>)

    // --- Level 3: Subjects / Courses ---
    @Query("SELECT * FROM subjects ORDER BY code ASC")
    fun getAllSubjects(): Flow<List<SubjectEntity>>

    @Query("SELECT * FROM subjects WHERE semesterId = :semesterId ORDER BY code ASC")
    fun getSubjectsForSemester(semesterId: String): Flow<List<SubjectEntity>>

    @Transaction
    @Query("SELECT * FROM subjects WHERE subjectId = :subjectId")
    fun getSubjectWithMaterials(subjectId: String): Flow<SubjectWithMaterials?>

    @Upsert
    suspend fun insertSubject(subject: SubjectEntity)

    @Upsert
    suspend fun insertSubjects(subjects: List<SubjectEntity>)

    @Update
    suspend fun updateSubject(subject: SubjectEntity)

    @Query("DELETE FROM subjects WHERE subjectId = :subjectId")
    suspend fun deleteSubjectById(subjectId: String)

    // --- Level 4: Study Materials (Videos, Photos, Notes, Past Papers) ---
    @Query("SELECT * FROM study_materials ORDER BY uploadedAt DESC")
    fun getAllMaterials(): Flow<List<StudyMaterialEntity>>

    @Query("SELECT * FROM study_materials WHERE semesterId = :semesterId ORDER BY uploadedAt DESC")
    fun getMaterialsForSemester(semesterId: String): Flow<List<StudyMaterialEntity>>

    @Query("SELECT * FROM study_materials WHERE subjectId = :subjectId ORDER BY uploadedAt DESC")
    fun getMaterialsForSubject(subjectId: String): Flow<List<StudyMaterialEntity>>

    // Access-controlled: Public materials for students and admins
    @Query("SELECT * FROM study_materials WHERE subjectId = :subjectId AND isFacultyOnly = 0 ORDER BY uploadedAt DESC")
    fun getPublicMaterialsForSubject(subjectId: String): Flow<List<StudyMaterialEntity>>

    // Access-controlled: Restricted faculty & admin materials (Marking schemes, Grade sheets)
    @Query("SELECT * FROM study_materials WHERE subjectId = :subjectId AND isFacultyOnly = 1 ORDER BY uploadedAt DESC")
    fun getFacultyRestrictedMaterialsForSubject(subjectId: String): Flow<List<StudyMaterialEntity>>

    // Bookmarked materials for offline reading
    @Query("SELECT * FROM study_materials WHERE isBookmarked = 1 ORDER BY uploadedAt DESC")
    fun getBookmarkedMaterials(): Flow<List<StudyMaterialEntity>>

    @Upsert
    suspend fun insertMaterial(material: StudyMaterialEntity)

    @Upsert
    suspend fun insertMaterials(materials: List<StudyMaterialEntity>)

    @Update
    suspend fun updateMaterial(material: StudyMaterialEntity)

    @Query("DELETE FROM study_materials WHERE materialId = :materialId")
    suspend fun deleteMaterialById(materialId: String)

    @Query("UPDATE study_materials SET isBookmarked = :isBookmarked WHERE materialId = :materialId")
    suspend fun updateBookmarkStatus(materialId: String, isBookmarked: Boolean)

    // --- Synchronization & Consistency Methods ---
    @Query("SELECT * FROM study_materials WHERE isSyncPending = 1 ORDER BY uploadedAt DESC")
    fun getPendingSyncMaterials(): Flow<List<StudyMaterialEntity>>

    @Query("SELECT * FROM study_materials WHERE isSyncPending = 1 ORDER BY uploadedAt DESC")
    suspend fun getPendingSyncMaterialsList(): List<StudyMaterialEntity>

    @Query("UPDATE study_materials SET isSyncPending = 0, syncStatus = 'SYNCED' WHERE materialId = :materialId")
    suspend fun markMaterialSynced(materialId: String)

    @Query("UPDATE study_materials SET isSyncPending = 1, syncStatus = 'PENDING_SYNC' WHERE materialId = :materialId")
    suspend fun markMaterialPendingSync(materialId: String)

    @Query("UPDATE study_materials SET isSyncPending = 0, syncStatus = 'SYNCED'")
    suspend fun markAllMaterialsSynced()

    @Query("SELECT COUNT(*) FROM study_materials WHERE isSyncPending = 1")
    fun getPendingSyncCount(): Flow<Int>

    // --- Level 5: Scheduled Class Meetings ---
    @Query("SELECT * FROM class_meetings ORDER BY scheduledDateEpochMs ASC")
    fun getAllMeetings(): Flow<List<MeetingEntity>>

    @Upsert
    suspend fun insertMeeting(meeting: MeetingEntity)

    @Upsert
    suspend fun insertMeetings(meetings: List<MeetingEntity>)

    @Update
    suspend fun updateMeeting(meeting: MeetingEntity)

    @Query("DELETE FROM class_meetings WHERE meetingId = :meetingId")
    suspend fun deleteMeetingById(meetingId: String)

    @Query("UPDATE class_meetings SET isLive = :isLive WHERE meetingId = :meetingId")
    suspend fun updateMeetingLiveStatus(meetingId: String, isLive: Boolean)

    @Query("UPDATE class_meetings SET isCompleted = :isCompleted WHERE meetingId = :meetingId")
    suspend fun updateMeetingCompletedStatus(meetingId: String, isCompleted: Boolean)

    @Transaction
    suspend fun seedAcademicHierarchy(
        years: List<AcademicYearEntity>,
        semesters: List<SemesterEntity>,
        subjects: List<SubjectEntity>,
        materials: List<StudyMaterialEntity>
    ) {
        insertYears(years)
        insertSemesters(semesters)
        insertSubjects(subjects)
        insertMaterials(materials)
    }
}

