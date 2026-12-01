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
 * Repository class managing classroom data storage in Cloud Firestore:
 * - User Profiles with Role-Based Access Control (Super Admin, Admin/Co-Admin, CR, Student)
 * - Semesters & Academic Courses (`semesters`, `subjects`)
 * - Study Materials (`study_materials`) with storagePath, mimeType, visibility, fileName
 * - Scheduled Class Meetings (`class_meetings`), Announcements (`announcements`), Timetable (`timetable`)
 * - Real-time Class Chat (`chat_messages`), Meeting Transcripts (`meeting_transcripts`), Settings (`class_settings`)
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
        const val COLLECTION_SEMESTERS = "semesters"
        const val COLLECTION_COURSES = "subjects"
        const val COLLECTION_MATERIALS = "study_materials"
        const val COLLECTION_MEETINGS = "class_meetings"
        const val COLLECTION_ANNOUNCEMENTS = "announcements"
        const val COLLECTION_TIMETABLE = "timetable"
        const val COLLECTION_CHAT = "chat_messages"
        const val COLLECTION_TRANSCRIPTS = "meeting_transcripts"
        const val COLLECTION_SETTINGS = "class_settings"
        const val SUBCOLLECTION_PARTICIPANTS = "participants"
        const val SUBCOLLECTION_AUDIO_CHUNKS = "audio_chunks"
        const val SUBCOLLECTION_VIDEO_FRAMES = "video_frames"
        const val SUBCOLLECTION_RTC_SIGNALS = "rtc_signals"
    }

    // =========================================================================
    // 1. USER PROFILES & ROLE-BASED ACCESS CONTROL (RBAC)
    // =========================================================================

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

    suspend fun getUserProfile(userId: String): Result<UserProfile?> = runCatching {
        if (userId.isBlank()) return@runCatching null
        val snapshot = db.collection(COLLECTION_USERS).document(userId).get().awaitTask()
        if (snapshot.exists()) {
            UserProfile.fromMap(snapshot.id, snapshot.data ?: emptyMap())
        } else {
            null
        }
    }

    fun getUsersFlow(role: UserRole? = null): Flow<List<UserProfile>> = callbackFlow {
        var query: Query = db.collection(COLLECTION_USERS)
        if (role != null) {
            query = query.whereEqualTo("role", role.name.lowercase())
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

    suspend fun updateUserRole(
        userId: String,
        newRole: UserRole,
        permissions: List<String> = emptyList()
    ): Result<Unit> = runCatching {
        val roleString = when (newRole) {
            UserRole.SUPER_ADMIN -> "superadmin"
            UserRole.ADMIN, UserRole.CO_ADMIN -> "admin"
            UserRole.CR -> "cr"
            UserRole.STUDENT -> "student"
        }
        val updates = mapOf(
            "role" to roleString,
            "last_login_at" to System.currentTimeMillis()
        )
        db.collection(COLLECTION_USERS).document(userId).update(updates).awaitTask()
    }

    suspend fun updateUserStatus(
        userId: String,
        status: StudentStatus
    ): Result<Unit> = runCatching {
        val statusString = when (status) {
            StudentStatus.ACTIVE -> "approved"
            StudentStatus.PENDING -> "pending"
            StudentStatus.BLOCKED -> "blocked"
        }
        db.collection(COLLECTION_USERS).document(userId)
            .update("status", statusString)
            .awaitTask()
    }

    // =========================================================================
    // 2. STUDY MATERIALS REPOSITORY
    // =========================================================================

    suspend fun addMaterial(material: MaterialItem): Result<String> = runCatching {
        val docRef = if (material.id.isNotBlank()) {
            db.collection(COLLECTION_MATERIALS).document(material.id)
        } else {
            db.collection(COLLECTION_MATERIALS).document()
        }

        val payload = materialToMap(docRef.id, material)
        docRef.set(payload, SetOptions.merge()).awaitTask()
        docRef.id
    }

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
                doc.data?.let { materialFromMap(doc.id, it) }
            }?.sortedByDescending { it.uploadedAtEpochMs } ?: emptyList()
            trySend(items)
        }

        awaitClose { listener.remove() }
    }

    suspend fun deleteMaterial(materialId: String): Result<Unit> = runCatching {
        db.collection(COLLECTION_MATERIALS).document(materialId).delete().awaitTask()
    }

    suspend fun toggleBookmark(materialId: String, isBookmarked: Boolean): Result<Unit> = runCatching {
        db.collection(COLLECTION_MATERIALS).document(materialId)
            .update("isBookmarked", isBookmarked)
            .awaitTask()
    }

    fun materialToMap(docId: String, material: MaterialItem): Map<String, Any?> = mapOf(
        "id" to docId,
        "courseId" to material.courseId,
        "semesterId" to material.semesterId,
        "title" to material.title,
        "description" to material.description,
        "type" to material.type.name,
        "urlOrPath" to material.urlOrPath,
        "storagePath" to material.storagePath,
        "authorName" to material.authorName,
        "authorRole" to material.authorRole.name,
        "uploadedAt" to material.uploadedAt,
        "uploadedAtEpochMs" to material.uploadedAtEpochMs,
        "isApproved" to material.isApproved,
        "viewsCount" to material.viewsCount,
        "isBookmarked" to material.isBookmarked,
        "isFacultyOnly" to material.isFacultyOnly,
        "visibility" to if (material.isFacultyOnly) "faculty" else "public",
        "fileSizeMb" to material.fileSizeMb,
        "fileSizeBytes" to material.fileSizeBytes,
        "isCompressed" to material.isCompressed,
        "compressionSavingsPercent" to material.compressionSavingsPercent,
        "mimeType" to material.mimeType,
        "fileName" to material.fileName,
        "contentText" to material.contentText,
        "isSyncPending" to false,
        "syncStatus" to SyncStatus.SYNCED.name
    )

    fun materialFromMap(id: String, data: Map<String, Any?>): MaterialItem {
        val typeStr = data["type"] as? String ?: MaterialType.DOCUMENT.name
        val type = try { MaterialType.valueOf(typeStr) } catch (e: Exception) { MaterialType.DOCUMENT }
        val roleStr = data["authorRole"] as? String ?: UserRole.STUDENT.name
        val role = try { UserRole.valueOf(roleStr) } catch (e: Exception) { UserRole.STUDENT }
        val visibility = data["visibility"] as? String ?: if (data["isFacultyOnly"] == true) "faculty" else "public"
        val isFaculty = data["isFacultyOnly"] as? Boolean ?: (visibility == "faculty")

        return MaterialItem(
            id = id,
            courseId = data["courseId"] as? String ?: "",
            semesterId = data["semesterId"] as? String ?: "",
            title = data["title"] as? String ?: "",
            description = data["description"] as? String ?: "",
            type = type,
            urlOrPath = data["urlOrPath"] as? String ?: "",
            storagePath = data["storagePath"] as? String ?: "",
            authorName = data["authorName"] as? String ?: "",
            authorRole = role,
            uploadedAt = data["uploadedAt"] as? String ?: "",
            uploadedAtEpochMs = (data["uploadedAtEpochMs"] as? Number)?.toLong() ?: System.currentTimeMillis(),
            isApproved = data["isApproved"] as? Boolean ?: true,
            viewsCount = (data["viewsCount"] as? Number)?.toInt() ?: 0,
            isBookmarked = data["isBookmarked"] as? Boolean ?: false,
            isFacultyOnly = isFaculty,
            visibility = visibility,
            fileSizeMb = (data["fileSizeMb"] as? Number)?.toDouble() ?: 0.0,
            fileSizeBytes = (data["fileSizeBytes"] as? Number)?.toLong() ?: 0L,
            isCompressed = data["isCompressed"] as? Boolean ?: false,
            compressionSavingsPercent = (data["compressionSavingsPercent"] as? Number)?.toInt() ?: 0,
            localCachePath = null,
            isSyncPending = false,
            syncStatus = SyncStatus.SYNCED,
            mimeType = data["mimeType"] as? String ?: "",
            fileName = data["fileName"] as? String ?: "",
            contentText = data["contentText"] as? String ?: ""
        )
    }

    // =========================================================================
    // 3. SEMESTERS & COURSE SUBJECTS REPOSITORY
    // =========================================================================

    suspend fun saveSemester(semester: SemesterInfo): Result<Unit> = runCatching {
        val docRef = db.collection(COLLECTION_SEMESTERS).document(semester.id)
        docRef.set(semesterToMap(semester), SetOptions.merge()).awaitTask()
    }

    fun semesterToMap(semester: SemesterInfo): Map<String, Any?> = mapOf(
        "id" to semester.id,
        "yearNumber" to semester.yearNumber,
        "semesterNumber" to semester.semesterNumber,
        "titleSwahili" to semester.titleSwahili,
        "titleEnglish" to semester.titleEnglish,
        "description" to semester.description,
        "isVisible" to semester.isVisible
    )

    fun semesterFromMap(id: String, data: Map<String, Any?>): SemesterInfo = SemesterInfo(
        id = id,
        yearNumber = (data["yearNumber"] as? Number)?.toInt() ?: 1,
        semesterNumber = (data["semesterNumber"] as? Number)?.toInt() ?: 1,
        titleSwahili = data["titleSwahili"] as? String ?: "Muhula",
        titleEnglish = data["titleEnglish"] as? String ?: "Semester",
        description = data["description"] as? String ?: "",
        isVisible = data["isVisible"] as? Boolean ?: true
    )

    suspend fun saveCourse(course: CourseSubject): Result<Unit> = runCatching {
        val docRef = db.collection(COLLECTION_COURSES).document(course.id)
        docRef.set(courseToMap(course), SetOptions.merge()).awaitTask()
    }

    suspend fun deleteCourse(courseId: String): Result<Unit> = runCatching {
        db.collection(COLLECTION_COURSES).document(courseId).delete().awaitTask()
    }

    fun courseToMap(course: CourseSubject): Map<String, Any?> = mapOf(
        "id" to course.id,
        "semesterId" to course.semesterId,
        "code" to course.code,
        "name" to course.name,
        "lecturer" to course.lecturer,
        "credits" to course.credits,
        "description" to course.description,
        "colorHex" to course.colorHex
    )

    fun courseFromMap(id: String, data: Map<String, Any?>): CourseSubject = CourseSubject(
        id = id,
        semesterId = data["semesterId"] as? String ?: "",
        code = data["code"] as? String ?: "",
        name = data["name"] as? String ?: "",
        lecturer = data["lecturer"] as? String ?: "",
        credits = (data["credits"] as? Number)?.toInt() ?: 3,
        description = data["description"] as? String ?: "",
        colorHex = (data["colorHex"] as? Number)?.toLong() ?: 0xFF059669
    )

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
                doc.data?.let { courseFromMap(doc.id, it) }
            } ?: emptyList()
            trySend(courses)
        }

        awaitClose { listener.remove() }
    }

    // =========================================================================
    // 4. CLASS MEETINGS, ANNOUNCEMENTS, TIMETABLE & CHAT
    // =========================================================================

    suspend fun saveMeeting(meeting: ClassMeeting): Result<Unit> = runCatching {
        val docRef = if (meeting.id.isNotBlank()) {
            db.collection(COLLECTION_MEETINGS).document(meeting.id)
        } else {
            db.collection(COLLECTION_MEETINGS).document()
        }
        docRef.set(meetingToMap(docRef.id, meeting), SetOptions.merge()).awaitTask()
    }

    suspend fun deleteMeeting(meetingId: String): Result<Unit> = runCatching {
        db.collection(COLLECTION_MEETINGS).document(meetingId).delete().awaitTask()
    }

    fun meetingToMap(id: String, meeting: ClassMeeting): Map<String, Any?> = mapOf(
        "id" to id,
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
        "createdByRole" to meeting.createdByRole.name,
        "requireHostApproval" to meeting.requireHostApproval
    )

    fun meetingFromMap(id: String, data: Map<String, Any?>): ClassMeeting {
        val roleStr = data["createdByRole"] as? String ?: UserRole.ADMIN.name
        val role = try { UserRole.valueOf(roleStr) } catch (e: Exception) { UserRole.ADMIN }
        return ClassMeeting(
            id = id,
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
            createdByRole = role,
            requireHostApproval = data["requireHostApproval"] as? Boolean ?: false
        )
    }

    fun participantToMap(participant: MeetingParticipant): Map<String, Any?> = mapOf(
        "id" to participant.id,
        "meetingId" to participant.meetingId,
        "userId" to participant.userId,
        "name" to participant.name,
        "role" to participant.role.name,
        "status" to participant.status.name.lowercase(),
        "isMicOn" to participant.isMicOn,
        "isCameraOn" to participant.isCameraOn,
        "isMicAllowed" to participant.isMicAllowed,
        "isCameraAllowed" to participant.isCameraAllowed,
        "isHandRaised" to participant.isHandRaised,
        "isSpeaking" to participant.isSpeaking,
        "liveCaption" to participant.liveCaption,
        "joinedAtEpochMs" to participant.joinedAtEpochMs,
        "lastActiveEpochMs" to participant.lastActiveEpochMs
    )

    fun participantFromMap(id: String, data: Map<String, Any?>): MeetingParticipant {
        val roleStr = data["role"] as? String ?: UserRole.STUDENT.name
        val role = runCatching { UserRole.valueOf(roleStr) }.getOrDefault(UserRole.STUDENT)
        val statusStr = (data["status"] as? String ?: "admitted").trim().lowercase()
        val status = when (statusStr) {
            "waiting" -> MeetingParticipantStatus.WAITING
            "denied" -> MeetingParticipantStatus.DENIED
            else -> MeetingParticipantStatus.ADMITTED
        }
        return MeetingParticipant(
            id = id,
            meetingId = data["meetingId"] as? String ?: "",
            userId = data["userId"] as? String ?: id,
            name = data["name"] as? String ?: "Mshiriki",
            role = role,
            status = status,
            isMicOn = data["isMicOn"] as? Boolean ?: false,
            isCameraOn = data["isCameraOn"] as? Boolean ?: false,
            isMicAllowed = data["isMicAllowed"] as? Boolean ?: true,
            isCameraAllowed = data["isCameraAllowed"] as? Boolean ?: true,
            isHandRaised = data["isHandRaised"] as? Boolean ?: false,
            isSpeaking = data["isSpeaking"] as? Boolean ?: false,
            liveCaption = data["liveCaption"] as? String ?: "",
            joinedAtEpochMs = (data["joinedAtEpochMs"] as? Number)?.toLong() ?: System.currentTimeMillis(),
            lastActiveEpochMs = (data["lastActiveEpochMs"] as? Number)?.toLong() ?: System.currentTimeMillis()
        )
    }

    fun audioChunkFromMap(id: String, data: Map<String, Any?>): MeetingAudioChunk = MeetingAudioChunk(
        id = id,
        meetingId = data["meetingId"] as? String ?: "",
        senderId = data["senderId"] as? String ?: "",
        senderName = data["senderName"] as? String ?: "Mshiriki",
        seq = (data["seq"] as? Number)?.toLong() ?: 0L,
        sampleRate = (data["sampleRate"] as? Number)?.toInt() ?: 8000,
        encoding = data["encoding"] as? String ?: "ulaw8",
        audioBase64 = data["audioBase64"] as? String ?: "",
        rmsLevel = (data["rmsLevel"] as? Number)?.toFloat() ?: 0f,
        captionText = data["captionText"] as? String ?: "",
        timestampEpochMs = (data["timestampEpochMs"] as? Number)?.toLong() ?: System.currentTimeMillis()
    )

    fun videoFrameFromMap(id: String, data: Map<String, Any?>): MeetingVideoFrame = MeetingVideoFrame(
        id = id,
        meetingId = data["meetingId"] as? String ?: "",
        senderId = data["senderId"] as? String ?: id,
        senderName = data["senderName"] as? String ?: "Mshiriki",
        frameBase64 = data["frameBase64"] as? String ?: "",
        isCameraOn = data["isCameraOn"] as? Boolean ?: false,
        width = (data["width"] as? Number)?.toInt() ?: 240,
        height = (data["height"] as? Number)?.toInt() ?: 180,
        seq = (data["seq"] as? Number)?.toLong() ?: 0L,
        timestampEpochMs = (data["timestampEpochMs"] as? Number)?.toLong() ?: System.currentTimeMillis()
    )

    fun rtcSignalToMap(signal: MeetingRtcSignal): Map<String, Any?> = mapOf(
        "id" to signal.id,
        "meetingId" to signal.meetingId,
        "pairId" to signal.pairId,
        "type" to signal.type,
        "fromUid" to signal.fromUid,
        "toUid" to signal.toUid,
        "sdp" to signal.sdp,
        "candidate" to signal.candidate,
        "sdpMid" to signal.sdpMid,
        "sdpMLineIndex" to signal.sdpMLineIndex,
        "sessionEpochMs" to signal.sessionEpochMs,
        "seq" to signal.seq,
        "timestampEpochMs" to signal.timestampEpochMs
    )

    fun rtcSignalFromMap(id: String, data: Map<String, Any?>): MeetingRtcSignal = MeetingRtcSignal(
        id = id,
        meetingId = data["meetingId"] as? String ?: "",
        pairId = data["pairId"] as? String ?: "",
        type = data["type"] as? String ?: "",
        fromUid = data["fromUid"] as? String ?: "",
        toUid = data["toUid"] as? String ?: "",
        sdp = data["sdp"] as? String ?: "",
        candidate = data["candidate"] as? String ?: "",
        sdpMid = data["sdpMid"] as? String ?: "",
        sdpMLineIndex = (data["sdpMLineIndex"] as? Number)?.toInt() ?: 0,
        sessionEpochMs = (data["sessionEpochMs"] as? Number)?.toLong() ?: 0L,
        seq = (data["seq"] as? Number)?.toLong() ?: 0L,
        timestampEpochMs = (data["timestampEpochMs"] as? Number)?.toLong() ?: System.currentTimeMillis()
    )

    fun getMeetingsFlow(): Flow<List<ClassMeeting>> = callbackFlow {
        val listener = db.collection(COLLECTION_MEETINGS)
            .orderBy("scheduledDateEpochMs", Query.Direction.ASCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val meetings = snapshot?.documents?.mapNotNull { doc ->
                    doc.data?.let { meetingFromMap(doc.id, it) }
                } ?: emptyList()
                trySend(meetings)
            }

        awaitClose { listener.remove() }
    }

    fun announcementToMap(a: Announcement): Map<String, Any?> = mapOf(
        "id" to a.id,
        "title" to a.title,
        "content" to a.content,
        "date" to a.date,
        "isUrgent" to a.isUrgent,
        "author" to a.author,
        "createdAtEpochMs" to a.createdAtEpochMs
    )

    fun announcementFromMap(id: String, data: Map<String, Any?>): Announcement = Announcement(
        id = id,
        title = data["title"] as? String ?: "",
        content = data["content"] as? String ?: "",
        date = data["date"] as? String ?: "Sasa hivi",
        isUrgent = data["isUrgent"] as? Boolean ?: false,
        author = data["author"] as? String ?: "Msimamizi",
        createdAtEpochMs = (data["createdAtEpochMs"] as? Number)?.toLong() ?: System.currentTimeMillis()
    )

    fun timetableToMap(slot: TimetableSlot): Map<String, Any?> = mapOf(
        "id" to slot.id,
        "dayOfWeek" to slot.dayOfWeek,
        "timeSlot" to slot.timeSlot,
        "courseCode" to slot.courseCode,
        "courseName" to slot.courseName,
        "venue" to slot.venue,
        "lecturer" to slot.lecturer
    )

    fun timetableFromMap(id: String, data: Map<String, Any?>): TimetableSlot = TimetableSlot(
        id = id,
        dayOfWeek = data["dayOfWeek"] as? String ?: "",
        timeSlot = data["timeSlot"] as? String ?: "",
        courseCode = data["courseCode"] as? String ?: "",
        courseName = data["courseName"] as? String ?: "",
        venue = data["venue"] as? String ?: "",
        lecturer = data["lecturer"] as? String ?: ""
    )

    fun chatMessageToMap(msg: ChatMessage): Map<String, Any?> {
        val base = mutableMapOf<String, Any?>(
            "id" to msg.id,
            "sender_id" to msg.senderId,
            "sender_name" to msg.senderName,
            "sender_role" to msg.senderRole.name,
            "text" to msg.text,
            "timestamp" to msg.timestamp,
            "timestamp_epoch_ms" to msg.timestampEpochMs,
            "is_reported" to msg.isReported,
            "is_deleted" to msg.isDeleted
        )
        msg.attachmentType?.let { base["attachment_type"] = it.name }
        msg.attachmentTitle?.let { base["attachment_title"] = it }
        msg.attachmentUrl?.let { base["attachment_url"] = it }
        msg.attachmentMimeType?.let { base["attachment_mime_type"] = it }
        return base
    }

    fun chatMessageFromMap(id: String, data: Map<String, Any?>): ChatMessage {
        val roleStr = data["sender_role"] as? String ?: UserRole.STUDENT.name
        val role = try { UserRole.valueOf(roleStr) } catch (e: Exception) { UserRole.STUDENT }
        val attachStr = data["attachment_type"] as? String
        val attachType = attachStr?.let {
            try { MaterialType.valueOf(it) } catch (e: Exception) { null }
        }
        return ChatMessage(
            id = id,
            senderId = data["sender_id"] as? String ?: "",
            senderName = data["sender_name"] as? String ?: "Mwanafunzi",
            senderRole = role,
            text = data["text"] as? String ?: "",
            timestamp = data["timestamp"] as? String ?: "",
            isReported = data["is_reported"] as? Boolean ?: false,
            isDeleted = data["is_deleted"] as? Boolean ?: false,
            attachmentType = attachType,
            attachmentTitle = data["attachment_title"] as? String,
            attachmentUrl = data["attachment_url"] as? String,
            attachmentMimeType = data["attachment_mime_type"] as? String,
            timestampEpochMs = (data["timestamp_epoch_ms"] as? Number)?.toLong() ?: System.currentTimeMillis()
        )
    }

    // =========================================================================
    // 5. MEETING TRANSCRIPTS REPOSITORY
    // =========================================================================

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

    suspend fun deleteMeetingTranscript(transcriptId: String): Result<Unit> = runCatching {
        db.collection(COLLECTION_TRANSCRIPTS).document(transcriptId).delete().awaitTask()
    }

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
