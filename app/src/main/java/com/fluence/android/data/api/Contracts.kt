package com.fluence.android.data.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

val wireJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    classDiscriminator = "status"
}

@Serializable
data class SessionConfig(
    val scenarioSource: String,
    val scenarioSlug: String? = null,
    val customScenarioText: String? = null,
    val difficulty: Int = 4,
    val interactionStyle: String = "supportive",
    val targetLanguageTag: String = "ko-KR",
    val uiLanguageTag: String = "en-US",
    val textModel: String = "gpt-5.6-luna",
    val speechToTextModel: String = "gpt-4o-mini-transcribe",
    val textToSpeechModel: String = "gpt-4o-mini-tts",
)

@Serializable
data class SessionOpening(
    val sessionId: String,
    val assistantOpeningUtterances: List<Utterance>,
    val assistantAudio: List<AudioAsset>,
    val vocabulary: List<VocabularyEntry> = emptyList(),
)

@Serializable
data class Utterance(
    val languageTag: String,
    val text: String,
    val tokenGlosses: List<TokenGloss> = emptyList(),
)

@Serializable
data class TokenGloss(val token: String, val gloss: String)

@Serializable
data class AudioAsset(val playbackUrl: String? = null)

@Serializable
data class VocabularyEntry(
    val text: String,
    val translation: String,
    val category: String = "phrase",
    val tokenGlosses: List<TokenGloss> = emptyList(),
)

@Serializable
data class SessionListResponse(val sessions: List<HistorySession>)

@Serializable
data class HistorySession(
    val id: String,
    val scenarioTitle: String,
    val createdAt: String,
    val status: SessionStatus,
    val config: SessionConfig,
    val vocabulary: List<VocabularyEntry> = emptyList(),
)

@Serializable
data class SessionDetailResponse(val session: SessionDetail, val turns: List<TurnPayload>)

@Serializable
data class SessionDetail(
    val id: String,
    val createdAt: String,
    val updatedAt: String,
    val status: SessionStatus,
    val config: SessionConfig,
    val scenarioTitle: String,
    val openingUtterances: List<Utterance>,
    val openingAudio: List<AudioAsset>,
    val vocabulary: List<VocabularyEntry> = emptyList(),
)

@Serializable
enum class SessionStatus {
    @SerialName("active") ACTIVE,
    @SerialName("report_pending") REPORT_PENDING,
    @SerialName("completed") COMPLETED,
}

@Serializable
data class TurnResponse(val turnPayload: TurnPayload)

@Serializable
data class TurnPayload(
    val id: String,
    val turnIndex: Int,
    val userUtterance: Utterance,
    val userTranslation: Utterance,
    val corrections: List<Correction>,
    val assistantUtterances: List<Utterance>,
    val assistantAudio: List<AudioAsset>,
    val audio: TurnAudio,
    val feedbackSummary: Feedback?,
)

@Serializable
data class TurnAudio(val userRecording: AudioAsset)

@Serializable
data class Correction(val type: String, val sourceText: String, val replacementText: String, val explanation: String)

@Serializable
data class HintRequest(val currentLevel: Int = 0)

@Serializable
data class HintResponse(val hint: Hint, val hasMore: Boolean)

@Serializable
data class Hint(
    val level: Int,
    val kind: String,
    val title: String,
    val content: String,
    val supportPhrases: List<DisplayText> = emptyList(),
    val contentTokenGlosses: List<TokenGloss> = emptyList(),
)

@Serializable
data class DisplayText(val text: String, val tokenGlosses: List<TokenGloss> = emptyList())

@Serializable
data class Feedback(
    val scores: Scores,
    val highlights: List<Highlight>,
    val insight: String,
    val practiceDrill: String,
    val listenUrl: String? = null,
    val pronunciationAssessment: Pronunciation? = null,
)

@Serializable
data class Scores(
    val accuracy: Double?,
    val fluency: Double?,
    val pronunciation: Double?,
    val appropriateness: Double?,
)

@Serializable
data class Highlight(val label: String, val score: Double, val detail: String)

@Serializable
data class Pronunciation(
    val overallImpression: String,
    val approximateScore: Double?,
    val flaggedSounds: List<FlaggedSound>,
    val coachingNote: String,
)

@Serializable
data class FlaggedSound(val text: String, val issue: String)

@Serializable
data class CompleteResponse(val status: String, val pollAfterMs: Long)

@Serializable
sealed interface ReportResponse {
    @Serializable @SerialName("report_pending")
    data class Pending(val pollAfterMs: Long) : ReportResponse

    @Serializable @SerialName("completed")
    data class Completed(val report: Report) : ReportResponse
}

@Serializable
data class Report(
    val overall: Overall,
    val rubric: List<RubricItem>,
    val strengths: List<DisplayText>,
    val growthAreas: List<DisplayText>,
    val nextSteps: List<DisplayText>,
    val sessionExamples: List<ReportExample>,
)

@Serializable
data class Overall(val label: String, val score: Double, val summary: DisplayText)

@Serializable
data class RubricItem(val category: String, val score: Double, val rationale: DisplayText)

@Serializable
data class ReportExample(val original: DisplayText, val improved: DisplayText, val explanation: DisplayText)

@Serializable
data class ApiError(val error: String)
