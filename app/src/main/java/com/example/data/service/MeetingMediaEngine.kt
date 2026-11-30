package com.example.data.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.util.Base64
import android.util.Log
import androidx.camera.core.ImageProxy
import androidx.core.content.ContextCompat
import com.example.data.model.MeetingAudioChunk
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import kotlin.math.sqrt

/**
 * Self-contained meeting audio & video frame engine for Wanyambi Class Live Rooms.
 *
 * - Captures spoken PCM16 audio via AudioRecord, compresses with G.711 mu-law (8 kHz mono),
 *   and emits compact chunks for Firestore realtime room relay.
 * - Plays remote participants' audio chunks via AudioTrack completely independently of the
 *   Captions (Manukuu) UI toggle.
 * - Compresses CameraX ImageProxy frames to compact 240px JPEG Base64 thumbnails so remote
 *   participants can see active video feeds inside the app without third-party meeting servers.
 */
class MeetingMediaEngine(private val context: Context) {

    companion object {
        private const val TAG = "MeetingMediaEngine"
        const val SAMPLE_RATE_HZ = 8000
        private const val CHUNK_SAMPLES = 4000 // ~500ms at 8kHz
        private const val MAX_PLAYED_IDS = 240
        private const val STALE_CHUNK_AGE_MS = 20_000L

        private val MU_LAW_EXP_TABLE = shortArrayOf(
            0, 132, 396, 924, 1980, 4092, 8316, 16764
        )

        fun encodeMuLawSample(sample: Int): Byte {
            var pcm = sample
            var sign = 0
            if (pcm < 0) {
                sign = 0x80
                pcm = -pcm
            }
            if (pcm > 32635) pcm = 32635
            pcm += 132

            var exponent = 7
            var expMask = 0x4000
            while ((pcm and expMask) == 0 && exponent > 0) {
                exponent--
                expMask = expMask shr 1
            }
            val mantissa = (pcm shr (exponent + 3)) and 0x0F
            val ulaw = (sign or (exponent shl 4) or mantissa).inv()
            return (ulaw and 0xFF).toByte()
        }

        fun decodeMuLawSample(ulawByte: Byte): Short {
            val ulaw = ulawByte.toInt().inv() and 0xFF
            val sign = ulaw and 0x80
            val exponent = (ulaw shr 4) and 0x07
            val mantissa = ulaw and 0x0F
            var sample = ((mantissa shl 3) + 132) shl exponent
            sample -= 132
            return (if (sign != 0) -sample else sample).coerceIn(-32768, 32767).toShort()
        }

        fun encodePcm16ToMuLawBytes(samples: ShortArray, count: Int = samples.size): ByteArray {
            val out = ByteArray(count)
            for (i in 0 until count) {
                out[i] = encodeMuLawSample(samples[i].toInt())
            }
            return out
        }

        fun decodeMuLawBytesToPcm16LittleEndian(ulawBytes: ByteArray): ByteArray {
            val pcmBytes = ByteArray(ulawBytes.size * 2)
            for (i in ulawBytes.indices) {
                val sample = decodeMuLawSample(ulawBytes[i]).toInt()
                pcmBytes[i * 2] = (sample and 0xFF).toByte()
                pcmBytes[i * 2 + 1] = ((sample shr 8) and 0xFF).toByte()
            }
            return pcmBytes
        }

        fun computeRmsNormalized(samples: ShortArray, count: Int = samples.size): Float {
            if (count <= 0) return 0f
            var sumSq = 0.0
            for (i in 0 until count) {
                val norm = samples[i] / 32768.0
                sumSq += norm * norm
            }
            val rms = sqrt(sumSq / count)
            return (rms * 4.5).toFloat().coerceIn(0f, 1f)
        }
    }

