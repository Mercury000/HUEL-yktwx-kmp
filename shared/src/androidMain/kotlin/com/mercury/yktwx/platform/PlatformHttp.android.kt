package com.mercury.yktwx.platform

import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import okhttp3.Call
import okhttp3.Callback
import okhttp3.ConnectionPool
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.BufferedSink
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.time.Duration.Companion.nanoseconds

private class AndroidAppHttpClients : AppHttpClients {
    private val noServiceReplay = Interceptor { chain ->
        val response = chain.proceed(chain.request())
        when {
            response.code == 421 -> {
                response.close()
                throw IOException("Misdirected service request (HTTP 421)")
            }
            response.code == 503 -> response.newBuilder().removeHeader("Retry-After").build()
            else -> response
        }
    }

    private val boundedPublicRetryDelay = Interceptor { chain ->
        val response = chain.proceed(chain.request())
        val delay = response.header("Retry-After")
        if (response.code in setOf(408, 503) && !delay.isNullOrEmpty() &&
            delay.all { it in '0'..'9' } && delay.toIntOrNull() == null
        ) {
            response.newBuilder().header("Retry-After", Int.MAX_VALUE.toString()).build()
        } else {
            response
        }
    }

    private val disposableServicePool = ConnectionPool(0, 1, TimeUnit.SECONDS)
    private val reusableReadPool = ConnectionPool()

    private val serviceClient: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(CookieJar.NO_COOKIES)
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(false)
        .connectionPool(disposableServicePool)
        .addNetworkInterceptor(noServiceReplay)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .build()

    private val publicReadClient: OkHttpClient = serviceClient.newBuilder()
        .apply { networkInterceptors().remove(noServiceReplay) }
        .addNetworkInterceptor(boundedPublicRetryDelay)
        .connectionPool(reusableReadPool)
        .retryOnConnectionFailure(true)
        .build()

    private val updateClient: OkHttpClient = publicReadClient.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(0, TimeUnit.SECONDS)
        .build()

    override val service: HttpTransport = OkHttpTransport(serviceClient)
    override val publicRead: HttpTransport = OkHttpTransport(publicReadClient)
    override val update: HttpTransport = OkHttpTransport(updateClient)
}

private class OkHttpTransport(private val factory: Call.Factory) : HttpTransport {
    override suspend fun execute(request: HttpRequest): HttpResponse {
        val okRequest = Request.Builder()
            .url(request.url)
            .header("Cache-Control", "no-store")
            .header("Accept", "application/json")
            .apply {
                request.headers.forEach { (key, value) -> header(key, value) }
                val body = request.body?.toOkHttpBody()
                method(request.method, body)
            }
            .build()
        require(okRequest.url.isHttps && okRequest.url.username.isEmpty() && okRequest.url.password.isEmpty())
        currentCoroutineContext().ensureActive()
        val call = factory.newCall(okRequest)
        val timeoutNanos = call.timeout().timeoutNanos()
        try {
            return if (timeoutNanos == 0L) {
                call.awaitHttpResponse(request.maxResponseBytes)
            } else {
                withTimeout(timeoutNanos.nanoseconds) { call.awaitHttpResponse(request.maxResponseBytes) }
            }
        } catch (expired: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            throw PlatformIoException("timeout", expired)
        } catch (error: IOException) {
            throw PlatformIoException(error.message, error)
        }
    }
}

private fun HttpBody.toOkHttpBody(): RequestBody = when (this) {
    is HttpBody.Form -> {
        val form = FormBody.Builder(Charsets.UTF_8).apply {
            fields.forEach { (key, value) -> add(key, value) }
        }.build()
        val overrideType = contentType
        if (overrideType == null) {
            form
        } else {
            object : RequestBody() {
                override fun contentType() = overrideType.toMediaType()
                override fun contentLength() = form.contentLength()
                override fun writeTo(sink: BufferedSink) = form.writeTo(sink)
            }
        }
    }
    is HttpBody.Text -> content.toRequestBody(contentType.toMediaType())
    is HttpBody.Bytes -> content.toRequestBody(contentType.toMediaType())
}

private suspend fun Call.awaitHttpResponse(maxBytes: Int): HttpResponse =
    suspendCancellableCoroutine { continuation ->
        val call = this
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (continuation.isActive) continuation.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                try {
                    val result = response.use { res ->
                        continuation.context.ensureActive()
                        val bytes = res.body.byteStream().readNBytes(maxBytes + 1)
                        continuation.context.ensureActive()
                        val headerMap = LinkedHashMap<String, String>()
                        for (index in 0 until res.headers.size) {
                            headerMap[res.headers.name(index)] = res.headers.value(index)
                        }
                        HttpResponse(res.code, bytes, headerMap)
                    }
                    continuation.resume(result)
                } catch (error: Exception) {
                    if (continuation.isActive) continuation.resumeWithException(error)
                }
            }
        })
    }

actual fun createAppHttpClients(): AppHttpClients = AndroidAppHttpClients()
