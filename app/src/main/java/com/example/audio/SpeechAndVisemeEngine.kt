package com.example.audio

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.model.AvatarStyle
import com.example.model.LanguageOption
import com.example.model.VisemeState
import com.example.model.VisemeType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.sin

class SpeechAndVisemeEngine(
    context: Context,
    private val scope: CoroutineScope,
) : TextToSpeech.OnInitListener {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = TextToSpeech(appContext, this)
    private var ttsReady = false
    private var visemeJob: Job? = null

    private val _visemeState = MutableStateFlow(VisemeState())
    val visemeState: StateFlow<VisemeState> = _visemeState.asStateFlow()

    private val _speaking = MutableStateFlow(false)
    val speaking: StateFlow<Boolean> = _speaking.asStateFlow()

    private val _ttsNotice = MutableStateFlow<String?>(null)
    val ttsNotice: StateFlow<String?> = _ttsNotice.asStateFlow()

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            ttsReady = true
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _speaking.value = true
                }

                override fun onDone(utteranceId: String?) {
                    // Let viseme animation glide smoothly back to rest.
                    _speaking.value = false
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    _speaking.value = false
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    Log.w(TAG, "TTS error code=$errorCode for utterance=$utteranceId")
                    _speaking.value = false
                }

                override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                    // Keep active lip-sync energy aligned to live speech boundary ticks.
                    if (_speaking.value) {
                        val current = _visemeState.value
                        _visemeState.value = current.copy(audioLevel = maxOf(current.audioLevel, 0.72f))
                    }
                }
            })
        } else {
            Log.w(TAG, "TextToSpeech init failed with status=$status")
            ttsReady = false
        }
    }

    fun speakAndAnimate(
        text: String,
        language: LanguageOption,
        avatarStyle: AvatarStyle,
        onFinished: () -> Unit = {},
    ) {
        val clean = text.trim()
        if (clean.isEmpty()) {
            onFinished()
            return
        }

        visemeJob?.cancel()
        _ttsNotice.value = null
        val utteranceId = "bol3d-${UUID.randomUUID()}"

        // Start TTS audio with gender-appropriate pitch & crisp conversational rate
        var audioDispatched = false
        if (ttsReady) {
            val engine = tts
            if (engine != null) {
                val targetLocale = language.toLocale()
                val availability = try {
                    engine.setLanguage(targetLocale)
                } catch (e: Exception) {
                    Log.w(TAG, "TTS setLanguage failed for ${language.localeTag}", e)
                    TextToSpeech.LANG_NOT_SUPPORTED
                }
                if (availability == TextToSpeech.LANG_MISSING_DATA || availability == TextToSpeech.LANG_NOT_SUPPORTED) {
                    _ttsNotice.value = "${language.name} voice pack unavailable on device; playing lip-sync preview."
                    try {
                        engine.setLanguage(Locale.US)
                    } catch (_: Exception) {
                    }
                } else {
                    try {
                        engine.setPitch(if (avatarStyle == AvatarStyle.MALE) 0.92f else 1.12f)
                        engine.setSpeechRate(0.98f)
                        val res = engine.speak(clean, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
                        audioDispatched = res == TextToSpeech.SUCCESS
                        if (!audioDispatched) {
                            _ttsNotice.value = "Audio playback unavailable; showing lip-sync animation."
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "TTS speak failed", e)
                        _ttsNotice.value = "Audio playback unavailable; showing lip-sync animation."
                    }
                }
            }
        } else {
            _ttsNotice.value = "Voice synthesizer initializing; playing lip-sync animation."
        }

        // Drive synchronized 60fps phoneme viseme animation for the translated utterance
        val sequence = buildVisemeSequence(clean)
        _speaking.value = true
        visemeJob = scope.launch(Dispatchers.Default) {
            val startMs = System.currentTimeMillis()
            val estimatedDurationMs = sequence.sumOf { it.durationMs.toLong() }.coerceIn(1100L, 16_000L)
            var currentOpen = 0.04f
            var currentWidth = 0.50f
            var currentRound = 0.0f
            var currentSmile = 0.25f
            var currentBrow = 0.0f
            var idx = 0
            var stepElapsed = 0L

            while (idx < sequence.size) {
                val target = sequence[idx]
                val targetShape = target.type
                val (tOpen, tWidth, tRound, tSmile) = shapeFor(targetShape)
                val pulse = 0.85f + 0.15f * sin((System.currentTimeMillis() - startMs) * 0.028).toFloat()
                val tBrow = if (clean.contains("?") || clean.contains("؟")) 0.45f else (tOpen * 0.22f)

                currentOpen += (tOpen * pulse - currentOpen) * 0.42f
                currentWidth += (tWidth - currentWidth) * 0.36f
                currentRound += (tRound - currentRound) * 0.36f
                currentSmile += (tSmile - currentSmile) * 0.24f
                currentBrow += (tBrow - currentBrow) * 0.16f

                val energy = (currentOpen * 0.95f + currentRound * 0.35f).coerceIn(0.10f, 1.0f)
                val spectrum = List(14) { i ->
                    val centerBias = 1f - abs((i - 6.5f) / 7.5f) * 0.48f
                    val wave = 0.55f + 0.45f * sin((System.currentTimeMillis() * 0.017) + i * 0.7).toFloat()
                    (energy * centerBias * wave).coerceIn(0.08f, 1.0f)
                }

                _visemeState.value = VisemeState(
                    type = targetShape,
                    mouthOpen = currentOpen.coerceIn(0.02f, 1.0f),
                    mouthWidth = currentWidth.coerceIn(0.28f, 0.92f),
                    lipRound = currentRound.coerceIn(0f, 1f),
                    smile = currentSmile.coerceIn(0f, 0.8f),
                    browRaise = currentBrow.coerceIn(0f, 1f),
                    audioLevel = energy,
                    spectrum = spectrum,
                )

                delay(28L)
                stepElapsed += 28L
                if (stepElapsed >= target.durationMs) {
                    stepElapsed = 0L
                    idx++
                }
                // Stop early if TTS was active and has already finished after min estimate
                if (audioDispatched && !_speaking.value && System.currentTimeMillis() - startMs > estimatedDurationMs * 0.65) {
                    break
                }
            }

            // Smooth settle back to gentle neutral smile
            repeat(12) {
                currentOpen += (0.04f - currentOpen) * 0.32f
                currentWidth += (0.50f - currentWidth) * 0.28f
                currentRound += (0.0f - currentRound) * 0.30f
                currentSmile += (0.28f - currentSmile) * 0.22f
                currentBrow += (0.0f - currentBrow) * 0.25f
                _visemeState.value = VisemeState(
                    type = VisemeType.REST,
                    mouthOpen = currentOpen,
                    mouthWidth = currentWidth,
                    lipRound = currentRound,
                    smile = currentSmile,
                    browRaise = currentBrow,
                    audioLevel = (currentOpen * 1.2f).coerceIn(0f, 0.15f),
                    spectrum = List(14) { 0.08f },
                )
                delay(24L)
            }
            _speaking.value = false
            _visemeState.value = VisemeState()
            onFinished()
        }
    }

    fun stop() {
        visemeJob?.cancel()
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        _speaking.value = false
        _visemeState.value = VisemeState()
    }

    fun clearNotice() {
        _ttsNotice.value = null
    }

    fun shutdown() {
        stop()
        try {
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
    }

    private data class VisemeStep(val type: VisemeType, val durationMs: Int)
    private data class ShapeParams(val open: Float, val width: Float, val round: Float, val smile: Float)

    private fun shapeFor(type: VisemeType): ShapeParams = when (type) {
        VisemeType.REST -> ShapeParams(0.04f, 0.50f, 0.0f, 0.28f)
        VisemeType.AA -> ShapeParams(0.86f, 0.56f, 0.12f, 0.18f)
        VisemeType.EE -> ShapeParams(0.38f, 0.78f, 0.0f, 0.58f)
        VisemeType.OH -> ShapeParams(0.68f, 0.40f, 0.82f, 0.08f)
        VisemeType.UU -> ShapeParams(0.34f, 0.30f, 0.95f, 0.0f)
        VisemeType.FV -> ShapeParams(0.18f, 0.56f, 0.08f, 0.15f)
        VisemeType.MBP -> ShapeParams(0.03f, 0.48f, 0.05f, 0.14f)
        VisemeType.TH -> ShapeParams(0.28f, 0.62f, 0.0f, 0.26f)
    }

    private fun buildVisemeSequence(text: String): List<VisemeStep> {
        val steps = mutableListOf<VisemeStep>()
        val isNonLatin = text.any { it.code > 0x0500 }

        if (isNonLatin) {
            // Smooth rhythmic syllable pattern mapped from Unicode characters for Urdu/Arabic/Hindi/Punjabi/CJK
            val cycle = listOf(VisemeType.AA, VisemeType.MBP, VisemeType.EE, VisemeType.TH, VisemeType.OH, VisemeType.UU, VisemeType.AA, VisemeType.FV)
            text.forEachIndexed { i, ch ->
                when {
                    ch.isWhitespace() -> steps.add(VisemeStep(VisemeType.REST, 75))
                    ch == '،' || ch == ',' || ch == '۔' || ch == '.' || ch == '？' || ch == '?' ->
                        steps.add(VisemeStep(VisemeType.REST, 170))
                    else -> {
                        val v = cycle[(ch.code + i) % cycle.size]
                        steps.add(VisemeStep(v, 95))
                    }
                }
            }
        } else {
            text.lowercase(Locale.ROOT).forEach { ch ->
                val step = when (ch) {
                    'a', 'á', 'à', 'â', 'ä' -> VisemeStep(VisemeType.AA, 105)
                    'e', 'i', 'y', 'é', 'í' -> VisemeStep(VisemeType.EE, 95)
                    'o', 'ó', 'ö' -> VisemeStep(VisemeType.OH, 105)
                    'u', 'w', 'ü', 'ú' -> VisemeStep(VisemeType.UU, 100)
                    'f', 'v' -> VisemeStep(VisemeType.FV, 75)
                    'm', 'b', 'p' -> VisemeStep(VisemeType.MBP, 70)
                    ' ' -> VisemeStep(VisemeType.REST, 60)
                    ',', ';', ':' -> VisemeStep(VisemeType.REST, 145)
                    '.', '!', '?' -> VisemeStep(VisemeType.REST, 200)
                    in 'a'..'z' -> VisemeStep(VisemeType.TH, 75)
                    else -> null
                }
                if (step != null) steps.add(step)
            }
        }

        if (steps.isEmpty()) {
            steps.add(VisemeStep(VisemeType.AA, 140))
            steps.add(VisemeStep(VisemeType.EE, 140))
            steps.add(VisemeStep(VisemeType.REST, 120))
        }
        return steps.take(120)
    }

    private companion object {
        const val TAG = "SpeechVisemeEngine"
    }
}