    private val engineScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, throwable ->
            Log.w(TAG, "Recovered background media error: ${throwable.message}")
        }
    )

    private val _isCapturingAudio = MutableStateFlow(false)
    val isCapturingAudio: StateFlow<Boolean> = _isCapturingAudio.asStateFlow()

    private val _micRmsLevel = MutableStateFlow(0f)
    val micRmsLevel: StateFlow<Float> = _micRmsLevel.asStateFlow()

    private val _isSpeakerMuted = MutableStateFlow(false)
    val isSpeakerMuted: StateFlow<Boolean> = _isSpeakerMuted.asStateFlow()

    private val _audioEngineError = MutableStateFlow<String?>(null)
    val audioEngineError: StateFlow<String?> = _audioEngineError.asStateFlow()

    private var captureJob: Job? = null
    private var playbackJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private val playbackChannel = Channel<ByteArray>(capacity = 24)
    private val playedChunkIds = LinkedHashSet<String>()
    private var chunkSequence = 0L

    fun hasAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    fun setSpeakerMuted(muted: Boolean) {
        _isSpeakerMuted.value = muted
        if (muted) {
            while (playbackChannel.tryReceive().isSuccess) {
                // Drain queued audio when user mutes incoming speaker audio
            }
        }
    }

    fun startAudioCapture(
        onChunkReady: (audioBase64: String, rms: Float, seq: Long) -> Unit
    ) {
        if (!hasAudioPermission()) {
            _audioEngineError.value = "Ruhusa ya maikrofoni haijatolewa."
            return
        }
        if (captureJob?.isActive == true) return

        _audioEngineError.value = null
        captureJob = engineScope.launch {
            var recorder: AudioRecord? = null
            try {
                val rawMinBuf = AudioRecord.getMinBufferSize(
                    SAMPLE_RATE_HZ,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                val safeBufBytes = (if (rawMinBuf > 0) rawMinBuf else CHUNK_SAMPLES * 2)
                    .coerceAtLeast(CHUNK_SAMPLES * 2) * 2

                recorder = createAudioRecord(safeBufBytes)
                if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
                    _audioEngineError.value = "Maikrofoni ya kifaa haikupatikana kwa sauti ya moja kwa moja."
                    return@launch
                }

                audioRecord = recorder
                recorder.startRecording()
                if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                    _audioEngineError.value = "Maikrofoni inatumika na mfumo mwingine kwa sasa."
                    return@launch
                }
                _isCapturingAudio.value = true

                val readBuffer = ShortArray(1024)
                val accumulator = ShortArray(CHUNK_SAMPLES)
                var accCount = 0

                while (isActive && _isCapturingAudio.value) {
                    val read = recorder.read(readBuffer, 0, readBuffer.size)
                    if (read > 0) {
                        var offset = 0
                        while (offset < read) {
                            val toCopy = minOf(read - offset, CHUNK_SAMPLES - accCount)
                            System.arraycopy(readBuffer, offset, accumulator, accCount, toCopy)
                            accCount += toCopy
                            offset += toCopy

                            if (accCount >= CHUNK_SAMPLES) {
                                val rms = computeRmsNormalized(accumulator, accCount)
                                _micRmsLevel.value = rms
                                if (rms >= 0.008f) {
                                    val ulaw = encodePcm16ToMuLawBytes(accumulator, accCount)
                                    val encoded = Base64.encodeToString(ulaw, Base64.NO_WRAP)
                                    chunkSequence += 1L
                                    runCatching { onChunkReady(encoded, rms, chunkSequence) }
                                }
                                accCount = 0
                            }
                        }
                    } else if (read < 0) {
                        Log.w(TAG, "AudioRecord read returned $read")
                        break
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: SecurityException) {
                _audioEngineError.value = "Ruhusa ya maikrofoni inahitajika."
            } catch (t: Throwable) {
                Log.w(TAG, "Audio capture stopped: ${t.message}")
            } finally {
                _isCapturingAudio.value = false
                _micRmsLevel.value = 0f
                runCatching { recorder?.stop() }
                runCatching { recorder?.release() }
                if (audioRecord === recorder) {
                    audioRecord = null
                }
            }
        }
    }

    private fun createAudioRecord(bufferSizeInBytes: Int): AudioRecord? {
        val sources = listOf(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            MediaRecorder.AudioSource.MIC
        )
        for (source in sources) {
            val candidate = runCatching {
                AudioRecord(
                    source,
                    SAMPLE_RATE_HZ,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSizeInBytes
                )
            }.getOrNull()
            if (candidate != null && candidate.state == AudioRecord.STATE_INITIALIZED) {
                return candidate
            }
            runCatching { candidate?.release() }
        }
        return null
    }

    fun stopAudioCapture() {
        _isCapturingAudio.value = false
        _micRmsLevel.value = 0f
        captureJob?.cancel()
        captureJob = null
        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
        audioRecord = null
    }

    private fun createAudioTrack(bufferSizeInBytes: Int): AudioTrack? {
        val usages = listOf(
            AudioAttributes.USAGE_VOICE_COMMUNICATION,
            AudioAttributes.USAGE_MEDIA
        )
        for (usage in usages) {
            val candidate = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(usage)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(SAMPLE_RATE_HZ)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(bufferSizeInBytes)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrNull()
            if (candidate != null && candidate.state == AudioTrack.STATE_INITIALIZED) {
                return candidate
            }
            runCatching { candidate?.release() }
        }
        return null
    }

    fun startAudioPlayback() {
        if (playbackJob?.isActive == true) return
        playbackJob = engineScope.launch {
            var track: AudioTrack? = null
            try {
                val rawMinBuf = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE_HZ,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                val safeBufBytes = (if (rawMinBuf > 0) rawMinBuf else CHUNK_SAMPLES * 2)
                    .coerceAtLeast(CHUNK_SAMPLES * 2) * 2

                track = createAudioTrack(safeBufBytes) ?: return@launch
                audioTrack = track
                track.play()

                for (pcmBytes in playbackChannel) {
                    if (!isActive) break
                    if (!_isSpeakerMuted.value && pcmBytes.isNotEmpty() && track.state == AudioTrack.STATE_INITIALIZED) {
                        val written = track.write(pcmBytes, 0, pcmBytes.size)
                        if (written < 0) {
                            Log.w(TAG, "AudioTrack write returned $written")
                            break
                        }
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w(TAG, "AudioTrack playback ended: ${t.message}")
            } finally {
                runCatching { track?.pause() }
                runCatching { track?.flush() }
                runCatching { track?.release() }
                if (audioTrack === track) {
                    audioTrack = null
                }
            }
        }
    }

    fun enqueueRemoteAudioChunks(chunks: List<MeetingAudioChunk>, localUserId: String) {
        if (_isSpeakerMuted.value || chunks.isEmpty()) return
        val now = System.currentTimeMillis()
        val ordered = chunks.sortedBy { it.timestampEpochMs }
        for (chunk in ordered) {
            if (chunk.id.isBlank()) continue
            if (chunk.senderId == localUserId) continue
            if (chunk.audioBase64.isBlank()) continue
            if (now - chunk.timestampEpochMs > STALE_CHUNK_AGE_MS) continue

            val isNew = synchronized(playedChunkIds) {
                if (playedChunkIds.contains(chunk.id)) {
                    false
                } else {
                    if (playedChunkIds.size >= MAX_PLAYED_IDS) {
                        val oldest = playedChunkIds.firstOrNull()
                        if (oldest != null) playedChunkIds.remove(oldest)
                    }
                    playedChunkIds.add(chunk.id)
                    true
                }
            }
            if (!isNew) continue

            runCatching {
                val ulawBytes = Base64.decode(chunk.audioBase64, Base64.DEFAULT)
                if (ulawBytes.isNotEmpty()) {
                    val pcmBytes = decodeMuLawBytesToPcm16LittleEndian(ulawBytes)
                    playbackChannel.trySend(pcmBytes)
                }
            }
        }
    }

    fun stopAudioPlayback() {
        playbackJob?.cancel()
        playbackJob = null
        while (playbackChannel.tryReceive().isSuccess) {
            // Drain queue
        }
        runCatching { audioTrack?.pause() }
        runCatching { audioTrack?.flush() }
        runCatching { audioTrack?.release() }
        audioTrack = null
    }

    fun encodeImageProxyToJpegBase64(
        imageProxy: ImageProxy,
        isFrontCamera: Boolean,
        maxWidth: Int = 240,
        quality: Int = 55
    ): String? = runCatching {
        val rawBitmap = imageProxy.toBitmap()
        val rotation = imageProxy.imageInfo.rotationDegrees.toFloat()

        val matrix = Matrix().apply {
            if (rotation != 0f) {
                postRotate(rotation)
            }
            if (isFrontCamera) {
                postScale(-1f, 1f)
            }
        }

        val transformed = if (rotation != 0f || isFrontCamera) {
            Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
                .also { if (it !== rawBitmap) rawBitmap.recycle() }
        } else {
            rawBitmap
        }

        val targetWidth = maxWidth.coerceAtMost(transformed.width.coerceAtLeast(1))
        val targetHeight = ((transformed.height.toFloat() / transformed.width.coerceAtLeast(1)) * targetWidth)
            .toInt()
            .coerceAtLeast(1)

        val scaled = if (transformed.width != targetWidth) {
            Bitmap.createScaledBitmap(transformed, targetWidth, targetHeight, true)
                .also { if (it !== transformed) transformed.recycle() }
        } else {
            transformed
        }

        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
        scaled.recycle()
        Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }.getOrNull()

    fun decodeFrameBase64(base64: String): Bitmap? {
        if (base64.isBlank()) return null
        return runCatching {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }

    fun stopAll() {
        stopAudioCapture()
        stopAudioPlayback()
        synchronized(playedChunkIds) {
            playedChunkIds.clear()
        }
    }
}
