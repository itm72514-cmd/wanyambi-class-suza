package com.example.data.service

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.data.security.AppSecurityGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class GitHubReleaseInfo(
    val currentVersion: String,
    val latestVersion: String,
    val tagName: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val releasePageUrl: String,
    val apkDownloadUrl: String?,
    val apkFileName: String?,
    val apkSizeBytes: Long,
    val expectedSha256: String?,
    val publishedAt: String,
    val isUpdateAvailable: Boolean
)

sealed class AppUpdateState {
    data object Idle : AppUpdateState()
    data object Checking : AppUpdateState()
    data class UpToDate(val currentVersion: String, val checkedAt: String) : AppUpdateState()
    data class UpdateAvailable(val release: GitHubReleaseInfo) : AppUpdateState()
    data class Downloading(val progress: Float, val fileName: String) : AppUpdateState()
    data class DownloadReady(
        val fileName: String,
        val savedLocationMessage: String,
        val sha256Hex: String,
        val sha256Verified: Boolean?,
        val localCacheFile: File?,
        val releasePageUrl: String,
        val publicDownloadUri: String? = null
    ) : AppUpdateState()
    data class Error(val message: String) : AppUpdateState()
}

/**
 * Direct GitHub Releases Update Manager:
 * - Queries `https://api.github.com/repos/<owner>/<repo>/releases/latest` over strict HTTPS
 * - Enforces GitHub domain allowlist on API & CDN redirects (prevents SSRF / spoofed mirrors)
 * - Performs semantic version comparison against `BuildConfig.VERSION_NAME`
 * - Verifies SHA-256 digest of downloaded APKs when published in release notes or `.sha256` assets
 * - Uses zero-permission MediaStore Downloads + Browser / FileProvider handoff (Google Play policy compliant)
 */
object GitHubAppUpdateManager {

    private const val MAX_APK_SIZE_BYTES = 250L * 1024L * 1024L // 250 MB safety cap
    private const val UPDATES_CACHE_DIR = "updates"

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    /**
     * Compares two semantic version strings (e.g. "1.0" vs "v1.2.0").
     * Returns < 0 if [current] is older than [remote], 0 if equal, > 0 if newer.
     */
    fun compareVersions(current: String, remote: String): Int {
        val currentParts = parseVersionSegments(current)
        val remoteParts = parseVersionSegments(remote)
        val maxLen = maxOf(currentParts.size, remoteParts.size)
        for (i in 0 until maxLen) {
            val c = currentParts.getOrElse(i) { 0 }
            val r = remoteParts.getOrElse(i) { 0 }
            if (c != r) return c.compareTo(r)
        }
        return 0
    }

    private fun parseVersionSegments(raw: String): List<Int> {
        val clean = raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
        return clean.split('.')
            .mapNotNull { seg -> seg.filter { it.isDigit() }.toIntOrNull() }
            .ifEmpty { listOf(0) }
    }

