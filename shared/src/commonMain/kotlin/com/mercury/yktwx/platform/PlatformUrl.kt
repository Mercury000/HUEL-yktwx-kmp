package com.mercury.yktwx.platform

import io.ktor.http.URLBuilder
import io.ktor.http.Url
import io.ktor.http.decodeURLQueryComponent
import io.ktor.http.encodeURLParameter
import io.ktor.http.takeFrom

fun urlDecode(value: String): String = value.decodeURLQueryComponent(plusIsSpace = true)

fun urlDecodeStrict(value: String): String = value.decodeURLQueryComponent(plusIsSpace = false)

fun urlEncode(value: String): String = value.encodeURLParameter(spaceToPlus = false)

data class ParsedUrl(
    val raw: String,
    val scheme: String,
    val host: String,
    val port: Int,
    val path: String,
    val rawQuery: String?,
    val fragment: String?,
    val hasUserInfo: Boolean,
) {
    val isHttps: Boolean get() = scheme.equals("https", ignoreCase = true)

    fun queryParameters(): Map<String, String> = parseRawQuery(rawQuery)

    override fun toString(): String = raw

    companion object {
        fun parse(raw: String): ParsedUrl {
            val trimmed = raw.trim()
            val url = Url(trimmed)
            val queryIndex = trimmed.indexOf('?')
            val fragmentIndex = trimmed.indexOf('#')
            val rawQuery = if (queryIndex >= 0) {
                val end = if (fragmentIndex > queryIndex) fragmentIndex else trimmed.length
                trimmed.substring(queryIndex + 1, end)
            } else {
                null
            }
            val fragment = if (fragmentIndex >= 0) trimmed.substring(fragmentIndex + 1) else null
            val hasUser = !url.user.isNullOrEmpty() || !url.password.isNullOrEmpty() ||
                trimmed.substringAfter("://", "").substringBefore('/').contains('@')
            return ParsedUrl(
                raw = trimmed,
                scheme = url.protocol.name,
                host = url.host,
                port = url.specifiedPort,
                path = url.encodedPath,
                rawQuery = rawQuery,
                fragment = fragment,
                hasUserInfo = hasUser,
            )
        }

        fun resolve(base: String, reference: String): ParsedUrl {
            val ref = reference.trim()
            if (ref.contains("://") || ref.startsWith("weixin:") || ref.startsWith("alipays:")) {
                return parse(ref)
            }
            val builder = URLBuilder(base).takeFrom(ref)
            return parse(builder.buildString())
        }

        fun buildUrl(base: String, query: Map<String, String>): String {
            if (query.isEmpty()) return base
            val builder = URLBuilder(base)
            query.forEach { (key, value) -> builder.parameters.append(key, value) }
            return builder.buildString()
        }
    }
}

fun parseRawQuery(rawQuery: String?): Map<String, String> {
    if (rawQuery.isNullOrEmpty()) return emptyMap()
    return rawQuery.split('&').filter { it.isNotEmpty() }.associate { entry ->
        val pair = entry.split('=', limit = 2)
        urlDecode(pair[0]) to urlDecode(pair.getOrElse(1) { "" })
    }
}
