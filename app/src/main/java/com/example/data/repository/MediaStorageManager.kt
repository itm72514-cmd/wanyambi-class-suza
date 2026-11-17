package com.example.data.repository

import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.data.local.EncryptedFileStorage
import com.example.data.model.MaterialItem
import com.example.data.model.MaterialType
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.Dispatchers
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

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    fun inspectUri(context: Context, uri: Uri, fallbackType: MaterialType? = null): PickedFileInfo {
        val resolver: ContentResolver = context.contentResolver
        var displayName = ""
        var sizeBytes = 0L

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

        if (sizeBytes <= 0L) {
            runCatching {
                resolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                    if (afd.length > 0) sizeBytes = afd.length
                }
            }
        }

        val mimeFromResolver = resolver.getType(uri).orEmpty()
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
            val info = inspectUri(context, uri, fallbackType)
            val isImage = isAvatar || info.detectedType == MaterialType.PHOTO || info.mimeType.startsWith("image/", true)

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

            if (!storageBucketUnavailable) {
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
                val err = storageAttempt.exceptionOrNull()
                val msg = err?.message.orEmpty()
                val isStorageNotProvisioned = msg.contains("404") ||
                    msg.contains("Not Found", ignoreCase = true) ||
                    msg.contains("Object does not exist", ignoreCase = true) ||
                    msg.contains("bucket", ignoreCase = true) ||
                    msg.contains("Blaze", ignoreCase = true) ||
                    msg.contains("Permission denied", ignoreCase = true) ||
                    msg.contains("403")
                if (!isStorageNotProvisioned && msg.isNotBlank()) {
                    // Still try free Firestore fallback if file <= 12 MB so users aren't blocked
                    storageBucketUnavailable = true
                } else {
                    storageBucketUnavailable = true
                }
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
        val storageRef = FirebaseStorage.getInstance().reference.child(fullStoragePath)

        val tempUploadFile = File(context.cacheDir, "upload_$safeName")
        try {
            if (precompressedBytes != null) {
                tempUploadFile.writeBytes(precompressedBytes)
            } else {
                context.contentResolver.openInputStream(uri)?.use { input ->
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
                uploadTask.addOnProgressListener { snapshot ->
                    val total = snapshot.totalByteCount
                    if (total > 0) {
                        onProgress((snapshot.bytesTransferred.toFloat() / total.toFloat()).coerceIn(0f, 0.99f))
                    }
                }
                uploadTask.addOnSuccessListener {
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
                    if (cont.isActive) cont.resumeWithException(err)
                }
                cont.invokeOnCancellation { uploadTask.cancel() }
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

        val fs = FirebaseFirestore.getInstance()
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
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Imeshindikana kusoma faili uliyochagua kutoka kwenye simu.")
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
        val fileId = cloudUrl.removePrefix(FIRESTORE_CLOUD_PREFIX).trim()
        if (fileId.isBlank()) return@withContext null

        val safeHint = sanitizeStorageFileName(fileNameHint)
        val cacheDir = File(context.cacheDir, CLOUD_CACHE_DIR).apply { if (!exists()) mkdirs() }
        val existing = cacheDir.listFiles()?.firstOrNull { it.name.startsWith("${fileId}_") && it.length() > 0L }
        if (existing != null) return@withContext existing

        val outFile = File(cacheDir, "${fileId}_$safeHint")
        val ok = runCatching {
            downloadFirestoreCloudFileToFile(fileId, outFile) {}
            outFile.exists() && outFile.length() > 0L
        }.getOrDefault(false)
        if (ok) outFile else null
    }

    private suspend fun downloadFirestoreCloudFileToFile(
        fileId: String,
        destFile: File,
        onProgress: (Float) -> Unit
    ) {
        val fs = FirebaseFirestore.getInstance()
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

    suspend fun deleteFromFirebaseStorage(storagePath: String, urlOrPath: String = ""): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cloudId = when {
                urlOrPath.startsWith(FIRESTORE_CLOUD_PREFIX) -> urlOrPath.removePrefix(FIRESTORE_CLOUD_PREFIX).trim()
                storagePath.startsWith("firestore_cloud/") -> storagePath.removePrefix("firestore_cloud/").trim()
                else -> ""
            }
            if (cloudId.isNotBlank()) {
                val fs = FirebaseFirestore.getInstance()
                val chunks = fs.collection(COLLECTION_CLOUD_FILES).document(cloudId).collection(SUBCOLLECTION_CHUNKS).get().awaitTask()
                chunks.documents.forEach { it.reference.delete().awaitTask() }
                fs.collection(COLLECTION_CLOUD_FILES).document(cloudId).delete().awaitTask()
            } else if (storagePath.isNotBlank() && !storageBucketUnavailable) {
                FirebaseStorage.getInstance().reference.child(storagePath).delete().awaitTask()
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
            val cleanName = resolvePreferredFileName(material)
            val tempFile = File(getOpenCacheDir(context), "${material.id}_$cleanName")

            when {
                material.urlOrPath.startsWith(FIRESTORE_CLOUD_PREFIX) -> {
                    val fileId = material.urlOrPath.removePrefix(FIRESTORE_CLOUD_PREFIX).trim()
                    downloadFirestoreCloudFileToFile(fileId, tempFile, onProgress)
                }
                material.urlOrPath.startsWith("http://", ignoreCase = true) ||
                    material.urlOrPath.startsWith("https://", ignoreCase = true) -> {
                    val effectiveUrl = normalizeExternalMediaUrl(material.urlOrPath)
                    val request = Request.Builder().url(effectiveUrl).build()
                    httpClient.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) {
                            throw IllegalStateException("Seva imekataa kupakua (HTTP ${response.code}).")
                        }
                        val body = response.body ?: throw IllegalStateException("Hakuna data kwenye kiungo hiki.")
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
                    val ref = FirebaseStorage.getInstance().reference.child(material.storagePath)
                    suspendCancellableCoroutine<Unit> { cont ->
                        val task = ref.getFile(tempFile)
                        task.addOnProgressListener { snap ->
                            if (snap.totalByteCount > 0) {
                                onProgress((snap.bytesTransferred.toFloat() / snap.totalByteCount.toFloat()).coerceIn(0f, 0.99f))
                            }
                        }
                        task.addOnSuccessListener { if (cont.isActive) cont.resume(Unit) }
                        task.addOnFailureListener { e -> if (cont.isActive) cont.resumeWithException(e) }
                        cont.invokeOnCancellation { task.cancel() }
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
                val permanentFile = File(secureDir, "${material.id}_$cleanName")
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
        val cleanName = resolvePreferredFileName(material)
        val openFile = File(getOpenCacheDir(context), "${material.id}_$cleanName")
        if (openFile.exists() && openFile.length() > 0L) {
            return@withContext openFile
        }

        // Check streaming private file
        val streamFile = File(getSecureStreamDir(context), "${material.id}_$cleanName")
        if (streamFile.exists() && streamFile.length() > 0L) {
            return@withContext streamFile
        }

        // Check existing localCachePath directly if it's unencrypted stream path
        material.localCachePath?.let { path ->
            val direct = File(path)
            if (direct.exists() && !path.endsWith(".enc") && direct.length() > 0L) {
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
        localCachePath?.let { runCatching { File(it).delete() } }
        getSecureStreamDir(context).listFiles()?.filter { it.name.startsWith("${materialId}_") }?.forEach { it.delete() }
        getOpenCacheDir(context).listFiles()?.filter { it.name.startsWith("${materialId}_") }?.forEach { it.delete() }
    }

    fun wipeAllOpenTempFiles(context: Context) {
        runCatching {
            getOpenCacheDir(context).listFiles()?.forEach { it.delete() }
            getSecureStreamDir(context).listFiles()?.forEach { it.delete() }
        }
    }

    fun openFileWithExternalApp(context: Context, file: File, mimeType: String) {
        try {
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
            val normalized = if (!url.startsWith("http://") && !url.startsWith("https://")) {
                "https://$url"
            } else url
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "Imeshindikana kufungua kiungo hiki.", Toast.LENGTH_SHORT).show()
        }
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
