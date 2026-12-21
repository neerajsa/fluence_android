package com.fluence.android.data.api

import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Response

const val ACCESS_KEY_HEADER = "x-fluence-access-key"

class AccessKeyInterceptor(private val origin: HttpUrl, private val key: String) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val url = request.url
        val sameOrigin = url.scheme == origin.scheme && url.host == origin.host && url.port == origin.port
        val authenticated = request.newBuilder().removeHeader(ACCESS_KEY_HEADER).apply {
            if (sameOrigin && key.isNotEmpty()) header(ACCESS_KEY_HEADER, key)
        }.build()
        return chain.proceed(authenticated)
    }
}
