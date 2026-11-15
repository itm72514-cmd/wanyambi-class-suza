package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.*
import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Extension to await Google Play Tasks in Kotlin Coroutines safely.
 */
suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { result -> continuation.resume(result) }
    addOnFailureListener { exception -> continuation.resumeWithException(exception) }
    addOnCanceledListener { continuation.cancel() }
}

/**
 * Basic Repository class managing classroom data storage in Firebase Firestore:
 * - User Profiles with Role-Based Access Control (Admin, Co-Admin, CR, Student)
 * - Academic Courses & Semester Curriculums
 * - Study Materials (Videos, Notes, PDFs, Whiteboard Photos)
 * - Scheduled Class Meetings & Announcements
 */
class FirestoreClassroomRepository(
    private val customFirestore: FirebaseFirestore? = null,
    private val databaseId: String? = null
) {

    constructor(context: Context) : this(
        customFirestore = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        databaseId = context.applicationContext.getString(R.string.firestore_database_id)
    )

    private val db: FirebaseFirestore
        get() = customFirestore
            ?: databaseId?.takeIf { it.isNotBlank() }?.let { FirebaseFirestore.getInstance(it) }
            ?: throw IllegalStateException("FirestoreClassroomRepository requires customFirestore or databaseId")

    companion object {
        const val COLLECTION_USERS = "users"
        const val COLLECTION_MATERIALS = "materials"
        const val COLLECTION_COURSES = "courses"
        const val COLLECTION_MEETINGS = "meetings"
        const val COLLECTION_ANNOUNCEMENTS = "announcements"
        const val COLLECTION_TRANSCRIPTS = "meeting_transcripts"
    }

    // =========================================================================
    // 1. USER PROFILES & ROLE-BASED ACCESS CONTROL (RBAC)
    // =========================================================================

    /**
     * Creates or updates a user profile with role-based access fields
     */
    suspend fun saveUserProfile(profile: UserProfile): Result<Unit> = runCatching {
        val docRef = if (profile.id.isNotBlank()) {
            db.collection(COLLECTION_USERS).document(profile.id)
        } else {
            db.collection(COLLECTION_USERS).document()
        }
        val targetId = docRef.id
        val finalProfile = if (profile.id.isBlank()) profile.copy(id = targetId) else profile
        docRef.set(finalProfile.toMap(), SetOptions.merge()).awaitTask()
    }

    /**
     * Listens to real-time changes to a specific user's profile and permissions
     */
    fun getUserProfileFlow(userId: String): Flow<UserProfile?> = callbackFlow {
        if (userId.isBlank()) {
            trySend(null)
            close()
            return@callbackFlow
        }

        val listener = db.collection(COLLECTION_USERS).document(userId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(null)
                    return@addSnapshotListener
                }
                if (snapshot != null && snapshot.exists()) {
                    val data = snapshot.data ?: emptyMap<String, Any?>()
                    trySend(UserProfile.fromMap(snapshot.id, data))
                } else {
                    trySend(null)
                }
            }

        awaitClose { listener.remove() }
    }

    /**
     * Fetches a single user profile once
     */
    suspend fun getUserProfile(userId: String): Result<UserProfile?> = runCatching {
        if (userId.isBlank()) return@runCatching null
        val snapshot = db.collection(COLLECTION_USERS).document(userId).get().awaitTask()
        if (snapshot.exists()) {
            UserProfile.fromMap(snapshot.id, snapshot.data ?: emptyMap())
        } else {
            null
        }
    }

    /**
     * Real-time stream of all user profiles in the institution, optionally filtered by Role
     */
    fun getUsersFlow(role: UserRole? = null): Flow<List<UserProfile>> = callbackFlow {
        var query: Query = db.collection(COLLECTION_USERS)
        if (role != null) {
            query = query.whereEqualTo("role", role.name)
        }

        val listener = query.addSnapshotListener { snapshot, error ->
            if (error != null) {
                trySend(emptyList())
                return@addSnapshotListener
            }
            val users = snapshot?.documents?.mapNotNull { doc ->
                doc.data?.let { UserProfile.fromMap(doc.id, it) }
            } ?: emptyList()
            trySend(users)
        }

        awaitClose { listener.remove() }
    }

    /**
     * Updates user role and custom permissions (Admin only operation)
     */
    suspend fun updateUserRole(
        userId: String,
        newRole: UserRole,
        permissions: List<String> = emptyList()
    ): Result<Unit> = runCatching {
        val updates = mapOf(
            "role" to newRole.name,
            "permissions" to permissions,
            "lastActiveEpochMs" to System.currentTimeMillis()
        )
        db.collection(COLLECTION_USERS).document(userId).update(updates).awaitTask()
    }

    /**
     * Updates student approval status (Active, Pending, Blocked)
     */
    suspend fun updateUserStatus(
        userId: String,
        status: StudentStatus
    ): Result<Unit> = runCatching {
        db.collection(COLLECTION_USERS).document(userId)
            .update("status", status.name, "lastActiveEpochMs", System.currentTimeMillis())
            .awaitTask()
    }

    // =========================================================================
    // 2. STUDY MATERIALS REPOSITORY
    // =========================================================================

    /**
     * Saves or adds study material (Video, Notes, Photo, Document)
     */
    suspend fun addMaterial(material: MaterialItem): Result<String> = runCatching {
        val docRef = if (material.id.isNotBlank()) {
            db.collection(COLLECTION_MATERIALS).document(material.id)
        } else {
            db.collection(COLLECTION_MATERIALS).document()
        }

        val payload = mapOf(
            "id" to docRef.id,
            "courseId" to material.courseId,
            "semesterId" to material.semesterId,
            "title" to material.title,
            "description" to material.description,
            "type" to material.type.name,
            "urlOrPath" to material.urlOrPath,
            "authorName" to material.authorName,
            "authorRole" to material.authorRole.name,
            "uploadedAt" to material.uploadedAt,
            "isApproved" to material.isApproved,
            "viewsCount" to material.viewsCount,
            "isBookmarked" to material.isBookmarked,
            "isFacultyOnly" to material.isFacultyOnly,
            "fileSizeMb" to material.fileSizeMb,
            "isCompressed" to material.isCompressed,
            "compressionSavingsPercent" to material.compressionSavingsPercent,
            "localCachePath" to material.localCachePath,
            "isSyncPending" to false,
            "syncStatus" to SyncStatus.SYNCED.name
        )

        docRef.set(payload, SetOptions.merge()).awaitTask()
        docRef.id
    }

    /**
     * Real-time stream of materials filtered optionally by semester or course
     */
    fun getMaterialsFlow(semesterId: String? = null, courseId: String? = null): Flow<List<MaterialItem>> = callbackFlow {
        var query: Query = db.collection(COLLECTION_MATERIALS)
        if (!semesterId.isNullOrBlank()) {
            query = query.whereEqualTo("semesterId", semesterId)
        }
        if (!courseId.isNullOrBlank()) {
            query = query.whereEqualTo("courseId", courseId)
        }

        val listener = query.addSnapshotListener { snapshot, error ->
            if (error != null) {
                trySend(emptyList())
                return@addSnapshotListener
            }
            val items = snapshot?.documents?.mapNotNull { doc ->
                val data = doc.data ?: return@mapNotNull null
                val typeStr = data["type"] as? String ?: MaterialType.DOCUMENT.name
                val type = try { MaterialType.valueOf(typeStr) } catch (e: Exception) { MaterialType.DOCUMENT }
                val roleStr = data["authorRole"] as? String ?: UserRole.STUDENT.name
                val role = try { UserRole.valueOf(roleStr) } catch (e: Exception) { UserRole.STUDENT }

                MaterialItem(
                    id = doc.id,
                    courseId = data["courseId"] as? String ?: "",
                    semesterId = data["semesterId"] as? String ?: "",
                    title = data["title"] as? String ?: "",
                    description = data["description"] as? String ?: "",
                    type = type,
                    urlOrPath = data["urlOrPath"] as? String ?: "",
                    authorName = data["authorName"] as? String ?: "",
                    authorRole = role,
                    uploadedAt = data["uploadedAt"] as? String ?: "",
                    isApproved = data["isApproved"] as? Boolean ?: true,
                    viewsCount = (data["viewsCount"] as? Number)?.toInt() ?: 0,
                    isBookmarked = data["isBookmarked"] as? Boolean ?: false,
                    isFacultyOnly = data["isFacultyOnly"] as? Boolean ?: false,
                    fileSizeMb = (data["fileSizeMb"] as? Number)?.toDouble() ?: 0.0,
                    isCompressed = data["isCompressed"] as? Boolean ?: false,
                    compressionSavingsPercent = (data["compressionSavingsPercent"] as? Number)?.toInt() ?: 0,
                    localCachePath = data["localCachePath"] as? String,
                    isSyncPending = false,
                    syncStatus = SyncStatus.SYNCED
                )
            } ?: emptyList()
            trySend(items)
        }

        awaitClose { listener.remove() }
    }

    /**
     * Deletes a study material document
     */
    suspend fun deleteMaterial(materialId: String): Result<Unit> = runCatching {
        db.collection(COLLECTION_MATERIALS).document(materialId).delete().awaitTask()
    }

    /**
     * Toggles bookmark state on a material
     */
    suspend fun toggleBookmark(materialId: String, isBookmarked: Boolean): Result<Unit> = runCatching {
        db.collection(COLLECTION_MATERIALS).document(materialId)
            .update("isBookmarked", isBookmarked)
            .awaitTask()
    }

    // =========================================================================
    // 3. COURSE SUBJECTS REPOSITORY
    // =========================================================================

    /**
     * Saves or creates a course subject
     */
    suspend fun saveCourse(course: CourseSubject): Result<Unit> = runCatching {
        val docRef = db.collection(COLLECTION_COURSES).document(course.id)
        val payload = mapOf(
            "id" to course.id,
            "semesterId" to course.semesterId,
            "code" to course.code,
            "name" to course.name,
            "lecturer" to course.lecturer,
            "credits" to course.credits,
            "description" to course.description,
            "colorHex" to course.colorHex
        )
        docRef.set(payload, SetOptions.merge()).awaitTask()
    }

    /**
     * Real-time stream of courses for a semester
     */
    fun getCoursesFlow(semesterId: String? = null): Flow<List<CourseSubject>> = callbackFlow {
        var query: Query = db.collection(COLLECTION_COURSES)
        if (!semesterId.isNullOrBlank()) {
            query = query.whereEqualTo("semesterId", semesterId)
        }

        val listener = query.addSnapshotListener { snapshot, error ->
            if (error != null) {
                trySend(emptyList())
                return@addSnapshotListener
            }
            val courses = snapshot?.documents?.mapNotNull { doc ->
                val data = doc.data ?: return@mapNotNull null
                CourseSubject(
                    id = doc.id,
                    semesterId = data["semesterId"] as? String ?: "",
                    code = data["code"] as? String ?: "",
                    name = data["name"] as? String ?: "",
                    lecturer = data["lecturer"] as? String ?: "",
                    credits = (data["credits"] as? Number)?.toInt() ?: 3,
                    description = data["description"] as? String ?: "",
                    colorHex = (data["colorHex"] as? Number)?.toLong() ?: 0xFF4338CA
                )
            } ?: emptyList()
            trySend(courses)
        }

        awaitClose { listener.remove() }
    }

    // =========================================================================
    // 4. CLASS MEETINGS REPOSITORY
    // =========================================================================

    /**
     * Saves a scheduled class meeting
     */
    suspend fun saveMeeting(meeting: ClassMeeting): Result<Unit> = runCatching {
        val docRef = if (meeting.id.isNotBlank()) {
            db.collection(COLLECTION_MEETINGS).document(meeting.id)
        } else {
            db.collection(COLLECTION_MEETINGS).document()
        }

        val payload = mapOf(
            "id" to docRef.id,
            "title" to meeting.title,
            "description" to meeting.description,
            "scheduledTime" to meeting.scheduledTime,
            "duration" to meeting.duration,
            "platform" to meeting.platform,
            "meetLink" to meeting.meetLink,
            "hostName" to meeting.hostName,
            "isLive" to meeting.isLive,
            "scheduledDateEpochMs" to meeting.scheduledDateEpochMs,
            "dateDisplay" to meeting.dateDisplay,
            "timeDisplay" to meeting.timeDisplay,
            "courseCode" to meeting.courseCode,
            "isCompleted" to meeting.isCompleted,
            "createdByRole" to meeting.createdByRole.name
        )
        docRef.set(payload, SetOptions.merge()).awaitTask()
    }

    /**
     * Real-time stream of upcoming and past meetings
     */
    fun getMeetingsFlow(): Flow<List<ClassMeeting>> = callbackFlow {
        val listener = db.collection(COLLECTION_MEETINGS)
            .orderBy("scheduledDateEpochMs", Query.Direction.ASCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val meetings = snapshot?.documents?.mapNotNull { doc ->
                    val data = doc.data ?: return@mapNotNull null
                    val roleStr = data["createdByRole"] as? String ?: UserRole.ADMIN.name
                    val role = try { UserRole.valueOf(roleStr) } catch (e: Exception) { UserRole.ADMIN }

                    ClassMeeting(
                        id = doc.id,
                        title = data["title"] as? String ?: "",
                        description = data["description"] as? String ?: "",
                        scheduledTime = data["scheduledTime"] as? String ?: "Leo saa 17:00",
                        duration = data["duration"] as? String ?: "Dakika 60",
                        platform = data["platform"] as? String ?: "Google Meet",
                        meetLink = data["meetLink"] as? String ?: "",
                        hostName = data["hostName"] as? String ?: "",
                        isLive = data["isLive"] as? Boolean ?: false,
                        scheduledDateEpochMs = (data["scheduledDateEpochMs"] as? Number)?.toLong() ?: 0L,
                        dateDisplay = data["dateDisplay"] as? String ?: "Leo",
                        timeDisplay = data["timeDisplay"] as? String ?: "17:00",
                        courseCode = data["courseCode"] as? String,
                        isCompleted = data["isCompleted"] as? Boolean ?: false,
                        createdByRole = role
                    )
                } ?: emptyList()
                trySend(meetings)
            }

        awaitClose { listener.remove() }
    }

    // =========================================================================
    // 5. MEETING TRANSCRIPTS REPOSITORY
    // =========================================================================

    /**
     * Saves a captured audio meeting discussion transcript to Firestore
     */
    suspend fun saveMeetingTranscript(transcript: MeetingTranscript): Result<Unit> = runCatching {
        val docRef = if (transcript.id.isNotBlank()) {
            db.collection(COLLECTION_TRANSCRIPTS).document(transcript.id)
        } else {
            db.collection(COLLECTION_TRANSCRIPTS).document()
        }
        val targetId = docRef.id
        val finalTranscript = if (transcript.id.isBlank()) transcript.copy(id = targetId) else transcript
        docRef.set(finalTranscript.toMap(), SetOptions.merge()).awaitTask()
    }

    /**
     * Real-time stream of meeting transcripts for group reference
     */
    fun getMeetingTranscriptsFlow(meetingId: String? = null): Flow<List<MeetingTranscript>> = callbackFlow {
        val collection = db.collection(COLLECTION_TRANSCRIPTS)
        val query = if (!meetingId.isNullOrBlank()) {
            collection.whereEqualTo("meeting_id", meetingId)
        } else {
            collection
        }

        val listener = query.addSnapshotListener { snapshot, error ->
            if (error != null) {
                trySend(emptyList())
                return@addSnapshotListener
            }
            val transcripts = snapshot?.documents?.mapNotNull { doc ->
                val data = doc.data ?: return@mapNotNull null
                MeetingTranscript.fromMap(doc.id, data)
            }?.sortedByDescending { it.timestampEpochMs } ?: emptyList()
            trySend(transcripts)
        }

        awaitClose { listener.remove() }
    }

    /**
     * Deletes a meeting transcript
     */
    suspend fun deleteMeetingTranscript(transcriptId: String): Result<Unit> = runCatching {
        db.collection(COLLECTION_TRANSCRIPTS).document(transcriptId).delete().awaitTask()
    }

    /**
     * Seeds initial classroom data if Firestore is currently empty
     */
    suspend fun seedInitialDataIfEmpty(
        users: List<UserProfile>,
        courses: List<CourseSubject>,
        materials: List<MaterialItem>
    ): Result<Unit> = runCatching {
        val existing = db.collection(COLLECTION_COURSES).limit(1).get().awaitTask()
        if (existing.isEmpty) {
            for (user in users) {
                saveUserProfile(user)
            }
            for (course in courses) {
                saveCourse(course)
            }
            for (material in materials) {
                addMaterial(material)
            }
        }
    }
}
