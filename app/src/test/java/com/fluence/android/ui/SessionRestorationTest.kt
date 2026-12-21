package com.fluence.android.ui

import com.fluence.android.data.api.FluenceApi
import com.fluence.android.data.api.SessionDetailResponse
import com.fluence.android.data.api.SessionOpening
import com.fluence.android.data.api.SessionStatus
import com.fluence.android.data.api.wireJson
import com.fluence.android.ui.history.HistoryViewModel
import com.fluence.android.ui.launch.ActiveSession
import com.fluence.android.ui.practice.MAX_TURNS
import com.fluence.android.ui.practice.PracticeViewModel
import com.fluence.android.ui.report.ReportViewModel
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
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

class SessionRestorationTest {
    private val wire = wireJson.decodeFromString<JsonObject>(
        checkNotNull(javaClass.getResourceAsStream("/wire-v1.json")).bufferedReader().use { it.readText() },
    )
    private val detail = wireJson.decodeFromString<SessionDetailResponse>(wire.getValue("sessionDetail").toString())
    private val session = detail.session

    @Test fun restoresSavedTurnsAndAppliesTheExistingTurnCap() {
        MockWebServer().use { server ->
            val client = OkHttpClient()
            val opening = SessionOpening(session.id, session.openingUtterances, session.openingAudio, session.vocabulary)
            val active = ActiveSession(FluenceApi(client, server.url("/")), session.config, opening, client, null)
            val turns = List(MAX_TURNS) { index -> detail.turns.single().copy(id = "turn-$index", turnIndex = index + 1) }
            val resumed = PracticeViewModel(active.copy(initialTurns = turns)).state.value
            assertEquals(turns, resumed.turns)
            assertNotNull(resumed.turns.first().feedbackSummary)
            assertTrue(resumed.atLimit)
            val empty = PracticeViewModel(active).state.value
            assertTrue(empty.turns.isEmpty())
            assertFalse(empty.atLimit)
            assertNull(resumed.clip)
        }
    }

    @Test fun resumeIgnoresDuplicateTapsAndCanOpenAnEmptyPractice() {
        MockWebServer().use { server ->
            val emptyPractice = detail.copy(turns = emptyList())
            val model = HistoryViewModel { FluenceApi(OkHttpClient(), server.url("/")) }
            runBlocking {
                var opened: SessionDetailResponse? = null
                val first = launch(start = CoroutineStart.UNDISPATCHED) {
                    model.resume(session.id) { opened = it }
                }
                assertEquals(session.id, model.state.value.resumingId)
                model.resume(session.id) { error("Duplicate tap was accepted") }
                server.enqueue(detailResponse(emptyPractice))
                first.join()
                assertEquals(emptyPractice, opened)
            }
            assertEquals(1, server.requestCount)
            assertNull(model.state.value.resumingId)
            assertNull(model.state.value.resumeError)
        }
    }

    @Test fun resumeReportsAnUnavailableSessionAndRetainsRedirectVocabularyOnRetry() {
        MockWebServer().use { server ->
            val completed = session.copy(status = SessionStatus.COMPLETED)
            server.enqueue(MockResponse().setResponseCode(405))
            server.enqueue(detailResponse(detail.copy(session = completed)))
            val model = HistoryViewModel { FluenceApi(OkHttpClient(), server.url("/")) }
            runBlocking {
                model.resume(session.id) { error("An unavailable session was opened") }
                assertTrue(checkNotNull(model.state.value.resumeError).contains("may no longer be available"))
                assertNull(model.state.value.resumingId)
                model.resume(session.id) { assertEquals(SessionStatus.COMPLETED, it.session.status) }
                assertEquals(completed, model.state.value.redirectedReport)
                assertNull(model.state.value.resumeError)
            }
        }
    }

    @Test fun reportPollingPreservesVocabularyIncludingAnAuthoritativeEmptyPack() {
        for (pack in listOf(session.vocabulary, emptyList())) {
            MockWebServer().use { server ->
                server.enqueue(detailResponse(detail.copy(session = session.copy(vocabulary = pack))))
                server.enqueue(MockResponse().setBody(wire.getValue("completed").toString()))
                val model = ReportViewModel({ FluenceApi(OkHttpClient(), server.url("/")) }, session.id)
                runBlocking {
                    model.loadVocabulary()
                    assertEquals(pack, model.state.value.vocabulary)
                    model.poll(0)
                    model.loadVocabulary()
                }
                assertEquals(2, server.requestCount)
                assertEquals(pack, model.state.value.vocabulary)
                assertNotNull(model.state.value.report)
                assertNull(model.state.value.error)
            }
        }
    }

    @Test fun failedDetailLeavesReportAndFallbackVocabularyUntouched() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody(wire.getValue("completed").toString()))
            server.enqueue(MockResponse().setResponseCode(404))
            val model = ReportViewModel({ FluenceApi(OkHttpClient(), server.url("/")) }, session.id)
            runBlocking {
                model.poll(0)
                model.loadVocabulary()
            }
            assertNotNull(model.state.value.report)
            assertNull(model.state.value.vocabulary)
            assertNull(model.state.value.error)
        }
    }

    private fun detailResponse(value: SessionDetailResponse) = MockResponse().setBody(wireJson.encodeToString(value))
}
