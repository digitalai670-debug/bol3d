package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Locale

data class LanguageOption(
    val code: String,
    val name: String,
    val nativeName: String,
    val badge: String,
    val localeTag: String,
    val sampleGreeting: String,
) {
    fun toLocale(): Locale = Locale.forLanguageTag(localeTag)
}

object SupportedLanguages {
    val ALL: List<LanguageOption> = listOf(
        LanguageOption("ur", "Urdu", "اردو", "PK", "ur-PK", "Assalam o Alaikum, aap kaise hain?"),
        LanguageOption("en", "English", "English", "US", "en-US", "Hey! Can you hear me clearly in your language?"),
        LanguageOption("ar", "Arabic", "العربية", "SA", "ar-SA", "مرحباً، كيف حالك اليوم؟"),
        LanguageOption("pa", "Punjabi", "پنجابی / ਪੰਜਾਬੀ", "PK", "pa-IN", "Sat Sri Akal, tusi kiven ho?"),
        LanguageOption("hi", "Hindi", "हिन्दी", "IN", "hi-IN", "Namaste, aaj aap kaise hain?"),
        LanguageOption("es", "Spanish", "Español", "ES", "es-ES", "Hola, ¿cómo estás hoy?"),
        LanguageOption("fr", "French", "Français", "FR", "fr-FR", "Bonjour, comment allez-vous aujourd'hui ?"),
        LanguageOption("de", "German", "Deutsch", "DE", "de-DE", "Hallo, wie geht es dir heute?"),
        LanguageOption("tr", "Turkish", "Türkçe", "TR", "tr-TR", "Merhaba, bugün nasılsın?"),
        LanguageOption("zh", "Mandarin", "中文", "CN", "zh-CN", "你好，你今天好吗？"),
        LanguageOption("ja", "Japanese", "日本語", "JP", "ja-JP", "こんにちは、お元気ですか？"),
    )

    fun byCode(code: String): LanguageOption =
        ALL.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: ALL.first()
}

enum class AvatarStyle(val displayName: String, val roleLabel: String) {
    MALE("Zain", "Male 3D"),
    FEMALE("Aisha", "Female 3D");

    companion object {
        fun fromRaw(raw: String?): AvatarStyle =
            entries.firstOrNull { it.name == raw } ?: FEMALE
    }
}

enum class RoomMode {
    LIVE_ROOM,
    SOLO_TEST;

    companion object {
        fun fromRaw(raw: String?): RoomMode =
            entries.firstOrNull { it.name == raw } ?: SOLO_TEST
    }
}

enum class RoomStatus {
    WAITING,
    ACTIVE,
    ENDED;

    companion object {
        fun fromRaw(raw: String?): RoomStatus =
            entries.firstOrNull { it.name == raw } ?: WAITING
    }
}

enum class CallPhase {
    READY,
    WAITING_PARTNER,
    LISTENING,
    TRANSLATING,
    SPEAKING,
    MUTED,
}

enum class VisemeType {
    REST,
    AA,   // Open jaw: a, aa, ah
    EE,   // Wide smile: e, i, y
    OH,   // Rounded open: o, aw
    UU,   // Tight pucker: u, w, oo
    FV,   // Lower lip bite: f, v
    MBP,  // Closed pressed lips: m, b, p
    TH,   // Slight teeth gap: t, d, s, z, n, l
}

data class VisemeState(
    val type: VisemeType = VisemeType.REST,
    val mouthOpen: Float = 0.04f,
    val mouthWidth: Float = 0.50f,
    val lipRound: Float = 0.0f,
    val smile: Float = 0.25f,
    val browRaise: Float = 0.0f,
    val audioLevel: Float = 0.0f,
    val spectrum: List<Float> = List(14) { 0.08f },
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val spokenLanguage: String = "ur",
    val targetLanguage: String = "en",
    val avatarStyle: String = AvatarStyle.FEMALE.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CallRoom(
    @DocumentId val id: String = "",
    val roomCode: String = "",
    val hostId: String = "",
    val guestId: String? = null,
    val memberUids: List<String> = emptyList(),
    val hostName: String = "",
    val guestName: String? = null,
    val hostSpokenLang: String = "ur",
    val hostTargetLang: String = "en",
    val guestSpokenLang: String? = null,
    val guestTargetLang: String? = null,
    val hostAvatar: String = AvatarStyle.FEMALE.name,
    val guestAvatar: String? = null,
    val mode: String = RoomMode.SOLO_TEST.name,
    val status: String = RoomStatus.ACTIVE.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Utterance(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderAvatar: String = AvatarStyle.FEMALE.name,
    val memberUids: List<String> = emptyList(),
    val sourceLang: String = "ur",
    val targetLang: String = "en",
    val originalText: String = "",
    val translatedText: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
