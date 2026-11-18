package com.example

import com.example.data.model.ChatMessage
import com.example.data.model.MaterialItem
import com.example.data.model.MaterialType
import com.example.data.model.UserRole
import com.example.data.repository.FirestoreClassroomRepository
import com.example.data.repository.MediaStorageManager
import org.junit.Assert.*
import org.junit.Test

class MediaStorageAndSerializationTest {

    @Test
    fun detectMaterialType_recognizesAllFiveAcademicCategories() {
        assertEquals(
            MaterialType.VIDEO,
            MediaStorageManager.detectMaterialType("video/mp4", "anatomy_lecture.mp4")
        )
        assertEquals(
            MaterialType.AUDIO,
            MediaStorageManager.detectMaterialType("audio/mpeg", "voice_note.mp3")
        )
        assertEquals(
            MaterialType.AUDIO,
            MediaStorageManager.detectMaterialType("application/octet-stream", "seminar_recording.m4a")
        )
        assertEquals(
            MaterialType.PHOTO,
            MediaStorageManager.detectMaterialType("image/jpeg", "whiteboard_photo.jpg")
        )
        assertEquals(
            MaterialType.NOTES,
            MediaStorageManager.detectMaterialType("text/plain", "summary_notes.txt")
        )
        assertEquals(
            MaterialType.DOCUMENT,
            MediaStorageManager.detectMaterialType("application/pdf", "past_paper_2025.pdf")
        )
    }

    @Test
    fun isDirectPlayableMediaUrl_distinguishesDirectStreamsFromWebPages() {
        assertTrue(
            MediaStorageManager.isDirectPlayableMediaUrl(
                "https://firebasestorage.googleapis.com/v0/b/test/o/lecture.mp4?alt=media"
            )
        )
        assertTrue(
            MediaStorageManager.isDirectPlayableMediaUrl("https://cdn.example.com/audio/lesson1.mp3")
        )
        assertFalse(
            MediaStorageManager.isDirectPlayableMediaUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        )
        assertFalse(
            MediaStorageManager.isDirectPlayableMediaUrl("https://youtu.be/dQw4w9WgXcQ")
        )
        assertFalse(
            MediaStorageManager.isDirectPlayableMediaUrl("https://drive.google.com/file/d/abc123/view")
        )
    }

    @Test
    fun isPdfMaterial_checksMimeTypeFileNameAndUrl() {
        val pdfByMime = MaterialItem(
            id = "m1",
            courseId = "AHP101",
            semesterId = "Y1S1",
            title = "Notes",
            description = "Desc",
            type = MaterialType.DOCUMENT,
            urlOrPath = "https://example.com/download?id=12",
            authorName = "Admin",
            authorRole = UserRole.ADMIN,
            uploadedAt = "2026-11-15",
            mimeType = "application/pdf"
        )
        assertTrue(MediaStorageManager.isPdfMaterial(pdfByMime))

        val docxFile = pdfByMime.copy(
            mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            fileName = "assignment.docx",
            urlOrPath = "https://example.com/assignment.docx"
        )
        assertFalse(MediaStorageManager.isPdfMaterial(docxFile))
    }

    @Test
    fun sanitizeStorageFileName_replacesUnsafeCharacters() {
        val safe = MediaStorageManager.sanitizeStorageFileName("AHP 101: Anatomy (Final)#1.pdf")
        assertFalse(safe.contains(" "))
        assertFalse(safe.contains("#"))
        assertTrue(safe.endsWith(".pdf"))
    }

