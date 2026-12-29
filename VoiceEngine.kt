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

data class VoiceAvailability(
    val network: Boolean = false,
    val internet: Boolean = false,
    val speech: Boolean = false,
    val tts: Boolean = false
)

class VoiceEngine(context: Context) : TextToSpeech.OnInitListener {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady: Boolean = false

    private val _availability = MutableStateFlow(VoiceAvailability())
    val availability: StateFlow<VoiceAvailability> = _availability.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _transcript = MutableStateFlow("")
    val transcript: StateFlow<String> = _transcript.asStateFlow()

    private val _finalTranscript = MutableStateFlow<String?>(null)
    val finalTranscript: StateFlow<String?> = _finalTranscript.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val _statusMessage = MutableStateFlow("")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    private val _diagnosticFa = MutableStateFlow("")
    val diagnosticFa: StateFlow<String> = _diagnosticFa.asStateFlow()

    private val _diagnosticEn = MutableStateFlow("")
    val diagnosticEn: StateFlow<String> = _diagnosticEn.asStateFlow()

    init {
        tts = TextToSpeech(appContext, this)
        refreshDiagnostics(AppLanguage.FA)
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
        refreshDiagnostics(AppLanguage.FA)
    }

    fun refreshDiagnostics(language: AppLanguage) {
        val sttOk = SpeechRecognizer.isRecognitionAvailable(appContext)
        val locale = if (language == AppLanguage.FA) Locale("fa", "IR") else Locale.US
        val ttsLangCode = if (ttsReady) tts?.isLanguageAvailable(locale) ?: TextToSpeech.LANG_MISSING_DATA else TextToSpeech.LANG_MISSING_DATA
        val ttsOk = ttsLangCode >= TextToSpeech.LANG_AVAILABLE
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        _availability.value = VoiceAvailability(
            network = caps != null,
            internet = caps?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true,
            speech = sttOk,
            tts = ttsOk
        )

        _diagnosticFa.value = buildString {
            if (!sttOk) append("سرویس SpeechRecognizer روی این دستگاه در دسترس نیست (سرویس صوتی گوگل را نصب/فعال کنید).")
            if (!ttsOk) {
                if (isNotEmpty()) append(" ")
                append("بسته زبان صوتی TTS برای ${if (language == AppLanguage.FA) "فارسی" else "انگلیسی"} نصب نیست.")
            }
        }
        _diagnosticEn.value = buildString {
            if (!sttOk) append("SpeechRecognizer is unavailable on this device (install/enable Google Speech Services).")
            if (!ttsOk) {
                if (isNotEmpty()) append(" ")
                append("TTS voice pack for ${if (language == AppLanguage.FA) "Persian" else "English"} is missing.")
            }
        }
    }

    fun startListening(language: AppLanguage) {
        stopSpeaking() // barge-in
        refreshDiagnostics(language)
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            _statusMessage.value = if (language == AppLanguage.FA) {
                "سرویس تشخیص گفتار (SpeechRecognizer) روی این دستگاه در دسترس نیست."
            } else {
                "Speech recognition service is not available on this device."
            }
            return
        }
        mainHandler.post {
            _transcript.value = ""
            _finalTranscript.value = null
            _rmsLevel.value = 0.08f
            speechRecognizer?.destroy()
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _isListening.value = true
                        _statusMessage.value = if (language == AppLanguage.FA) "در حال شنیدن…" else "Listening…"
                    }

                    override fun onBeginningOfSpeech() {
                        _isListening.value = true
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                        _rmsLevel.value = normalized
                    }

                    override fun onBufferReceived(buffer: ByteArray?) {}

                    override fun onEndOfSpeech() {
                        _isListening.value = false
                        _rmsLevel.value = 0f
                    }

                    override fun onError(error: Int) {
                        _isListening.value = false
                        _rmsLevel.value = 0f
                        _statusMessage.value = mapSpeechError(error, language)
                    }

                    override fun onResults(results: Bundle?) {
                        _isListening.value = false
                        _rmsLevel.value = 0f
                        val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            .orEmpty()
                            .trim()
                        _transcript.value = text
                        if (text.isNotEmpty()) {
                            _finalTranscript.value = text
                            _statusMessage.value = if (language == AppLanguage.FA) "گفتار دریافت شد؛ در حال ارسال…" else "Speech recognized; sending…"
                        } else {
                            _statusMessage.value = if (language == AppLanguage.FA) "صدایی تشخیص داده نشد." else "No speech detected."
                        }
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
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            speechRecognizer?.startListening(intent)
        }
    }

    fun consumeFinalTranscript() {
        _finalTranscript.value = null
    }

    fun stopListening() {
        mainHandler.post {
            speechRecognizer?.stopListening()
            _isListening.value = false
            _rmsLevel.value = 0f
        }
    }

    fun speak(text: String, language: AppLanguage) {
        if (!ttsReady || text.isBlank()) return
        val locale = if (language == AppLanguage.FA) Locale("fa", "IR") else Locale.US
        val result = tts?.setLanguage(locale) ?: TextToSpeech.LANG_MISSING_DATA
        if (result < TextToSpeech.LANG_AVAILABLE) {
            refreshDiagnostics(language)
            return
        }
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
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> if (language == AppLanguage.FA) "زمان انتظار صحبت تمام شد." else "Speech timeout."
                else -> if (language == AppLanguage.FA) "خطای تشخیص گفتار ($code)." else "Speech recognition error ($code)."
            }
        }
    }
}
