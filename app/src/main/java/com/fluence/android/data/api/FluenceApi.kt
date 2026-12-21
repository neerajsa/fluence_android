package com.fluence.android.data.api

import com.fluence.android.media.capture.WavClip
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import okhttp3.Call
import okhttp3.Callback
import okhttp3.ConnectionPool
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

class ApiException(val status: Int, message: String) : IOException(message)

fun parseServerUrl(value: String, allowHttp: Boolean): HttpUrl? =
    value.trim().toHttpUrlOrNull()?.takeIf {
        (it.isHttps || allowHttp) && it.username.isEmpty() && it.password.isEmpty() &&
            it.query == null && it.fragment == null
    }?.let { if (it.encodedPath.endsWith("/")) it else it.newBuilder().addPathSegment("").build() }

@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
class FluenceApi(client: OkHttpClient, private val base: HttpUrl) {
    // Avoid reusing idle HTTP/1 sockets closed by the local Next.js host during capture.
    private val client = if (base.isHttps) client else client.newBuilder()
        .connectionPool(ConnectionPool(0, 1, TimeUnit.SECONDS))
        .build()

    suspend fun launch(config: SessionConfig): SessionOpening {
        // Optional Zod strings accept omission, not JSON null.
        val requestJson = kotlinx.serialization.json.Json(wireJson) { explicitNulls = false }
        return call("sessions", body = requestJson.encodeToString(config).toRequestBody(jsonType))
    }

    suspend fun listSessions(): SessionListResponse = call("sessions")

    suspend fun getSessionDetail(sessionId: String): SessionDetailResponse = call("sessions", sessionId)

    suspend fun turn(sessionId: String, wav: WavClip): TurnResponse = call(
        "sessions", sessionId, "turns", body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("audioFile", "turn.wav", wav.bytes.toRequestBody(wavType))
            .addFormDataPart("durationMs", wav.durationMs.toString())
            .addFormDataPart("mimeType", "audio/wav")
            .build(),
    )

    suspend fun hint(sessionId: String, level: Int): HintResponse =
        call("sessions", sessionId, "hint", body = wireJson.encodeToString(HintRequest(level)).toRequestBody(jsonType))

    suspend fun feedback(turnId: String): Feedback = call("turns", turnId, "feedback", body = emptyBody)
    suspend fun complete(sessionId: String): CompleteResponse = call("sessions", sessionId, "complete", body = emptyBody)
    suspend fun report(sessionId: String): ReportResponse = call("report", sessionId)
    suspend fun reviewQueue(): ReviewQueue = call("review", "queue")
    suspend fun enrollVocabulary(entry: VocabularyEntry, sessionId: String): ReviewItemResponse =
        call("review", "items", body = wireJson.encodeToString(ReviewEnrollment(entry, sessionId)).toRequestBody(jsonType))
    suspend fun gradeReview(itemId: String, grade: ReviewGrade): ReviewItemResponse =
        call("review", "items", itemId, "grade", body = wireJson.encodeToString(ReviewGrading(grade)).toRequestBody(jsonType))
    suspend fun mistakes(): MistakeList = call("mistakes")
    suspend fun enrollMistake(mistakeId: String): ReviewItemResponse =
        call("mistakes", mistakeId, "review", body = emptyBody)

    fun playbackUrl(path: String): HttpUrl? {
        val resolved = base.resolve(path) ?: return null
        return resolved.takeIf {
            it.host == base.host && it.port == base.port && it.scheme == base.scheme &&
                it.username.isEmpty() && it.password.isEmpty()
        }
    }

    private suspend inline fun <reified T> call(vararg segments: String, body: RequestBody? = null): T {
        val url = checkNotNull(base.resolve("api/")).newBuilder()
            .apply { segments.forEach { addPathSegment(it) } }.build()
        val request = Request.Builder().url(url).apply { if (body != null) post(body) }.build()
        val response = client.newCall(request).read()
        if (response.code !in 200..299) {
            val error = runCatching { wireJson.decodeFromString<ApiError>(response.body) }.getOrNull()
            throw ApiException(response.code, error?.error ?: "Server request failed (HTTP ${response.code}).")
        }
        return try {
            wireJson.decodeFromString<T>(response.body)
        } catch (error: SerializationException) {
            throw IOException("The server returned an unexpected response.", error)
        }
    }

    private companion object {
        val jsonType = "application/json".toMediaType()
        val wavType = "audio/wav".toMediaType()
        val emptyBody = ByteArray(0).toRequestBody()
    }
}

private data class WireResponse(val code: Int, val body: String)

private suspend fun Call.read(): WireResponse = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) = continuation.resumeWithException(e)

        override fun onResponse(call: Call, response: Response) {
            val result = runCatching { response.use { WireResponse(it.code, it.body?.string().orEmpty()) } }
            continuation.resumeWith(result)
        }
    })
}
