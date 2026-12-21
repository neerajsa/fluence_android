package com.fluence.android.data.api

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonClassDiscriminator

@Serializable
data class ReviewQueue(val items: List<ReviewItem>, val dueCount: Int, val totalCount: Int)

@Serializable
data class ReviewItemResponse(val item: ReviewItem)

@Serializable
data class ReviewItem(val id: String, val source: ReviewSource, val schedule: ReviewSchedule)

@Serializable
data class ReviewSchedule(val box: Int, val dueAt: String, val intervalDays: Int)

@Serializable
@OptIn(ExperimentalSerializationApi::class)
@JsonClassDiscriminator("sourceType")
sealed interface ReviewSource {
    @Serializable
    @SerialName("vocabulary")
    data class Vocabulary(val entry: VocabularyEntry) : ReviewSource

    @Serializable
    @SerialName("mistake")
    data class Mistake(val prompt: DisplayText, val answer: DisplayText, val explanation: DisplayText) : ReviewSource
}

@Serializable
enum class ReviewGrade {
    @SerialName("again") AGAIN,
    @SerialName("good") GOOD,
}

@Serializable
internal data class ReviewEnrollment(val entry: VocabularyEntry, val originSessionId: String)

@Serializable
internal data class ReviewGrading(val grade: ReviewGrade)

@Serializable
data class MistakeList(val mistakes: List<MistakeRecord>)

@Serializable
data class MistakeRecord(
    val id: String,
    val type: String,
    val sourceText: DisplayText,
    val replacementText: DisplayText,
    val explanation: DisplayText,
    val occurrenceCount: Int,
    val lastSeenAt: String,
    val lastOccurrence: MistakeOccurrence,
)

@Serializable
data class MistakeOccurrence(val sessionId: String)
