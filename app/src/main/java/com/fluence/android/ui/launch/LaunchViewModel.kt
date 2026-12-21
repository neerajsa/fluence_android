package com.fluence.android.ui.launch

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fluence.android.BuildConfig
import com.fluence.android.data.api.AccessKeyInterceptor
import com.fluence.android.data.api.FluenceApi
import com.fluence.android.data.api.SessionConfig
import com.fluence.android.data.api.SessionOpening
import com.fluence.android.data.api.parseServerUrl
import com.fluence.android.data.api.wireJson
import com.fluence.android.data.session.GuestCookieJar
import com.fluence.android.data.session.LaunchCatalog
import com.fluence.android.data.session.PrivateCookieStore
import com.fluence.android.data.session.Scenario
import com.fluence.android.data.session.ServerSettings
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

data class ActiveSession(
    val api: FluenceApi,
    val config: SessionConfig,
    val opening: SessionOpening,
    val mediaClient: OkHttpClient,
    val scenario: Scenario?,
)

data class LaunchState(
    val address: String,
    val catalog: LaunchCatalog,
    val loading: Boolean = false,
    val error: String? = null,
    val active: ActiveSession? = null,
)

class LaunchViewModel(application: Application) : AndroidViewModel(application) {
    private val settings = ServerSettings(application)
    private val client = OkHttpClient.Builder()
        .cookieJar(GuestCookieJar(PrivateCookieStore(application)))
        .followRedirects(false)
        .retryOnConnectionFailure(false)
        .callTimeout(90, TimeUnit.SECONDS)
        .build()

    private val catalog = application.assets.open("scenario-model-manifest.json").bufferedReader().use {
        wireJson.decodeFromString<LaunchCatalog>(it.readText())
    }
    private val mutable = MutableStateFlow(LaunchState(settings.address, catalog))
    val state = mutable.asStateFlow()

    fun saveServer(value: String, rawKey: String?): String? {
        val url = parseServerUrl(value, BuildConfig.DEBUG)
            ?: return if (BuildConfig.DEBUG) "Enter an HTTP or HTTPS URL without credentials, query or fragment."
                else "Enter an HTTPS URL without credentials, query or fragment."
        val key = rawKey?.trim()
        if (key != null && key.any { it !in '!'..'~' }) return "The access key must not contain whitespace or non-ASCII characters."
        if (runCatching { settings.save(url, key) }.isFailure) return "Could not save the access key securely."
        mutable.update { it.copy(address = url.toString(), error = null) }
        return null
    }

    fun launch(config: SessionConfig) {
        if (mutable.value.loading || mutable.value.active != null) return
        mutable.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val (api, authenticated) = connect()
                // Media endpoints may redirect to a signed HTTPS URL on a different origin.
                val media = authenticated.newBuilder().followRedirects(true).followSslRedirects(false).build()
                val opening = api.launch(config)
                val scenario = catalog.scenarios.find { it.slug == config.scenarioSlug }
                mutable.update { it.copy(active = ActiveSession(api, config, opening, media, scenario)) }
            } catch (error: IOException) {
                mutable.update { it.copy(error = error.message ?: "Could not start practice.") }
            } finally {
                mutable.update { it.copy(loading = false) }
            }
        }
    }

    fun serverApi(): FluenceApi = connect().first

    private fun connect(): Pair<FluenceApi, OkHttpClient> {
        val base = parseServerUrl(mutable.value.address, BuildConfig.DEBUG)
            ?: throw IOException("Set a valid server address in Settings first.")
        val key = runCatching { settings.accessKey(base) }.getOrElse {
            throw IOException("Could not read the access key. Enter it again in Settings.", it)
        }
        val authenticated = client.newBuilder().addNetworkInterceptor(AccessKeyInterceptor(base, key)).build()
        return FluenceApi(authenticated, base) to authenticated
    }

    fun clearSession() { mutable.update { it.copy(active = null, error = null) } }
}
