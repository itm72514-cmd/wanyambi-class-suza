package com.example

import com.example.data.model.MaterialType
import com.example.data.model.UserRole
import com.example.data.repository.ClassroomRepository
import com.example.data.security.AppSecurityGuard
import com.example.data.service.GitHubAppUpdateManager
import com.example.ui.ClassroomViewModel
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SecurityAndGitHubUpdateTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Before
    fun setUp() {
        AppSecurityGuard.RateLimiter.clearAll()
    }

    @After
    fun tearDown() {
        AppSecurityGuard.RateLimiter.clearAll()
    }

    @Test
    fun testHttpsUrlBlocksCleartextAndSsrfTargets() {
        // Blocked schemes & credentials
        assertTrue(AppSecurityGuard.validateHttpsUrl("http://example.com/file.pdf").isFailure)
        assertTrue(AppSecurityGuard.validateHttpsUrl("file:///etc/passwd").isFailure)
        assertTrue(AppSecurityGuard.validateHttpsUrl("javascript:alert(1)").isFailure)
        assertTrue(AppSecurityGuard.validateHttpsUrl("https://admin:secret@example.com/a.jpg").isFailure)

        // Blocked loopback, private, link-local / cloud metadata, and obfuscated IPs
        assertTrue(AppSecurityGuard.validateHttpsUrl("https://localhost/admin").isFailure)
        assertTrue(AppSecurityGuard.validateHttpsUrl("https://127.0.0.1/secret").isFailure)
        assertTrue(AppSecurityGuard.validateHttpsUrl("https://[::1]/secret").isFailure)
        assertTrue(AppSecurityGuard.validateHttpsUrl("https://10.0.0.5/internal").isFailure)
        assertTrue(AppSecurityGuard.validateHttpsUrl("https://172.16.4.2/internal").isFailure)
        assertTrue(AppSecurityGuard.validateHttpsUrl("https://192.168.1.1/router").isFailure)
        assertTrue(AppSecurityGuard.validateHttpsUrl("https://169.254.169.254/latest/meta-data/").isFailure)
        assertTrue(AppSecurityGuard.validateHttpsUrl("https://metadata.google.internal/computeMetadata/v1/").isFailure)
        assertTrue(AppSecurityGuard.validateHttpsUrl("https://2130706433/admin").isFailure)

        // Valid public HTTPS URL
        val valid = AppSecurityGuard.validateHttpsUrl("https://firebasestorage.googleapis.com/v0/b/demo/o/file.pdf")
        assertTrue(valid.isSuccess)
    }

    @Test
    fun testGitHubUrlAllowlistAndRepoNormalization() {
        assertTrue(AppSecurityGuard.validateGitHubUrl("https://api.github.com/repos/suza/wanyambi/releases/latest").isSuccess)
        assertTrue(AppSecurityGuard.validateGitHubUrl("https://github.com/suza/wanyambi/releases/download/v1.1/app-release.apk").isSuccess)
        assertTrue(AppSecurityGuard.validateGitHubUrl("https://objects.githubusercontent.com/github-production-release-asset/123").isSuccess)

        // Spoofed or untrusted hosts must be rejected
        assertTrue(AppSecurityGuard.validateGitHubUrl("https://evil-github-mirror.com/app-release.apk").isFailure)
        assertTrue(AppSecurityGuard.validateGitHubUrl("http://github.com/suza/wanyambi").isFailure)

        // Normalization from pasted URLs
        assertEquals("suza/wanyambi-class", AppSecurityGuard.normalizeGitHubRepo("https://github.com/suza/wanyambi-class/releases/latest").getOrThrow())
        assertEquals("suza/wanyambi-class", AppSecurityGuard.normalizeGitHubRepo("suza/wanyambi-class.git").getOrThrow())
        assertTrue(AppSecurityGuard.normalizeGitHubRepo("../../etc/passwd").isFailure)
        assertTrue(AppSecurityGuard.normalizeGitHubRepo("onlyonepart").isFailure)
    }

    @Test
    fun testPathTraversalConfinementBlocksEscapePayloads() {
        val baseDir = tempFolder.newFolder("confined_cache")

        val traversalPayloads = listOf(
            "../../etc/passwd",
            "..\\..\\secret.key",
            "subdir/escape.enc",
            "bad\u0000name.enc",
            "..",
            "."
        )
        for (payload in traversalPayloads) {
            try {
                AppSecurityGuard.resolveConfinedFile(baseDir, payload)
                fail("Expected SecurityException for traversal payload: $payload")
            } catch (_: SecurityException) {
                // Expected
            }
        }

        val safeFile = AppSecurityGuard.resolveConfinedFile(baseDir, "mat_ahp101_01.enc")
        assertTrue(AppSecurityGuard.isFileConfinedToAny(safeFile, listOf(baseDir)))
        assertFalse(AppSecurityGuard.isFileConfinedToAny(File(tempFolder.root, "outside.txt"), listOf(baseDir)))
    }

    @Test
    fun testSaltedSecretHashingAndVerification() {
        val hash1 = AppSecurityGuard.hashSecret("8492")
        val hash2 = AppSecurityGuard.hashSecret("8492")

        assertTrue(AppSecurityGuard.isHashedSecret(hash1))
        assertNotEquals("Salted hashes for same secret must differ", hash1, hash2)
        assertTrue(AppSecurityGuard.verifySecret("8492", hash1))
        assertFalse(AppSecurityGuard.verifySecret("0000", hash1))

        val codeHash = AppSecurityGuard.hashSecret("SUZA2026")
        assertTrue(AppSecurityGuard.verifySecret("suza2026", codeHash, caseInsensitive = true))
        assertFalse(AppSecurityGuard.verifySecret("SUZA2025", codeHash, caseInsensitive = true))
    }

    @Test
    fun testFileSha256IntegrityVerification() {
        val apkFile = tempFolder.newFile("wanyambi-v1.1.apk")
        apkFile.writeText("fake-apk-binary-payload-v1.1")

        val expectedDigest = AppSecurityGuard.computeSha256Hex(apkFile)
        assertEquals(64, expectedDigest.length)
        assertTrue(AppSecurityGuard.verifyFileSha256(apkFile, expectedDigest))
        assertEquals(expectedDigest, AppSecurityGuard.extractSha256FromText("APK SHA-256: $expectedDigest\nBuilt by CI"))

        // Tampered file fails verification
        apkFile.writeText("tampered-payload")
        assertFalse(AppSecurityGuard.verifyFileSha256(apkFile, expectedDigest))
        assertFalse(AppSecurityGuard.verifyFileSha256(apkFile, null))
    }

    @Test
    fun testBruteForceRateLimiterLockoutAndReset() {
        val key = "test_pin_gate"
        for (attempt in 1 until AppSecurityGuard.RateLimiter.MAX_ATTEMPTS_BEFORE_LOCK) {
            val st = AppSecurityGuard.RateLimiter.recordFailure(key, nowMs = 1_000L)
            assertFalse(st.isLocked)
            assertEquals(AppSecurityGuard.RateLimiter.MAX_ATTEMPTS_BEFORE_LOCK - attempt, st.remainingAttempts)
        }

        // 5th consecutive failure triggers 30s lockout
        val locked = AppSecurityGuard.RateLimiter.recordFailure(key, nowMs = 1_000L)
        assertTrue(locked.isLocked)
        assertTrue(locked.remainingSeconds in 29L..30L)
        assertTrue(AppSecurityGuard.RateLimiter.checkStatus(key, nowMs = 5_000L).isLocked)

        // Reset clears lock immediately
        AppSecurityGuard.RateLimiter.reset(key)
        assertFalse(AppSecurityGuard.RateLimiter.checkStatus(key, nowMs = 5_000L).isLocked)
    }

    @Test
    fun testSemanticVersionComparisonAndReleaseJsonParsing() {
        assertTrue(GitHubAppUpdateManager.compareVersions("1.0", "v1.0.1") < 0)
        assertTrue(GitHubAppUpdateManager.compareVersions("1.2", "v1.10.0") < 0)
        assertEquals(0, GitHubAppUpdateManager.compareVersions("1.2.0", "v1.2"))
        assertTrue(GitHubAppUpdateManager.compareVersions("2.0", "v1.9.9") > 0)

        val validDigest = "a".repeat(64)
        val releaseJson = """
            {
              "tag_name": "v1.2.0",
              "name": "Wanyambi Class v1.2.0",
              "body": "Maboresho makubwa ya usalama.\nSHA-256: $validDigest",
              "html_url": "https://github.com/suza/wanyambi-class/releases/tag/v1.2.0",
              "published_at": "2026-11-28T10:00:00Z",
              "assets": [
                {
                  "name": "app-debug.apk",
                  "browser_download_url": "https://github.com/suza/wanyambi-class/releases/download/v1.2.0/app-debug.apk",
                  "size": 12000000
                },
                {
                  "name": "wanyambi-release.apk",
                  "browser_download_url": "https://github.com/suza/wanyambi-class/releases/download/v1.2.0/wanyambi-release.apk",
                  "size": 9500000
                },
                {
                  "name": "evil.apk",
                  "browser_download_url": "https://attacker.example.com/evil.apk",
                  "size": 9500000
                }
              ]
            }
        """.trimIndent()

        val parsed = GitHubAppUpdateManager.parseReleaseJson(releaseJson, currentVersion = "1.0").getOrThrow()
        assertTrue(parsed.isUpdateAvailable)
        assertEquals("v1.2.0", parsed.tagName)
        assertEquals("wanyambi-release.apk", parsed.apkFileName)
        assertEquals(
            "https://github.com/suza/wanyambi-class/releases/download/v1.2.0/wanyambi-release.apk",
            parsed.apkDownloadUrl
        )
        assertEquals(validDigest, parsed.expectedSha256)
    }

    @Test
    fun testHashedCredentialsUnauthenticatedGatesAndMeetingUrlSanitization() {
        val repository = ClassroomRepository()
        val viewModel = ClassroomViewModel(repository)

        // Unauthenticated user cannot verify Admin PIN or bypass security gates
        assertNull(repository.currentUser.value)
        repository.updateAdminPin("5566")
        repository.updateClassPasscode("SUZA2026")
        assertTrue(repository.verifyAdminPin("5566"))
        assertFalse(repository.verifyAdminPin("0000"))
        assertTrue(repository.verifyClassPasscode("suza2026"))
        assertFalse(repository.verifyClassPasscode("WRONG"))

        assertFalse(viewModel.verifyAdminPin("5566"))
        assertFalse(viewModel.unlockSemesterAsStaff("Y2S1"))
        assertFalse(viewModel.unlockDiscussionAsStaff())
        viewModel.unlockPrivateContentAsAdmin()
        assertFalse(viewModel.isPrivateContentUnlocked.value)

        // Meeting links with cleartext HTTP or SSRF internal hosts are stripped; valid HTTPS links are kept
        repository.scheduleMeeting(
            title = "Kikao Kisicho Salama",
            courseCode = "AHP101",
            platform = "Wanyambi Meet",
            meetLink = "http://169.254.169.254/latest/meta-data/",
            dateDisplay = "2026-12-01",
            timeDisplay = "10:00"
        )
        assertEquals("", repository.meetings.value.first { it.title == "Kikao Kisicho Salama" }.meetLink)

        repository.scheduleMeeting(
            title = "Kikao Salama",
            courseCode = "AHP101",
            platform = "Wanyambi Meet",
            meetLink = "https://meet.jit.si/wanyambi-ahp101",
            dateDisplay = "2026-12-01",
            timeDisplay = "12:00"
        )
        assertEquals("https://meet.jit.si/wanyambi-ahp101", repository.meetings.value.first { it.title == "Kikao Salama" }.meetLink)
    }

    @Test
    fun testSeededMeetingUsesInteractiveClassroomLiveAndBiometricRequiresSession() {
        val repository = ClassroomRepository()

        // Default seeded meet_01 uses Classroom Live room so joining never hits an empty dead link
        val seededMeet = repository.meetings.value.firstOrNull { it.id == "meet_01" }
        assertNotNull(seededMeet)
        assertTrue(seededMeet!!.platform.contains("Classroom Live", ignoreCase = true))
        assertEquals("wanyambi-live-room", seededMeet.meetLink)

        // Unauthenticated repository cannot enroll or authenticate biometric without Keystore session
        val (enrolledOk, enrollMsg) = kotlinx.coroutines.runBlocking {
            repository.enrollBiometricFromSession()
        }
        assertFalse(enrolledOk)
        assertTrue(enrollMsg.isNotBlank())

        val (bioResult, _) = kotlinx.coroutines.runBlocking {
            repository.loginWithBiometric()
        }
        assertNotEquals(com.example.data.model.AuthResultType.SUCCESS, bioResult)

        // DownloadReady state holds optional publicDownloadUri without requiring external re-download
        val ready = com.example.data.service.AppUpdateState.DownloadReady(
            fileName = "wanyambi-v1.1.apk",
            savedLocationMessage = "Downloads/WanyambiClass/wanyambi-v1.1.apk",
            sha256Hex = "b".repeat(64),
            sha256Verified = true,
            localCacheFile = tempFolder.newFile("wanyambi-v1.1.apk"),
            releasePageUrl = "https://github.com/suza/wanyambi-class/releases/tag/v1.1",
            publicDownloadUri = "content://media/external/downloads/42"
        )
        assertEquals("content://media/external/downloads/42", ready.publicDownloadUri)
    }

    @Test
    fun testAllSemestersOpenWithoutPasscodeForStudentsAndMaterialVisibilityExplicit() {
        val repository = ClassroomRepository()
        val viewModel = ClassroomViewModel(repository)

        // Signed-in student can open all 6 semesters across all 3 years with NO semester passcode prompt
        viewModel.switchRole(UserRole.STUDENT)
        listOf("Y1S1", "Y1S2", "Y2S1", "Y2S2", "Y3S1", "Y3S2").forEach { semId ->
            assertTrue("Semester $semId must open directly for students", viewModel.isSemesterUnlocked(semId))
        }

        // Confidential Admin/Faculty material gate remains locked unless valid Admin PIN is supplied
        assertFalse(viewModel.isPrivateContentUnlocked.value)

        // Firestore payload always writes explicit visibility ('public' or 'faculty') for student query rules
        val firestoreRepo = com.example.data.repository.FirestoreClassroomRepository()
        val publicMaterial = com.example.data.model.MaterialItem(
            id = "mat_test_pub",
            courseId = "AHP105",
            semesterId = "Y1S2",
            title = "Mikrobiolojia Nothi",
            description = "Nothi za umma",
            type = MaterialType.NOTES,
            urlOrPath = "notes.pdf",
            authorName = "Admin",
            authorRole = UserRole.SUPER_ADMIN,
            uploadedAt = "Leo",
            isFacultyOnly = false
        )
        val publicMap = firestoreRepo.materialToMap(publicMaterial.id, publicMaterial)
        assertEquals("public", publicMap["visibility"])

        val facultyMaterial = publicMaterial.copy(id = "mat_test_priv", isFacultyOnly = true)
        val facultyMap = firestoreRepo.materialToMap(facultyMaterial.id, facultyMaterial)
        assertEquals("faculty", facultyMap["visibility"])
    }
}
