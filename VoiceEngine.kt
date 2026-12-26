package com.example.novaaiagent.platform.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.novaaiagent.domain.model.AppLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

class VoiceEngine(context: Context) : TextToSpeech.OnInitListener {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady: Boolean = false

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _transcript = MutableStateFlow("")
    val transcript: StateFlow<String> = _transcript.asStateFlow()

    private val _statusMessage = MutableStateFlow("")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    init {
        tts = TextToSpeech(appContext, this)
    }

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        if (ttsReady) {
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    mainHandler.post { _isSpeaking.value = true }
                }

                override fun onDone(utteranceId: String?) {
                    mainHandler.post { _isSpeaking.value = false }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    mainHandler.post { _isSpeaking.value = false }
                }
            })
        }
    }

    fun startListening(language: AppLanguage) {
        stopSpeaking() // barge-in: interrupt assistant immediately
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            _statusMessage.value = if (language == AppLanguage.FA) {
                "سرویس تشخیص گفتار (SpeechRecognizer) روی این دستگاه در دسترس نیست."
            } else {
                "Speech recognition service is not available on this device."
            }
            return
        }
        mainHandler.post {
            speechRecognizer?.destroy()
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _isListening.value = true
                        _statusMessage.value = if (language == AppLanguage.FA) "در حال شنیدن…" else "Listening…"
                    }
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {
                        _isListening.value = false
                    }
                    override fun onError(error: Int) {
                        _isListening.value = false
                        _statusMessage.value = mapSpeechError(error, language)
                    }
                    override fun onResults(results: Bundle?) {
                        _isListening.value = false
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        _transcript.value = matches?.firstOrNull().orEmpty()
                        _statusMessage.value = if (language == AppLanguage.FA) "گفتار دریافت شد." else "Speech recognized."
                    }
                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        if (!partial.isNullOrEmpty()) {
                            _transcript.value = partial.first()
                        }
                    }
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }
            val localeTag = if (language == AppLanguage.FA) "fa-IR" else "en-US"
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            }
            speechRecognizer?.startListening(intent)
        }
    }

    fun stopListening() {
        mainHandler.post {
            speechRecognizer?.stopListening()
            _isListening.value = false
        }
    }

    fun speak(text: String, language: AppLanguage) {
        if (!ttsReady || text.isBlank()) return
        val locale = if (language == AppLanguage.FA) Locale("fa", "IR") else Locale.US
        tts?.language = locale
        tts?.speak(text.take(1200), TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
    }

    fun stopSpeaking() {
        tts?.stop()
        mainHandler.post { _isSpeaking.value = false }
    }

    fun release() {
        stopListening()
        stopSpeaking()
        mainHandler.post {
            speechRecognizer?.destroy()
            speechRecognizer = null
        }
        tts?.shutdown()
        tts = null
        ttsReady = false
    }

    companion object {
        fun mapSpeechError(code: Int, language: AppLanguage): String {
            return when (code) {
                SpeechRecognizer.ERROR_AUDIO -> if (language == AppLanguage.FA) "خطای ضبط صدا از میکروفون." else "Microphone audio error."
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> if (language == AppLanguage.FA) "مجوز میکروفون داده نشده است." else "Microphone permission denied."
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> if (language == AppLanguage.FA) "خطای شبکه در تشخیص گفتار." else "Network error during speech recognition."
                SpeechRecognizer.ERROR_NO_MATCH -> if (language == AppLanguage.FA) "صدایی تشخیص داده نشد." else "No speech match found."
                else -> if (language == AppLanguage.FA) "خطای تشخیص گفتار ($code)." else "Speech recognition error ($code)."
            }
        }
    }
}