    fun parseReleaseJson(
        jsonBody: String,
        currentVersion: String = BuildConfig.VERSION_NAME
    ): Result<GitHubReleaseInfo> = runCatching {
        @Suppress("UNCHECKED_CAST")
        val root = (SimpleJsonParser(jsonBody).parseValue() as? Map<String, Any?>)
            ?: throw IllegalStateException("Muundo wa JSON ya GitHub si sahihi.")

        val tagName = (root["tag_name"] as? String).orEmpty().trim()
        if (tagName.isBlank()) {
            throw IllegalStateException("Hakuna toleo rasmi (Release) lililopatikana kwenye GitHub.")
        }

        val latestVersion = tagName.removePrefix("v").removePrefix("V").trim()
        val releaseTitle = (root["name"] as? String).orEmpty().trim().ifBlank { tagName }
        val releaseNotes = (root["body"] as? String).orEmpty().trim()
        val rawHtmlUrl = (root["html_url"] as? String).orEmpty().trim()
        val releasePageUrl = AppSecurityGuard.validateGitHubUrl(rawHtmlUrl).getOrThrow()
        val publishedAt = (root["published_at"] as? String).orEmpty().take(10)

        var apkUrl: String? = null
        var apkName: String? = null
        var apkSize = 0L
        var shaAssetUrl: String? = null

        val assets = root["assets"] as? List<*>
        if (assets != null) {
            for (rawAsset in assets) {
                @Suppress("UNCHECKED_CAST")
                val asset = rawAsset as? Map<String, Any?> ?: continue
                val name = (asset["name"] as? String).orEmpty().trim()
                val downloadUrl = (asset["browser_download_url"] as? String).orEmpty().trim()
                val size = (asset["size"] as? Number)?.toLong() ?: 0L
                if (name.endsWith(".apk", ignoreCase = true) && downloadUrl.isNotBlank()) {
                    val validUrl = AppSecurityGuard.validateGitHubUrl(downloadUrl).getOrNull() ?: continue
                    // Prefer signed release APK over debug APK when both exist
                    val isReleaseApk = name.contains("release", ignoreCase = true)
                    if (apkUrl == null || isReleaseApk) {
                        apkUrl = validUrl
                        apkName = AppSecurityGuard.sanitizeIdentifier(name)
                        apkSize = size
                    }
                } else if (name.endsWith(".sha256", ignoreCase = true) && downloadUrl.isNotBlank()) {
                    shaAssetUrl = AppSecurityGuard.validateGitHubUrl(downloadUrl).getOrNull()
                }
            }
        }

        val shaFromBody = AppSecurityGuard.extractSha256FromText(releaseNotes)
            ?: shaAssetUrl?.let { fetchSha256AssetSync(it) }

        val isUpdateAvailable = compareVersions(currentVersion, latestVersion) < 0

        GitHubReleaseInfo(
            currentVersion = currentVersion,
            latestVersion = latestVersion,
            tagName = tagName,
            releaseTitle = releaseTitle,
            releaseNotes = releaseNotes,
            releasePageUrl = releasePageUrl,
            apkDownloadUrl = apkUrl,
            apkFileName = apkName,
            apkSizeBytes = apkSize,
            expectedSha256 = shaFromBody,
            publishedAt = publishedAt,
            isUpdateAvailable = isUpdateAvailable
        )
    }

    private class SimpleJsonParser(private val src: String) {
        private var pos = 0

        fun parseValue(): Any? {
            skipWhitespace()
            if (pos >= src.length) throw IllegalStateException("Unexpected end of JSON")
            return when (val ch = src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> parseLiteral("true", true)
                'f' -> parseLiteral("false", false)
                'n' -> parseLiteral("null", null)
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalStateException("Unexpected JSON char '$ch' at $pos")
            }
        }

        private fun parseObject(): Map<String, Any?> {
            pos++ // '{'
            val map = linkedMapOf<String, Any?>()
            skipWhitespace()
            if (pos < src.length && src[pos] == '}') {
                pos++
                return map
            }
            while (pos < src.length) {
                skipWhitespace()
                val key = parseString()
                skipWhitespace()
                if (pos >= src.length || src[pos] != ':') {
                    throw IllegalStateException("Expected ':' in JSON object")
                }
                pos++
                val value = parseValue()
                map[key] = value
                skipWhitespace()
                if (pos < src.length && src[pos] == ',') {
                    pos++
                } else if (pos < src.length && src[pos] == '}') {
                    pos++
                    return map
                } else {
                    throw IllegalStateException("Unterminated JSON object")
                }
            }
            throw IllegalStateException("Unterminated JSON object")
        }

        private fun parseArray(): List<Any?> {
            pos++ // '['
            val list = mutableListOf<Any?>()
            skipWhitespace()
            if (pos < src.length && src[pos] == ']') {
                pos++
                return list
            }
            while (pos < src.length) {
                list.add(parseValue())
                skipWhitespace()
                if (pos < src.length && src[pos] == ',') {
                    pos++
                } else if (pos < src.length && src[pos] == ']') {
                    pos++
                    return list
                } else {
                    throw IllegalStateException("Unterminated JSON array")
                }
            }
            throw IllegalStateException("Unterminated JSON array")
        }

