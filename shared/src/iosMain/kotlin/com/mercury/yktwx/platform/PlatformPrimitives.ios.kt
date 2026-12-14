package com.mercury.yktwx.platform

import com.mercury.yktwx.data.AvatarCrop
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import platform.Foundation.NSRecursiveLock
import kotlin.math.min

actual class PlatformLock actual constructor() {
    private val delegate = NSRecursiveLock()
    actual fun lock() { delegate.lock() }
    actual fun unlock() { delegate.unlock() }
}

actual fun createDisplayCipher(): DisplayCipherBridge = object : DisplayCipherBridge {
    override fun seal(bytes: ByteArray, aad: ByteArray): ByteArray = bytes
    override fun open(bytes: ByteArray, aad: ByteArray): ByteArray = bytes
}

actual fun platformDefaultUserAgent(context: PlatformContext): String =
    "Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148"

actual fun encodeAvatarBytes(sourceBytes: ByteArray, crop: AvatarCrop, maxBytes: Int): ByteArray {
    require(sourceBytes.size <= 20 * 1024 * 1024)
    val image = Image.makeFromEncoded(sourceBytes)
    val safe = crop.clamped(image.width, image.height)
    val side = min(image.width, image.height) / safe.zoom
    val left = safe.centerX * image.width - side / 2f
    val top = safe.centerY * image.height - side / 2f
    val surface = Surface.makeRasterN32Premul(512, 512)
    surface.canvas.drawImageRect(
        image = image,
        src = Rect.makeXYWH(left, top, side, side),
        dst = Rect.makeXYWH(0f, 0f, 512f, 512f),
        samplingMode = SamplingMode.LINEAR,
        paint = Paint().apply { isAntiAlias = true },
        strict = true,
    )
    val snapshot = surface.makeImageSnapshot()
    for (quality in listOf(90, 80, 65, 45)) {
        val encoded = snapshot.encodeToData(EncodedImageFormat.WEBP, quality)?.bytes
            ?: snapshot.encodeToData(EncodedImageFormat.JPEG, quality)?.bytes
            ?: continue
        if (encoded.size <= maxBytes) return encoded
    }
    error("Image is too large")
}

actual fun validateStoredAvatarBytes(bytes: ByteArray, maxBytes: Int): Boolean {
    if (bytes.isEmpty() || bytes.size > maxBytes) return false
    val image = runCatching { Image.makeFromEncoded(bytes) }.getOrNull() ?: return false
    return image.width == 512 && image.height == 512
}

actual fun platformSdkLevel(): Int = Int.MAX_VALUE

actual fun platformStorageErrorDetail(error: Throwable): String? = null
