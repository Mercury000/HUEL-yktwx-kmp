package com.mercury.yktwx.data

import com.mercury.yktwx.platform.PlatformContext
import okio.FileSystem
import okio.Path.Companion.toPath

actual class AvatarDecoder actual constructor(private val context: PlatformContext) {
    actual fun readBytes(uri: String): ByteArray {
        val path = uri.removePrefix("file://").toPath()
        val bytes = FileSystem.SYSTEM.read(path) { readByteArray() }
        require(bytes.size <= 16 * 1024 * 1024) { "Avatar source too large" }
        return bytes
    }

    actual fun retain(uri: String) = Unit
    actual fun release(uri: String) = Unit
}
