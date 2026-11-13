package com.example.data.service

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Service managing live microphone audio capture and speech-to-text transcription
 * for academic meetings and study discussions in Wanyambi Class.
 *
 * Captures speech continuously, handles Swahili and English language models,
 * provides live audio amplitude for visual feedback, and aggregates text
 * before saving to Cloud Firestore.
 */
class MeetingSpeechTranscriber(
    private val context: Context
) : RecognitionListener {

    private var speechRecognizer: SpeechRecognizer? = null

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isSpeechAvailable = MutableStateFlow(true)
    val isSpeechAvailable: StateFlow<Boolean> = _isSpeechAvailable.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _confirmedTranscript = MutableStateFlow("")
    val confirmedTranscript: StateFlow<String> = _confirmedTranscript.asStateFlow()

    private val _audioRmsLevel = MutableStateFlow(0f)
    val audioRmsLevel: StateFlow<Float> = _audioRmsLevel.asStateFlow()

    private val _statusMessage = MutableStateFlow("Tayari kwa kurekodi mazungumzo ya mkutano")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private var currentLanguage: String = "sw-TZ"
    private var continuousMode: Boolean = true

    init {
        checkAvailability()
    }

    private fun checkAvailability() {
        try {
            val available = SpeechRecognizer.isRecognitionAvailable(context)
            _isSpeechAvailable.value = available
        } catch (e: Exception) {
            _isSpeechAvailable.value = false
        }
    }

    private fun initializeRecognizer() {
        if (speechRecognizer == null) {
            try {
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                    setRecognitionListener(this@MeetingSpeechTranscriber)
                }
            } catch (e: Exception) {
                Log.e("SpeechTranscriber", "Failed to create SpeechRecognizer", e)
                _errorMessage.value = "Hitilafu ya kuanzisha mfumo wa sauti: ${e.localizedMessage}"
            }
        }
    }

    fun startListening(languageCode: String = "sw-TZ") {
        currentLanguage = languageCode
        _errorMessage.value = null

        if (!_isSpeechAvailable.value) {
            // Emulators or devices without SpeechRecognition engine
            _statusMessage.value = "Mfumo wa Speech Services haupatikani moja kwa moja; unaweza kurekodi au kuandika kwa mkono."
            _isListening.value = true
            return
        }

        try {
            initializeRecognizer()

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageCode)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageCode)
                putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, languageCode)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            }

            speechRecognizer?.startListening(intent)
            _isListening.value = true
            _statusMessage.value = "Kipaza sauti kimesikiliza... Zungumza sasa..."
        } catch (e: Exception) {
            Log.e("SpeechTranscriber", "Error starting listening", e)
            _errorMessage.value = "Hitilafu wakati wa kusikiliza: ${e.message}"
            _isListening.value = false
        }
    }

    fun stopListening() {
        _isListening.value = false
        _audioRmsLevel.value = 0f
        _statusMessage.value = "Kurekodi kumesimamishwa."

        try {
            speechRecognizer?.stopListening()
        } catch (e: Exception) {
            Log.w("SpeechTranscriber", "Error stopping listening", e)
        }
    }

    fun clearTranscript() {
        _confirmedTranscript.value = ""
        _partialTranscript.value = ""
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
        try {
            speechRecognizer?.destroy()
            speechRecognizer = null
        } catch (e: Exception) {
            Log.w("SpeechTranscriber", "Error destroying speech recognizer", e)
        }
    }

    // =========================================================================
    // RecognitionListener Callbacks
    // =========================================================================

    override fun onReadyForSpeech(params: Bundle?) {
        _statusMessage.value = "Tayari kwa sauti. Zungumza..."
        _errorMessage.value = null
    }

    override fun onBeginningOfSpeech() {
        _statusMessage.value = "Sauti inasikika, inabadilishwa kuwa maandishi..."
    }

    override fun onRmsChanged(rmsdB: Float) {
        // Normalize RMS decibels to 0f - 1f for UI wave animation
        val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
        _audioRmsLevel.value = normalized
    }

    override fun onBufferReceived(buffer: ByteArray?) {}

    override fun onEndOfSpeech() {
        _statusMessage.value = "Mwisho wa sentensi, inachakata..."
    }

    override fun onError(error: Int) {
        val message = when (error) {
            SpeechRecognizer.ERROR_AUDIO -> "Hitilafu ya kurekodi sauti (Audio error)"
            SpeechRecognizer.ERROR_CLIENT -> "Hitilafu ya mteja (Client error)"
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Ruhusa ya maikrofoni (RECORD_AUDIO) inahitajika"
            SpeechRecognizer.ERROR_NETWORK -> "Hitilafu ya mtandao wakati wa kutafsiri sauti"
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Muda wa mtandao umekwisha"
            SpeechRecognizer.ERROR_NO_MATCH -> "Hakuna maneno yaliyotambuliwa, jaribu tena"
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Mfumo wa sauti unashughulika, subiri kidogo"
            SpeechRecognizer.ERROR_SERVER -> "Hitilafu ya seva ya kutafsiri sauti"
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Hakuna sauti iliyosikika kwa muda"
            else -> "Hitilafu isiyojulikana ya sauti ($error)"
        }

        // On timeout or no match in continuous mode, we can keep ready
        if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
            _statusMessage.value = "Tulia kidogo au endelea kuzungumza..."
            if (_isListening.value && continuousMode) {
                // Restart listening
                try {
                    startListening(currentLanguage)
                } catch (e: Exception) {
                    _isListening.value = false
                }
            }
        } else {
            _errorMessage.value = message
            _isListening.value = false
        }
    }

    override fun onResults(results: Bundle?) {
        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        val bestText = matches?.firstOrNull()?.trim()

        if (!bestText.isNullOrBlank()) {
            val current = _confirmedTranscript.value
            val separator = if (current.isBlank()) "" else " "
            _confirmedTranscript.value = "$current$separator$bestText".trim()
        }

        _partialTranscript.value = ""

        if (_isListening.value && continuousMode) {
            // Auto restart for continuous stream capture during meetings
            try {
                startListening(currentLanguage)
            } catch (e: Exception) {
                _isListening.value = false
            }
        }
    }

    override fun onPartialResults(partialResults: Bundle?) {
        val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        val partial = matches?.firstOrNull() ?: ""
        _partialTranscript.value = partial
    }

    override fun onEvent(eventType: Int, params: Bundle?) {}
}
