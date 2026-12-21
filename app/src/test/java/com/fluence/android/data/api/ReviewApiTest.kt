package com.fluence.android.data.api

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Test

class ReviewApiTest {
    @Test fun enrollsSessionVocabularyAndUsesServerQueueAndGrades() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(jsonResponse("""{"item":${item(vocabulary, 1)}}""", 201))
            server.enqueue(jsonResponse(
                """{"items":[${item(vocabulary, 1)},${item(mistake, 3)}],"dueCount":2,"totalCount":7}""",
            ))
            server.enqueue(jsonResponse("""{"item":${item(vocabulary, 2)}}"""))
            server.enqueue(jsonResponse("""{"item":${item(mistake, 1)}}"""))
            val api = FluenceApi(OkHttpClient(), server.url("/"))
            val entry = VocabularyEntry("커피", "coffee", "word", listOf(TokenGloss("커피", "coffee")))

            assertEquals(1, api.enrollVocabulary(entry, "session-1").item.schedule.box)
            server.takeRequest().apply {
                assertEquals("POST", method)
                assertEquals("/api/review/items", path)
                assertEquals(
                    wireJson.decodeFromString<JsonObject>("""{"entry":$entryJson,"originSessionId":"session-1"}"""),
                    wireJson.decodeFromString<JsonObject>(body.readUtf8()),
                )
            }
            val queue = api.reviewQueue()
            assertEquals(2, queue.dueCount)
            assertEquals(7, queue.totalCount)
            assertEquals(entry, (queue.items[0].source as ReviewSource.Vocabulary).entry)
            assertEquals("저는 학생이에요.", (queue.items[1].source as ReviewSource.Mistake).answer.text)
            server.takeRequest().apply {
                assertEquals("GET", method)
                assertEquals("/api/review/queue", path)
            }
            assertEquals(2, api.gradeReview("card/1", ReviewGrade.GOOD).item.schedule.box)
            server.takeRequest().apply {
                assertEquals("POST", method)
                assertEquals("/api/review/items/card%2F1/grade", path)
                assertEquals("""{"grade":"good"}""", body.readUtf8())
            }
            assertEquals(1, api.gradeReview("card-2", ReviewGrade.AGAIN).item.schedule.box)
            assertEquals("""{"grade":"again"}""", server.takeRequest().body.readUtf8())
        }
    }

    @Test fun listsAndEnrollsServerMistakes() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(jsonResponse(
                """{"mistakes":[{"id":"mistake-1","type":"grammar","sourceText":{"text":"저는 학생."},
                    "replacementText":{"text":"저는 학생이에요."},"explanation":{"text":"Use a polite ending."},
                    "occurrenceCount":3,"lastSeenAt":"2026-01-01T00:00:00.000Z",
                    "lastOccurrence":{"sessionId":"session-1"}}]}""",
            ))
            server.enqueue(jsonResponse("""{"item":${item(mistake, 1)}}""", 201))
            val api = FluenceApi(OkHttpClient(), server.url("/"))

            val record = api.mistakes().mistakes.single()
            assertEquals(3, record.occurrenceCount)
            assertEquals("session-1", record.lastOccurrence.sessionId)
            assertEquals("저는 학생이에요.", record.replacementText.text)
            server.takeRequest().apply {
                assertEquals("GET", method)
                assertEquals("/api/mistakes", path)
            }
            assertEquals(1, api.enrollMistake(record.id).item.schedule.box)
            val request = server.takeRequest()
            assertEquals("POST", request.method)
            assertEquals("/api/mistakes/mistake-1/review", request.path)
            assertEquals(0L, request.bodySize)
        }
    }

    private val entryJson = """{"text":"커피","translation":"coffee","category":"word","tokenGlosses":[{"token":"커피","gloss":"coffee"}]}"""
    private val vocabulary = """{"sourceType":"vocabulary","entry":$entryJson,"originSessionId":"session-1"}"""
    private val mistake = """{"sourceType":"mistake","mistakeId":"mistake-1","prompt":{"text":"저는 학생."},
        "answer":{"text":"저는 학생이에요."},"explanation":{"text":"Use a polite ending."}}"""

    private fun item(source: String, box: Int) =
        """{"id":"card","source":$source,"schedule":{"box":$box,"dueAt":"2026-01-01T00:00:00.000Z","intervalDays":3}}"""

    private fun jsonResponse(body: String, code: Int = 200) =
        MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body)
}