        private fun parseString(): String {
            if (src[pos] != '"') throw IllegalStateException("Expected string")
            pos++
            val sb = StringBuilder()
            while (pos < src.length) {
                val c = src[pos++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= src.length) throw IllegalStateException("Invalid escape")
                        when (val esc = src[pos++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                val hex = src.substring(pos, (pos + 4).coerceAtMost(src.length))
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(c)
                }
            }
            throw IllegalStateException("Unterminated JSON string")
        }

        private fun parseNumber(): Number {
            val start = pos
            if (src[pos] == '-') pos++
            while (pos < src.length && (src[pos].isDigit() || src[pos] in ".eE+-")) {
                pos++
            }
            val token = src.substring(start, pos)
            return if (token.contains('.') || token.contains('e', true)) {
                token.toDouble()
            } else {
                token.toLong()
            }
        }

        private fun parseLiteral(literal: String, value: Any?): Any? {
            if (!src.startsWith(literal, pos)) {
                throw IllegalStateException("Expected '$literal'")
            }
            pos += literal.length
            return value
        }

        private fun skipWhitespace() {
            while (pos < src.length && src[pos].isWhitespace()) {
                pos++
            }
        }
    }

    suspend fun checkForLatestRelease(
        rawRepo: String,
        currentVersion: String = BuildConfig.VERSION_NAME
    ): Result<GitHubReleaseInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val repo = AppSecurityGuard.normalizeGitHubRepo(rawRepo).getOrThrow()
            val apiUrl = "https://api.github.com/repos/$repo/releases/latest"
            AppSecurityGuard.validateGitHubUrl(apiUrl).getOrThrow()

            val request = Request.Builder()
                .url(apiUrl)
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "WanyambiClass-Android/${currentVersion}")
                .build()

