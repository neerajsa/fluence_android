package com.fluence.android.data.api

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AccessKeyInterceptorTest {
    @Test fun sendsKeyOnlyToConfiguredOriginIncludingAcrossRedirects() {
        MockWebServer().use { origin ->
            MockWebServer().use { storage ->
                origin.enqueue(MockResponse().setResponseCode(302).setHeader("Location", storage.url("/signed")))
                storage.enqueue(MockResponse().setBody("ok"))
                val client = OkHttpClient.Builder()
                    .addNetworkInterceptor(AccessKeyInterceptor(origin.url("/"), "fixture-key"))
                    .build()
                client.newCall(Request.Builder().url(origin.url("/api/audio/fixture")).build()).execute().use {
                    assertEquals(200, it.code)
                }
                assertEquals("fixture-key", origin.takeRequest().getHeader(ACCESS_KEY_HEADER))
                assertNull(storage.takeRequest().getHeader(ACCESS_KEY_HEADER))
            }
        }
    }

    @Test fun leavesHeaderAbsentWhenKeyIsEmpty() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("ok"))
            val client = OkHttpClient.Builder()
                .addNetworkInterceptor(AccessKeyInterceptor(server.url("/"), ""))
                .build()
            client.newCall(Request.Builder().url(server.url("/api/sessions")).build()).execute().close()
            assertNull(server.takeRequest().getHeader(ACCESS_KEY_HEADER))
        }
    }
}
