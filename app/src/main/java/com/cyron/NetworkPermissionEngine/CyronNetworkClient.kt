package com.cyron.NetworkPermissionEngine

import com.cyron.LoggingEngine.LogCategory
import com.cyron.LoggingEngine.LoggingEngine
import com.cyron.PrivacyEngine.PrivacyEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Thrown instead of opening a socket when the firewall denies a request. */
class PrivacyBlockedException(url: String) :
    IOException("Blocked by the CYRON network firewall: $url")

/** OkHttp interceptor that asks [PrivacyEngine] before any traffic leaves. */
class NetworkFirewall(private val privacyEngine: PrivacyEngine) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val url = request.url.toString()
        val approved = runBlocking {
            privacyEngine.authorize(
                url = url,
                reason = "OkHttp ${request.method} request",
                dataDisclosed = "Destination URL, method and headers",
            )
        }
        if (!approved) {
            throw PrivacyBlockedException(url)
        }
        return chain.proceed(request)
    }
}

sealed class NetworkProbeResult {
    data class Success(val code: Int, val url: String) : NetworkProbeResult()
    data class Blocked(val message: String) : NetworkProbeResult()
    data class Failure(val message: String) : NetworkProbeResult()
}

/**
 * The only HTTP client in CYRON. All requests pass through the firewall, so the
 * OFFLINE default genuinely prevents outbound traffic.
 */
class CyronNetworkClient(
    privacyEngine: PrivacyEngine,
    private val logger: LoggingEngine,
) {

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(NetworkFirewall(privacyEngine))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(150, TimeUnit.SECONDS)
        .build()

    suspend fun probe(url: String = DEFAULT_PROBE_URL): NetworkProbeResult =
        withContext(Dispatchers.IO) {
            runCatching {
                httpClient.newCall(
                    Request.Builder()
                        .url(url)
                        .header("User-Agent", "CYRON/1.0 (offline-first)")
                        .header("Accept", "text/html")
                        .get()
                        .build(),
                ).execute().use { response ->
                    logger.log(LogCategory.NETWORK, "Probe reached ${response.request.url.host} · HTTP ${response.code}")
                    NetworkProbeResult.Success(response.code, url)
                }
            }.getOrElse { error ->
                if (error is PrivacyBlockedException) {
                    NetworkProbeResult.Blocked("Firewall blocked the request before connecting.")
                } else {
                    logger.log(LogCategory.NETWORK, "Probe failed: ${error.javaClass.simpleName}")
                    NetworkProbeResult.Failure(error.message ?: "Unknown network failure")
                }
            }
        }

    fun shutdown() {
        runCatching {
            httpClient.dispatcher.executorService.shutdown()
            httpClient.connectionPool.evictAll()
        }
    }

    companion object {
        const val DEFAULT_PROBE_URL = "https://example.com/"
    }
}