            executeValidatedGitHubRequest(request).use { response ->
                when (response.code) {
                    200 -> {
                        val body = response.body?.string()
                            ?: throw IllegalStateException("Majibu ya GitHub hayana data.")
                        parseReleaseJson(body, currentVersion).getOrThrow()
                    }
                    404 -> {
                        // Fallback: check releases list in case pre-release or tag-based build exists
                        val listUrl = "https://api.github.com/repos/$repo/releases?per_page=1"
                        val listReq = Request.Builder()
                            .url(listUrl)
                            .header("Accept", "application/vnd.github+json")
                            .header("X-GitHub-Api-Version", "2022-11-28")
                            .header("User-Agent", "WanyambiClass-Android/${currentVersion}")
                            .build()
                        val fallbackRelease = executeValidatedGitHubRequest(listReq).use { listRes ->
                            if (listRes.code == 200) {
                                val arrText = listRes.body?.string().orEmpty()
                                @Suppress("UNCHECKED_CAST")
                                val arr = SimpleJsonParser(arrText).parseValue() as? List<*>
                                val firstObj = arr?.firstOrNull() as? Map<String, Any?>
                                val firstTag = (firstObj?.get("tag_name") as? String).orEmpty()
                                if (firstTag.isNotBlank()) {
                                    // Re-wrap single object slice
                                    val objStart = arrText.indexOf('{')
                                    val objEnd = arrText.lastIndexOf('}')
                                    if (objStart >= 0 && objEnd > objStart) {
                                        parseReleaseJson(arrText.substring(objStart, objEnd + 1), currentVersion).getOrNull()
                                    } else null
                                } else null
                            } else null
                        }
                        fallbackRelease ?: throw IllegalStateException(
                            "Repository '$repo' bado haina Release iliyochapishwa. Push tag (k.m. v1.1) au bump versionName kwenye main ili GitHub Actions itengeneze Release."
                        )
                    }
                    403 -> throw IllegalStateException(
                        "Kikomo cha maombi cha GitHub API kimefikiwa kwa muda. Jaribu tena baada ya dakika chache."
                    )
                    else -> throw IllegalStateException("GitHub imerudisha hitilafu (HTTP ${response.code}).")
                }
            }
        }
    }

    suspend fun downloadAndVerifyReleaseApk(
        context: Context,
        release: GitHubReleaseInfo,
        onProgress: (Float) -> Unit
    ): Result<AppUpdateState.DownloadReady> = withContext(Dispatchers.IO) {
        runCatching {
            val rawUrl = release.apkDownloadUrl
                ?: throw IllegalStateException("Release hii haina faili la APK la kupakua moja kwa moja.")
            val validatedUrl = AppSecurityGuard.validateGitHubUrl(rawUrl).getOrThrow()
            val rawFileName = release.apkFileName?.takeIf { it.endsWith(".apk", ignoreCase = true) }
                ?: "WanyambiClass-${release.tagName}.apk"
            val updatesDir = File(context.cacheDir, UPDATES_CACHE_DIR).apply { if (!exists()) mkdirs() }
            val localTempApk = AppSecurityGuard.resolveConfinedFile(updatesDir, rawFileName)

            val request = Request.Builder()
                .url(validatedUrl)
                .header("User-Agent", "WanyambiClass-Android/${BuildConfig.VERSION_NAME}")
                .build()

            executeValidatedGitHubRequest(request).use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("Upakuaji kutoka GitHub umeshindikana (HTTP ${response.code}).")
                }
                val body = response.body ?: throw IllegalStateException("Faili la APK halina data.")
                val total = body.contentLength()
                if (total > MAX_APK_SIZE_BYTES) {
                    throw IllegalStateException("Faili la update limezidi ukubwa unaoruhusiwa.")
                }

                FileOutputStream(localTempApk).use { fos ->
                    body.byteStream().use { input ->
                        val buffer = ByteArray(32 * 1024)
                        var downloaded = 0L
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            downloaded += read
                            if (downloaded > MAX_APK_SIZE_BYTES) {
                                throw IllegalStateException("Faili la update limezidi ukubwa unaoruhusiwa.")
                            }
                            fos.write(buffer, 0, read)
                            if (total > 0) {
                                onProgress((downloaded.toFloat() / total.toFloat()).coerceIn(0f, 0.99f))
                            }
                        }
                    }
                }
            }

            if (!localTempApk.exists() || localTempApk.length() == 0L) {
                throw IllegalStateException("Faili la APK lililopakuliwa ni tupu.")
            }

            val actualSha256 = AppSecurityGuard.computeSha256Hex(localTempApk)
            val shaVerified: Boolean? = if (!release.expectedSha256.isNullOrBlank()) {
                val ok = AppSecurityGuard.verifyFileSha256(localTempApk, release.expectedSha256)
                if (!ok) {
                    runCatching { localTempApk.delete() }
                    throw SecurityException(
                        "Ukaguzi wa usalama (SHA-256) umeshindwa! Faili limebadilishwa njiani, hivyo limefutwa kwa usalama wako."
                    )
                }
                true
            } else {
                null
            }

            val (savedMessage, publicUri) = exportApkToPublicDownloads(context, localTempApk, localTempApk.name)
            onProgress(1f)

            AppUpdateState.DownloadReady(
                fileName = localTempApk.name,
                savedLocationMessage = savedMessage,
                sha256Hex = actualSha256,
                sha256Verified = shaVerified,
                localCacheFile = localTempApk,
                releasePageUrl = release.releasePageUrl,
                publicDownloadUri = publicUri
            )
        }
    }

    fun openDownloadedApkForUserReview(
        context: Context,
        apkFile: File?,
        publicDownloadUri: String? = null
    ): Boolean {
        val canLaunchDirectApkInstaller =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.O || hasRequestInstallPackagesPermission(context)

        if (canLaunchDirectApkInstaller) {
            val updatesDir = File(context.cacheDir, UPDATES_CACHE_DIR)
            if (apkFile != null && AppSecurityGuard.isFileConfinedToAny(apkFile, listOf(updatesDir)) && apkFile.exists()) {
                val fileProviderLaunched = runCatching {
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, "application/vnd.android.package-archive")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    if (intent.resolveActivity(context.packageManager) != null) {
                        context.startActivity(intent)
                        true
                    } else {
                        false
                    }
                }.getOrDefault(false)
                if (fileProviderLaunched) return true
            }

            if (!publicDownloadUri.isNullOrBlank()) {
                val mediaUriLaunched = runCatching {
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(Uri.parse(publicDownloadUri), "application/vnd.android.package-archive")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    if (intent.resolveActivity(context.packageManager) != null) {
                        context.startActivity(intent)
                        true
                    } else {
                        false
                    }
                }.getOrDefault(false)
                if (mediaUriLaunched) return true
            }
        }

        val downloadsOpened = runCatching {
            val downloadsIntent = Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(downloadsIntent)
            true
        }.getOrDefault(false)
        if (downloadsOpened) return true

        return runCatching {
            val folderIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    "vnd.android.document/directory"
                )
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(folderIntent)
            true
        }.getOrDefault(false)
    }

    private fun hasRequestInstallPackagesPermission(context: Context): Boolean {
        val pkgInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    android.content.pm.PackageManager.PackageInfoFlags.of(
                        android.content.pm.PackageManager.GET_PERMISSIONS.toLong()
                    )
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(
                    context.packageName,
                    android.content.pm.PackageManager.GET_PERMISSIONS
                )
            }
        }.getOrNull() ?: return false
        return pkgInfo.requestedPermissions?.contains(android.Manifest.permission.REQUEST_INSTALL_PACKAGES) == true
    }

    fun openGitHubReleaseInBrowser(context: Context, url: String): Boolean {
        return try {
            val validated = AppSecurityGuard.validateGitHubUrl(url).getOrThrow()
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(validated)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun currentTimestampLabel(): String =
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

    private fun executeValidatedGitHubRequest(initialRequest: Request) = run {
        var currentRequest = initialRequest
        var hops = 0
        var response = httpClient.newCall(currentRequest).execute()
        while (response.isRedirect && hops < 5) {
            val location = response.header("Location").orEmpty()
            response.close()
            if (location.isBlank()) {
                throw SecurityException("Mwelekeo wa seva ya update hauna anwani.")
            }
            val resolved = currentRequest.url.resolve(location)?.toString().orEmpty()
            val validatedRedirect = AppSecurityGuard.validateGitHubUrl(resolved).getOrThrow()
            currentRequest = Request.Builder()
                .url(validatedRedirect)
                .header("User-Agent", "WanyambiClass-Android/${BuildConfig.VERSION_NAME}")
                .build()
            response = httpClient.newCall(currentRequest).execute()
            hops++
        }
        if (response.isRedirect) {
            response.close()
            throw SecurityException("Maelekezo mengi mno kutoka seva ya GitHub.")
        }
        response
    }

    private fun fetchSha256AssetSync(shaUrl: String): String? {
        return runCatching {
            AppSecurityGuard.validateGitHubUrl(shaUrl).getOrThrow()
            val req = Request.Builder()
                .url(shaUrl)
                .header("User-Agent", "WanyambiClass-Android/${BuildConfig.VERSION_NAME}")
                .build()
            executeValidatedGitHubRequest(req).use { res ->
                if (!res.isSuccessful) return@use null
                val content = res.body?.string().orEmpty()
                AppSecurityGuard.extractSha256FromText(content)
            }
        }.getOrNull()
    }

    private fun exportApkToPublicDownloads(context: Context, sourceApk: File, fileName: String): Pair<String, String?> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/WanyambiClass")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return Pair("Faili limepakuliwa kwenye kumbukumbu ya app.", null)

            return try {
                resolver.openOutputStream(itemUri)?.use { output ->
                    sourceApk.inputStream().use { input ->
                        input.copyTo(output, bufferSize = 32 * 1024)
                    }
                }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(itemUri, values, null, null)
                Pair("Imehifadhiwa kwenye: Downloads/WanyambiClass/$fileName", itemUri.toString())
            } catch (_: Exception) {
                runCatching { resolver.delete(itemUri, null, null) }
                Pair("Faili limepakuliwa kwenye kumbukumbu ya app.", null)
            }
        }
        return Pair("Faili liko tayari kwa kusakinishwa ($fileName).", null)
    }
}
