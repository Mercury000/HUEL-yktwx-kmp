package com.mercury.yktwx.data

import android.content.Intent
import android.net.Uri
import com.mercury.yktwx.platform.PlatformContext
import java.io.ByteArrayOutputStream

actual class AvatarDecoder actual constructor(private val context: PlatformContext) {
    actual fun readBytes(uri: String): ByteArray {
        val parsed = Uri.parse(uri)
        require(parsed.scheme == "content" || parsed.scheme == "file") { "Unsupported URI scheme" }
        return context.androidContext.contentResolver.openInputStream(parsed)?.use { input ->
            val buffer = ByteArray(16 * 1024)
            val output = ByteArrayOutputStream()
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                total += read
                require(total <= 16 * 1024 * 1024) { "Avatar source too large" }
                output.write(buffer, 0, read)
            }
            output.toByteArray()
        } ?: error("Cannot open avatar URI")
    }

    actual fun retain(uri: String) {
        runCatching {
            context.androidContext.contentResolver.takePersistableUriPermission(
                Uri.parse(uri),
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
    }

    actual fun release(uri: String) {
        runCatching {
            context.androidContext.contentResolver.releasePersistableUriPermission(
                Uri.parse(uri),
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
    }
}
