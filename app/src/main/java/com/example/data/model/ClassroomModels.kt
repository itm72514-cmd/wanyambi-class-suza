package com.example.data.model

import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Date

enum class UserRole {
    SUPER_ADMIN, // Msimamizi Mkuu: Udhibiti kamili, pekee anayeweza kuteua/kuondoa Co-Admins
    ADMIN,       // Msimamizi / Mhadhiri (Co-Admin): Kusimamia nyenzo, vipindi, matangazo
    CO_ADMIN,    // Alias kwa ADMIN
    STUDENT,     // Mwanafunzi wa Animal Health and Production
    CR;          // Class Representative

    val isAdmin: Boolean
        get() = this == SUPER_ADMIN || this == ADMIN || this == CO_ADMIN

    val isSuperAdmin: Boolean
        get() = this == SUPER_ADMIN
}

enum class StudentStatus {
    ACTIVE,    // Approved by Admin
    PENDING,   // Waiting for admin approval (default for new registrations)
    BLOCKED    // Suspended/Blocked by Admin
}

enum class MaterialType {
    VIDEO,
    AUDIO,
    PHOTO,
    DOCUMENT,
    NOTES
}

enum class MaterialVisibility {
    PUBLIC,
    FACULTY // Nyaraka za siri za kitivo (marking schemes, mitihani)
}

enum class AuthResultType {
    SUCCESS,
    SUCCESS_STUDENT,
    SUCCESS_ADMIN,
    EMAIL_NOT_VERIFIED,
    ACCOUNT_PENDING,
    ACCOUNT_BLOCKED,
    DEVICE_NOT_ALLOWED,
    INVALID_CREDENTIALS,
    FAILED
}

@IgnoreExtraProperties
data class CurrentUser(
    val id: String = "",
    val name: String = "",
    val email: String = "",
    val regNumber: String = "",
    val role: UserRole = UserRole.STUDENT,
    val status: StudentStatus = StudentStatus.PENDING,
    val deviceId: String = "",
    val isAuthenticated: Boolean = false,
    val isEmailVerified: Boolean = false,
    val phone: String = "",
    val bio: String = "Mwanafunzi wa Animal Health and Production (Wanyambi Class)",
    val specialization: String = "Animal Health & Production",
    val avatarId: String = "avatar_cow",
    val profilePhotoUri: String? = null
) {
    val isApproved: Boolean
        get() = status == StudentStatus.ACTIVE

    val isPending: Boolean
        get() = status == StudentStatus.PENDING

    val isBlocked: Boolean
        get() = status == StudentStatus.BLOCKED
}

@IgnoreExtraProperties
data class StudentProfile(
    val id: String = "",
    val name: String = "",
    val regNumber: String = "",
    val email: String = "",
    val phone: String = "",
    val academicYear: Int = 1,
    val currentSemester: String = "Y1S1",
    val programName: String = "Animal Health and Production — Wanyambi Class",
    val bio: String = "Mwanafunzi wa fani ya Afya na Uzalishaji wa Mifugo (Wanyambi Class).",
    val specialization: String = "Animal Health & Production",
    val gpa: String = "3.8 / 4.0",
    val completedCredits: Int = 42,
    val enrolledCoursesCount: Int = 4,
    val deviceId: String = "",
    val pushNotificationsEnabled: Boolean = true,
    val notifyNewMaterials: Boolean = true,
    val notifyUpcomingMeetings: Boolean = true,
    val notifyGroupChats: Boolean = true,
    val joinedDate: String = "2026",
    val avatarColorHex: Long = 0xFF10B981,
    val avatarId: String = "avatar_cow",
    val profilePhotoUri: String? = null,
    val showPhoneInProfile: Boolean = false,
    val showEmailInProfile: Boolean = true
)

@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val name: String = "",
    val email: String = "",
    val reg_no: String = "",
    val year: Int = 1,
    val role: String = "student",
    val status: String = "pending",
    val device_id: String = "",
    val avatar_id: String = "avatar_cow",
    val registered_at: Long = System.currentTimeMillis()
) {
    val userRole: UserRole
        get() = when (role.lowercase()) {
            "superadmin" -> UserRole.SUPER_ADMIN
            "admin", "coadmin", "co_admin" -> UserRole.ADMIN
            "cr" -> UserRole.CR
            else -> UserRole.STUDENT
        }

    val isAdmin: Boolean
        get() = userRole.isAdmin

    val isSuperAdmin: Boolean
        get() = userRole.isSuperAdmin

    val isStudent: Boolean
        get() = userRole == UserRole.STUDENT

    val studentStatus: StudentStatus
        get() = when (status.lowercase()) {
            "approved", "active" -> StudentStatus.ACTIVE
            "blocked" -> StudentStatus.BLOCKED
            else -> StudentStatus.PENDING
        }

    fun toMap(): Map<String, Any?> = mapOf(
        "id" to id,
        "name" to name,
        "email" to email,
        "reg_no" to reg_no,
        "year" to year,
        "role" to role,
        "status" to status,
        "device_id" to device_id,
        "avatar_id" to avatar_id,
        "registered_at" to registered_at
    )

    companion object {
        fun fromMap(id: String, map: Map<String, Any?>): UserProfile = UserProfile(
            id = id,
            name = map["name"] as? String ?: "",
            email = map["email"] as? String ?: "",
            reg_no = map["reg_no"] as? String ?: (map["regNumber"] as? String ?: ""),
            year = (map["year"] as? Number)?.toInt() ?: 1,
            role = map["role"] as? String ?: "student",
            status = map["status"] as? String ?: "pending",
            device_id = map["device_id"] as? String ?: (map["deviceId"] as? String ?: ""),
            avatar_id = map["avatar_id"] as? String ?: "avatar_cow",
            registered_at = (map["registered_at"] as? Number)?.toLong() ?: System.currentTimeMillis()
        )
    }
}

