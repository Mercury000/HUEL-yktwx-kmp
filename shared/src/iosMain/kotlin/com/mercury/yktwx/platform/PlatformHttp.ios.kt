package com.mercury.yktwx.platform

import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin
import io.ktor.client.request.header
import io.ktor.client.request.prepareRequest
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.Parameters
import io.ktor.http.content.ByteArrayContent
import io.ktor.http.content.TextContent
import io.ktor.http.formUrlEncode
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import kotlinx.io.readByteArray
import platform.Foundation.NSURLRequestReloadIgnoringLocalCacheData
import kotlin.time.Duration.Companion.seconds

private class IosAppHttpClients : AppHttpClients {
    private fun buildClient(timeoutSeconds: Double, retryable: Boolean): HttpClient = HttpClient(Darwin) {
        followRedirects = false
        expectSuccess = false
        engine {
            configureRequest {
                setCachePolicy(NSURLRequestReloadIgnoringLocalCacheData)
                setTimeoutInterval(timeoutSeconds)
            }
            configureSession {
                setHTTPShouldSetCookies(false)
                setHTTPCookieStorage(null)
                setURLCache(null)
                setTimeoutIntervalForRequest(timeoutSeconds)
                setTimeoutIntervalForResource(if (retryable) 60.0 else 30.0)
            }
        }
    }

    override val service: HttpTransport = KtorIosTransport(buildClient(15.0, retryable = false), timeoutSeconds = 30, serviceMode = true)
    override val publicRead: HttpTransport = KtorIosTransport(buildClient(15.0, retryable = true), timeoutSeconds = 30, serviceMode = false)
    override val update: HttpTransport = KtorIosTransport(buildClient(10.0, retryable = true), timeoutSeconds = 60, serviceMode = false)
}

private class KtorIosTransport(
    private val client: HttpClient,
    private val timeoutSeconds: Int,
    private val serviceMode: Boolean,
) : HttpTransport {
    override suspend fun execute(request: HttpRequest): HttpResponse {
        val parsed = ParsedUrl.parse(request.url)
        require(parsed.isHttps && !parsed.hasUserInfo)
        currentCoroutineContext().ensureActive()
        try {
            return withTimeout(timeoutSeconds.seconds) {
                client.prepareRequest(request.url) {
                    method = HttpMethod.parse(request.method)
                    header("Cache-Control", "no-store")
                    header("Accept", "application/json")
                    request.headers.forEach { (key, value) ->
                        headers.remove(key)
                        header(key, value)
                    }
                    when (val body = request.body) {
                        is HttpBody.Form -> {
                            val encoded = Parameters.build {
                                body.fields.forEach { (key, value) -> append(key, value) }
                            }.formUrlEncode()
                            val contentType = body.contentType?.let { ContentType.parse(it) }
                                ?: ContentType.Application.FormUrlEncoded
                            setBody(TextContent(encoded, contentType))
                        }
                        is HttpBody.Text -> setBody(TextContent(body.content, ContentType.parse(body.contentType)))
                        is HttpBody.Bytes -> setBody(ByteArrayContent(body.content, ContentType.parse(body.contentType)))
                        null -> Unit
                    }
                }.execute { response ->
                    val channel = response.bodyAsChannel()
                    val packet = channel.readRemaining(request.maxResponseBytes.toLong() + 1L)
                    val bytes = packet.readByteArray()
                    val headerMap = LinkedHashMap<String, String>()
                    response.headers.forEach { key, values ->
                        values.firstOrNull()?.let { headerMap[key] = it }
                    }
                    val status = response.status.value
                    if (serviceMode) {
                        if (status == 421) {
                            throw PlatformIoException("Misdirected service request (HTTP 421)")
                        }
                        if (status == 503) {
                            headerMap.keys.filter { it.equals("Retry-After", ignoreCase = true) }.forEach { headerMap.remove(it) }
                        }
                    } else if (status == 408 || status == 503) {
                        val retryKey = headerMap.keys.firstOrNull { it.equals("Retry-After", ignoreCase = true) }
                        val delayValue = retryKey?.let { headerMap[it] }
                        if (!delayValue.isNullOrEmpty() && delayValue.all { it in '0'..'9' } && delayValue.toIntOrNull() == null) {
                            headerMap[retryKey] = Int.MAX_VALUE.toString()
                        }
                    }
                    HttpResponse(status, bytes, headerMap)
                }
            }
        } catch (cancelled: CancellationException) {
            currentCoroutineContext().ensureActive()
            throw PlatformIoException("timeout", cancelled)
        } catch (io: PlatformIoException) {
            throw io
        } catch (error: Exception) {
            throw PlatformIoException(error.message, error)
        }
    }
}

actual fun createAppHttpClients(): AppHttpClients = IosAppHttpClients()
