package com.fluence.android.data.session

import android.content.Context
import com.fluence.android.BuildConfig
import okhttp3.HttpUrl

class ServerSettings(context: Context) {
    private val preferences = context.getSharedPreferences("server", Context.MODE_PRIVATE)
    private val keys = AccessKeyStore(context)

    val address: String
        get() = preferences.getString("base_url", null)
            ?: if (BuildConfig.DEBUG) "http://10.0.2.2:3000" else ""

    fun accessKey(url: HttpUrl): String = keys.get(origin(url))

    fun save(url: HttpUrl, accessKey: String?) {
        if (accessKey != null) keys.set(origin(url), accessKey)
        preferences.edit().putString("base_url", url.toString()).apply()
    }

    private fun origin(url: HttpUrl) = url.newBuilder().encodedPath("/").build().toString()
}

class PrivateCookieStore(context: Context) : CookieStore {
    private val preferences = context.getSharedPreferences("guest_cookies", Context.MODE_PRIVATE)

    override fun read(host: String): String? = preferences.getString(host, null)

    override fun write(host: String, cookie: String?) {
        preferences.edit().putString(host, cookie).apply()
    }
}
