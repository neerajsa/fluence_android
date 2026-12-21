package com.fluence.android.data.session

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl

interface CookieStore {
    fun read(host: String): String?
    fun write(host: String, cookie: String?)
}

class GuestCookieJar(private val store: CookieStore) : CookieJar {
    @Synchronized
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        cookies.filter { it.name == "fluence_guest_id" && it.hostOnly && it.domain == url.host }.forEach {
            if (!it.secure || url.isHttps) {
                store.write(url.host, if (it.expiresAt > System.currentTimeMillis()) it.toString() else null)
            }
        }
    }

    @Synchronized
    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val cookie = store.read(url.host)?.let { Cookie.parse(url, it) } ?: return emptyList()
        if (cookie.expiresAt <= System.currentTimeMillis()) {
            store.write(url.host, null)
            return emptyList()
        }
        return listOf(cookie).filter { it.matches(url) }
    }
}
