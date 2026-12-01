package com.example.data.repository

import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Base64
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.local.EncryptedFileStorage
import com.example.data.model.MaterialItem
import com.example.data.model.MaterialType
import com.example.data.security.AppSecurityGuard
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class PickedFileInfo(
    val uri: Uri,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val sizeMb: Double,
    val detectedType: MaterialType
)

data class UploadedStorageResult(
    val downloadUrl: String,
    val storagePath: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val sizeMb: Double
)

/**
 * MediaStorageManager
 * Handles zero-permission Android system document/media URI inspection,
 * streaming upload to Firebase Storage with progress, real HTTP/Storage downloads
 * with AES-GCM encryption (for documents/photos <= 20 MB) or private disk streaming
 * (for large video/audio files), and safe FileProvider viewing.
 */
object MediaStorageManager {

    const val FIRESTORE_CLOUD_PREFIX = "firestore://cloud_files/"
    const val COLLECTION_CLOUD_FILES = "cloud_files"
    const val SUBCOLLECTION_CHUNKS = "chunks"
    const val MAX_FIRESTORE_CLOUD_BYTES = 12L * 1024L * 1024L // 12 MB free tier ceiling per file
    private const val FIRESTORE_CHUNK_RAW_BYTES = 450 * 1024 // ~600 KB base64 per Firestore doc (< 1 MiB limit)

    private const val MAX_IN_MEMORY_ENCRYPT_BYTES = 20L * 1024L * 1024L // 20 MB
    private const val SECURE_STREAM_DIR = "secure_materials"
    private const val OPEN_CACHE_DIR = "open_materials"
    private const val CLOUD_CACHE_DIR = "cloud_cache"

    @Volatile
    var storageBucketUnavailable: Boolean = false

    @Volatile
    private var storageBucketCacheChecked: Boolean = false

    private const val PREF_MEDIA_STORAGE = "wanyambi_media_prefs"
    private const val KEY_STORAGE_UNAVAILABLE_UNTIL = "storage_bucket_unavailable_until_ms"
    private const val STORAGE_UNAVAILABLE_TTL_MS = 12L * 60L * 60L * 1000L

    private fun isStorageBucketCachedUnavailable(context: Context): Boolean {
        if (storageBucketUnavailable) return true
        if (!storageBucketCacheChecked) {
            storageBucketCacheChecked = true
            val until = runCatching {
                context.applicationContext
                    .getSharedPreferences(PREF_MEDIA_STORAGE, Context.MODE_PRIVATE)
                    .getLong(KEY_STORAGE_UNAVAILABLE_UNTIL, 0L)
            }.getOrDefault(0L)
            if (until > System.currentTimeMillis()) {
                storageBucketUnavailable = true
            }
        }
        return storageBucketUnavailable
    }

