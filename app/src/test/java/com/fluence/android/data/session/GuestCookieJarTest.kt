package com.fluence.android.data.session

import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GuestCookieJarTest {
    private val secure = "https://fluence.example/api/sessions".toHttpUrl()
    private val store = object : CookieStore {
        private val values = mutableMapOf<String, String>()
        override fun read(host: String) = values[host]
        override fun write(host: String, cookie: String?) {
            if (cookie == null) values.remove(host) else values[host] = cookie
        }
    }

    @Test fun guestSurvivesNewJarAndHonorsHostSecureAndPath() {
        val cookie = checkNotNull(Cookie.parse(secure,
            "fluence_guest_id=fixture-id; Max-Age=31536000; Path=/api; HttpOnly; Secure; SameSite=Lax"))
        GuestCookieJar(store).saveFromResponse(secure, listOf(cookie))
        val restored = GuestCookieJar(store)
        assertEquals(listOf(cookie.value), restored.loadForRequest(secure).map { it.value })
        assertTrue(restored.loadForRequest("http://fluence.example/api/sessions".toHttpUrl()).isEmpty())
        assertTrue(restored.loadForRequest("https://other.example/api/sessions".toHttpUrl()).isEmpty())
        assertTrue(restored.loadForRequest("https://fluence.example/other".toHttpUrl()).isEmpty())
    }

    @Test fun ignoresUnrelatedCookiesAndRemovesExpiredGuest() {
        val jar = GuestCookieJar(store)
        val unrelated = checkNotNull(Cookie.parse(secure, "something=else; Max-Age=3600; Path=/"))
        val guest = checkNotNull(Cookie.parse(secure, "fluence_guest_id=fixture-id; Max-Age=3600; Path=/"))
        jar.saveFromResponse(secure, listOf(unrelated, guest))
        assertEquals(listOf("fluence_guest_id"), jar.loadForRequest(secure).map { it.name })
        val expired = checkNotNull(Cookie.parse(secure, "fluence_guest_id=gone; Max-Age=0; Path=/"))
        jar.saveFromResponse(secure, listOf(expired))
        assertTrue(GuestCookieJar(store).loadForRequest(secure).isEmpty())
    }
}
