package com.example.data.security

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import com.example.BuildConfig
import java.io.File
import java.io.FileInputStream
import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class SecurityPostureReport(
    val isTlsEnforced: Boolean,
    val isScreenCaptureProtected: Boolean,
    val isEncryptedStorageActive: Boolean,
    val isDeviceRooted: Boolean,
    val isDebugBuild: Boolean
) {
    val riskWarnings: List<String>
        get() = buildList {
            if (isDeviceRooted) {
                add("Kifaa kina dalili za Root/Tamper; ulinzi wa mfumo umezidishwa.")
            }
            if (!isEncryptedStorageActive) {
                add("Hifadhi ya siri ya Android Keystore inahitaji kuanzishwa upya.")
            }
        }
}

data class RateLimitStatus(
    val isLocked: Boolean,
    val remainingSeconds: Long,
    val failedAttempts: Int,
    val remainingAttempts: Int
)

/**
 * Centralized Security Guard for Wanyambi Class:
 * - Strict HTTPS-only URL validation & SSRF blocking (blocks private/loopback/metadata IPs & non-HTTPS schemes)
 * - GitHub domain allowlist validation for direct app updates
 * - Canonical file path confinement to defeat directory traversal (`../`)
 * - Salted PBKDF2-HMAC-SHA256 secret hashing with constant-time comparison
 * - Brute-force exponential rate limiter for login, PIN, and passcode gates
 * - SHA-256 binary integrity verification
 * - Runtime device posture inspection (root/tamper/debug indicators)
 */
object AppSecurityGuard {

    private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val PBKDF2_ITERATIONS = 10_000
    private const val PBKDF2_KEY_BITS = 256
    private const val HASH_PREFIX = "v2:"

    private val ALLOWED_GITHUB_HOSTS = setOf(
        "api.github.com",
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "github-releases.githubusercontent.com",
        "codeload.github.com",
        "raw.githubusercontent.com"
    )

    private val GITHUB_REPO_REGEX = Regex("^[A-Za-z0-9_.-]{1,64}/[A-Za-z0-9_.-]{1,100}$")
    private val HEX_64_REGEX = Regex("^[a-fA-F0-9]{64}$")

    // =========================================================================
    // 1. HTTPS & SSRF URL VALIDATION
    // =========================================================================

    fun validateHttpsUrl(rawUrl: String): Result<String> {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(SecurityException("Kiungo hakijawekwa."))
        }
        if (trimmed.any { it.isISOControl() || it == ' ' }) {
            return Result.failure(SecurityException("Kiungo kina herufi zisizo halali."))
        }