    @Test
    fun firestoreMaterialRoundtrip_preservesAudioMimeTypeAndNotesContent() {
        val repo = FirestoreClassroomRepository(customFirestore = null)
        val original = MaterialItem(
            id = "mat_audio_01",
            courseId = "AHP102",
            semesterId = "Y1S1",
            title = "Sauti ya Mhadhara: Physiology",
            description = "Maelezo ya sauti kutoka darasani",
            type = MaterialType.AUDIO,
            urlOrPath = "https://firebasestorage.googleapis.com/v0/b/test/o/audio.mp3?alt=media",
            storagePath = "academic_materials/Y1S1/AHP102/audio.mp3",
            authorName = "Mhadhiri Mkuu",
            authorRole = UserRole.SUPER_ADMIN,
            uploadedAt = "2026-11-15 10:00",
            uploadedAtEpochMs = 1794736800000L,
            isFacultyOnly = false,
            visibility = "public",
            fileSizeMb = 4.25,
            fileSizeBytes = 4456448L,
            mimeType = "audio/mpeg",
            fileName = "physiology_part1.mp3",
            contentText = "Pointi muhimu za sauti hii"
        )

        val map = repo.materialToMap("mat_audio_01", original)
        val decoded = repo.materialFromMap("mat_audio_01", map)

        assertEquals(MaterialType.AUDIO, decoded.type)
        assertEquals("audio/mpeg", decoded.mimeType)
        assertEquals("physiology_part1.mp3", decoded.fileName)
        assertEquals("Pointi muhimu za sauti hii", decoded.contentText)
        assertEquals("academic_materials/Y1S1/AHP102/audio.mp3", decoded.storagePath)
        assertEquals(UserRole.SUPER_ADMIN, decoded.authorRole)
        assertEquals("public", decoded.visibility)
        assertEquals(4.25, decoded.fileSizeMb, 0.001)
    }

    @Test
    fun firestoreChatMessageRoundtrip_preservesAttachmentUrlAndMimeType() {
        val repo = FirestoreClassroomRepository(customFirestore = null)
        val original = ChatMessage(
            id = "chat_01",
            senderId = "uid_123",
            senderName = "Mwanachama",
            senderRole = UserRole.CO_ADMIN,
            text = "Tafadhali sikilizeni rekodi hii",
            timestamp = "10:15",
            attachmentType = MaterialType.AUDIO,
            attachmentTitle = "clinical_notes.mp3",
            attachmentUrl = "https://firebasestorage.googleapis.com/v0/b/test/o/clinical_notes.mp3?alt=media",
            attachmentMimeType = "audio/mpeg",
            timestampEpochMs = 1794737700000L
        )

        val map = repo.chatMessageToMap(original)
        val decoded = repo.chatMessageFromMap("chat_01", map)

        assertEquals(MaterialType.AUDIO, decoded.attachmentType)
        assertEquals("clinical_notes.mp3", decoded.attachmentTitle)
        assertEquals(original.attachmentUrl, decoded.attachmentUrl)
        assertEquals("audio/mpeg", decoded.attachmentMimeType)
        assertEquals(UserRole.CO_ADMIN, decoded.senderRole)
        assertEquals(1794737700000L, decoded.timestampEpochMs)
    }

    @Test
    fun normalizeExternalMediaUrl_convertsGoogleDriveAndDropboxShareLinks() {
        val driveView = "https://drive.google.com/file/d/1AbCdEfGhIjKlMnOpQr/view?usp=sharing"
        assertEquals(
            "https://drive.google.com/uc?export=download&id=1AbCdEfGhIjKlMnOpQr",
            MediaStorageManager.normalizeExternalMediaUrl(driveView)
        )

        val driveOpen = "https://drive.google.com/open?id=99887766aabbcc"
        assertEquals(
            "https://drive.google.com/uc?export=download&id=99887766aabbcc",
            MediaStorageManager.normalizeExternalMediaUrl(driveOpen)
        )

        val dropbox = "https://www.dropbox.com/s/xyz/notes.pdf?dl=0"
        assertEquals(
            "https://www.dropbox.com/s/xyz/notes.pdf?dl=1",
            MediaStorageManager.normalizeExternalMediaUrl(dropbox)
        )
    }

    @Test
    fun isWebStreamingPageUrl_identifiesStreamingPagesAndFreeCloudCeilingIsTwelveMb() {
        assertEquals(12L * 1024L * 1024L, MediaStorageManager.MAX_FIRESTORE_CLOUD_BYTES)
        assertTrue(MediaStorageManager.isWebStreamingPageUrl("https://www.youtube.com/watch?v=abc123"))
        assertTrue(MediaStorageManager.isWebStreamingPageUrl("https://youtu.be/abc123"))
        assertTrue(MediaStorageManager.isWebStreamingPageUrl("https://vimeo.com/123456"))
        assertFalse(MediaStorageManager.isWebStreamingPageUrl("https://cdn.example.com/lecture.mp4"))
        assertFalse(MediaStorageManager.isWebStreamingPageUrl("firestore_cloud://cloud_files/mat_123"))
    }
}
