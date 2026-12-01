package com.example.ui

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.local.ClassroomDatabase
import com.example.data.local.entity.StudyMaterialEntity
import com.example.data.model.*
import com.example.data.repository.ClassroomRepository
import com.example.data.repository.FirestoreClassroomRepository
import com.example.data.security.AppSecurityGuard
import com.example.data.security.SecurityPostureReport
import com.example.data.service.AppUpdateState
import com.example.data.service.FcmNotificationManager
import com.example.data.service.GitHubAppUpdateManager
import com.example.data.sync.NetworkSyncMonitor
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class UiNotification(
    val message: String,
    val isError: Boolean = false
)

class ClassroomViewModel(
    private val repository: ClassroomRepository = ClassroomRepository()
) : ViewModel() {

    private var networkSyncMonitor: NetworkSyncMonitor? = null

    val currentUser = repository.currentUser
    val classAccessCode = repository.classAccessCode
    val adminPin = repository.adminPin
    val deviceDeviceId = repository.deviceDeviceId
    val years = repository.years
    val semesters = repository.semesters
    val courses = repository.courses
    val materials = repository.materials
    val chatMessages = repository.chatMessages
    val meetings = repository.meetings
    val transcripts = repository.transcripts
    val meetingParticipants = repository.meetingParticipants
    val meetingAudioChunks = repository.meetingAudioChunks
    val meetingVideoFrames = repository.meetingVideoFrames
    val meetingRtcSignals = repository.meetingRtcSignals
    val meetingSyncError = repository.meetingSyncError
    val currentMeetingParticipant = repository.currentMeetingParticipant
    val students = repository.students
    val announcements = repository.announcements
    val timetable = repository.timetable
    val auditLogs = repository.auditLogs
    val isOfflineMode = repository.isOfflineMode
    val lastSyncTime = repository.lastSyncTime
    val syncState = repository.syncState
    val pendingSyncCount = repository.pendingSyncCount

    val fcmNotifications = repository.fcmNotifications
    val unreadNotificationsCount = repository.unreadNotificationsCount
    val fcmToken = repository.fcmToken
    val studentProfile = repository.studentProfile
    val uploadProgress = repository.uploadProgress
    val isUploading = repository.isUploading
    val githubUpdateRepo = repository.githubUpdateRepo

    private val _updateState = MutableStateFlow<AppUpdateState>(AppUpdateState.Idle)
    val updateState: StateFlow<AppUpdateState> = _updateState.asStateFlow()

    private val _securityPosture = MutableStateFlow<SecurityPostureReport?>(null)
    val securityPosture: StateFlow<SecurityPostureReport?> = _securityPosture.asStateFlow()

    private var boundFirestoreRepository: FirestoreClassroomRepository? = null

    val firestoreRepository: FirestoreClassroomRepository
        get() = boundFirestoreRepository ?: FirestoreClassroomRepository(
            customFirestore = repository.getConfiguredFirestore()
        ).also { boundFirestoreRepository = it }

    fun initFirestore() {
        repository.bindFirestoreRepository(firestoreRepository)
    }

    val isOnline: StateFlow<Boolean>
        get() = networkSyncMonitor?.isOnline ?: MutableStateFlow(true).asStateFlow()

    fun initDatabase(context: Context) {
        repository.attachContext(context)
        val db = ClassroomDatabase.getInstance(context)
        repository.bindRoomDatabase(db.academicHierarchyDao(), viewModelScope)

        if (boundFirestoreRepository == null) {
            boundFirestoreRepository = FirestoreClassroomRepository(context)
            repository.bindFirestoreRepository(boundFirestoreRepository!!)
        }

        // Retrieve and initialize FCM push token
        repository.refreshFcmToken(context)
        refreshSecurityPosture(context)

        if (networkSyncMonitor == null) {
            val monitor = NetworkSyncMonitor(context, viewModelScope)
            monitor.setOnNetworkRestoredListener {
                repository.syncOfflineData(viewModelScope)
            }
            networkSyncMonitor = monitor
        }
    }

    companion object {
        fun provideFactory(context: Context): androidx.lifecycle.ViewModelProvider.Factory {
            val appContext = context.applicationContext
            return object : androidx.lifecycle.ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return ClassroomViewModel(ClassroomRepository(appContext)) as T
                }
            }
        }
    }

    private val _selectedYear = MutableStateFlow(1)
    val selectedYear: StateFlow<Int> = _selectedYear.asStateFlow()

    private val _selectedSemesterId = MutableStateFlow("Y1S1")
    val selectedSemesterId: StateFlow<String> = _selectedSemesterId.asStateFlow()

    private val _selectedCourseId = MutableStateFlow<String?>(null)
    val selectedCourseId: StateFlow<String?> = _selectedCourseId.asStateFlow()

    private val _materialFilter = MutableStateFlow<MaterialType?>(null)
    val materialFilter: StateFlow<MaterialType?> = _materialFilter.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _notification = MutableStateFlow<UiNotification?>(null)
    val notification: StateFlow<UiNotification?> = _notification.asStateFlow()

    // Security Gate Authorization State (Year 1 Semester 1 is open by default, others require passcode for students)
    private val _unlockedSemesters = MutableStateFlow<Set<String>>(setOf("Y1S1"))
    val unlockedSemesters: StateFlow<Set<String>> = _unlockedSemesters.asStateFlow()

    private val _isDiscussionUnlocked = MutableStateFlow(true)
    val isDiscussionUnlocked: StateFlow<Boolean> = _isDiscussionUnlocked.asStateFlow()

    // Protective PIN & Passcode Lock for Private Course Content & Discussions
    private val _isPrivateContentUnlocked = MutableStateFlow(false)
    val isPrivateContentUnlocked: StateFlow<Boolean> = _isPrivateContentUnlocked.asStateFlow()

    private val _isDiscussionProtectedWithPin = MutableStateFlow(false)
    val isDiscussionProtectedWithPin: StateFlow<Boolean> = _isDiscussionProtectedWithPin.asStateFlow()

    fun selectYear(year: Int) {
        _selectedYear.value = year
        // Pick first semester of that year
        val firstSemOfYear = semesters.value.firstOrNull { it.yearNumber == year }
        if (firstSemOfYear != null) {
            _selectedSemesterId.value = firstSemOfYear.id
        }
        _selectedCourseId.value = null
    }

    fun selectSemester(semesterId: String) {
        _selectedSemesterId.value = semesterId
        _selectedCourseId.value = null
    }

    fun selectCourse(courseId: String?) {
        _selectedCourseId.value = courseId
    }

    fun setMaterialFilter(type: MaterialType?) {
        _materialFilter.value = type
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun showNotification(message: String, isError: Boolean = false) {
        _notification.value = UiNotification(message, isError)
    }

    fun clearNotification() {
        _notification.value = null
    }

    fun loginWithFirebase(
        email: String,
        passwordInput: String,
        rememberBiometric: Boolean = false,
        onResult: (AuthResultType, String) -> Unit
    ) {
        viewModelScope.launch {
            val (result, message) = repository.loginWithFirebase(email, passwordInput, rememberBiometric)
            val isError = result != AuthResultType.SUCCESS
            showNotification(message, isError)
            onResult(result, message)
        }
    }

    fun loginWithBiometric(
        onResult: (AuthResultType, String) -> Unit
    ) {
        viewModelScope.launch {
            val (result, message) = repository.loginWithBiometric()
            val isError = result != AuthResultType.SUCCESS
            showNotification(message, isError)
            onResult(result, message)
        }
    }

    fun enrollBiometricFromSession(
        confirmPassword: String? = null,
        onResult: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch {
            val (ok, msg) = repository.enrollBiometricFromSession(confirmPassword)
            if (msg != "NEEDS_PASSWORD") {
                showNotification(msg, !ok)
            }
            onResult(ok, msg)
        }
    }

    fun disableBiometricLogin() {
        repository.disableBiometricLogin()
        showNotification("Alama ya kidole imezimwa.", false)
    }

    fun resendVerificationEmail(
        email: String,
        passwordInput: String,
        onResult: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch {
            val (ok, msg) = repository.resendVerificationEmail(email, passwordInput)
            showNotification(msg, !ok)
            onResult(ok, msg)
        }
    }

    fun loginStudent(
        emailOrReg: String,
        personalPasswordInput: String,
        enteredPasscode: String = "",
        onResult: (AuthResultType, String) -> Unit
    ) {
        viewModelScope.launch {
            val (result, message) = repository.loginWithFirebase(emailOrReg, personalPasswordInput)
            val isError = result != AuthResultType.SUCCESS
            showNotification(message, isError)
            onResult(result, message)
        }
    }

    fun loginStudent(emailOrReg: String, enteredPasscode: String, onResult: (AuthResultType) -> Unit) {
        viewModelScope.launch {
            val (result, message) = repository.loginWithFirebase(emailOrReg, enteredPasscode)
            val isError = result != AuthResultType.SUCCESS
            showNotification(message, isError)
            onResult(result)
        }
    }

    fun registerStudentSecure(
        name: String,
        email: String,
        regNumber: String,
        personalPassword: String,
        year: Int = 1,
        avatarId: String = "avatar_cow",
        consentGiven: Boolean = true,
        onResult: (AuthResultType, String) -> Unit
    ) {
        viewModelScope.launch {
            val (result, message) = repository.registerStudentSecure(
                name = name,
                email = email,
                regNumber = regNumber,
                password = personalPassword,
                year = year,
                avatarId = avatarId,
                consentGiven = consentGiven
            )
            val isError = result != AuthResultType.ACCOUNT_PENDING && result != AuthResultType.SUCCESS
            showNotification(message, isError)
            onResult(result, message)
        }
    }

    fun registerStudent(
        name: String,
        email: String,
        regNumber: String,
        personalPassword: String,
        year: Int = 1,
        profilePhotoUri: String? = null,
        onResult: (AuthResultType, String) -> Unit
    ) {
        registerStudentSecure(
            name = name,
            email = email,
            regNumber = regNumber,
            personalPassword = personalPassword,
            year = year,
            avatarId = profilePhotoUri ?: "avatar_cow",
            consentGiven = true,
            onResult = onResult
        )
    }

    fun sendPasswordReset(email: String, onComplete: (String) -> Unit) {
        viewModelScope.launch {
            val msg = repository.sendPasswordReset(email)
            showNotification(msg, false)
            onComplete(msg)
        }
    }

    fun changePassword(oldPass: String, newPass: String, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            val (success, msg) = repository.changePassword(oldPass, newPass)
            showNotification(msg, !success)
            onResult(success, msg)
        }
    }

    fun approveStudentAccount(studentUid: String) {
        viewModelScope.launch {
            val success = repository.approveStudentAccount(studentUid)
            if (success) {
                showNotification("Akaunti ya mwanafunzi imeidhinishwa kikamilifu!", false)
            } else {
                showNotification("Hitilafu ya kuidhinisha akaunti.", true)
            }
        }
    }

    fun blockStudentAccount(studentUid: String) {
        viewModelScope.launch {
            val success = repository.blockStudentAccount(studentUid)
            if (success) {
                showNotification("Akaunti ya mwanafunzi imezuiwa.", false)
            } else {
                showNotification("Hitilafu ya kuzuia akaunti.", true)
            }
        }
    }

    fun resetStudentDeviceBinding(studentUid: String) {
        viewModelScope.launch {
            val success = repository.resetStudentDeviceBinding(studentUid)
            if (success) {
                showNotification("Kifaa cha mwanafunzi kimewekwa upya. Anaweza kuingia kwenye simu mpya.", false)
            } else {
                showNotification("Hitilafu ya kuweka upya kifaa.", true)
            }
        }
    }

    fun loginAdmin(pinOrPassword: String, onResult: (AuthResultType, String) -> Unit) {
        val (result, message) = repository.loginAdmin(pinOrPassword)
        val isError = result != AuthResultType.SUCCESS_ADMIN && result != AuthResultType.SUCCESS
        showNotification(message, isError)
        onResult(result, message)
    }

    fun loginAdmin(pinOrPassword: String, onResult: (AuthResultType) -> Unit) {
        val (result, message) = repository.loginAdmin(pinOrPassword)
        val isError = result != AuthResultType.SUCCESS_ADMIN && result != AuthResultType.SUCCESS
        showNotification(message, isError)
        onResult(result)
    }

    fun updateProfilePhoto(photoUri: String) {
        repository.updateProfilePhoto(photoUri)
        showNotification("Picha yako ya wasifu imesasishwa kikamilifu!", false)
    }

    fun uploadProfilePhotoFromUri(context: Context, uri: Uri, onComplete: (Boolean, String) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            val (success, msg) = repository.uploadProfilePhotoFromUri(context, uri)
            showNotification(msg, !success)
            onComplete(success, msg)
        }
    }

    fun updatePersonalPassword(newPass: String) {
        repository.updatePersonalPassword(newPass)
        showNotification("Nenosiri lako binafsi limesasishwa!", false)
    }

    fun logout() {
        repository.logout()
        showNotification("Umetoka kwenye mfumo wa darasa.", false)
    }

    val isRealSuperAdmin: StateFlow<Boolean> = repository.isRealSuperAdmin

    fun switchRole(role: UserRole) {
        repository.switchRole(role)
        showNotification("Mtazamo umebadilika kuwa: ${role.name}", false)
    }

    fun uploadMaterial(
        courseId: String,
        semesterId: String,
        title: String,
        description: String,
        type: MaterialType,
        urlOrPath: String,
        isFacultyOnly: Boolean = false,
        context: Context? = null,
        contentText: String = "",
        fileSizeMb: Double = 2.0,
        mimeType: String = "",
        fileName: String = ""
    ) {
        repository.addMaterial(
            courseId = courseId,
            semesterId = semesterId,
            title = title,
            description = description,
            type = type,
            urlOrPath = urlOrPath,
            isFacultyOnly = isFacultyOnly,
            fileSizeMb = fileSizeMb,
            scope = viewModelScope,
            context = context,
            mimeType = mimeType,
            fileName = fileName,
            contentText = contentText
        )
        val offlineMsg = if (isOfflineMode.value) " (Offline Cache - inasubiri mtandao)" else ""
        showNotification("Umefanikiwa kupakia ${type.name}: $title$offlineMsg [Imesawazishwa Cloud]", false)
    }

    fun uploadDeviceMaterial(
        context: Context,
        courseId: String,
        semesterId: String,
        title: String,
        description: String,
        type: MaterialType,
        fileUri: Uri,
        isFacultyOnly: Boolean = false,
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val (success, message) = repository.uploadDeviceMaterial(
                context = context,
                courseId = courseId,
                semesterId = semesterId,
                title = title,
                description = description,
                type = type,
                fileUri = fileUri,
                isFacultyOnly = isFacultyOnly
            )
            showNotification(message, !success)
            onComplete(success, message)
        }
    }

    fun prepareMaterialFile(material: MaterialItem, onResult: (Result<File>) -> Unit) {
        viewModelScope.launch {
            val res = repository.prepareMaterialFile(material)
            onResult(res)
        }
    }

    fun deleteMaterial(materialId: String) {
        repository.deleteMaterial(materialId, viewModelScope)
        showNotification("Nyenzo imefutwa kikamilifu.", false)
    }

    fun toggleBookmark(materialId: String) {
        repository.toggleBookmark(materialId, viewModelScope)
    }

    fun downloadMaterial(materialId: String) {
        val mat = materials.value.find { it.id == materialId }
        val title = mat?.title ?: "Nyenzo"
        showNotification("Upakuaji umeanza: $title...", false)
        repository.downloadMaterial(materialId, viewModelScope) { success, msg ->
            showNotification(msg, !success)
        }
    }

    fun saveMaterialToPhoneDownloads(material: MaterialItem) {
        showNotification("Inahifadhi '${material.title}' kwenye Downloads/WanyambiClass...", false)
        repository.exportMaterialToDownloads(material, viewModelScope) { success, msg ->
            showNotification(msg, !success)
        }
    }

    fun removeDownloadedMaterial(materialId: String) {
        repository.removeDownloadedMaterial(materialId, viewModelScope)
        showNotification("Nyenzo imeondolewa kwenye kumbukumbu ya ndani ya simu.", false)
    }

    fun sendChatMessage(
        text: String,
        attachmentType: MaterialType? = null,
        attachmentTitle: String? = null,
        context: Context? = null,
        attachmentUrl: String? = null,
        attachmentMimeType: String? = null
    ) {
        if (text.isNotBlank() || attachmentTitle != null) {
            repository.sendChatMessage(text, attachmentType, attachmentTitle, context, attachmentUrl, attachmentMimeType)
        }
    }

    fun uploadAndSendChatAttachment(
        context: Context,
        fileUri: Uri,
        caption: String,
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val (success, msg) = repository.uploadAndSendChatAttachment(context, fileUri, caption)
            showNotification(msg, !success)
            onComplete(success, msg)
        }
    }

    fun deleteChatMessage(messageId: String) {
        repository.deleteChatMessage(messageId)
        showNotification("Ujumbe umefutwa.", false)
    }

    fun reportChatMessage(messageId: String) {
        repository.reportChatMessage(messageId)
        showNotification("Ujumbe umeripotiwa kwa uongozi.", false)
    }

    fun updateStudentProfile(updated: StudentProfile) {
        repository.updateStudentProfile(updated)
        showNotification("Wasifu wa mwanafunzi umehifadhiwa kikamilifu!", false)
    }

    fun scheduleMeeting(
        title: String,
        description: String,
        date: String,
        time: String,
        duration: String,
        platform: String,
        link: String,
        courseCode: String? = null,
        scheduledDateEpochMs: Long = 0L,
        context: Context? = null,
        requireHostApproval: Boolean = false
    ) {
        repository.scheduleMeeting(
            title = title,
            description = description,
            date = date,
            time = time,
            duration = duration,
            platform = platform,
            link = link,
            courseCode = courseCode,
            scheduledDateEpochMs = scheduledDateEpochMs,
            context = context,
            scope = viewModelScope,
            requireHostApproval = requireHostApproval
        )
        showNotification("Mkutano '$title' umeratibiwa na arifa ya FCM imetumwa!", false)
    }

    // Backwards-compatible overload
    fun scheduleMeeting(
        title: String,
        description: String,
        time: String,
        duration: String,
        platform: String,
        link: String,
        context: Context? = null
    ) {
        scheduleMeeting(
            title = title,
            description = description,
            date = "Leo",
            time = time,
            duration = duration,
            platform = platform,
            link = link,
            courseCode = null,
            scheduledDateEpochMs = 0L,
            context = context
        )
    }

    fun deleteMeeting(meetingId: String) {
        repository.deleteMeeting(meetingId, viewModelScope)
        showNotification("Mkutano umefutwa.", false)
    }

    fun saveMeetingTranscript(
        meetingId: String,
        meetingTitle: String,
        courseCode: String,
        text: String,
        isSummary: Boolean = false,
        language: String = "sw"
    ) {
        repository.saveMeetingTranscript(
            meetingId = meetingId,
            meetingTitle = meetingTitle,
            courseCode = courseCode,
            text = text,
            isSummary = isSummary,
            language = language,
            scope = viewModelScope
        )
        showNotification("Nakala ya mazungumzo ya mkutano imehifadhiwa Firestore!", false)
    }

    fun deleteMeetingTranscript(transcriptId: String) {
        repository.deleteMeetingTranscript(transcriptId, viewModelScope)
        showNotification("Nakala ya mkutano imefutwa.", false)
    }

    fun toggleMeetingLive(meetingId: String, isLive: Boolean) {
        repository.toggleMeetingLive(meetingId, isLive, viewModelScope)
        showNotification(if (isLive) "Mkutano sasa uko LIVE kwa wanafunzi!" else "Hali ya Live imesitishwa.", false)
    }

    fun toggleMeetingCompleted(meetingId: String, isCompleted: Boolean) {
        repository.toggleMeetingCompleted(meetingId, isCompleted, viewModelScope)
        showNotification(if (isCompleted) "Mkutano umetiwa alama kuwa umekamilika." else "Mkutano umerudishwa kwenye ratiba.", false)
    }

    // --- Live Meeting Room, Lobby & Media Controls ---

    fun startObservingMeetingRoom(meetingId: String) {
        repository.startObservingMeetingRoom(meetingId)
    }

    fun stopObservingMeetingRoom() {
        repository.stopObservingMeetingRoom()
    }

    fun joinMeetingRoom(meeting: ClassMeeting) {
        repository.joinMeetingRoom(meeting)
    }

    fun leaveMeetingRoom(meetingId: String) {
        repository.leaveMeetingRoom(meetingId)
    }

    fun toggleMeetingAdmissionMode(meetingId: String, requireHostApproval: Boolean) {
        repository.toggleMeetingAdmissionMode(meetingId, requireHostApproval)
        showNotification(
            if (requireHostApproval) "Hali ya Lobby imewashwa: Admin ataidhinisha washiriki kabla ya kuingia."
            else "Lobby imezimwa: Wanafunzi wanaweza kuingia moja kwa moja.",
            false
        )
    }

    fun admitParticipant(meetingId: String, userId: String) {
        repository.admitParticipant(meetingId, userId)
        showNotification("Mshiriki ameruhusiwa kuingia mkutanoni.", false)
    }

    fun admitAllParticipants(meetingId: String) {
        repository.admitAllParticipants(meetingId)
        showNotification("Washiriki wote waliokuwa wanasubiri wameruhusiwa kuingia!", false)
    }

    fun denyParticipant(meetingId: String, userId: String) {
        repository.denyParticipant(meetingId, userId)
        showNotification("Mshiriki amezuiwa kuingia au ameondolewa chumbani.", false)
    }

    fun setParticipantMicAllowed(meetingId: String, userId: String, allowed: Boolean) {
        repository.setParticipantMicAllowed(meetingId, userId, allowed)
        showNotification(
            if (allowed) "Ruhusa ya maikrofoni imefunguliwa." else "Maikrofoni ya mshiriki imezimwa na msimamizi.",
            false
        )
    }

    fun setParticipantCameraAllowed(meetingId: String, userId: String, allowed: Boolean) {
        repository.setParticipantCameraAllowed(meetingId, userId, allowed)
        showNotification(
            if (allowed) "Ruhusa ya kamera imefunguliwa." else "Kamera ya mshiriki imezuiwa na msimamizi.",
            false
        )
    }

    fun updateSelfMediaState(
        meetingId: String,
        isMicOn: Boolean? = null,
        isCameraOn: Boolean? = null,
        isHandRaised: Boolean? = null,
        isSpeaking: Boolean? = null,
        liveCaption: String? = null
    ) {
        repository.updateSelfMediaState(
            meetingId = meetingId,
            isMicOn = isMicOn,
            isCameraOn = isCameraOn,
            isHandRaised = isHandRaised,
            isSpeaking = isSpeaking,
            liveCaption = liveCaption
        )
    }

    fun publishMeetingAudioChunk(
        meetingId: String,
        audioBase64: String,
        rmsLevel: Float,
        seq: Long,
        captionText: String = ""
    ) {
        repository.publishMeetingAudioChunk(meetingId, audioBase64, rmsLevel, seq, captionText)
    }

    fun publishMeetingVideoFrame(
        meetingId: String,
        frameBase64: String,
        isCameraOn: Boolean,
        seq: Long
    ) {
        repository.publishMeetingVideoFrame(meetingId, frameBase64, isCameraOn, seq)
    }

    fun sendMeetingRtcSignal(signal: MeetingRtcSignal) {
        repository.sendMeetingRtcSignal(signal)
    }

    fun updateStudentStatus(studentId: String, newStatus: StudentStatus) {
        repository.updateStudentStatus(studentId, newStatus)
        showNotification("Hali ya mwanafunzi imebadilishwa.", false)
    }

    fun removeStudent(studentId: String) {
        val (success, message) = repository.removeStudent(studentId)
        showNotification(message, !success)
    }

    fun assignCoAdmin(studentId: String) {
        val (success, message) = repository.assignCoAdmin(studentId)
        showNotification(message, !success)
    }

    fun removeCoAdmin(studentId: String) {
        val (success, message) = repository.removeCoAdmin(studentId)
        showNotification(message, !success)
    }

    fun toggleStudentCR(studentId: String) {
        repository.toggleStudentCR(studentId)
        showNotification("Cheo cha Class Representative kimesasishwa.", false)
    }

    fun addStudent(name: String, email: String, regNo: String, year: Int) {
        repository.addStudent(name, email, regNo, year)
        showNotification("Mwanafunzi wa SUZA ($regNo) ameongezwa darasani.", false)
    }

    fun updateClassPasscode(newCode: String) {
        repository.updateClassPasscode(newCode)
        showNotification("Kodi ya darasa imesasishwa kuwa: $newCode", false)
    }

    fun postAnnouncement(title: String, content: String, isUrgent: Boolean, context: Context? = null) {
        repository.postAnnouncement(title, content, isUrgent, context)
        showNotification("Tangazo limetumwa kwa darasa zima na arifa ya FCM imetumwa!", false)
    }

    fun deleteAnnouncement(id: String) {
        repository.deleteAnnouncement(id)
        showNotification("Tangazo limefutwa.", false)
    }

    fun deleteOldAnnouncements(olderThanDays: Int) {
        val count = repository.deleteOldAnnouncements(olderThanDays)
        val msg = if (count > 0) {
            "Matangazo $count ya zamani (zaidi ya siku $olderThanDays) yamefutwa."
        } else {
            "Hakuna matangazo yaliyozidi siku $olderThanDays."
        }
        showNotification(msg, false)
    }

    fun clearAllAnnouncements() {
        val count = repository.clearAllAnnouncements()
        showNotification("Matangazo yote ($count) yamesafishwa.", false)
    }

    fun toggleAnnouncementUrgency(id: String, isUrgent: Boolean) {
        repository.toggleAnnouncementUrgency(id, isUrgent)
        showNotification(
            if (isUrgent) "Tangazo limewekwa kama la dharura." else "Tangazo limeondolewa kwenye dharura.",
            false
        )
    }

    // --- Timetable Editing Methods ---

    fun updateTimetableSlot(slot: TimetableSlot) {
        updateTimetableSlot(
            slotId = slot.id,
            courseCode = slot.courseCode,
            courseName = slot.courseName,
            venue = slot.venue,
            timeSlot = slot.timeSlot,
            lecturer = slot.lecturer,
            dayOfWeek = slot.dayOfWeek
        )
    }

    fun updateTimetableSlot(
        slotId: String,
        courseCode: String,
        courseName: String,
        venue: String,
        timeSlot: String,
        lecturer: String,
        dayOfWeek: String
    ) {
        repository.updateTimetableSlot(slotId, courseCode, courseName, venue, timeSlot, lecturer, dayOfWeek)
        showNotification("Ratiba ya somo $courseCode ($dayOfWeek) imesasishwa kikamilifu!", false)
    }

    fun addTimetableSlot(slot: TimetableSlot) {
        addTimetableSlot(
            courseCode = slot.courseCode,
            courseName = slot.courseName,
            venue = slot.venue,
            timeSlot = slot.timeSlot,
            lecturer = slot.lecturer,
            dayOfWeek = slot.dayOfWeek
        )
    }

    fun addTimetableSlot(
        courseCode: String,
        courseName: String,
        venue: String,
        timeSlot: String,
        lecturer: String,
        dayOfWeek: String
    ) {
        repository.addTimetableSlot(courseCode, courseName, venue, timeSlot, lecturer, dayOfWeek)
        showNotification("Kipindi kipya cha $courseCode kimeongezwa kwenye ratiba!", false)
    }

    fun deleteTimetableSlot(slotId: String) {
        repository.deleteTimetableSlot(slotId)
        showNotification("Kipindi kimeondolewa kwenye ratiba.", false)
    }

    // --- Offline Capabilities & Local Caching ---

    fun toggleOfflineMode() {
        repository.toggleOfflineMode(viewModelScope)
        val isOff = repository.isOfflineMode.value
        if (isOff) {
            showNotification("Uko kwenye Hali ya Nje ya Mtandao (Offline Cache). Unaweza kusoma data zilizohifadhiwa.", false)
        } else {
            showNotification("Uko Mtandaoni (Online). Usawazishaji wa data zilizobadilika unafanyika...", false)
        }
    }

    fun syncOfflineData() {
        repository.syncOfflineData(viewModelScope)
        showNotification("Usawazishaji na SQLite Room Database unafanyika...", false)
    }

    fun addCourseSubject(
        semesterId: String,
        code: String,
        name: String,
        lecturer: String,
        credits: Int,
        desc: String,
        colorHex: Long = 0xFF0F5C58
    ) {
        repository.addCourseSubject(semesterId, code, name, lecturer, credits, desc, colorHex, viewModelScope)
        showNotification("Somo jipya $code limeongezwa kikamilifu kwenye $semesterId!", false)
    }

    fun updateCourseSubject(
        courseId: String,
        semesterId: String,
        code: String,
        name: String,
        lecturer: String,
        credits: Int,
        desc: String,
        colorHex: Long? = null
    ) {
        repository.updateCourseSubject(courseId, semesterId, code, name, lecturer, credits, desc, colorHex, viewModelScope)
        showNotification("Marekebisho ya somo $code yamehifadhiwa kikamilifu!", false)
    }

    fun deleteCourseSubject(courseId: String) {
        val course = courses.value.find { it.id == courseId }
        repository.deleteCourseSubject(courseId, viewModelScope)
        showNotification("Somo ${course?.code ?: courseId} limefutwa darasani.", false)
    }

    fun getGateLockoutSeconds(scopeKey: String): Long {
        return AppSecurityGuard.RateLimiter.checkStatus(scopeKey).remainingSeconds
    }

    fun verifyAdminPin(enteredPin: String): Boolean {
        val role = currentUser.value?.role ?: return false
        if (!role.isAdmin) return false
        val rateStatus = AppSecurityGuard.RateLimiter.checkStatus("admin_pin")
        if (rateStatus.isLocked) {
            showNotification("Majaribio mengi yameshindwa. Subiri sekunde ${rateStatus.remainingSeconds}.", true)
            return false
        }
        val trimmed = enteredPin.trim()
        val hasStoredPin = adminPin.value.isNotBlank() || repository.verifyAdminPin(trimmed)
        val isMatch = if (role == UserRole.SUPER_ADMIN && !hasStoredPin) {
            true
        } else {
            repository.verifyAdminPin(trimmed)
        }
        if (isMatch) {
            AppSecurityGuard.RateLimiter.reset("admin_pin")
        } else {
            val nextStatus = AppSecurityGuard.RateLimiter.recordFailure("admin_pin")
            if (nextStatus.isLocked) {
                showNotification("PIN ya Admin imefungiwa kwa sekunde ${nextStatus.remainingSeconds}.", true)
            }
        }
        return isMatch
    }

    fun updateAdminPin(newPin: String) {
        val trimmed = newPin.trim()
        if (trimmed.length >= 4) {
            repository.updateAdminPin(trimmed)
            AppSecurityGuard.RateLimiter.reset("admin_pin")
            AppSecurityGuard.RateLimiter.reset("private_pin")
            showNotification("PIN mpya ya Admin imehifadhiwa salama (PBKDF2-SHA256)!", false)
        } else if (trimmed.isNotBlank()) {
            showNotification("PIN lazima iwe na angalau tarakimu 4.", true)
        }
    }

    fun toggleSemesterVisibility(semesterId: String) {
        repository.toggleSemesterVisibility(semesterId)
        val sem = semesters.value.find { it.id == semesterId }
        val statusText = if (sem?.isVisible == true) "imefichwa (Hidden)" else "inaonekana kwa wote (Visible)"
        showNotification("Hali ya muhula $semesterId: $statusText", false)
    }

    fun updateSemesterDetails(semesterId: String, titleSwahili: String, titleEnglish: String, description: String) {
        repository.updateSemesterDetails(semesterId, titleSwahili, titleEnglish, description)
        showNotification("Taarifa za muhula $semesterId zimehifadhiwa kikamilifu!", false)
    }

    // --- Security Gate Validation Methods ---

    fun isSemesterUnlocked(semesterId: String): Boolean {
        // Once logged into the class, all academic years & semesters open directly without a passcode gate.
        // Faculty-only confidential items remain separately locked via isPrivateContentUnlocked.
        return currentUser.value != null || semesterId == "Y1S1" || _unlockedSemesters.value.contains(semesterId)
    }

    fun unlockSemester(semesterId: String, enteredCode: String): Boolean {
        val rateStatus = AppSecurityGuard.RateLimiter.checkStatus("gate_passcode")
        if (rateStatus.isLocked) {
            showNotification("Majaribio mengi yameshindwa. Subiri sekunde ${rateStatus.remainingSeconds}.", true)
            return false
        }

        val isValid = repository.verifyClassPasscode(enteredCode)
        if (isValid) {
            AppSecurityGuard.RateLimiter.reset("gate_passcode")
            _unlockedSemesters.value = _unlockedSemesters.value + semesterId
            showNotification("Muhula $semesterId umefunguliwa kikamilifu!", false)
            return true
        }
        AppSecurityGuard.RateLimiter.recordFailure("gate_passcode")
        return false
    }

    fun unlockSemesterAsStaff(semesterId: String): Boolean {
        val role = currentUser.value?.role
        if (role?.isAdmin == true || role == UserRole.CR) {
            _unlockedSemesters.value = _unlockedSemesters.value + semesterId
            showNotification("Muhula $semesterId umefunguliwa kwa mamlaka ya uongozi.", false)
            return true
        }
        return false
    }

    fun unlockDiscussion(enteredCode: String): Boolean {
        val rateStatus = AppSecurityGuard.RateLimiter.checkStatus("gate_passcode")
        if (rateStatus.isLocked) {
            showNotification("Majaribio mengi yameshindwa. Subiri sekunde ${rateStatus.remainingSeconds}.", true)
            return false
        }

        val isValid = repository.verifyClassPasscode(enteredCode)
        if (isValid) {
            AppSecurityGuard.RateLimiter.reset("gate_passcode")
            _isDiscussionUnlocked.value = true
            showNotification("Chumba cha majadiliano kimefunguliwa!", false)
            return true
        }
        AppSecurityGuard.RateLimiter.recordFailure("gate_passcode")
        return false
    }

    fun unlockDiscussionAsStaff(): Boolean {
        val role = currentUser.value?.role
        if (role?.isAdmin == true || role == UserRole.CR) {
            _isDiscussionUnlocked.value = true
            showNotification("Chumba cha majadiliano kimefunguliwa kwa mamlaka ya uongozi.", false)
            return true
        }
        return false
    }

    fun validatePrivateContentPin(enteredPin: String): Boolean {
        if (currentUser.value?.role?.isAdmin == true) {
            _isPrivateContentUnlocked.value = true
            AppSecurityGuard.RateLimiter.reset("private_pin")
            return true
        }

        val rateStatus = AppSecurityGuard.RateLimiter.checkStatus("private_pin")
        if (rateStatus.isLocked) {
            showNotification("PIN imefungiwa kwa sekunde ${rateStatus.remainingSeconds}.", true)
            return false
        }

        val isValid = repository.verifyAdminPin(enteredPin)
        if (isValid) {
            AppSecurityGuard.RateLimiter.reset("private_pin")
            _isPrivateContentUnlocked.value = true
            showNotification("Uthibitisho wa PIN umefaulu! Maudhui ya ndani yamefunguliwa.", false)
            return true
        }
        AppSecurityGuard.RateLimiter.recordFailure("private_pin")
        return false
    }

    fun unlockPrivateContentAsAdmin() {
        if (currentUser.value?.role?.isAdmin == true) {
            _isPrivateContentUnlocked.value = true
            showNotification("Umeingia kama Admin: Maudhui ya ndani yamefunguliwa.", false)
        }
    }

    fun lockPrivateContent() {
        _isPrivateContentUnlocked.value = false
        showNotification("Maudhui ya ndani yamefungwa kwa usalama.", false)
    }

    fun toggleDiscussionPinProtection(enable: Boolean) {
        _isDiscussionProtectedWithPin.value = enable
        if (enable) {
            _isDiscussionUnlocked.value = false
            showNotification("Chumba cha majadiliano sasa kimelindwa kwa PIN ya usalama.", false)
        } else {
            _isDiscussionUnlocked.value = true
            showNotification("Ulinzi wa PIN kwenye majadiliano umezimwa.", false)
        }
    }

    // --- Direct GitHub Releases Update & Security Posture Methods ---

    fun refreshSecurityPosture(context: Context) {
        _securityPosture.value = AppSecurityGuard.evaluateSecurityPosture(
            context = context,
            isEncryptedStorageReady = repository.isEncryptedStorageReady()
        )
    }

    fun updateGitHubRepo(rawRepo: String, onResult: (Boolean, String) -> Unit = { _, _ -> }) {
        val result = repository.updateGitHubRepo(rawRepo)
        result.fold(
            onSuccess = { normalized ->
                val msg = "Chanzo cha sasisho la GitHub kimehifadhiwa: $normalized"
                showNotification(msg, false)
                onResult(true, msg)
            },
            onFailure = { err ->
                val msg = err.message ?: "Imeshindikana kuhifadhi repository ya GitHub."
                showNotification(msg, true)
                onResult(false, msg)
            }
        )
    }

    fun checkForAppUpdate(silentIfConfigured: Boolean = false) {
        val configuredRepo = githubUpdateRepo.value.trim()
        if (configuredRepo.isBlank()) {
            if (!silentIfConfigured) {
                val msg = "Repository ya GitHub haijawekwa bado. Super Admin aiweke kwenye Mipangilio ya Usimamizi."
                _updateState.value = AppUpdateState.Error(msg)
                showNotification(msg, true)
            }
            return
        }

        if (!silentIfConfigured) {
            _updateState.value = AppUpdateState.Checking
        }

        viewModelScope.launch {
            val result = GitHubAppUpdateManager.checkForLatestRelease(
                rawRepo = configuredRepo,
                currentVersion = BuildConfig.VERSION_NAME
            )
            result.fold(
                onSuccess = { release ->
                    if (release.isUpdateAvailable) {
                        _updateState.value = AppUpdateState.UpdateAvailable(release)
                        if (!silentIfConfigured) {
                            showNotification("Toleo jipya ${release.tagName} linapatikana kwenye GitHub!", false)
                        }
                    } else {
                        _updateState.value = AppUpdateState.UpToDate(
                            currentVersion = BuildConfig.VERSION_NAME,
                            checkedAt = GitHubAppUpdateManager.currentTimestampLabel()
                        )
                        if (!silentIfConfigured) {
                            showNotification("App yako iko toleo la hivi punde (${BuildConfig.VERSION_NAME}).", false)
                        }
                    }
                },
                onFailure = { err ->
                    if (!silentIfConfigured) {
                        val msg = err.message ?: "Imeshindikana kukagua sasisho kwenye GitHub."
                        _updateState.value = AppUpdateState.Error(msg)
                        showNotification(msg, true)
                    }
                }
            )
        }
    }

    fun downloadAppUpdate(context: Context) {
        val state = _updateState.value
        val release = (state as? AppUpdateState.UpdateAvailable)?.release ?: return
        val fileLabel = release.apkFileName ?: "WanyambiClass-${release.tagName}.apk"
        _updateState.value = AppUpdateState.Downloading(0.05f, fileLabel)

        viewModelScope.launch {
            val res = GitHubAppUpdateManager.downloadAndVerifyReleaseApk(
                context = context,
                release = release,
                onProgress = { progress ->
                    _updateState.value = AppUpdateState.Downloading(progress, fileLabel)
                }
            )
            res.fold(
                onSuccess = { readyState ->
                    _updateState.value = readyState
                    showNotification("Sasisho limepakuliwa na kuthibitishwa! Unaweza kusakinisha sasa.", false)
                },
                onFailure = { err ->
                    val msg = err.message ?: "Upakuaji wa sasisho umeshindikana."
                    _updateState.value = AppUpdateState.Error(msg)
                    showNotification(msg, true)
                }
            )
        }
    }

    fun openDownloadedUpdate(context: Context) {
        val ready = _updateState.value as? AppUpdateState.DownloadReady ?: return
        val opened = GitHubAppUpdateManager.openDownloadedApkForUserReview(
            context = context,
            apkFile = ready.localCacheFile,
            publicDownloadUri = ready.publicDownloadUri
        )
        if (!opened) {
            showNotification(
                "APK tayari ipo kwenye ${ready.savedLocationMessage}. Fungua Files / Downloads kugusa faili ili kusakinisha.",
                false
            )
        }
    }

    fun openUpdateReleaseInBrowser(context: Context, releaseUrl: String) {
        if (!GitHubAppUpdateManager.openGitHubReleaseInBrowser(context, releaseUrl)) {
            showNotification("Anwani ya GitHub si halali.", true)
        }
    }

    fun clearAppUpdateState() {
        _updateState.value = AppUpdateState.Idle
    }

    // --- Room Database Material Insertion ---

    fun insertStudyMaterialToRoom(
        context: Context,
        semesterId: String,
        subjectId: String,
        title: String,
        description: String,
        type: MaterialType,
        urlOrPath: String,
        isFacultyOnly: Boolean = false,
        fileSizeMb: Double = 18.5,
        isCompressed: Boolean = false,
        compressionSavingsPercent: Int = 0,
        localCachePath: String? = null,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val user = currentUser.value
            val isOffline = isOfflineMode.value
            val authorName = user?.name ?: "Mwanachama"
            val authorRole = user?.role?.name ?: "STUDENT"
            val materialId = "room_${UUID.randomUUID().toString().take(8)}"
            val timeString = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())

            val entity = StudyMaterialEntity(
                materialId = materialId,
                subjectId = subjectId,
                semesterId = semesterId,
                title = title,
                description = description,
                type = type.name,
                urlOrPath = urlOrPath,
                authorName = authorName,
                authorRole = authorRole,
                uploadedAt = timeString,
                isApproved = true,
                viewsCount = 1,
                isBookmarked = false,
                isFacultyOnly = isFacultyOnly,
                isSyncPending = isOffline,
                syncStatus = if (isOffline) "PENDING_SYNC" else "SYNCED",
                fileSizeMb = fileSizeMb,
                isCompressed = isCompressed,
                compressionSavingsPercent = compressionSavingsPercent,
                localCachePath = localCachePath
            )

            try {
                ClassroomDatabase.getInstance(context).academicHierarchyDao().insertMaterial(entity)
            } catch (e: Exception) {
                Log.w("ClassroomViewModel", "Room insert skipped: ${e.message}")
            }

            // Sync with in-memory repository to guarantee instant reactive UI updates and dispatch FCM push
            repository.addMaterial(
                courseId = subjectId,
                semesterId = semesterId,
                title = title,
                description = description,
                type = type,
                urlOrPath = urlOrPath,
                isFacultyOnly = isFacultyOnly,
                fileSizeMb = fileSizeMb,
                isCompressed = isCompressed,
                compressionSavingsPercent = compressionSavingsPercent,
                localCachePath = localCachePath,
                scope = viewModelScope,
                context = context
            )

            launch(Dispatchers.Main) {
                val compressMsg = if (isCompressed) " (Imebanwa kwa $compressionSavingsPercent%)" else ""
                val syncStatusMsg = if (isOffline) " [Offline Cache - Inasubiri Mtandao]" else " [Imesawazishwa]"
                showNotification("Nyenzo '$title'$compressMsg$syncStatusMsg imehifadhiwa na arifa ya FCM imetumwa!", false)
                onSuccess()
            }
        }
    }

    // --- Firebase Cloud Messaging (FCM) Notification Center Methods ---

    fun markNotificationRead(id: String) {
        repository.markNotificationRead(id)
    }

    fun markAllNotificationsRead() {
        repository.markAllNotificationsRead()
        showNotification("Arifa zote zimetiwa alama ya kusomwa.", false)
    }

    fun deleteNotification(id: String) {
        repository.deleteNotification(id)
        showNotification("Arifa imefutwa.", false)
    }

    fun deleteReadNotifications() {
        val count = repository.deleteReadNotifications()
        val msg = if (count > 0) "Arifa $count zilizosomwa zimefutwa." else "Hakuna arifa zilizosomwa za kufuta."
        showNotification(msg, false)
    }

    fun deleteOldNotifications(olderThanDays: Int) {
        val count = repository.deleteOldNotifications(olderThanDays)
        val msg = if (count > 0) {
            "Arifa $count za zamani (zaidi ya siku $olderThanDays) zimefutwa."
        } else {
            "Hakuna arifa zilizozidi siku $olderThanDays."
        }
        showNotification(msg, false)
    }

    fun clearAllNotifications() {
        repository.clearAllNotifications()
        showNotification("Kituo cha arifa kimesafishwa.", false)
    }
}

