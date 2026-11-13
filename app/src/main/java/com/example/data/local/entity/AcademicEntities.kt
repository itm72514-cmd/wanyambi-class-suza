package com.example.data.local.entity

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.example.data.model.*

/**
 * Level 1: 3-Year Academic Hierarchy Table
 */
@Entity(tableName = "academic_years")
data class AcademicYearEntity(
    @PrimaryKey
    val yearNumber: Int, // 1, 2, 3
    val titleSwahili: String,
    val titleEnglish: String
)

/**
 * Level 2: 6 Semesters Table (2 Semesters per Year)
 */
@Entity(
    tableName = "semesters",
    foreignKeys = [
        ForeignKey(
            entity = AcademicYearEntity::class,
            parentColumns = ["yearNumber"],
            childColumns = ["yearNumber"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["yearNumber"])]
)
data class SemesterEntity(
    @PrimaryKey
    val semesterId: String, // e.g. "Y1S1", "Y1S2", "Y2S1", "Y2S2", "Y3S1", "Y3S2"
    val yearNumber: Int,    // 1, 2, 3
    val semesterNumber: Int, // 1 or 2
    val titleSwahili: String,
    val titleEnglish: String,
    val description: String
)

/**
 * Level 3: Subjects / Courses Table
 */
@Entity(
    tableName = "subjects",
    foreignKeys = [
        ForeignKey(
            entity = SemesterEntity::class,
            parentColumns = ["semesterId"],
            childColumns = ["semesterId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["semesterId"])]
)
data class SubjectEntity(
    @PrimaryKey
    val subjectId: String, // e.g. "CS101", "CS105"
    val semesterId: String,
    val code: String,
    val name: String,
    val lecturer: String,
    val credits: Int = 3,
    val description: String,
    val colorHex: Long = 0xFF4338CA
)

/**
 * Level 4: Study Materials Table (Videos, Photos, Notes, Past Papers)
 */
@Entity(
    tableName = "study_materials",
    foreignKeys = [
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["subjectId"],
            childColumns = ["subjectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["subjectId"]),
        Index(value = ["semesterId"]),
        Index(value = ["isFacultyOnly"]),
        Index(value = ["isSyncPending"])
    ]
)
data class StudyMaterialEntity(
    @PrimaryKey
    val materialId: String,
    val subjectId: String,
    val semesterId: String,
    val title: String,
    val description: String,
    val type: String, // "VIDEO", "PHOTO", "DOCUMENT", "NOTES"
    val urlOrPath: String,
    val authorName: String,
    val authorRole: String, // "ADMIN", "STUDENT", "CR"
    val uploadedAt: String,
    val isApproved: Boolean = true,
    val viewsCount: Int = 0,
    val isBookmarked: Boolean = false,
    val isFacultyOnly: Boolean = false, // Access-control flag for Admin & Faculty restricted content
    val isSyncPending: Boolean = false, // Synchronization flag for offline/online consistency
    val syncStatus: String = "SYNCED",  // "SYNCED", "PENDING_SYNC", "SYNCING"
    val fileSizeMb: Double = 18.5,
    val isCompressed: Boolean = false,
    val compressionSavingsPercent: Int = 0,
    val localCachePath: String? = null
)

/**
 * Relational POJO: Academic Year with its 2 Semesters
 */
data class YearWithSemesters(
    @Embedded val year: AcademicYearEntity,
    @Relation(
        parentColumn = "yearNumber",
        entityColumn = "yearNumber"
    )
    val semesters: List<SemesterEntity>
)

/**
 * Relational POJO: Semester with all its Subjects
 */
data class SemesterWithSubjects(
    @Embedded val semester: SemesterEntity,
    @Relation(
        parentColumn = "semesterId",
        entityColumn = "semesterId"
    )
    val subjects: List<SubjectEntity>
)

/**
 * Relational POJO: Subject with all its Study Materials
 */
data class SubjectWithMaterials(
    @Embedded val subject: SubjectEntity,
    @Relation(
        parentColumn = "subjectId",
        entityColumn = "subjectId"
    )
    val materials: List<StudyMaterialEntity>
)

// --- Mapper Extension Functions ---

fun StudyMaterialEntity.toMaterialItem(): MaterialItem {
    return MaterialItem(
        id = materialId,
        courseId = subjectId,
        semesterId = semesterId,
        title = title,
        description = description,
        type = try { MaterialType.valueOf(type) } catch (e: Exception) { MaterialType.DOCUMENT },
        urlOrPath = urlOrPath,
        authorName = authorName,
        authorRole = try { UserRole.valueOf(authorRole) } catch (e: Exception) { UserRole.STUDENT },
        uploadedAt = uploadedAt,
        isApproved = isApproved,
        viewsCount = viewsCount,
        isBookmarked = isBookmarked,
        isFacultyOnly = isFacultyOnly,
        fileSizeMb = fileSizeMb,
        isCompressed = isCompressed,
        compressionSavingsPercent = compressionSavingsPercent,
        localCachePath = localCachePath,
        isSyncPending = isSyncPending,
        syncStatus = when (syncStatus) {
            "PENDING_SYNC" -> SyncStatus.PENDING_SYNC
            "SYNCING" -> SyncStatus.SYNCING
            "FAILED" -> SyncStatus.FAILED
            else -> SyncStatus.SYNCED
        },
        isDownloaded = localCachePath != null,
        downloadProgress = null
    )
}

fun MaterialItem.toEntity(): StudyMaterialEntity {
    return StudyMaterialEntity(
        materialId = id,
        subjectId = courseId,
        semesterId = semesterId,
        title = title,
        description = description,
        type = type.name,
        urlOrPath = urlOrPath,
        authorName = authorName,
        authorRole = authorRole.name,
        uploadedAt = uploadedAt,
        isApproved = isApproved,
        viewsCount = viewsCount,
        isBookmarked = isBookmarked,
        isFacultyOnly = isFacultyOnly,
        isSyncPending = isSyncPending,
        syncStatus = syncStatus.name,
        fileSizeMb = fileSizeMb,
        isCompressed = isCompressed,
        compressionSavingsPercent = compressionSavingsPercent,
        localCachePath = localCachePath
    )
}

fun AcademicYearEntity.toAcademicYear(): AcademicYear =
    AcademicYear(yearNumber = yearNumber, titleSwahili = titleSwahili, titleEnglish = titleEnglish)

fun SemesterEntity.toSemesterInfo(): SemesterInfo =
    SemesterInfo(
        id = semesterId,
        yearNumber = yearNumber,
        semesterNumber = semesterNumber,
        titleSwahili = titleSwahili,
        titleEnglish = titleEnglish,
        description = description
    )

fun SubjectEntity.toCourseSubject(): CourseSubject =
    CourseSubject(
        id = subjectId,
        semesterId = semesterId,
        code = code,
        name = name,
        lecturer = lecturer,
        credits = credits,
        description = description,
        colorHex = colorHex
    )

/**
 * Level 5: Scheduled Class Meetings Table for Offline Durability
 */
@Entity(
    tableName = "class_meetings",
    indices = [
        Index(value = ["scheduledDateEpochMs"]),
        Index(value = ["isLive"]),
        Index(value = ["isCompleted"])
    ]
)
data class MeetingEntity(
    @PrimaryKey
    val meetingId: String,
    val title: String,
    val description: String,
    val scheduledTime: String,
    val duration: String,
    val platform: String,
    val meetLink: String,
    val hostName: String,
    val isLive: Boolean = false,
    val scheduledDateEpochMs: Long = 0L,
    val dateDisplay: String = "Leo",
    val timeDisplay: String = "17:00",
    val courseCode: String? = null,
    val isCompleted: Boolean = false,
    val createdByRole: String = "ADMIN",
    val isSyncPending: Boolean = false
)

fun MeetingEntity.toClassMeeting(): ClassMeeting {
    return ClassMeeting(
        id = meetingId,
        title = title,
        description = description,
        scheduledTime = scheduledTime,
        duration = duration,
        platform = platform,
        meetLink = meetLink,
        hostName = hostName,
        isLive = isLive,
        scheduledDateEpochMs = scheduledDateEpochMs,
        dateDisplay = dateDisplay,
        timeDisplay = timeDisplay,
        courseCode = courseCode,
        isCompleted = isCompleted,
        createdByRole = try { UserRole.valueOf(createdByRole) } catch (e: Exception) { UserRole.ADMIN }
    )
}

fun ClassMeeting.toEntity(): MeetingEntity {
    return MeetingEntity(
        meetingId = id,
        title = title,
        description = description,
        scheduledTime = scheduledTime,
        duration = duration,
        platform = platform,
        meetLink = meetLink,
        hostName = hostName,
        isLive = isLive,
        scheduledDateEpochMs = scheduledDateEpochMs,
        dateDisplay = dateDisplay,
        timeDisplay = timeDisplay,
        courseCode = courseCode,
        isCompleted = isCompleted,
        createdByRole = createdByRole.name,
        isSyncPending = false
    )
}


