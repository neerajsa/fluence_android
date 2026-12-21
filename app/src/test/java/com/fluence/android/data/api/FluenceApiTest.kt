package com.fluence.android.data.api

import com.fluence.android.media.capture.encodeWav
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FluenceApiTest {
    private val fixture = wireJson.decodeFromString<JsonObject>(
        checkNotNull(javaClass.getResourceAsStream("/wire-v1.json")).bufferedReader().use { it.readText() },
    )

    private inline fun <reified T> fixture(name: String): T =
        wireJson.decodeFromString(checkNotNull(fixture[name]).toString())

    @Test fun decodesWebDefaultsNullsAndVariants() {
        assertEquals("gpt-5.6-luna", fixture<SessionConfig>("launchRequest").textModel)
        assertTrue(fixture<SessionOpening>("launch").vocabulary.isEmpty())
        val turn = fixture<TurnResponse>("turn").turnPayload
        assertEquals(1, turn.turnIndex)
        assertNull(turn.feedbackSummary)
        assertTrue(fixture<HintResponse>("hint").hasMore)
        val feedback = fixture<Feedback>("feedback")
        assertNull(feedback.scores.pronunciation)
        assertNull(feedback.pronunciationAssessment)
        assertEquals(1000L, fixture<CompleteResponse>("complete").pollAfterMs)
        assertEquals(1000L, (fixture<ReportResponse>("pending") as ReportResponse.Pending).pollAfterMs)
        assertEquals(78.0, (fixture<ReportResponse>("completed") as ReportResponse.Completed).report.overall.score, 0.0)
        assertEquals("Session not found.", fixture<ApiError>("error").error)
    }

    @Test fun sendsPresetConfigWithoutNullsAndUploadsWavMultipart() {
        MockWebServer().use { server ->
            server.enqueue(response("launch"))
            server.enqueue(response("turn"))
            val api = FluenceApi(OkHttpClient(), server.url("/base/"))
            runBlocking {
                val opened = api.launch(SessionConfig(scenarioSource = "preset", scenarioSlug = "cafe-order"))
                assertEquals("fixture-session", opened.sessionId)
                assertNotNull(api.turn(opened.sessionId, encodeWav(ShortArray(16), 16)))
            }
            val launch = server.takeRequest()
            assertEquals("/base/api/sessions", launch.path)
            val config = launch.body.readUtf8()
            assertTrue(config.contains("\"scenarioSlug\":\"cafe-order\""))
            assertFalse(config.contains("customScenarioText"))
            val turn = server.takeRequest()
            assertEquals(0, turn.sequenceNumber)
            assertEquals("/base/api/sessions/fixture-session/turns", turn.path)
            assertTrue(turn.getHeader("Content-Type").orEmpty().startsWith("multipart/form-data;"))
            val body = turn.body.readUtf8()
            assertTrue(body.contains("name=\"audioFile\"; filename=\"turn.wav\""))
            assertTrue(body.contains("Content-Type: audio/wav"))
            assertTrue(body.contains("RIFF"))
            assertTrue(body.contains("name=\"durationMs\""))
            assertTrue(body.contains("name=\"mimeType\""))
        }
    }

    @Test fun accepts202AndPreservesServerErrors() {
        MockWebServer().use { server ->
            server.enqueue(response("pending").setResponseCode(202))
            server.enqueue(response("error").setResponseCode(404))
            val api = FluenceApi(OkHttpClient(), server.url("/"))
            runBlocking {
                assertTrue(api.report("fixture-session") is ReportResponse.Pending)
                val error = runCatching { api.feedback("missing") }.exceptionOrNull() as ApiException
                assertEquals(404, error.status)
                assertEquals("Session not found.", error.message)
            }
        }
    }

    @Test fun opensACompletedReportFromTheServerHistory() {
        MockWebServer().use { server ->
            server.enqueue(response("history"))
            server.enqueue(response("completed"))
            val api = FluenceApi(OkHttpClient(), server.url("/base/"))
            runBlocking {
                val sessions = api.listSessions().sessions
                assertEquals(listOf(SessionStatus.ACTIVE, SessionStatus.COMPLETED), sessions.map { it.status })
                val completed = sessions.last()
                assertEquals("Ordering Coffee", completed.scenarioTitle)
                assertEquals("2026-01-01T00:00:00Z", completed.createdAt)
                assertEquals("coffee", completed.vocabulary.single().tokenGlosses.single().gloss)
                val report = api.report(completed.id) as ReportResponse.Completed
                assertEquals("please give me", report.report.sessionExamples.single().improved.tokenGlosses.single().gloss)
            }
            val history = server.takeRequest()
            assertEquals("GET", history.method)
            assertEquals("/base/api/sessions", history.path)
            val report = server.takeRequest()
            assertEquals("GET", report.method)
            assertEquals("/base/api/report/fixture-session", report.path)
        }
    }

    @Test fun decodesGlossesAndKeepsUnglossedTextUsable() {
        val opening = fixture<SessionOpening>("launch").assistantOpeningUtterances.single()
        assertEquals(listOf(TokenGloss("안녕하세요", "hello")), opening.tokenGlosses)
        val turn = fixture<TurnResponse>("turn").turnPayload
        assertTrue(turn.userUtterance.tokenGlosses.isEmpty())
        val hint = fixture<HintResponse>("hint").hint
        assertEquals("coffee", hint.contentTokenGlosses.single().gloss)
        assertEquals("please give me", hint.supportPhrases.single().tokenGlosses.single().gloss)
    }

    @Test fun validatesAndNormalizesServerUrl() {
        assertEquals("http://localhost:3000/base/", parseServerUrl("http://localhost:3000/base", true).toString())
        assertNull(parseServerUrl("http://localhost:3000", false))
        assertNull(parseServerUrl("https://user:secret@example.test", true))
        assertNull(parseServerUrl("https://example.test/?key=test", true))
    }

    private fun response(name: String) = MockResponse()
        .setHeader("Content-Type", "application/json")
        .setBody(checkNotNull(fixture[name]).toString())
}