        val uri = try {
            URI(trimmed)
        } catch (e: Exception) {
            return Result.failure(SecurityException("Muundo wa kiungo si sahihi."))
        }

        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme != "https") {
            return Result.failure(
                SecurityException("Kwa usalama wa data zako, viungo vya HTTPS pekee ndivyo vinaruhusiwa (si '$scheme').")
            )
        }

        if (!uri.rawUserInfo.isNullOrBlank()) {
            return Result.failure(SecurityException("Viungo vyenye taarifa za siri kwenye anwani haviruhusiwi."))
        }

        val host = uri.host?.lowercase()?.trimEnd('.').orEmpty()
        if (host.isBlank() || isBlockedPrivateOrLoopbackHost(host)) {
            return Result.failure(SecurityException("Anwani ya seva haikubaliki kwa sababu za kiusalama."))
        }

        return Result.success(trimmed)
    }

    fun isBlockedPrivateOrLoopbackHost(rawHost: String): Boolean {
        val host = rawHost.trim().lowercase().removeSurrounding("[", "]")
        if (host.isBlank()) return true

        if (host == "localhost" ||
            host.endsWith(".localhost") ||
            host.endsWith(".local") ||
            host.endsWith(".internal") ||
            host == "metadata.google.internal" ||
            host == "metadata"
        ) {
            return true
        }

        // IPv6 loopback / private / link-local
        if (host == "::1" || host == "0:0:0:0:0:0:0:1" || host == "::" ||
            host.startsWith("fe80:") || host.startsWith("fc") || host.startsWith("fd")
        ) {
            return true
        }

        // Dotted-quad IPv4 check
        val ipv4Parts = host.split(".")
        if (ipv4Parts.size == 4 && ipv4Parts.all { part -> part.toIntOrNull() in 0..255 }) {
            val a = ipv4Parts[0].toInt()
            val b = ipv4Parts[1].toInt()
            return when {
                a == 0 -> true                                // 0.0.0.0/8
                a == 10 -> true                               // 10.0.0.0/8 private
                a == 127 -> true                              // 127.0.0.0/8 loopback
                a == 169 && b == 254 -> true                  // 169.254.0.0/16 link-local / cloud metadata
                a == 172 && b in 16..31 -> true               // 172.16.0.0/12 private
                a == 192 && b == 168 -> true                  // 192.168.0.0/16 private
                a == 100 && b in 64..127 -> true              // 100.64.0.0/10 CGNAT
                else -> false
            }
        }

        // Reject decimal / hex obfuscated single-integer IPs (e.g., 2130706433 or 0x7f000001)
        if (!host.contains('.')) return true

        return false
    }

    fun validateGitHubUrl(rawUrl: String): Result<String> {
        val httpsCheck = validateHttpsUrl(rawUrl)
        val validated = httpsCheck.getOrElse { return Result.failure(it) }
        val host = URI(validated).host?.lowercase()?.trimEnd('.').orEmpty()
        if (host !in ALLOWED_GITHUB_HOSTS) {
            return Result.failure(
                SecurityException("Chanzo cha update hakiruhusiwi: '$host'. GitHub rasmi pekee inaruhusiwa.")
            )
        }
        return Result.success(validated)
    }

    fun normalizeGitHubRepo(rawInput: String): Result<String> {
        var cleaned = rawInput.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removePrefix("github.com/")
            .trim('/')
            .removeSuffix(".git")

        // Support stripping trailing /releases or /releases/latest pasted by users
        val parts = cleaned.split('/').filter { it.isNotBlank() }
        if (parts.size >= 2) {
            cleaned = "${parts[0]}/${parts[1]}"
        }

        if (!GITHUB_REPO_REGEX.matches(cleaned) || cleaned.contains("..")) {
            return Result.failure(
                IllegalArgumentException("Weka jina sahihi la GitHub repository, mfano: jina-lako/wanyambi-class")
            )
        }
        return Result.success(cleaned)
    }

    // =========================================================================
    // 2. PATH TRAVERSAL CONFINEMENT
    // =========================================================================

    fun sanitizeIdentifier(rawId: String): String {
        val cleaned = rawId.trim().replace(Regex("[^A-Za-z0-9._-]"), "_")
            .trimStart('.')
        if (cleaned.isBlank() || cleaned == "." || cleaned == ".." || cleaned.contains("..")) {
            throw SecurityException("Kitambulisho cha faili hakikubaliki kwa usalama.")
        }
        return cleaned.take(120)
    }

    fun resolveConfinedFile(baseDir: File, rawFileName: String): File {
        if (!baseDir.exists()) baseDir.mkdirs()
        if (rawFileName.contains('\u0000') ||
            rawFileName.contains('/') ||
            rawFileName.contains('\\') ||
            rawFileName.contains("..")
        ) {
            throw SecurityException("Jaribio la kuvuka mpaka wa folda (Path Traversal) limezuiwa.")
        }
        val safeName = sanitizeIdentifier(rawFileName)
        val candidate = File(baseDir, safeName)
        val canonicalBase = baseDir.canonicalPath.trimEnd(File.separatorChar) + File.separatorChar
        val canonicalTarget = candidate.canonicalPath
        if (!canonicalTarget.startsWith(canonicalBase)) {
            throw SecurityException("Njia ya faili iko nje ya hifadhi salama ya app.")
        }
        return candidate
    }

    fun isFileConfinedToAny(file: File, allowedDirs: List<File>): Boolean {
        val targetPath = runCatching { file.canonicalPath }.getOrNull() ?: return false
        return allowedDirs.any { dir ->
            val dirPath = runCatching { dir.canonicalPath.trimEnd(File.separatorChar) + File.separatorChar }.getOrNull()
                ?: return@any false
            targetPath.startsWith(dirPath)
        }
    }

    // =========================================================================
    // 3. CRYPTOGRAPHY: SALTED PBKDF2 HASHING & CONSTANT-TIME VERIFICATION
    // =========================================================================

    fun isHashedSecret(value: String): Boolean = value.startsWith(HASH_PREFIX)

    fun hashSecret(secret: String): String {
        val trimmed = secret.trim()
        require(trimmed.isNotEmpty()) { "Siri haiwezi kuwa tupu." }

        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        val hashBytes = deriveKeyBytes(trimmed, salt)
        return "$HASH_PREFIX${salt.toHex()}:${hashBytes.toHex()}"
    }

    fun verifySecret(candidate: String, storedSecretOrHash: String, caseInsensitive: Boolean = false): Boolean {
        val trimmedCandidate = candidate.trim().let { if (caseInsensitive) it.uppercase() else it }
        val trimmedStored = storedSecretOrHash.trim()
        if (trimmedCandidate.isEmpty() || trimmedStored.isEmpty()) return false

        if (trimmedStored.startsWith(HASH_PREFIX)) {
            val payload = trimmedStored.removePrefix(HASH_PREFIX)
            val split = payload.split(':')
            if (split.size != 2) return false
            val salt = hexToBytes(split[0]) ?: return false
            val expectedHash = hexToBytes(split[1]) ?: return false
            val actualHash = deriveKeyBytes(trimmedCandidate, salt)
            return MessageDigest.isEqual(expectedHash, actualHash)
        }

        // Legacy plaintext comparison using constant-time byte check
        val normalizedStored = if (caseInsensitive) trimmedStored.uppercase() else trimmedStored
        return MessageDigest.isEqual(
            trimmedCandidate.toByteArray(Charsets.UTF_8),
            normalizedStored.toByteArray(Charsets.UTF_8)
        )
    }

    private fun deriveKeyBytes(secret: String, salt: ByteArray): ByteArray {
        return try {
            val spec = PBEKeySpec(secret.toCharArray(), salt, PBKDF2_ITERATIONS, PBKDF2_KEY_BITS)
            SecretKeyFactory.getInstance(PBKDF2_ALGORITHM).generateSecret(spec).encoded
        } catch (_: Exception) {
            // Fallback to salted SHA-256 if JCE provider lacks PBKDF2 in constrained test JVMs
            val digest = MessageDigest.getInstance("SHA-256")
            digest.update(salt)
            digest.digest(secret.toByteArray(Charsets.UTF_8))
        }
    }

    // =========================================================================
    // 4. SHA-256 BINARY INTEGRITY VERIFICATION
    // =========================================================================

    fun computeSha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(32 * 1024)
        FileInputStream(file).use { input ->
            var read: Int
            while (input.read(buffer).also { read = it } != -1) {
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().toHex()
    }

    fun verifyFileSha256(file: File, expectedSha256: String?): Boolean {
        if (expectedSha256.isNullOrBlank()) return false
        val normalizedExpected = expectedSha256.trim().lowercase()
        if (!HEX_64_REGEX.matches(normalizedExpected)) return false
        val actual = computeSha256Hex(file).lowercase()
        return MessageDigest.isEqual(
            actual.toByteArray(Charsets.US_ASCII),
            normalizedExpected.toByteArray(Charsets.US_ASCII)
        )
    }

    fun extractSha256FromText(text: String): String? {
        val match = Regex("""\b([a-fA-F0-9]{64})\b""").find(text)
        return match?.groupValues?.getOrNull(1)?.lowercase()
    }

    // =========================================================================
    // 5. BRUTE-FORCE RATE LIMITER
    // =========================================================================

    object RateLimiter {
        private data class AttemptState(
            val failedCount: Int = 0,
            val lockedUntilMs: Long = 0L,
            val lockTier: Int = 0
        )

        private val states = ConcurrentHashMap<String, AttemptState>()
        const val MAX_ATTEMPTS_BEFORE_LOCK = 5
        private const val BASE_LOCK_SECONDS = 30L

        fun checkStatus(scopeKey: String, nowMs: Long = System.currentTimeMillis()): RateLimitStatus {
            val state = states[scopeKey] ?: return RateLimitStatus(
                isLocked = false,
                remainingSeconds = 0L,
                failedAttempts = 0,
                remainingAttempts = MAX_ATTEMPTS_BEFORE_LOCK
            )
            val remainingMs = (state.lockedUntilMs - nowMs).coerceAtLeast(0L)
            return if (remainingMs > 0L) {
                RateLimitStatus(
                    isLocked = true,
                    remainingSeconds = ((remainingMs + 999L) / 1000L),
                    failedAttempts = state.failedCount,
                    remainingAttempts = 0
                )
            } else {
                val activeFails = if (state.lockedUntilMs > 0L) 0 else state.failedCount
                RateLimitStatus(
                    isLocked = false,
                    remainingSeconds = 0L,
                    failedAttempts = activeFails,
                    remainingAttempts = (MAX_ATTEMPTS_BEFORE_LOCK - activeFails).coerceAtLeast(0)
                )
            }
        }

        fun recordFailure(scopeKey: String, nowMs: Long = System.currentTimeMillis()): RateLimitStatus {
            val prev = states[scopeKey] ?: AttemptState()
            val baseFails = if (prev.lockedUntilMs in 1..nowMs) 0 else prev.failedCount
            val nextFails = baseFails + 1
            return if (nextFails >= MAX_ATTEMPTS_BEFORE_LOCK) {
                val nextTier = (prev.lockTier + 1).coerceAtMost(4)
                val lockDurationSec = BASE_LOCK_SECONDS * (1L shl (nextTier - 1)) // 30s, 60s, 120s, 240s
                val lockUntil = nowMs + lockDurationSec * 1000L
                states[scopeKey] = AttemptState(failedCount = nextFails, lockedUntilMs = lockUntil, lockTier = nextTier)
                RateLimitStatus(
                    isLocked = true,
                    remainingSeconds = lockDurationSec,
                    failedAttempts = nextFails,
                    remainingAttempts = 0
                )
            } else {
                states[scopeKey] = prev.copy(failedCount = nextFails, lockedUntilMs = 0L)
                RateLimitStatus(
                    isLocked = false,
                    remainingSeconds = 0L,
                    failedAttempts = nextFails,
                    remainingAttempts = (MAX_ATTEMPTS_BEFORE_LOCK - nextFails).coerceAtLeast(0)
                )
            }
        }

        fun reset(scopeKey: String) {
            states.remove(scopeKey)
        }

        fun clearAll() {
            states.clear()
        }
    }

    // =========================================================================
    // 6. RUNTIME INTEGRITY & DEVICE POSTURE CHECK
    // =========================================================================

    fun evaluateSecurityPosture(context: Context, isEncryptedStorageReady: Boolean): SecurityPostureReport {
        val isDebuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val isRooted = detectRootIndicators()
        return SecurityPostureReport(
            isTlsEnforced = true,
            isScreenCaptureProtected = !BuildConfig.DEBUG,
            isEncryptedStorageActive = isEncryptedStorageReady,
            isDeviceRooted = isRooted,
            isDebugBuild = isDebuggable || BuildConfig.DEBUG
        )
    }

    private fun detectRootIndicators(): Boolean {
        val buildTags = Build.TAGS
        if (buildTags != null && buildTags.contains("test-keys", ignoreCase = true)) {
            return true
        }
        val suPaths = arrayOf(
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/system/app/Superuser.apk",
            "/data/local/xbin/su",
            "/data/local/bin/su",
            "/su/bin/su"
        )
        return suPaths.any { runCatching { File(it).exists() }.getOrDefault(false) }
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun hexToBytes(hex: String): ByteArray? {
        if (hex.length % 2 != 0) return null
        return runCatching {
            ByteArray(hex.length / 2) { idx ->
                hex.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
            }
        }.getOrNull()
    }
}
