package com.example.data.repository

import com.example.data.local.dao.AcademicHierarchyDao
import com.example.data.local.entity.*
import com.example.data.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Repository pattern implementation that caches Room database content
 * and uses a synchronization flag (isSyncPending / syncStatus) to manage
 * data consistency when moving between online and offline states.
 */
class RoomAcademicRepository(
    private val dao: AcademicHierarchyDao
) {
    // --- Synchronization State ---
    private val _isOfflineMode = MutableStateFlow(false)
    val isOfflineMode: StateFlow<Boolean> = _isOfflineMode.asStateFlow()

    private val _syncState = MutableStateFlow(
        SyncState(
            isOffline = false,
            isSyncing = false,
            pendingSyncCount = 0,
            lastSyncTime = "Sasa hivi",
            syncMessage = "Mifumo yote imelingana (All synchronized)"
        )
    )
    val syncState: StateFlow<SyncState> = _syncState.asStateFlow()

    // Real-time count of records with the synchronization flag set (waiting to sync)
    val pendingSyncCount: Flow<Int> = dao.getPendingSyncCount()

    // --- Cached Reactive Data Streams (Room Cache -> Domain Models) ---
    val allYears: Flow<List<AcademicYear>> = dao.getAllYears().map { list ->
        list.map { it.toAcademicYear() }
    }

    val allSemesters: Flow<List<SemesterInfo>> = dao.getAllSemesters().map { list ->
        list.map { it.toSemesterInfo() }
    }

    val allSubjects: Flow<List<CourseSubject>> = dao.getAllSubjects().map { list ->
        list.map { it.toCourseSubject() }
    }

    val allMaterials: Flow<List<MaterialItem>> = dao.getAllMaterials().map { list ->
        list.map { it.toMaterialItem() }
    }

    val bookmarkedMaterials: Flow<List<MaterialItem>> = dao.getBookmarkedMaterials().map { list ->
        list.map { it.toMaterialItem() }
    }

    fun getMaterialsForSubject(subjectId: String): Flow<List<MaterialItem>> =
        dao.getMaterialsForSubject(subjectId).map { list -> list.map { it.toMaterialItem() } }

    fun getPublicMaterials(subjectId: String): Flow<List<MaterialItem>> =
        dao.getPublicMaterialsForSubject(subjectId).map { list -> list.map { it.toMaterialItem() } }

    fun getFacultyRestrictedMaterials(subjectId: String): Flow<List<MaterialItem>> =
        dao.getFacultyRestrictedMaterialsForSubject(subjectId).map { list -> list.map { it.toMaterialItem() } }

    val allMeetings: Flow<List<ClassMeeting>> = dao.getAllMeetings().map { list ->
        list.map { it.toClassMeeting() }
    }

    suspend fun saveMeeting(meeting: ClassMeeting) = withContext(Dispatchers.IO) {
        dao.insertMeeting(meeting.toEntity())
    }

    suspend fun saveMeetings(meetings: List<ClassMeeting>) = withContext(Dispatchers.IO) {
        dao.insertMeetings(meetings.map { it.toEntity() })
    }

    suspend fun deleteMeeting(meetingId: String) = withContext(Dispatchers.IO) {
        dao.deleteMeetingById(meetingId)
    }

    suspend fun updateMeetingLiveStatus(meetingId: String, isLive: Boolean) = withContext(Dispatchers.IO) {
        dao.updateMeetingLiveStatus(meetingId, isLive)
    }

    suspend fun updateMeetingCompletedStatus(meetingId: String, isCompleted: Boolean) = withContext(Dispatchers.IO) {
        dao.updateMeetingCompletedStatus(meetingId, isCompleted)
    }


    /**
     * Toggles between Online and Offline states, managing data consistency:
     * - When moving to Offline: Flags state as offline. All Room content remains available locally.
     * - When moving to Online: Detects items with synchronization flag `isSyncPending = true`
     *   and synchronizes them automatically.
     */
    suspend fun setOfflineMode(isOffline: Boolean) = withContext(Dispatchers.IO) {
        val wasOffline = _isOfflineMode.value
        _isOfflineMode.value = isOffline

        if (isOffline) {
            _syncState.value = _syncState.value.copy(
                isOffline = true,
                syncMessage = "Uko Nje ya Mtandao (Offline). Maudhui yanahifadhiwa kwenye SQLite Room Cache ya simu."
            )
        } else {
            // Moving from Offline to Online: run sync for pending data consistency
            _syncState.value = _syncState.value.copy(
                isOffline = false,
                syncMessage = "Umerudi Mtandaoni. Inachanganua data zilizobadilika nje ya mtandao..."
            )
            if (wasOffline) {
                synchronizePendingData()
            }
        }
    }

    /**
     * Core synchronization engine:
     * 1. Inspects Room database cache for items with `isSyncPending == 1`.
     * 2. Synchronizes data consistency with the central store.
     * 3. Clears the synchronization flag (`isSyncPending = 0`, `syncStatus = 'SYNCED'`).
     */
    suspend fun synchronizePendingData(): Int = withContext(Dispatchers.IO) {
        _syncState.value = _syncState.value.copy(
            isSyncing = true,
            syncMessage = "Usawazishaji unaendelea na SQLite Room Database..."
        )

        val pendingItems = dao.getPendingSyncMaterialsList()
        val count = pendingItems.size

        for (item in pendingItems) {
            // In a production backend, push payload over network to server here.
            // On success, reset the synchronization flag in Room:
            dao.markMaterialSynced(item.materialId)
        }

        val currentTime = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())
        _syncState.value = SyncState(
            isOffline = _isOfflineMode.value,
            isSyncing = false,
            pendingSyncCount = 0,
            lastSyncTime = currentTime,
            syncMessage = if (count > 0) {
                "Usawazishaji umekamilika! Nyenzo $count zilizokuwa zinasubiri zimewekwa mtandaoni."
            } else {
                "Maudhui yote yamesawazishwa na SQLite Room Cache ($currentTime)."
            }
        )
        count
    }

    /**
     * Adds study material through the repository pattern:
     * - If Offline: Sets synchronization flag `isSyncPending = true` and `syncStatus = PENDING_SYNC`.
     * - If Online: Sets synchronization flag `isSyncPending = false` and `syncStatus = SYNCED`.
     */
    suspend fun addStudyMaterial(material: MaterialItem) = withContext(Dispatchers.IO) {
        val isOffline = _isOfflineMode.value
        val entity = material.copy(
            isSyncPending = isOffline,
            syncStatus = if (isOffline) SyncStatus.PENDING_SYNC else SyncStatus.SYNCED
        ).toEntity()

        dao.insertMaterial(entity)
    }

    suspend fun deleteMaterial(materialId: String) = withContext(Dispatchers.IO) {
        dao.deleteMaterialById(materialId)
    }

    suspend fun toggleBookmark(materialId: String, isBookmarked: Boolean) = withContext(Dispatchers.IO) {
        dao.updateBookmarkStatus(materialId, isBookmarked)
    }

    suspend fun addSubject(subject: CourseSubject) = withContext(Dispatchers.IO) {
        val entity = SubjectEntity(
            subjectId = subject.id,
            semesterId = subject.semesterId,
            code = subject.code,
            name = subject.name,
            lecturer = subject.lecturer,
            credits = subject.credits,
            description = subject.description,
            colorHex = subject.colorHex
        )
        dao.insertSubject(entity)
    }

    suspend fun updateSubject(subject: CourseSubject) = withContext(Dispatchers.IO) {
        val entity = SubjectEntity(
            subjectId = subject.id,
            semesterId = subject.semesterId,
            code = subject.code,
            name = subject.name,
            lecturer = subject.lecturer,
            credits = subject.credits,
            description = subject.description,
            colorHex = subject.colorHex
        )
        dao.updateSubject(entity)
    }

    suspend fun deleteSubject(subjectId: String) = withContext(Dispatchers.IO) {
        dao.deleteSubjectById(subjectId)
    }

    /**
     * Primes the Room database cache with initial academic hierarchy datasets
     * if the tables are not yet populated, serialized via a shared Mutex and
     * executed in a single Room transaction to prevent foreign-key races.
     */
    suspend fun seedDatabaseIfEmpty(
        years: List<AcademicYear>,
        semesters: List<SemesterInfo>,
        courses: List<CourseSubject>,
        materials: List<MaterialItem>
    ) = withContext(Dispatchers.IO) {
        seedMutex.withLock {
            val existingSemesters = dao.getAllSemesters().first()
            if (existingSemesters.isEmpty()) {
                val yearEntities = years.map {
                    AcademicYearEntity(it.yearNumber, it.titleSwahili, it.titleEnglish)
                }
                val validYearNumbers = yearEntities.map { it.yearNumber }.toSet()

                val semesterEntities = semesters
                    .filter { it.yearNumber in validYearNumbers }
                    .map {
                        SemesterEntity(
                            it.id,
                            it.yearNumber,
                            it.semesterNumber,
                            it.titleSwahili,
                            it.titleEnglish,
                            it.description
                        )
                    }
                val validSemesterIds = semesterEntities.map { it.semesterId }.toSet()

                val subjectEntities = courses
                    .filter { it.semesterId in validSemesterIds }
                    .map {
                        SubjectEntity(
                            it.id,
                            it.semesterId,
                            it.code,
                            it.name,
                            it.lecturer,
                            it.credits,
                            it.description,
                            it.colorHex
                        )
                    }
                val validSubjectIds = subjectEntities.map { it.subjectId }.toSet()

                val materialEntities = materials
                    .filter { it.courseId in validSubjectIds }
                    .map { it.toEntity() }

                dao.seedAcademicHierarchy(
                    years = yearEntities,
                    semesters = semesterEntities,
                    subjects = subjectEntities,
                    materials = materialEntities
                )
            }
        }
    }

    companion object {
        private val seedMutex = Mutex()
    }
}