data class AcademicYear(
    val yearNumber: Int,
    val titleSwahili: String,
    val titleEnglish: String
)

data class SemesterInfo(
    val id: String, // e.g. "Y1S1", "Y1S2", "Y2S1", "Y2S2", "Y3S1", "Y3S2"
    val yearNumber: Int,
    val semesterNumber: Int,
    val titleSwahili: String,
    val titleEnglish: String,
    val description: String,
    val isVisible: Boolean = true
) {
    val name: String
        get() = titleSwahili

    val code: String
        get() = id
}

data class CourseSubject(
    val id: String,
    val semesterId: String,
    val code: String,
    val name: String,
    val lecturer: String,
    val credits: Int = 3,
    val description: String,
    val colorHex: Long = 0xFF059669
)

enum class SyncStatus {
    SYNCED,
    PENDING_SYNC,
    SYNCING,
    FAILED
}

data class SyncState(
    val isOffline: Boolean = false,
    val isSyncing: Boolean = false,
    val pendingSyncCount: Int = 0,
    val lastSyncTime: String = "Sasa hivi",
    val syncMessage: String = "Mifumo yote imelingana (Synced)"
)

data class MaterialItem(
    val id: String,
    val courseId: String,
    val semesterId: String,
    val title: String,
    val description: String,
    val type: MaterialType,
    val urlOrPath: String,
    val storagePath: String = "",
    val authorName: String,
    val authorRole: UserRole,
    val uploadedAt: String,
    val uploadedAtEpochMs: Long = System.currentTimeMillis(),
    val isApproved: Boolean = true,
    val viewsCount: Int = 0,
    val isBookmarked: Boolean = false,
    val isFacultyOnly: Boolean = false,
    val visibility: String = "public", // "public" au "faculty"
    val fileSizeMb: Double = 12.5,
    val fileSizeBytes: Long = 12500000L,
    val isCompressed: Boolean = false,
    val compressionSavingsPercent: Int = 0,
    val localCachePath: String? = null,
    val isSyncPending: Boolean = false,
    val syncStatus: SyncStatus = SyncStatus.SYNCED,
    val isDownloaded: Boolean = false,
    val downloadProgress: Float? = null,
    val mimeType: String = "",
    val fileName: String = "",
    val contentText: String = ""
)

data class ChatMessage(
    val id: String,
    val senderId: String,
    val senderName: String,
    val senderRole: UserRole,
    val text: String,
    val timestamp: String,
    val isReported: Boolean = false,
    val isDeleted: Boolean = false,
    val attachmentType: MaterialType? = null,
    val attachmentTitle: String? = null,
    val attachmentUrl: String? = null,
    val attachmentMimeType: String? = null,
    val timestampEpochMs: Long = System.currentTimeMillis()
)

data class ClassMeeting(
    val id: String,
    val title: String,
    val description: String,
    val scheduledTime: String,
    val duration: String,
    val platform: String, // "Google Meet", "Zoom", "Classroom Live"
    val meetLink: String,
    val hostName: String,
    val isLive: Boolean = false,
    val scheduledDateEpochMs: Long = System.currentTimeMillis() + 3600000L,
    val dateDisplay: String = "Leo",
    val timeDisplay: String = "17:00",
    val courseCode: String? = null,
    val isCompleted: Boolean = false,
    val createdByRole: UserRole = UserRole.ADMIN,
    val requireHostApproval: Boolean = false
)

enum class MeetingParticipantStatus {
    WAITING,
    ADMITTED,
    DENIED
}

