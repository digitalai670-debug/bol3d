package com.example.data

import android.util.Log
import com.example.model.LanguageOption
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class TranslationResult(
    val originalText: String,
    val translatedText: String,
)

class GeminiTranslationService {
    private val translationSchema = Schema.obj(
        properties = mapOf(
            "originalText" to Schema.string(description = "Exact transcription of what the speaker said in the source language"),
            "translatedText" to Schema.string(description = "Natural, conversational spoken translation in the target language"),
        )
    )

    private fun jsonConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = translationSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun textConfig(level: ThinkingLevel) = generationConfig {
        temperature = 0.25f
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryJsonModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = jsonConfig(ThinkingLevel.LOW),
            systemInstruction = content {
                text(SYSTEM_TRANSLATE_JSON)
            },
        )
    }

    private val fallbackJsonModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = jsonConfig(ThinkingLevel.MINIMAL),
            systemInstruction = content {
                text(SYSTEM_TRANSLATE_JSON)
            },
        )
    }

    private val primaryStreamModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = textConfig(ThinkingLevel.LOW),
            systemInstruction = content {
                text(SYSTEM_TRANSLATE_STREAM)
            },
        )
    }

    private val fallbackStreamModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = textConfig(ThinkingLevel.MINIMAL),
            systemInstruction = content {
                text(SYSTEM_TRANSLATE_STREAM)
            },
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_REGEX.containsMatchIn(message) ||
                TRANSIENT_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model transient failure; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun translateAudioWav(
        wavBytes: ByteArray,
        sourceLang: LanguageOption,
        targetLang: LanguageOption,
    ): TranslationResult {
        require(wavBytes.size < MAX_INLINE_AUDIO_BYTES) {
            "Audio clip is too large. Please record a shorter phrase."
        }
        val prompt = content {
            inlineData(wavBytes, "audio/wav")
            text(
                "Listen carefully to this speaker. Transcribe exactly what they said in ${sourceLang.name} " +
                    "(if they actually spoke another language, detect and transcribe accurately), then translate it " +
                    "into natural conversational ${targetLang.name} suitable to be spoken aloud by a 3D avatar."
            )
        }
        val jsonText = runWithFallback(primaryJsonModel, fallbackJsonModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }
        if (jsonText.isBlank()) {
            throw IllegalStateException("Translation returned an empty response.")
        }
        val cleanedJson = stripJsonCodeFences(jsonText)
        val parsed = try {
            JSONObject(cleanedJson)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse translation JSON: $cleanedJson", e)
            throw IllegalStateException("Could not read translation response. Please try again.", e)
        }
        val original = parsed.optString("originalText").trim()
        val translated = parsed.optString("translatedText").trim()
        if (original.isBlank() && translated.isBlank()) {
            throw IllegalStateException("No speech was detected in the recording.")
        }
        return TranslationResult(
            originalText = original.ifBlank { "(Voice message)" },
            translatedText = translated.ifBlank { original },
        )
    }

    private fun stripJsonCodeFences(raw: String): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("```")) return trimmed
        return trimmed
            .removePrefix("```json")
            .removePrefix("```JSON")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
    }

    fun streamTextTranslation(
        sourceText: String,
        sourceLang: LanguageOption,
        targetLang: LanguageOption,
    ): Flow<String> = flow {
        val clean = sourceText.trim()
        require(clean.isNotEmpty()) { "Enter a phrase to translate." }
        val prompt = "Source language: ${sourceLang.name}\nTarget language: ${targetLang.name}\nText: $clean"
        try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                val acc = StringBuilder()
                primaryStreamModel.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        acc.append(delta)
                        emit(acc.toString().trim())
                    }
                }
                if (acc.isBlank()) {
                    throw IllegalStateException("Translation stream returned empty text.")
                }
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary stream timed out; falling back", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                val acc = StringBuilder()
                fallbackStreamModel.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        acc.append(delta)
                        emit(acc.toString().trim())
                    }
                }
                if (acc.isBlank()) {
                    throw IllegalStateException("Translation stream returned empty text.")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary stream transient error; falling back", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                val acc = StringBuilder()
                fallbackStreamModel.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        acc.append(delta)
                        emit(acc.toString().trim())
                    }
                }
                if (acc.isBlank()) {
                    throw IllegalStateException("Translation stream returned empty text.")
                }
            }
        }
    }

    private companion object {
        const val TAG = "GeminiTranslate"
        const val PRIMARY_MODEL = "gemini-4-hydrogen"
        const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        const val PRIMARY_TIMEOUT_MS = 25_000L
        const val FALLBACK_TIMEOUT_MS = 35_000L
        const val MAX_INLINE_AUDIO_BYTES = 18 * 1024 * 1024

        const val SYSTEM_TRANSLATE_JSON =
            "You are Bol3D, a real-time speech-to-speech translator. " +
                "Return accurate transcription and natural conversational translation in the requested target language. " +
                "Use native script for Urdu, Arabic, Hindi, Punjabi, Chinese, and Japanese. " +
                "Never add commentary or extra explanations."

        const val SYSTEM_TRANSLATE_STREAM =
            "You are Bol3D, a real-time spoken translator. " +
                "Output ONLY the natural conversational translation in the target language using native script when appropriate. " +
                "Do not add quotes, labels, explanations, or transliteration."

        val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
        val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
        val TRANSIENT_PHRASES = listOf(
            "unavailable", "overloaded", "high demand",
            "resource exhausted", "resource_exhausted",
            "quota", "rate limit", "too many requests", "deadline exceeded",
        )
    }
}
