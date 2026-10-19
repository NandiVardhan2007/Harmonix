package com.nandu.harmonix.data.remote

import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * OkHttp-backed [Downloader] for NewPipeExtractor. Faithful port of NewPipe's
 * canonical `DownloaderImpl`, trimmed to the single required [execute] override
 * (all get/head/post helpers on [Downloader] delegate to it).
 *
 * NewPipe's [Request]/[Response] accessors are prefix-free (`httpMethod()`,
 * `url()`, `headers()`, `dataToSend()` / `responseCode()`, `responseBody()`),
 * and the [Response] constructor takes a trailing nullable `latestUrl`.
 *
 * All calls block the calling thread — [com.nandu.harmonix.data.source.YouTubeEngine]
 * runs every extraction on [kotlinx.coroutines.Dispatchers.IO].
 */
@Singleton
class NewPipeDownloader @Inject constructor() : Downloader() {

    private val connectionPool = okhttp3.ConnectionPool(24, 4, TimeUnit.MINUTES)

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectionPool(connectionPool)
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    @Throws(IOException::class, ReCaptchaException::class)
    override fun execute(request: Request): Response {
        val httpMethod = request.httpMethod()
        val url = request.url()
        val headers = request.headers()
        val dataToSend = request.dataToSend()

        // GET/HEAD carry no body (NewPipe only sets dataToSend for POST); okhttp
        // rejects a body on GET and requires one on POST, matching this mapping.
        val requestBody = dataToSend?.toRequestBody(null)

        val builder = okhttp3.Request.Builder()
            .method(httpMethod, requestBody)
            .url(url)
            .addHeader("User-Agent", USER_AGENT)

        for ((headerName, headerValues) in headers) {
            when {
                headerValues.size > 1 -> {
                    builder.removeHeader(headerName)
                    for (value in headerValues) builder.addHeader(headerName, value)
                }
                headerValues.size == 1 -> builder.header(headerName, headerValues[0])
            }
        }

        val response = client.newCall(builder.build()).execute()

        if (response.code == 429) {
            response.close()
            throw ReCaptchaException("reCaptcha Challenge requested", url)
        }

        val body = response.body?.string()
        val latestUrl = response.request.url.toString()

        return Response(
            response.code,
            response.message,
            response.headers.toMultimap(),
            body,
            latestUrl,
        )
    }

    companion object {
        // A recent desktop UA; YouTube throttles unknown/absent agents.
        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:130.0) Gecko/20100101 Firefox/130.0"
    }
}
