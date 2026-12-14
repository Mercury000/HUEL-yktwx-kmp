package com.mercury.yktwx.platform

class PlatformIoException(message: String? = null, cause: Throwable? = null) : Exception(message, cause)

sealed interface HttpBody {
    data class Form(val fields: Map<String, String>, val contentType: String? = null) : HttpBody
    data class Text(val content: String, val contentType: String) : HttpBody
    data class Bytes(val content: ByteArray, val contentType: String) : HttpBody
}

data class HttpRequest(
    val url: String,
    val method: String = "GET",
    val headers: Map<String, String> = emptyMap(),
    val body: HttpBody? = null,
    val maxResponseBytes: Int = 1_048_576,
)

class HttpResponse(
    val status: Int,
    val bytes: ByteArray,
    val headers: Map<String, String> = emptyMap(),
) {
    val text: String get() = bytes.decodeToString()

    fun header(name: String): String? =
        headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
}

fun interface HttpTransport {
    suspend fun execute(request: HttpRequest): HttpResponse
}

interface AppHttpClients {
    val service: HttpTransport
    val publicRead: HttpTransport
    val update: HttpTransport
}

expect fun createAppHttpClients(): AppHttpClients
