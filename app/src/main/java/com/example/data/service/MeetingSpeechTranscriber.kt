package com.example.data.service

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Crash-safe controller for Android SpeechRecognizer captions/transcription.
 *
 * All SpeechRecognizer calls run strictly on the Main Looper, with debounced restarts
 * (never recursively inside RecognitionListener callbacks) and bounded error retries
 * to avoid Samsung One UI / Android 14-15 Speech & Live Captions binder crashes.
 */
class MeetingSpeechTranscriber(
    private val context: Context
) : RecognitionListener {

    private var speechRecognizer: SpeechRecognizer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingRestartRunnable: Runnable? = null
    private var isDestroyed = false
    private var consecutiveErrorCount = 0

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isSpeechAvailable = MutableStateFlow(true)
    val isSpeechAvailable: StateFlow<Boolean> = _isSpeechAvailable.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _confirmedTranscript = MutableStateFlow("")
    val confirmedTranscript: StateFlow<String> = _confirmedTranscript.asStateFlow()

    private val _latestUtterance = MutableStateFlow("")
    val latestUtterance: StateFlow<String> = _latestUtterance.asStateFlow()

    private val _audioRmsLevel = MutableStateFlow(0f)
    val audioRmsLevel: StateFlow<Float> = _audioRmsLevel.asStateFlow()

    private val _statusMessage = MutableStateFlow("Tayari kwa manukuu ya sauti ya mkutano")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private var currentLanguage: String = "sw-TZ"
    private var continuousMode: Boolean = true

    companion object {
        private const val RESTART_DELAY_MS = 750L
        private const val MAX_CONSECUTIVE_ERRORS = 3

        fun shouldRetryAfterError(errorCode: Int, consecutiveErrors: Int): Boolean {
            if (consecutiveErrors >= MAX_CONSECUTIVE_ERRORS) return false
            return errorCode == SpeechRecognizer.ERROR_NO_MATCH ||
                errorCode == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
        }
    }

    init {
        checkAvailability()
    }

    private fun checkAvailability() {
        runCatching {
            _isSpeechAvailable.value = SpeechRecognizer.isRecognitionAvailable(context.applicationContext)
        }.onFailure {
            _isSpeechAvailable.value = false
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private fun cancelPendingRestart() {
        pendingRestartRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingRestartRunnable = null
    }

    private fun scheduleDelayedRestart() {
        cancelPendingRestart()
        if (isDestroyed || !_isListening.value || !continuousMode) return
        val runnable = Runnable {
            pendingRestartRunnable = null
            if (!isDestroyed && _isListening.value && continuousMode) {
                startListeningInternal(currentLanguage)
            }
        }
        pendingRestartRunnable = runnable
        mainHandler.postDelayed(runnable, RESTART_DELAY_MS)
    }

    private fun initializeRecognizer() {
        if (isDestroyed) return
        if (speechRecognizer == null) {
            try {
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext).apply {
                    setRecognitionListener(this@MeetingSpeechTranscriber)
                }
            } catch (e: Exception) {
                Log.e("SpeechTranscriber", "Failed to create SpeechRecognizer", e)
                _errorMessage.value = "Hitilafu ya kuanzisha manukuu ya sauti: ${e.localizedMessage ?: "Jaribu tena"}"
            }
        }
    }

    fun startListening(languageCode: String = "sw-TZ") {
        currentLanguage = languageCode
        consecutiveErrorCount = 0
        _errorMessage.value = null
        runOnMain {
            if (!isDestroyed) {
                startListeningInternal(languageCode)
            }
        }
    }

    private fun startListeningInternal(languageCode: String) {
        if (isDestroyed) return
        cancelPendingRestart()

        if (!_isSpeechAvailable.value) {
            _statusMessage.value = "Huduma ya manukuu (Speech Services) haipatikani kwenye kifaa hiki."
            _isListening.value = false
            return
        }

        try {
            initializeRecognizer()
            val recognizer = speechRecognizer ?: run {
                _isListening.value = false
                return
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageCode)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageCode)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 2)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            }

            recognizer.startListening(intent)
            _isListening.value = true
            _statusMessage.value = "Manukuu ya sauti yamewashwa... Zungumza sasa"
        } catch (e: Exception) {
            Log.e("SpeechTranscriber", "Error starting listening", e)
            _errorMessage.value = "Hitilafu wakati wa kusikiliza: ${e.message ?: "Jaribu tena"}"
            _isListening.value = false
        }
    }

    fun stopListening() {
        _isListening.value = false
        _audioRmsLevel.value = 0f
        _statusMessage.value = "Manukuu ya sauti yamesimamishwa."
        runOnMain {
            cancelPendingRestart()
            runCatching { speechRecognizer?.cancel() }
            runCatching { speechRecognizer?.stopListening() }
        }
    }

    fun clearTranscript() {
        _confirmedTranscript.value = ""
        _partialTranscript.value = ""
        _latestUtterance.value = ""
        _errorMessage.value = null
    }

    fun setFullTranscript(text: String) {
        _confirmedTranscript.value = text
    }

    fun appendSampleSpeech(sampleText: String) {
        val current = _confirmedTranscript.value
        val separator = if (current.isBlank()) "" else " "
        _confirmedTranscript.value = "$current$separator$sampleText".trim()
    }

    fun destroy() {
        isDestroyed = true
        _isListening.value = false
        runOnMain {
            cancelPendingRestart()
            runCatching { speechRecognizer?.cancel() }
            runCatching { speechRecognizer?.destroy() }
            speechRecognizer = null
        }
    }

    override fun onReadyForSpeech(params: Bundle?) {
        _statusMessage.value = "Tayari kwa sauti. Zungumza..."
        _errorMessage.value = null
    }

    override fun onBeginningOfSpeech() {
        consecutiveErrorCount = 0
        _statusMessage.value = "Sauti inasikika, manukuu yanaandikwa..."
    }

    override fun onRmsChanged(rmsdB: Float) {
        val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
        _audioRmsLevel.value = normalized
    }

    override fun onBufferReceived(buffer: ByteArray?) {}

    override fun onEndOfSpeech() {
        _statusMessage.value = "Inamalizia sentensi..."
    }

    override fun onError(error: Int) {
        consecutiveErrorCount++
        val message = when (error) {
            SpeechRecognizer.ERROR_AUDIO -> "Maikrofoni inatumika na mfumo mwingine wa sauti"
            SpeechRecognizer.ERROR_CLIENT -> "Hitilafu ya huduma ya manukuu (Client error)"
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Ruhusa ya maikrofoni (RECORD_AUDIO) inahitajika"
            SpeechRecognizer.ERROR_NETWORK -> "Hitilafu ya mtandao wakati wa kutafsiri manukuu"
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Muda wa mtandao umekwisha"
            SpeechRecognizer.ERROR_NO_MATCH -> "Hakuna maneno yaliyotambuliwa"
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Mfumo wa manukuu unashughulika, jaribu tena"
            SpeechRecognizer.ERROR_SERVER -> "Hitilafu ya seva ya kutafsiri sauti"
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Hakuna sauti iliyosikika"
            else -> "Hitilafu ya sauti ($error)"
        }

        if (shouldRetryAfterError(error, consecutiveErrorCount) && _isListening.value && continuousMode && !isDestroyed) {
            _statusMessage.value = "Tulia kidogo au endelea kuzungumza..."
            scheduleDelayedRestart()
        } else {
            if (error != SpeechRecognizer.ERROR_NO_MATCH && error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                _errorMessage.value = message
            } else {
                _statusMessage.value = "Manukuu yamesimama kwa ukimya — bonyeza tena kuendelea."
            }
            _isListening.value = false
            cancelPendingRestart()
        }
    }

    override fun onResults(results: Bundle?) {
        consecutiveErrorCount = 0
        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        val bestText = matches?.firstOrNull()?.trim().orEmpty()

        if (bestText.isNotBlank()) {
            _latestUtterance.value = bestText
            val current = _confirmedTranscript.value
            val separator = if (current.isBlank()) "" else " "
            _confirmedTranscript.value = "$current$separator$bestText".trim()
        }

        _partialTranscript.value = ""

        if (_isListening.value && continuousMode && !isDestroyed) {
            scheduleDelayedRestart()
        }
    }

    override fun onPartialResults(partialResults: Bundle?) {
        val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        _partialTranscript.value = matches?.firstOrNull() ?: ""
    }

    override fun onEvent(eventType: Int, params: Bundle?) {}
}
