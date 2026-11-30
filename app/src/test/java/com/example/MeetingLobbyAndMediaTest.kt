package com.example

import android.speech.SpeechRecognizer
import com.example.data.model.ClassMeeting
import com.example.data.model.MeetingParticipant
import com.example.data.model.MeetingParticipantStatus
import com.example.data.model.UserRole
import com.example.data.repository.ClassroomRepository
import com.example.data.repository.FirestoreClassroomRepository
import com.example.data.service.MeetingMediaEngine
import com.example.data.service.MeetingSpeechTranscriber
import com.example.ui.screens.partitionChronologicalMeetings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class MeetingLobbyAndMediaTest {

    @Test
    fun speechTranscriberRetryCapsAtThreeTransientErrors() {
        assertTrue(MeetingSpeechTranscriber.shouldRetryAfterError(SpeechRecognizer.ERROR_NO_MATCH, 0))
        assertTrue(MeetingSpeechTranscriber.shouldRetryAfterError(SpeechRecognizer.ERROR_SPEECH_TIMEOUT, 2))
        assertFalse(MeetingSpeechTranscriber.shouldRetryAfterError(SpeechRecognizer.ERROR_NO_MATCH, 3))
        assertFalse(MeetingSpeechTranscriber.shouldRetryAfterError(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS, 0))
        assertFalse(MeetingSpeechTranscriber.shouldRetryAfterError(SpeechRecognizer.ERROR_AUDIO, 0))
    }

    @Test
    fun muLawCodecRoundTripPreservesSpokenSignalAndRms() {
        val original = ShortArray(400) { idx ->
            val phase = (idx % 20) / 20.0
            ((phase - 0.5) * 16000.0).toInt().toShort()
        }
        val rms = MeetingMediaEngine.computeRmsNormalized(original)
        assertTrue("Expected audible RMS > 0.2, got $rms", rms > 0.2f)

        val ulaw = MeetingMediaEngine.encodePcm16ToMuLawBytes(original)
        val pcmBytes = MeetingMediaEngine.decodeMuLawBytesToPcm16LittleEndian(ulaw)
        assertEquals(original.size, ulaw.size)
        assertEquals(original.size * 2, pcmBytes.size)

        // Verify reconstructed sample stays close to quantized G.711 curve
        val sample0 = ((pcmBytes[1].toInt() shl 8) or (pcmBytes[0].toInt() and 0xFF)).toShort()
        assertTrue(abs(original[0] - sample0) < 600)
    }

    @Test
    fun firestoreMappersPreserveLobbyAndMediaFields() {
        val repo = FirestoreClassroomRepository(customFirestore = null, databaseId = "test-db")
        val meeting = ClassMeeting(
            id = "meet_lobby_01",
            title = "Kipindi cha Kliniki",
            description = "Mazoezi",
            scheduledTime = "Leo saa 16:00",
            duration = "Dakika 60",
            platform = "Classroom Live (Ndani ya App)",
            meetLink = "wanyambi-live-room",
            hostName = "Dkt. Mlinga",
            isLive = true,
            requireHostApproval = true
        )
        val mappedMeeting = repo.meetingToMap(meeting.id, meeting)
        val decodedMeeting = repo.meetingFromMap(meeting.id, mappedMeeting)
        assertTrue(decodedMeeting.requireHostApproval)
        assertTrue(decodedMeeting.isLive)

        val participant = MeetingParticipant(
            id = "u_student",
            meetingId = meeting.id,
            userId = "u_student",
            name = "Asha Said",
            role = UserRole.STUDENT,
            status = MeetingParticipantStatus.WAITING,
            isMicOn = true,
            isCameraOn = true,
            isMicAllowed = true,
            isCameraAllowed = false,
            isHandRaised = true,
            liveCaption = "Je chanjo inatolewa lini?"
        )
        val mappedParticipant = repo.participantToMap(participant)
        val decodedParticipant = repo.participantFromMap(participant.id, mappedParticipant)
        assertEquals(MeetingParticipantStatus.WAITING, decodedParticipant.status)
        assertTrue(decodedParticipant.isMicAllowed)
        assertFalse(decodedParticipant.isCameraAllowed)
        assertEquals("Je chanjo inatolewa lini?", decodedParticipant.liveCaption)

        val chunk = repo.audioChunkFromMap(
            "chk_1",
            mapOf(
                "meetingId" to meeting.id,
                "senderId" to "u_host",
                "senderName" to "Dkt. Mlinga",
                "seq" to 4L,
                "audioBase64" to "AAAA",
                "rmsLevel" to 0.45f,
                "captionText" to ""
            )
        )
        assertEquals("u_host", chunk.senderId)
        assertEquals(4L, chunk.seq)
        assertEquals("", chunk.captionText)

        val frame = repo.videoFrameFromMap(
            "u_host",
            mapOf(
                "meetingId" to meeting.id,
                "senderId" to "u_host",
                "senderName" to "Dkt. Mlinga",
                "frameBase64" to "frame_data",
                "isCameraOn" to true,
                "seq" to 7L
            )
        )
        assertTrue(frame.isCameraOn)
        assertEquals("frame_data", frame.frameBase64)
    }

    @Test
    fun hostLobbyAdmissionAndMediaModerationWorkEndToEnd() {
        val repo = ClassroomRepository()
        repo.scheduleMeeting(
            title = "Kikao cha Maabara",
            description = "Upimaji",
            date = "Leo",
            time = "18:00",
            duration = "Dakika 45",
            platform = "Classroom Live (Ndani ya App)",
            link = "wanyambi-live-room",
            requireHostApproval = true
        )

        val meeting = repo.meetings.value.first { it.title == "Kikao cha Maabara" }
        assertTrue(meeting.requireHostApproval)

        // Staff test harness joins directly as ADMITTED
        repo.joinMeetingRoom(meeting)
        assertEquals(MeetingParticipantStatus.ADMITTED, repo.currentMeetingParticipant.value?.status)

        // Separate student client joins with requireHostApproval == true -> starts in WAITING lobby
        val studentRepo = ClassroomRepository()
        studentRepo.switchRole(UserRole.STUDENT)
        studentRepo.joinMeetingRoom(meeting)
        assertEquals(MeetingParticipantStatus.WAITING, studentRepo.currentMeetingParticipant.value?.status)

        // Non-staff student cannot self-admit via admitAllParticipants (zero-trust check)
        studentRepo.admitAllParticipants(meeting.id)
        assertEquals(MeetingParticipantStatus.WAITING, studentRepo.currentMeetingParticipant.value?.status)

        // Host lobby mode toggle & moderation checks
        repo.toggleMeetingAdmissionMode(meeting.id, false)
        assertFalse(repo.meetings.value.first { it.id == meeting.id }.requireHostApproval)
        repo.toggleMeetingAdmissionMode(meeting.id, true)
        assertTrue(repo.meetings.value.first { it.id == meeting.id }.requireHostApproval)

        // Moderate mic & camera
        val targetUid = repo.meetingParticipants.value.first().userId
        repo.updateSelfMediaState(meeting.id, isMicOn = true, isCameraOn = true)
        assertTrue(repo.meetingParticipants.value.first { it.userId == targetUid }.isMicOn)

        repo.setParticipantMicAllowed(meeting.id, targetUid, false)
        val mutedParticipant = repo.meetingParticipants.value.first { it.userId == targetUid }
        assertFalse(mutedParticipant.isMicAllowed)
        assertFalse(mutedParticipant.isMicOn)

        repo.setParticipantCameraAllowed(meeting.id, targetUid, false)
        val camBlockedParticipant = repo.meetingParticipants.value.first { it.userId == targetUid }
        assertFalse(camBlockedParticipant.isCameraAllowed)
        assertFalse(camBlockedParticipant.isCameraOn)

        // Publish audio chunk independently without captions
        repo.publishMeetingAudioChunk(
            meetingId = meeting.id,
            audioBase64 = "SGVsbG8=",
            rmsLevel = 0.6f,
            seq = 1L,
            captionText = ""
        )
        assertEquals(1, repo.meetingAudioChunks.value.size)
        assertEquals("", repo.meetingAudioChunks.value.first().captionText)

        // Deny participant clears active media flags
        repo.denyParticipant(meeting.id, targetUid)
        assertEquals(MeetingParticipantStatus.DENIED, repo.meetingParticipants.value.first { it.userId == targetUid }.status)

        // Admit single restores ADMITTED status
        repo.admitParticipant(meeting.id, targetUid)
        assertEquals(MeetingParticipantStatus.ADMITTED, repo.meetingParticipants.value.first { it.userId == targetUid }.status)
    }

    @Test
    fun partitionChronologicalMeetingsNeverDuplicatesIdsAcrossSections() {
        val completedButLive = ClassMeeting(
            id = "meet_live_past",
            title = "Kipindi Kilichowashwa Tena",
            description = "Marudio",
            scheduledTime = "Jana saa 14:00",
            duration = "Dakika 60",
            platform = "Classroom Live (Ndani ya App)",
            meetLink = "wanyambi-live-room",
            hostName = "Msimamizi",
            dateDisplay = "Jana",
            timeDisplay = "14:00",
            isLive = true,
            isCompleted = true
        )
        val duplicateIdItem = completedButLive.copy(title = "Nakala ya Pili")
        val todayAndTomorrowText = ClassMeeting(
            id = "meet_mixed_label",
            title = "Mjadala",
            description = "Leo na Kesho",
            scheduledTime = "Leo / Kesho",
            duration = "Dakika 30",
            platform = "Classroom Live (Ndani ya App)",
            meetLink = "wanyambi-live-room",
            hostName = "CR",
            dateDisplay = "Leo / Kesho",
            timeDisplay = "16:00",
            isLive = false,
            isCompleted = false
        )
        val pastItem = ClassMeeting(
            id = "meet_past_only",
            title = "Kikao Kilichopita",
            description = "Jana",
            scheduledTime = "Jana saa 10:00",
            duration = "Dakika 45",
            platform = "Classroom Live (Ndani ya App)",
            meetLink = "wanyambi-live-room",
            hostName = "Mwalimu",
            dateDisplay = "Jana",
            timeDisplay = "10:00",
            isLive = false,
            isCompleted = false
        )

        val sections = partitionChronologicalMeetings(
            listOf(completedButLive, duplicateIdItem, todayAndTomorrowText, pastItem)
        )

        val allIds = (
            sections.liveMeetings +
                sections.todayMeetings +
                sections.tomorrowMeetings +
                sections.upcomingFutureMeetings +
                sections.pastMeetings
            ).map { it.id }

        assertEquals(allIds.size, allIds.toSet().size)
        assertEquals(listOf("meet_live_past"), sections.liveMeetings.map { it.id })
        assertEquals(listOf("meet_mixed_label"), sections.todayMeetings.map { it.id })
        assertTrue(sections.tomorrowMeetings.isEmpty())
        assertEquals(listOf("meet_past_only"), sections.pastMeetings.map { it.id })
    }

    @Test
    fun repositoryGuardsBlankAndInvalidMeetingRoomIdsSafely() {
        val repo = ClassroomRepository()
        val initialCount = repo.meetings.value.size

        repo.startObservingMeetingRoom("")
        repo.startObservingMeetingRoom("invalid/path")
        repo.joinMeetingRoom(
            ClassMeeting(
                id = "",
                title = "Batili",
                description = "",
                scheduledTime = "Leo",
                duration = "30m",
                platform = "Classroom Live",
                meetLink = "",
                hostName = "Admin"
            )
        )
        repo.leaveMeetingRoom("invalid/path")
        repo.publishMeetingAudioChunk("", "AAAA", 0.5f, 1L)
        repo.publishMeetingVideoFrame("bad/id", "frame", true, 1L)

        assertTrue(repo.meetingParticipants.value.isEmpty())
        assertTrue(repo.meetingAudioChunks.value.isEmpty())

        val firstMeeting = repo.meetings.value.first()
        repo.toggleMeetingLive(firstMeeting.id, true)
        assertTrue(repo.meetings.value.first { it.id == firstMeeting.id }.isLive)
        repo.toggleMeetingLive(firstMeeting.id, false)
        assertFalse(repo.meetings.value.first { it.id == firstMeeting.id }.isLive)
        assertEquals(initialCount, repo.meetings.value.size)
    }
}