@IgnoreExtraProperties
data class MeetingParticipant(
    val id: String = "",
    val meetingId: String = "",
    val userId: String = "",
    val name: String = "",
    val role: UserRole = UserRole.STUDENT,
    val status: MeetingParticipantStatus = MeetingParticipantStatus.ADMITTED,
    val isMicOn: Boolean = false,
    val isCameraOn: Boolean = false,
    val isMicAllowed: Boolean = true,
    val isCameraAllowed: Boolean = true,
    val isHandRaised: Boolean = false,
    val isSpeaking: Boolean = false,
    val liveCaption: String = "",
    val joinedAtEpochMs: Long = System.currentTimeMillis(),
    val lastActiveEpochMs: Long = System.currentTimeMillis()
)

@IgnoreExtraProperties
data class MeetingAudioChunk(
    val id: String = "",
    val meetingId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val seq: Long = 0L,
    val sampleRate: Int = 8000,
    val encoding: String = "ulaw8",
    val audioBase64: String = "",
    val rmsLevel: Float = 0f,
    val captionText: String = "",
    val timestampEpochMs: Long = System.currentTimeMillis()
)

@IgnoreExtraProperties
data class MeetingVideoFrame(
    val id: String = "",
    val meetingId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val frameBase64: String = "",
    val isCameraOn: Boolean = false,
    val width: Int = 240,
    val height: Int = 180,
    val seq: Long = 0L,
    val timestampEpochMs: Long = System.currentTimeMillis()
)

@IgnoreExtraProperties
data class MeetingRtcSignal(
    val id: String = "",
    val meetingId: String = "",
    val pairId: String = "",
    val type: String = "",
    val fromUid: String = "",
    val toUid: String = "",
    val sdp: String = "",
    val candidate: String = "",
    val sdpMid: String = "",
    val sdpMLineIndex: Int = 0,
    val sessionEpochMs: Long = 0L,
    val seq: Long = 0L,
    val timestampEpochMs: Long = System.currentTimeMillis()
)

data class StudentMember(
    val id: String,
    val name: String,
    val email: String,
    val regNumber: String,
    val year: Int,
    val role: UserRole,
    val status: StudentStatus,
    val deviceId: String,
    val joinedDate: String,
    val avatarColorHex: Long = 0xFF10B981,
    val avatarId: String = "avatar_cow",
    val profilePhotoUri: String? = null,
    val bio: String = "",
    val specialization: String = "",
    val phone: String = "",
    val showPhoneInProfile: Boolean = false,
    val showEmailInProfile: Boolean = true
)

data class Announcement(
    val id: String,
    val title: String,
    val content: String,
    val date: String,
    val isUrgent: Boolean,
    val author: String,
    val createdAtEpochMs: Long = System.currentTimeMillis()
)

data class TimetableSlot(
    val id: String,
    val dayOfWeek: String,
    val timeSlot: String,
    val courseCode: String,
    val courseName: String,
    val venue: String,
    val lecturer: String
)

data class AuditLog(
    val id: String,
    val eventType: String,
    val userId: String,
    val deviceId: String,
    val timestamp: Long,
    val details: String = "",
    val actor: String = userId
)

data class MeetingTranscript(
    val id: String = "",
    val meetingId: String = "",
    val meetingTitle: String = "",
    val courseCode: String = "",
    val text: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorRole: UserRole = UserRole.STUDENT,
    val timestampEpochMs: Long = System.currentTimeMillis(),
    val timestampDisplay: String = "Sasa hivi",
    val isSummary: Boolean = false,
    val language: String = "sw"
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "id" to id,
        "meeting_id" to meetingId,
        "meeting_title" to meetingTitle,
        "course_code" to courseCode,
        "text" to text,
        "author_id" to authorId,
        "author_name" to authorName,
        "author_role" to authorRole.name,
        "timestamp_epoch_ms" to timestampEpochMs,
        "timestamp_display" to timestampDisplay,
        "is_summary" to isSummary,
        "language" to language
    )

    companion object {
        fun fromMap(id: String, map: Map<String, Any?>): MeetingTranscript = MeetingTranscript(
            id = id,
            meetingId = map["meeting_id"] as? String ?: (map["meetingId"] as? String ?: ""),
            meetingTitle = map["meeting_title"] as? String ?: (map["meetingTitle"] as? String ?: ""),
            courseCode = map["course_code"] as? String ?: (map["courseCode"] as? String ?: ""),
            text = map["text"] as? String ?: "",
            authorId = map["author_id"] as? String ?: (map["authorId"] as? String ?: ""),
            authorName = map["author_name"] as? String ?: (map["authorName"] as? String ?: "Mwanafunzi"),
            authorRole = try {
                UserRole.valueOf(map["author_role"] as? String ?: "STUDENT")
            } catch (e: Exception) {
                UserRole.STUDENT
            },
            timestampEpochMs = (map["timestamp_epoch_ms"] as? Number)?.toLong() ?: System.currentTimeMillis(),
            timestampDisplay = map["timestamp_display"] as? String ?: "Sasa hivi",
            isSummary = map["is_summary"] as? Boolean ?: false,
            language = map["language"] as? String ?: "sw"
        )
    }
}