    private fun markStorageBucketUnavailable(context: Context) {
        storageBucketUnavailable = true
        storageBucketCacheChecked = true
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREF_MEDIA_STORAGE, Context.MODE_PRIVATE)
                .edit()
                .putLong(KEY_STORAGE_UNAVAILABLE_UNTIL, System.currentTimeMillis() + STORAGE_UNAVAILABLE_TTL_MS)
                .apply()
        }
    }

    @Volatile
    private var configuredDatabaseId: String? = null

    fun configureDatabase(context: Context) {
        if (configuredDatabaseId.isNullOrBlank()) {
            val dbId = runCatching {
                context.applicationContext.getString(R.string.firestore_database_id)
            }.getOrNull()
            if (!dbId.isNullOrBlank()) {
                configuredDatabaseId = dbId
            }
        }
    }

    private fun getFirestore(context: Context? = null): FirebaseFirestore {
        context?.let { configureDatabase(it) }
        val dbId = configuredDatabaseId
            ?: context?.applicationContext?.let { ctx ->
                runCatching { ctx.getString(R.string.firestore_database_id) }.getOrNull()
            }
        return if (!dbId.isNullOrBlank()) {
            FirebaseFirestore.getInstance(dbId)
        } else {
            throw IllegalStateException("Firestore database ID haijawekwa. Tafadhali jaribu tena.")
        }
    }

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    private fun executeValidatedHttpRequest(initialUrl: String): okhttp3.Response {
        var currentUrl = AppSecurityGuard.validateHttpsUrl(initialUrl).getOrThrow()
        var hops = 0
        while (true) {
            val request = Request.Builder().url(currentUrl).build()
            val response = httpClient.newCall(request).execute()
            if (!response.isRedirect) {
                return response
            }
            val location = response.header("Location").orEmpty()
            response.close()
            if (hops >= 5 || location.isBlank()) {
                throw SecurityException("Mwelekeo wa kiungo (Redirect) umezuiwa kwa usalama.")
            }
            val resolved = request.url.resolve(location)?.toString().orEmpty()
            currentUrl = AppSecurityGuard.validateHttpsUrl(resolved).getOrThrow()
            hops++
        }
    }

    fun inspectUri(context: Context, uri: Uri, fallbackType: MaterialType? = null): PickedFileInfo {
        val resolver: ContentResolver = context.contentResolver
        var displayName = ""
        var sizeBytes = 0L

        if (uri.scheme == ContentResolver.SCHEME_FILE && !uri.path.isNullOrBlank()) {
            val localFile = File(uri.path!!)
            if (localFile.exists()) {
                displayName = localFile.name
                sizeBytes = localFile.length()
            }
        } else {
            runCatching {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                    ?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (nameIdx >= 0) {
                                displayName = cursor.getString(nameIdx).orEmpty()
                            }
                            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                            if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                                sizeBytes = cursor.getLong(sizeIdx)
                            }
                        }
                    }
            }
        }

        if (sizeBytes <= 0L) {
            runCatching {
                resolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                    if (afd.length > 0) sizeBytes = afd.length
                }
            }
        }

        val mimeFromResolver = if (uri.scheme == ContentResolver.SCHEME_FILE) "" else resolver.getType(uri).orEmpty()
        val extFromName = displayName.substringAfterLast('.', "").lowercase()
        val mimeFromExt = if (extFromName.isNotBlank()) {
            KNOWN_MIME_BY_EXT[extFromName]
                ?: runCatching { MimeTypeMap.getSingleton().getMimeTypeFromExtension(extFromName) }.getOrNull().orEmpty()
        } else ""
        val effectiveMime = mimeFromResolver.ifBlank { mimeFromExt }.ifBlank { "application/octet-stream" }

        val cleanName = displayName.ifBlank {
            val ext = runCatching { MimeTypeMap.getSingleton().getExtensionFromMimeType(effectiveMime) }.getOrNull() ?: "bin"
            "wanyambi_file_${System.currentTimeMillis()}.$ext"
        }

        val detected = detectMaterialType(effectiveMime, cleanName, fallbackType)
        val sizeMb = ((sizeBytes.coerceAtLeast(0L).toDouble() / (1024.0 * 1024.0)) * 100.0).toLong() / 100.0

        return PickedFileInfo(
            uri = uri,
            fileName = cleanName,
            mimeType = effectiveMime,
            sizeBytes = sizeBytes,
            sizeMb = if (sizeMb <= 0.0 && sizeBytes > 0L) 0.01 else sizeMb,
            detectedType = detected
        )
    }

    private val KNOWN_MIME_BY_EXT = mapOf(
        "mp4" to "video/mp4",
        "m4v" to "video/mp4",
        "mkv" to "video/x-matroska",
        "webm" to "video/webm",
        "3gp" to "video/3gpp",
        "mov" to "video/quicktime",
        "avi" to "video/x-msvideo",
        "mp3" to "audio/mpeg",
        "m4a" to "audio/mp4",
        "aac" to "audio/aac",
        "wav" to "audio/wav",
        "ogg" to "audio/ogg",
        "opus" to "audio/opus",
        "flac" to "audio/flac",
        "amr" to "audio/amr",
        "jpg" to "image/jpeg",
        "jpeg" to "image/jpeg",
        "png" to "image/png",
        "webp" to "image/webp",
        "gif" to "image/gif",
        "bmp" to "image/bmp",
        "heic" to "image/heic",
        "pdf" to "application/pdf",
        "txt" to "text/plain",
        "md" to "text/markdown",
        "csv" to "text/csv",
        "doc" to "application/msword",
        "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "ppt" to "application/vnd.ms-powerpoint",
        "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "xls" to "application/vnd.ms-excel",
        "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    )

    fun detectMaterialType(mimeType: String, fileName: String, fallback: MaterialType? = null): MaterialType {
        val m = mimeType.lowercase()
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when {
            m.startsWith("video/") || ext in setOf("mp4", "mkv", "webm", "3gp", "mov", "avi", "m4v") -> MaterialType.VIDEO
            m.startsWith("audio/") || ext in setOf("mp3", "m4a", "aac", "wav", "ogg", "opus", "flac", "amr") -> MaterialType.AUDIO
            m.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic") -> MaterialType.PHOTO
            m == "text/plain" || m == "text/markdown" || ext in setOf("txt", "md") -> MaterialType.NOTES
            m.contains("pdf") || m.contains("word") || m.contains("presentation") || m.contains("powerpoint") ||
                m.contains("spreadsheet") || m.contains("excel") ||
                ext in setOf("pdf", "doc", "docx", "ppt", "pptx", "xls", "xlsx", "csv") -> MaterialType.DOCUMENT
            else -> fallback ?: MaterialType.DOCUMENT
        }
    }

    fun inferMimeType(urlOrFileName: String, type: MaterialType): String {
        val clean = urlOrFileName.substringBefore('?').substringAfterLast('.', "").lowercase()
        val fromExt = if (clean.isNotBlank()) {
            KNOWN_MIME_BY_EXT[clean]
                ?: runCatching { MimeTypeMap.getSingleton().getMimeTypeFromExtension(clean) }.getOrNull()
        } else null
        if (!fromExt.isNullOrBlank()) return fromExt
        return when (type) {
            MaterialType.VIDEO -> "video/mp4"
            MaterialType.AUDIO -> "audio/mpeg"
            MaterialType.PHOTO -> "image/jpeg"
            MaterialType.NOTES -> "application/pdf"
            MaterialType.DOCUMENT -> "application/pdf"
        }
    }

    fun sanitizeStorageFileName(rawName: String): String {
        val trimmed = rawName.trim().ifBlank { "file_${System.currentTimeMillis()}" }
        return trimmed.replace(Regex("[^A-Za-z0-9._-]"), "_")
    }

    /**
     * Primary smart uploader:
     * 1. Compresses images client-side (avoids huge 6MB phone photos & saves bandwidth).
     * 2. Uses Firebase Storage if enabled; if Firebase Storage requires Blaze / isn't activated (404 / unprovisioned),
     *    automatically saves to Free Cloud Firestore (`cloud_files` + `chunks`) with ZERO billing card required!
     */
    suspend fun uploadFileWithFreeCloudFallback(
        context: Context,
        storageFolderPath: String,
        uri: Uri,
        fallbackType: MaterialType? = null,
        isAvatar: Boolean = false,
        exactStoragePath: String? = null,
        onProgress: (Float) -> Unit = {}
    ): Result<UploadedStorageResult> = withContext(Dispatchers.IO) {
        runCatching {
            configureDatabase(context)
            val info = inspectUri(context, uri, fallbackType)
            val isImage = isAvatar || info.detectedType == MaterialType.PHOTO || info.mimeType.startsWith("image/", true)

            if (storageBucketUnavailable && !isImage && info.sizeBytes > MAX_FIRESTORE_CLOUD_BYTES) {
                val actualMb = ((info.sizeBytes.toDouble() / (1024.0 * 1024.0)) * 100.0).toLong() / 100.0
                throw IllegalStateException(
                    "Faili ina ukubwa wa $actualMb MB (imezidi kikomo cha bure cha 12 MB bila Blaze Storage). " +
                        "Punguza ukubwa wa faili AU ipakie kwenye Google Drive / YouTube kisha ubandike kiungo (URL) hapa."
                )
            }

            val preparedBytes: ByteArray?
            val effectiveFileName: String
            val effectiveMime: String

            if (isImage) {
                val maxDim = if (isAvatar) 420 else 1280
                val maxTarget = if (isAvatar) 140 * 1024 else 420 * 1024
                val compressed = compressImageBytesForFreeCloud(context, uri, maxDim, maxTarget)
                if (compressed != null) {
                    preparedBytes = compressed
                    val base = info.fileName.substringBeforeLast('.', info.fileName)
                    effectiveFileName = "${sanitizeStorageFileName(base)}.jpg"
                    effectiveMime = "image/jpeg"
                } else {
                    preparedBytes = readUriBytesLimited(context, uri, MAX_FIRESTORE_CLOUD_BYTES)
                    effectiveFileName = info.fileName
                    effectiveMime = info.mimeType
                }
            } else {
                preparedBytes = null
                effectiveFileName = info.fileName
                effectiveMime = info.mimeType
            }

            if (!isStorageBucketCachedUnavailable(context)) {
                val hasBucket = !runCatching {
                    FirebaseApp.getInstance().options.storageBucket
                }.getOrNull().isNullOrBlank()

                if (!hasBucket) {
                    markStorageBucketUnavailable(context)
                } else {
                    val storageAttempt = uploadBytesOrUriToFirebaseStorage(
                        context = context,
                        storageFolderPath = storageFolderPath,
                        exactStoragePath = exactStoragePath,
                        uri = uri,
                        precompressedBytes = preparedBytes,
                        fileName = effectiveFileName,
                        mimeType = effectiveMime,
                        sizeBytesHint = info.sizeBytes,
                        onProgress = onProgress
                    )
                    if (storageAttempt.isSuccess) {
                        return@runCatching storageAttempt.getOrThrow()
                    }
                    markStorageBucketUnavailable(context)
                }
            }

            if (!isImage && info.sizeBytes > MAX_FIRESTORE_CLOUD_BYTES) {
                val actualMb = ((info.sizeBytes.toDouble() / (1024.0 * 1024.0)) * 100.0).toLong() / 100.0
                throw IllegalStateException(
                    "Faili ina ukubwa wa $actualMb MB (imezidi kikomo cha bure cha 12 MB bila Blaze Storage). " +
                        "Punguza ukubwa wa faili AU ipakie kwenye Google Drive / YouTube (bure) kisha ubandike kiungo (URL) hapa."
                )
            }

            // Free Spark-Plan Cloud Firestore Storage Fallback (zero card / zero Blaze needed)
            val rawBytes = preparedBytes ?: readUriBytesLimited(context, uri, MAX_FIRESTORE_CLOUD_BYTES)
                ?: run {
                    val actualMb = ((info.sizeBytes.toDouble() / (1024.0 * 1024.0)) * 100.0).toLong() / 100.0
                    throw IllegalStateException(
                        "Faili ina ukubwa wa $actualMb MB (imezidi kikomo cha bure cha 12 MB bila Blaze Storage). " +
                            "Punguza ukubwa wa faili AU ipakie kwenye Google Drive / YouTube (bure) kisha ubandike kiungo (URL) hapa."
                    )
                }

            uploadBytesToFirestoreCloud(
                context = context,
                bytes = rawBytes,
                fileName = effectiveFileName,
                mimeType = effectiveMime,
                folderTag = storageFolderPath,
                onProgress = onProgress
            )
        }
    }

    private suspend fun uploadBytesOrUriToFirebaseStorage(
        context: Context,
        storageFolderPath: String,
        exactStoragePath: String?,
        uri: Uri,
        precompressedBytes: ByteArray?,
        fileName: String,
        mimeType: String,
        sizeBytesHint: Long,
        onProgress: (Float) -> Unit
    ): Result<UploadedStorageResult> = runCatching {
        val safeName = "${System.currentTimeMillis()}_${sanitizeStorageFileName(fileName)}"
        val fullStoragePath = exactStoragePath ?: "${storageFolderPath.trimEnd('/')}/$safeName"
        val storage = FirebaseStorage.getInstance().apply {
            maxUploadRetryTimeMillis = 2_500L
            maxDownloadRetryTimeMillis = 3_500L
            maxOperationRetryTimeMillis = 2_500L
        }
        val storageRef = storage.reference.child(fullStoragePath)

        val tempUploadFile = File(context.cacheDir, "upload_$safeName")
        try {
            if (precompressedBytes != null) {
                tempUploadFile.writeBytes(precompressedBytes)
            } else {
                val inputStream = if (uri.scheme == ContentResolver.SCHEME_FILE && !uri.path.isNullOrBlank()) {
                    File(uri.path!!).inputStream()
                } else {
                    context.contentResolver.openInputStream(uri)
                }
                inputStream?.use { input ->
                    FileOutputStream(tempUploadFile).use { output ->
                        input.copyTo(output, bufferSize = 32 * 1024)
                    }
                } ?: throw IllegalStateException("Imeshindikana kusoma faili uliyochagua kutoka kwenye simu.")
            }

            val actualBytes = tempUploadFile.length().coerceAtLeast(sizeBytesHint)
            if (actualBytes <= 0L) {
                throw IllegalStateException("Faili uliyochagua haina data (0 bytes).")
            }

            val metadata = com.google.firebase.storage.StorageMetadata.Builder()
                .setContentType(mimeType)
                .build()

            val downloadUri = suspendCancellableCoroutine<Uri> { cont ->
                val uploadTask = storageRef.putFile(Uri.fromFile(tempUploadFile), metadata)
                val hasMadeProgress = java.util.concurrent.atomic.AtomicBoolean(false)
                val watchdogJob = CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO + kotlinx.coroutines.CoroutineExceptionHandler { _, _ -> }).launch {
                    delay(3_000L)
                    if (!hasMadeProgress.get() && cont.isActive) {
                        uploadTask.cancel()
                        cont.resumeWithException(
                            IllegalStateException("Firebase Storage haijawashwa au haina jibu la haraka; inahamia Wingu la Bure.")
                        )
                    }
                }
                uploadTask.addOnProgressListener { snapshot ->
                    if (snapshot.bytesTransferred > 0L) {
                        hasMadeProgress.set(true)
                        watchdogJob.cancel()
                    }
                    val total = snapshot.totalByteCount
                    if (total > 0) {
                        onProgress((snapshot.bytesTransferred.toFloat() / total.toFloat()).coerceIn(0f, 0.99f))
                    }
                }
                uploadTask.addOnSuccessListener {
                    hasMadeProgress.set(true)
                    watchdogJob.cancel()
                    storageRef.downloadUrl
                        .addOnSuccessListener { url ->
                            onProgress(1f)
                            if (cont.isActive) cont.resume(url)
                        }
                        .addOnFailureListener { err ->
                            if (cont.isActive) cont.resumeWithException(err)
                        }
                }
                uploadTask.addOnFailureListener { err ->
                    watchdogJob.cancel()
                    if (cont.isActive) cont.resumeWithException(err)
                }
                cont.invokeOnCancellation {
                    watchdogJob.cancel()
                    uploadTask.cancel()
                }
            }

            val sizeMb = ((actualBytes.toDouble() / (1024.0 * 1024.0)) * 100.0).toLong() / 100.0
            UploadedStorageResult(
                downloadUrl = downloadUri.toString(),
                storagePath = fullStoragePath,
                fileName = fileName,
                mimeType = mimeType,
                sizeBytes = actualBytes,
                sizeMb = if (sizeMb <= 0.0) 0.01 else sizeMb
            )
        } finally {
            runCatching { tempUploadFile.delete() }
        }
    }

    private suspend fun uploadBytesToFirestoreCloud(
        context: Context,
        bytes: ByteArray,
        fileName: String,
        mimeType: String,
        folderTag: String,
        onProgress: (Float) -> Unit
    ): UploadedStorageResult {
        if (bytes.isEmpty()) {
            throw IllegalStateException("Faili uliyochagua haina data (0 bytes).")
        }
        val uid = FirebaseAuth.getInstance().currentUser?.uid
            ?: throw IllegalStateException("Tafadhali ingia kwenye akaunti yako kwanza.")

        val fs = getFirestore(context)
        val fileId = "cf_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val totalBytes = bytes.size
        val chunkCount = ((totalBytes + FIRESTORE_CHUNK_RAW_BYTES - 1) / FIRESTORE_CHUNK_RAW_BYTES).coerceAtLeast(1)

        val metaMap = mapOf(
            "file_name" to fileName,
            "mime_type" to mimeType,
            "size_bytes" to totalBytes.toLong(),
            "chunk_count" to chunkCount,
            "folder_tag" to folderTag,
            "uploader_id" to uid,
            "created_at" to System.currentTimeMillis()
        )
        fs.collection(COLLECTION_CLOUD_FILES).document(fileId).set(metaMap).awaitTask()

        for (index in 0 until chunkCount) {
            val start = index * FIRESTORE_CHUNK_RAW_BYTES
            val end = minOf(totalBytes, start + FIRESTORE_CHUNK_RAW_BYTES)
            val slice = bytes.copyOfRange(start, end)
            val b64 = Base64.encodeToString(slice, Base64.NO_WRAP)
            val chunkMap = mapOf(
                "index" to index,
                "data_b64" to b64
            )
            fs.collection(COLLECTION_CLOUD_FILES)
                .document(fileId)
                .collection(SUBCOLLECTION_CHUNKS)
                .document(index.toString().padStart(5, '0'))
                .set(chunkMap)
                .awaitTask()

            onProgress(((index + 1).toFloat() / chunkCount.toFloat()).coerceIn(0.05f, 0.99f))
        }
        onProgress(1f)

        val sizeMb = ((totalBytes.toDouble() / (1024.0 * 1024.0)) * 100.0).toLong() / 100.0
        return UploadedStorageResult(
            downloadUrl = "$FIRESTORE_CLOUD_PREFIX$fileId",
            storagePath = "firestore_cloud/$fileId",
            fileName = fileName,
            mimeType = mimeType,
            sizeBytes = totalBytes.toLong(),
            sizeMb = if (sizeMb <= 0.0) 0.01 else sizeMb
        )
    }

    private fun readUriBytesLimited(context: Context, uri: Uri, maxBytes: Long): ByteArray? {
        val input = if (uri.scheme == ContentResolver.SCHEME_FILE && !uri.path.isNullOrBlank()) {
            val localFile = File(uri.path!!)
            if (localFile.exists()) localFile.inputStream() else null
        } else {
            context.contentResolver.openInputStream(uri)
        } ?: throw IllegalStateException("Imeshindikana kusoma faili uliyochagua kutoka kwenye simu.")
        return input.use { stream ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(32 * 1024)
            var total = 0L
            var read: Int
            while (stream.read(buf).also { read = it } != -1) {
                total += read
                if (total > maxBytes) {
                    return null
                }
                out.write(buf, 0, read)
            }
            out.toByteArray()
        }
    }

    private fun compressImageBytesForFreeCloud(
        context: Context,
        uri: Uri,
        maxDimensionPx: Int,
        targetMaxBytes: Int
    ): ByteArray? {
        return runCatching {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, boundsOpts)
            }
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

            var sampleSize = 1
            while ((boundsOpts.outWidth / sampleSize) > maxDimensionPx * 2 ||
                (boundsOpts.outHeight / sampleSize) > maxDimensionPx * 2
            ) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return null

            val maxSide = maxOf(decoded.width, decoded.height)
            val scaled = if (maxSide > maxDimensionPx) {
                val ratio = maxDimensionPx.toFloat() / maxSide.toFloat()
                val w = (decoded.width * ratio).toInt().coerceAtLeast(1)
                val h = (decoded.height * ratio).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(decoded, w, h, true).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else {
                decoded
            }

            var quality = 85
            var resultBytes: ByteArray
            do {
                val baos = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                resultBytes = baos.toByteArray()
                quality -= 12
            } while (resultBytes.size > targetMaxBytes && quality >= 40)

            scaled.recycle()
            resultBytes
        }.getOrNull()
    }

    /**
     * Resolves a `firestore://cloud_files/{fileId}` URI (for avatars, chat images, chat videos/PDFs)
     * into a cached local File so Coil / ExoPlayer / FileProvider can render it immediately.
     */
    suspend fun resolveCloudUriToLocalFile(
        context: Context,
        cloudUrl: String,
        fileNameHint: String = "cloud_item"
    ): File? = withContext(Dispatchers.IO) {
        if (!cloudUrl.startsWith(FIRESTORE_CLOUD_PREFIX)) return@withContext null
        val rawFileId = cloudUrl.removePrefix(FIRESTORE_CLOUD_PREFIX).trim()
        if (rawFileId.isBlank()) return@withContext null
        val fileId = runCatching { AppSecurityGuard.sanitizeIdentifier(rawFileId) }.getOrNull() ?: return@withContext null

        val safeHint = sanitizeStorageFileName(fileNameHint)
        val cacheDir = File(context.cacheDir, CLOUD_CACHE_DIR).apply { if (!exists()) mkdirs() }
        val existing = cacheDir.listFiles()?.firstOrNull {
            it.name.startsWith("${fileId}_") &&
                it.length() > 0L &&
                AppSecurityGuard.isFileConfinedToAny(it, listOf(cacheDir))
        }
        if (existing != null) return@withContext existing

        configureDatabase(context)
        val outFile = runCatching {
            AppSecurityGuard.resolveConfinedFile(cacheDir, "${fileId}_$safeHint")
        }.getOrNull() ?: return@withContext null
        val ok = runCatching {
            downloadFirestoreCloudFileToFile(context, fileId, outFile) {}
            outFile.exists() && outFile.length() > 0L
        }.getOrDefault(false)
        if (ok) outFile else null
    }

    private suspend fun downloadFirestoreCloudFileToFile(
        context: Context?,
        fileId: String,
        destFile: File,
        onProgress: (Float) -> Unit
    ) {
        val fs = getFirestore(context)
        val metaSnap = fs.collection(COLLECTION_CLOUD_FILES).document(fileId).get().awaitTask()
        if (!metaSnap.exists()) {
            throw IllegalStateException("Faili haipatikani kwenye wingu (huenda imefutwa).")
        }
        val chunkCount = (metaSnap.getLong("chunk_count") ?: 1L).toInt().coerceAtLeast(1)
        val chunksSnap = fs.collection(COLLECTION_CLOUD_FILES)
            .document(fileId)
            .collection(SUBCOLLECTION_CHUNKS)
            .orderBy("index", Query.Direction.ASCENDING)
            .get()
            .awaitTask()

        if (chunksSnap.isEmpty) {
            throw IllegalStateException("Sehemu za faili hazijapatikana kwenye wingu.")
        }

        FileOutputStream(destFile).use { fos ->
            chunksSnap.documents.forEachIndexed { idx, doc ->
                val b64 = doc.getString("data_b64").orEmpty()
                if (b64.isNotEmpty()) {
                    val decoded = Base64.decode(b64, Base64.DEFAULT)
                    fos.write(decoded)
                }
                onProgress(((idx + 1).toFloat() / chunkCount.toFloat()).coerceIn(0.05f, 0.99f))
            }
        }
    }

    /**
     * Uploads a local Android content URI using the smart free-cloud fallback.
     */
    suspend fun uploadFileToFirebaseStorage(
        context: Context,
        storageFolderPath: String,
        uri: Uri,
        fallbackType: MaterialType? = null,
        onProgress: (Float) -> Unit = {}
    ): Result<UploadedStorageResult> = uploadFileWithFreeCloudFallback(
        context = context,
        storageFolderPath = storageFolderPath,
        uri = uri,
        fallbackType = fallbackType,
        isAvatar = false,
        onProgress = onProgress
    )

    suspend fun deleteFromFirebaseStorage(
        storagePath: String,
        urlOrPath: String = "",
        context: Context? = null
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cloudId = when {
                urlOrPath.startsWith(FIRESTORE_CLOUD_PREFIX) -> urlOrPath.removePrefix(FIRESTORE_CLOUD_PREFIX).trim()
                storagePath.startsWith("firestore_cloud/") -> storagePath.removePrefix("firestore_cloud/").trim()
                else -> ""
            }
            if (cloudId.isNotBlank()) {
                val fs = getFirestore(context)
                val chunks = fs.collection(COLLECTION_CLOUD_FILES).document(cloudId).collection(SUBCOLLECTION_CHUNKS).get().awaitTask()
                chunks.documents.forEach { it.reference.delete().awaitTask() }
                fs.collection(COLLECTION_CLOUD_FILES).document(cloudId).delete().awaitTask()
            } else if (storagePath.isNotBlank() && !storageBucketUnavailable) {
                val storage = FirebaseStorage.getInstance().apply {
                    maxOperationRetryTimeMillis = 5_000L
                }
                storage.reference.child(storagePath).delete().awaitTask()
            }
            Unit
        }
    }

    /**
     * Converts standard Google Drive or Dropbox share URLs into direct download links when possible.
     */
    fun normalizeExternalMediaUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        // Google Drive: https://drive.google.com/file/d/<ID>/view?...
        val driveFileRegex = Regex("https?://drive\\.google\\.com/file/d/([a-zA-Z0-9_-]+)")
        driveFileRegex.find(trimmed)?.groupValues?.getOrNull(1)?.let { fileId ->
            return "https://drive.google.com/uc?export=download&id=$fileId"
        }
        // Google Drive open?id=<ID>
        val driveOpenRegex = Regex("https?://drive\\.google\\.com/open\\?id=([a-zA-Z0-9_-]+)")
        driveOpenRegex.find(trimmed)?.groupValues?.getOrNull(1)?.let { fileId ->
            return "https://drive.google.com/uc?export=download&id=$fileId"
        }
        // Dropbox dl=0 -> dl=1
        if (trimmed.contains("dropbox.com") && trimmed.contains("dl=0")) {
            return trimmed.replace("dl=0", "dl=1")
        }
        return trimmed
    }

    /**
     * Downloads material bytes from Free Firestore Cloud, HTTP(S) URL (including Google Drive/Dropbox), Firebase Storage, or local URI.
     */
    suspend fun downloadMaterialToLocal(
        context: Context,
        material: MaterialItem,
        encryptedStorage: EncryptedFileStorage,
        onProgress: (Float) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            configureDatabase(context)
            val safeMatId = AppSecurityGuard.sanitizeIdentifier(material.id)
            val cleanName = resolvePreferredFileName(material)
            val tempFile = AppSecurityGuard.resolveConfinedFile(getOpenCacheDir(context), "${safeMatId}_$cleanName")

            when {
                material.urlOrPath.startsWith(FIRESTORE_CLOUD_PREFIX) -> {
                    val fileId = AppSecurityGuard.sanitizeIdentifier(
                        material.urlOrPath.removePrefix(FIRESTORE_CLOUD_PREFIX).trim()
                    )
                    downloadFirestoreCloudFileToFile(context, fileId, tempFile, onProgress)
                }
                material.urlOrPath.startsWith("http://", ignoreCase = true) ||
                    material.urlOrPath.startsWith("https://", ignoreCase = true) -> {
                    if (isWebStreamingPageUrl(material.urlOrPath)) {
                        throw IllegalStateException(
                            "Kiungo hiki ni ukurasa wa tovuti/YouTube, si faili la moja kwa moja. Tumia kitufe cha kufungua mtandaoni."
                        )
                    }
                    val effectiveUrl = normalizeExternalMediaUrl(material.urlOrPath)
                    executeValidatedHttpRequest(effectiveUrl).use { response ->
                        if (!response.isSuccessful) {
                            throw IllegalStateException("Seva imekataa kupakua (HTTP ${response.code}).")
                        }
                        val body = response.body ?: throw IllegalStateException("Hakuna data kwenye kiungo hiki.")
                        val contentType = body.contentType()?.toString().orEmpty()
                        if (contentType.contains("text/html", ignoreCase = true)) {
                            throw IllegalStateException("Kiungo kimerudisha ukurasa wa tovuti badala ya faili la media.")
                        }
                        val total = body.contentLength()
                        FileOutputStream(tempFile).use { fos ->
                            body.byteStream().use { input ->
                                val buffer = ByteArray(16 * 1024)
                                var downloaded = 0L
                                var read: Int
                                while (input.read(buffer).also { read = it } != -1) {
                                    fos.write(buffer, 0, read)
                                    downloaded += read
                                    if (total > 0) {
                                        onProgress((downloaded.toFloat() / total.toFloat()).coerceIn(0f, 0.99f))
                                    }
                                }
                            }
                        }
                    }
                }
                material.storagePath.isNotBlank() -> {
                    if (storageBucketUnavailable) {
                        throw IllegalStateException("Nyenzo hii haina faili la wingu linalopatikana kwa kupakua.")
                    }
                    val storage = FirebaseStorage.getInstance().apply {
                        maxDownloadRetryTimeMillis = 5_000L
                        maxOperationRetryTimeMillis = 5_000L
                    }
                    val ref = storage.reference.child(material.storagePath)
                    suspendCancellableCoroutine<Unit> { cont ->
                        val task = ref.getFile(tempFile)
                        val hasBytes = java.util.concurrent.atomic.AtomicBoolean(false)
                        val watchdogJob = CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO + kotlinx.coroutines.CoroutineExceptionHandler { _, _ -> }).launch {
                            delay(8_000L)
                            if (!hasBytes.get() && cont.isActive) {
                                task.cancel()
                                storageBucketUnavailable = true
                                cont.resumeWithException(
                                    IllegalStateException("Upakuaji kutoka Firebase Storage umechelewa au hakuna faili.")
                                )
                            }
                        }
                        task.addOnProgressListener { snap ->
                            if (snap.bytesTransferred > 0L) {
                                hasBytes.set(true)
                                watchdogJob.cancel()
                            }
                            if (snap.totalByteCount > 0) {
                                onProgress((snap.bytesTransferred.toFloat() / snap.totalByteCount.toFloat()).coerceIn(0f, 0.99f))
                            }
                        }
                        task.addOnSuccessListener {
                            watchdogJob.cancel()
                            if (cont.isActive) cont.resume(Unit)
                        }
                        task.addOnFailureListener { e ->
                            watchdogJob.cancel()
                            storageBucketUnavailable = true
                            if (cont.isActive) cont.resumeWithException(e)
                        }
                        cont.invokeOnCancellation {
                            watchdogJob.cancel()
                            task.cancel()
                        }
                    }
                }
                material.urlOrPath.startsWith("content://") -> {
                    context.contentResolver.openInputStream(Uri.parse(material.urlOrPath))?.use { input ->
                        FileOutputStream(tempFile).use { output -> input.copyTo(output) }
                    } ?: throw IllegalStateException("Faili ya simu haipatikani tena.")
                }
                material.contentText.isNotBlank() -> {
                    tempFile.writeText(material.contentText)
                }
                else -> {
                    throw IllegalStateException("Nyenzo hii haina faili au kiungo halali cha kupakua.")
                }
            }

            if (!tempFile.exists() || tempFile.length() == 0L) {
                throw IllegalStateException("Faili iliyopakuliwa ni tupu.")
            }

            val savedPath = if (tempFile.length() <= MAX_IN_MEMORY_ENCRYPT_BYTES) {
                val bytes = tempFile.readBytes()
                val encPath = encryptedStorage.saveEncryptedFile(material.id, bytes)
                // Keep readable open copy too if needed; delete later via cleanup or prepareReadableTempFile
                encPath
            } else {
                val secureDir = getSecureStreamDir(context)
                val permanentFile = AppSecurityGuard.resolveConfinedFile(secureDir, "${safeMatId}_$cleanName")
                tempFile.copyTo(permanentFile, overwrite = true)
                tempFile.delete()
                permanentFile.absolutePath
            }

            onProgress(1f)
            savedPath
        }
    }

    /**
     * Decrypts or resolves a local readable File with proper file extension for ExoPlayer, PdfRenderer, Coil, or FileProvider.
     */
    suspend fun prepareReadableLocalFile(
        context: Context,
        material: MaterialItem,
        encryptedStorage: EncryptedFileStorage
    ): File? = withContext(Dispatchers.IO) {
        val safeMatId = runCatching { AppSecurityGuard.sanitizeIdentifier(material.id) }.getOrNull() ?: return@withContext null
        val cleanName = resolvePreferredFileName(material)
        val openDir = getOpenCacheDir(context)
        val secureDir = getSecureStreamDir(context)

        val openFile = runCatching {
            AppSecurityGuard.resolveConfinedFile(openDir, "${safeMatId}_$cleanName")
        }.getOrNull() ?: return@withContext null
        if (openFile.exists() && openFile.length() > 0L) {
            return@withContext openFile
        }

        // Check streaming private file
        val streamFile = runCatching {
            AppSecurityGuard.resolveConfinedFile(secureDir, "${safeMatId}_$cleanName")
        }.getOrNull()
        if (streamFile != null && streamFile.exists() && streamFile.length() > 0L) {
            return@withContext streamFile
        }

        // Check existing localCachePath directly only if strictly confined to app-owned media directories
        material.localCachePath?.let { path ->
            val direct = File(path)
            if (AppSecurityGuard.isFileConfinedToAny(direct, listOf(openDir, secureDir)) &&
                direct.exists() && !path.endsWith(".enc") && direct.length() > 0L
            ) {
                return@withContext direct
            }
        }

        // Check AES-GCM encrypted file
        if (encryptedStorage.isFileCached(material.id)) {
            val decrypted = runCatching { encryptedStorage.readDecryptedFile(material.id) }.getOrNull()
            if (decrypted != null && decrypted.isNotEmpty()) {
                openFile.writeBytes(decrypted)
                return@withContext openFile
            }
        }

        // Fallback if material has inline notes content
        if (material.type == MaterialType.NOTES && material.contentText.isNotBlank()) {
            openFile.writeText(material.contentText)
            return@withContext openFile
        }

        null
    }

    fun deleteLocalCachedMaterial(
        context: Context,
        materialId: String,
        localCachePath: String?,
        encryptedStorage: EncryptedFileStorage
    ) {
        encryptedStorage.deleteCachedFile(materialId)
        val openDir = getOpenCacheDir(context)
        val secureDir = getSecureStreamDir(context)
        val safeMatId = runCatching { AppSecurityGuard.sanitizeIdentifier(materialId) }.getOrNull() ?: return
        localCachePath?.let { path ->
            val target = File(path)
            if (AppSecurityGuard.isFileConfinedToAny(target, listOf(openDir, secureDir))) {
                runCatching { target.delete() }
            }
        }
        secureDir.listFiles()?.filter { it.name.startsWith("${safeMatId}_") }?.forEach { it.delete() }
        openDir.listFiles()?.filter { it.name.startsWith("${safeMatId}_") }?.forEach { it.delete() }
    }

    fun wipeAllOpenTempFiles(context: Context) {
        runCatching {
            getOpenCacheDir(context).listFiles()?.forEach { it.delete() }
            getSecureStreamDir(context).listFiles()?.forEach { it.delete() }
        }
    }

    fun openFileWithExternalApp(context: Context, file: File, mimeType: String) {
        try {
            val allowedDirs = listOf(
                getOpenCacheDir(context),
                getSecureStreamDir(context),
                File(context.cacheDir, CLOUD_CACHE_DIR),
                File(context.cacheDir, "updates")
            )
            if (!AppSecurityGuard.isFileConfinedToAny(file, allowedDirs)) {
                Toast.makeText(context, "Faili hili liko nje ya folda salama ya app.", Toast.LENGTH_LONG).show()
                return
            }
            val authority = "${context.packageName}.fileprovider"
            val contentUri = FileProvider.getUriForFile(context, authority, file)
            val resolvedMime = mimeType.ifBlank { inferMimeType(file.name, MaterialType.DOCUMENT) }
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, resolvedMime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "Fungua faili na...").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "Hakuna app kwenye simu ya kufungua aina hii ya faili.", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Imeshindikana kufungua faili: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    fun openUrlInBrowser(context: Context, url: String) {
        try {
            val trimmed = url.trim()
            val normalized = if (!trimmed.contains("://")) "https://$trimmed" else trimmed
            val validated = AppSecurityGuard.validateHttpsUrl(normalized).getOrElse { err ->
                Toast.makeText(context, err.message ?: "Kiungo hiki kimezuiwa kwa usalama.", Toast.LENGTH_LONG).show()
                return
            }
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(validated)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "Imeshindikana kufungua kiungo hiki.", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Exports a course or chat video/document/audio/image directly to the phone's public
     * Downloads/WanyambiClass folder via MediaStore (zero permissions on Android 10+),
     * or via FileProvider save/share sheet on Android 9 and below.
     */
    suspend fun exportMaterialToPublicDownloads(
        context: Context,
        material: MaterialItem,
        encryptedStorage: EncryptedFileStorage,
        onProgress: (Float) -> Unit = {}
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            configureDatabase(context)
            var sourceFile = prepareReadableLocalFile(context, material, encryptedStorage)
            if (sourceFile == null || !sourceFile.exists() || sourceFile.length() == 0L) {
                downloadMaterialToLocal(context, material, encryptedStorage, onProgress).getOrThrow()
                sourceFile = prepareReadableLocalFile(context, material, encryptedStorage)
            }
            val fileToExport = sourceFile
                ?: throw IllegalStateException("Imeshindikana kupata faili ya kuhifadhi kwenye simu.")

            val fileName = resolvePreferredFileName(material)
            val resolvedMime = material.mimeType.ifBlank { inferMimeType(fileName, material.type) }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, resolvedMime)
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/WanyambiClass")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("Imeshindikana kufungua folda ya Downloads kwenye simu.")

                try {
                    resolver.openOutputStream(itemUri)?.use { output ->
                        fileToExport.inputStream().use { input ->
                            input.copyTo(output, bufferSize = 32 * 1024)
                        }
                    } ?: throw IllegalStateException("Imeshindikana kuandika faili kwenye Downloads.")

                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(itemUri, values, null, null)
                } catch (e: Exception) {
                    runCatching { resolver.delete(itemUri, null, null) }
                    throw e
                }
                "Imehifadhiwa kwenye simu: Downloads/WanyambiClass/$fileName"
            } else {
                val authority = "${context.packageName}.fileprovider"
                val contentUri = FileProvider.getUriForFile(context, authority, fileToExport)
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = resolvedMime
                    putExtra(Intent.EXTRA_STREAM, contentUri)
                    putExtra(Intent.EXTRA_SUBJECT, material.title)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                withContext(Dispatchers.Main) {
                    context.startActivity(
                        Intent.createChooser(sendIntent, "Hifadhi faili ($fileName)").apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                }
                "Chagua mahali pa kuhifadhi faili ($fileName)"
            }
        }
    }

    fun isWebStreamingPageUrl(url: String): Boolean {
        val lower = url.trim().lowercase()
        if (lower.isBlank()) return false
        return lower.contains("youtube.com/watch") ||
            lower.contains("youtube.com/shorts") ||
            lower.contains("youtu.be/") ||
            lower.contains("vimeo.com/") ||
            lower.contains("drive.google.com/drive/folders")
    }

    fun isDirectPlayableMediaUrl(url: String, mimeType: String = ""): Boolean {
        val lower = url.lowercase().substringBefore('?')
        val m = mimeType.lowercase()
        if (lower.contains("youtube.com") || lower.contains("youtu.be") || lower.contains("drive.google.com/file")) {
            return false
        }
        return m.startsWith("video/") || m.startsWith("audio/") ||
            lower.contains("firebasestorage.googleapis.com") ||
            lower.endsWith(".mp4") || lower.endsWith(".m3u8") || lower.endsWith(".webm") ||
            lower.endsWith(".mkv") || lower.endsWith(".3gp") || lower.endsWith(".mov") ||
            lower.endsWith(".mp3") || lower.endsWith(".m4a") || lower.endsWith(".aac") ||
            lower.endsWith(".wav") || lower.endsWith(".ogg") || lower.endsWith(".opus")
    }

    fun isPdfMaterial(material: MaterialItem): Boolean {
        val m = material.mimeType.lowercase()
        val f = material.fileName.lowercase()
        val u = material.urlOrPath.substringBefore('?').lowercase()
        return m.contains("pdf") || f.endsWith(".pdf") || u.endsWith(".pdf")
    }

    private fun resolvePreferredFileName(material: MaterialItem): String {
        if (material.fileName.isNotBlank()) {
            return sanitizeStorageFileName(material.fileName)
        }
        val fromUrl = material.urlOrPath.substringBefore('?').substringAfterLast('/')
        if (fromUrl.contains('.') && fromUrl.length <= 80) {
            return sanitizeStorageFileName(fromUrl)
        }
        val ext = when (material.type) {
            MaterialType.VIDEO -> "mp4"
            MaterialType.AUDIO -> "mp3"
            MaterialType.PHOTO -> "jpg"
            MaterialType.NOTES -> if (material.contentText.isNotBlank()) "txt" else "pdf"
            MaterialType.DOCUMENT -> "pdf"
        }
        return "${sanitizeStorageFileName(material.title.take(30))}.$ext"
    }

    private fun getSecureStreamDir(context: Context): File =
        File(context.filesDir, SECURE_STREAM_DIR).apply { if (!exists()) mkdirs() }

    private fun getOpenCacheDir(context: Context): File =
        File(context.cacheDir, OPEN_CACHE_DIR).apply { if (!exists()) mkdirs() }
}
