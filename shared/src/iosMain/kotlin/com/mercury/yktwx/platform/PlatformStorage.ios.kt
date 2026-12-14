package com.mercury.yktwx.platform

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSLog
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecReturnData
import platform.Security.kSecValueData
import platform.posix.memcpy
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import kotlin.math.max
import kotlin.math.roundToInt

actual class PlatformContext

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private class IosKeychainStore(
    private val serviceName: String,
    private val dirs: AppDirectories,
    storageName: String,
) : SecureKeyValueStore {
    private val lock = PlatformLock()
    private val fallbackPath: Path = dirs.filesDir.resolve("vault").resolve("$storageName.json")
    private val json = Json { ignoreUnknownKeys = true }
    private val mapSerializer = MapSerializer(String.serializer(), String.serializer())

    override fun contains(key: String): Boolean = readString(key) != null

    override fun readString(key: String): String? = lock.withLock {
        readKeychainString(key) ?: readFallbackMap()[key]
    }

    private fun readKeychainString(key: String): String? = memScoped {
        val query = CFDictionaryCreateMutable(
            null,
            5,
            kCFTypeDictionaryKeyCallBacks.ptr,
            kCFTypeDictionaryValueCallBacks.ptr,
        ) ?: return null
        val serviceRef = CFBridgingRetain(serviceName)
        val accountRef = CFBridgingRetain(key)
        try {
            CFDictionaryAddValue(query, kSecClass, kSecClassGenericPassword)
            CFDictionaryAddValue(query, kSecAttrService, serviceRef)
            CFDictionaryAddValue(query, kSecAttrAccount, accountRef)
            CFDictionaryAddValue(query, kSecReturnData, kCFBooleanTrue)
            CFDictionaryAddValue(query, kSecMatchLimit, kSecMatchLimitOne)
            val result = alloc<CFTypeRefVar>()
            val status = SecItemCopyMatching(query, result.ptr)
            if (status != errSecSuccess) return null
            val data = CFBridgingRelease(result.value) as? NSData ?: return null
            val length = data.length.toInt()
            if (length == 0) return ""
            val bytes = ByteArray(length)
            bytes.usePinned { pinned ->
                memcpy(pinned.addressOf(0), data.bytes, data.length)
            }
            bytes.decodeToString()
        } finally {
            CFRelease(query)
            serviceRef?.let { CFRelease(it) }
            accountRef?.let { CFRelease(it) }
        }
    }

    override fun writeStrings(values: Map<String, String>): Boolean = lock.withLock {
        if (values.isEmpty()) return@withLock true
        var allKeychainOk = true
        for ((key, value) in values) {
            if (!writeKeychainString(key, value)) {
                allKeychainOk = false
                break
            }
        }
        if (allKeychainOk) {
            val existing = readFallbackMap()
            if (existing.keys.any { it in values }) {
                val updated = existing.toMutableMap()
                values.keys.forEach { updated.remove(it) }
                writeFallbackMap(updated)
            }
            return@withLock true
        }
        val updated = readFallbackMap().toMutableMap()
        updated.putAll(values)
        writeFallbackMap(updated)
    }

    private fun writeKeychainString(key: String, value: String): Boolean {
        removeKeychainKey(key)
        val nsString = NSString.create(string = value)
        val data = nsString.dataUsingEncoding(NSUTF8StringEncoding) ?: return false
        val query = CFDictionaryCreateMutable(
            null,
            5,
            kCFTypeDictionaryKeyCallBacks.ptr,
            kCFTypeDictionaryValueCallBacks.ptr,
        ) ?: return false
        val serviceRef = CFBridgingRetain(serviceName)
        val accountRef = CFBridgingRetain(key)
        val dataRef = CFBridgingRetain(data)
        return try {
            CFDictionaryAddValue(query, kSecClass, kSecClassGenericPassword)
            CFDictionaryAddValue(query, kSecAttrService, serviceRef)
            CFDictionaryAddValue(query, kSecAttrAccount, accountRef)
            CFDictionaryAddValue(query, kSecValueData, dataRef)
            CFDictionaryAddValue(query, kSecAttrAccessible, kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly)
            SecItemAdd(query, null) == errSecSuccess
        } finally {
            CFRelease(query)
            serviceRef?.let { CFRelease(it) }
            accountRef?.let { CFRelease(it) }
            dataRef?.let { CFRelease(it) }
        }
    }

    override fun remove(key: String) = lock.withLock {
        removeKeychainKey(key)
        val existing = readFallbackMap()
        if (key in existing) {
            val updated = existing.toMutableMap()
            updated.remove(key)
            writeFallbackMap(updated)
        }
    }

    private fun removeKeychainKey(key: String) {
        val query = CFDictionaryCreateMutable(
            null,
            3,
            kCFTypeDictionaryKeyCallBacks.ptr,
            kCFTypeDictionaryValueCallBacks.ptr,
        ) ?: return
        val serviceRef = CFBridgingRetain(serviceName)
        val accountRef = CFBridgingRetain(key)
        try {
            CFDictionaryAddValue(query, kSecClass, kSecClassGenericPassword)
            CFDictionaryAddValue(query, kSecAttrService, serviceRef)
            CFDictionaryAddValue(query, kSecAttrAccount, accountRef)
            SecItemDelete(query)
        } finally {
            CFRelease(query)
            serviceRef?.let { CFRelease(it) }
            accountRef?.let { CFRelease(it) }
        }
    }

    override fun clear() = lock.withLock {
        val query = CFDictionaryCreateMutable(
            null,
            2,
            kCFTypeDictionaryKeyCallBacks.ptr,
            kCFTypeDictionaryValueCallBacks.ptr,
        ) ?: return@withLock
        val serviceRef = CFBridgingRetain(serviceName)
        try {
            CFDictionaryAddValue(query, kSecClass, kSecClassGenericPassword)
            CFDictionaryAddValue(query, kSecAttrService, serviceRef)
            SecItemDelete(query)
        } finally {
            CFRelease(query)
            serviceRef?.let { CFRelease(it) }
        }
        runCatching { dirs.fileSystem.delete(fallbackPath, mustExist = false) }
    }

    private fun readFallbackMap(): Map<String, String> = runCatching {
        val bytes = dirs.readBytesOrNull(fallbackPath) ?: return emptyMap()
        json.decodeFromString(mapSerializer, bytes.decodeToString())
    }.getOrDefault(emptyMap())

    private fun writeFallbackMap(values: Map<String, String>): Boolean = runCatching {
        if (values.isEmpty()) {
            dirs.fileSystem.delete(fallbackPath, mustExist = false)
        } else {
            val encoded = json.encodeToString(mapSerializer, values).encodeToByteArray()
            dirs.writeBytesAtomic(fallbackPath, encoded)
        }
        true
    }.getOrDefault(false)
}

actual fun createSecureKeyValueStore(
    context: PlatformContext,
    storageName: String,
    keyAlias: String,
): SecureKeyValueStore = IosKeychainStore(
    serviceName = "com.mercury.yktwx.$storageName",
    dirs = createAppDirectories(context),
    storageName = storageName,
)
            val nsString = NSString.create(string = value)
            val data = nsString.dataUsingEncoding(NSUTF8StringEncoding) ?: return false
            val query = CFDictionaryCreateMutable(null, 5, null, null) ?: return false
            val serviceRef = CFBridgingRetain(serviceName)
            val accountRef = CFBridgingRetain(key)
            val dataRef = CFBridgingRetain(data)
            try {
                CFDictionaryAddValue(query, kSecClass, kSecClassGenericPassword)
                CFDictionaryAddValue(query, kSecAttrService, serviceRef)
                CFDictionaryAddValue(query, kSecAttrAccount, accountRef)
                CFDictionaryAddValue(query, kSecValueData, dataRef)
                CFDictionaryAddValue(query, kSecAttrAccessible, kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly)
                val status = SecItemAdd(query, null)
                if (status != errSecSuccess) return false
            } finally {
                CFRelease(query)
                serviceRef?.let { CFRelease(it) }
                accountRef?.let { CFRelease(it) }
                dataRef?.let { CFRelease(it) }
            }
        }
        return true
    }

    override fun remove(key: String) {
        val query = CFDictionaryCreateMutable(null, 3, null, null) ?: return
        val serviceRef = CFBridgingRetain(serviceName)
        val accountRef = CFBridgingRetain(key)
        try {
            CFDictionaryAddValue(query, kSecClass, kSecClassGenericPassword)
            CFDictionaryAddValue(query, kSecAttrService, serviceRef)
            CFDictionaryAddValue(query, kSecAttrAccount, accountRef)
            SecItemDelete(query)
        } finally {
            CFRelease(query)
            serviceRef?.let { CFRelease(it) }
            accountRef?.let { CFRelease(it) }
        }
    }

    override fun clear() {
        val query = CFDictionaryCreateMutable(null, 2, null, null) ?: return
        val serviceRef = CFBridgingRetain(serviceName)
        try {
            CFDictionaryAddValue(query, kSecClass, kSecClassGenericPassword)
            CFDictionaryAddValue(query, kSecAttrService, serviceRef)
            SecItemDelete(query)
        } finally {
            CFRelease(query)
            serviceRef?.let { CFRelease(it) }
        }
    }
}

actual fun createSecureKeyValueStore(
    context: PlatformContext,
    storageName: String,
    keyAlias: String,
): SecureKeyValueStore = IosKeychainStore("com.mercury.yktwx.$storageName")

actual fun createAppDirectories(context: PlatformContext): AppDirectories = object : AppDirectories {
    private val appSupport: String =
        (NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).firstOrNull() as? String)
            ?: (NSFileManager.defaultManager.currentDirectoryPath)
    private val caches: String =
        (NSSearchPathForDirectoriesInDomains(NSCachesDirectory, NSUserDomainMask, true).firstOrNull() as? String)
            ?: appSupport

    override val filesDir: Path = "$appSupport/CaiXiaoTong".toPath().also {
        FileSystem.SYSTEM.createDirectories(it)
    }
    override val cacheDir: Path = "$caches/CaiXiaoTong".toPath().also {
        FileSystem.SYSTEM.createDirectories(it)
    }
    override val fileSystem: FileSystem = FileSystem.SYSTEM
}

actual fun decodeImageBitmap(bytes: ByteArray, maxDimension: Int?): ImageBitmap? = runCatching {
    if (bytes.isEmpty()) return null
    val image = Image.makeFromEncoded(bytes)
    val limit = maxDimension?.takeIf { it > 0 }
    val largest = max(image.width, image.height)
    if (limit == null || largest <= limit) {
        return@runCatching image.toComposeImageBitmap()
    }
    val scale = limit.toFloat() / largest.toFloat()
    val targetWidth = (image.width * scale).roundToInt().coerceAtLeast(1)
    val targetHeight = (image.height * scale).roundToInt().coerceAtLeast(1)
    val surface = Surface.makeRasterN32Premul(targetWidth, targetHeight)
    surface.canvas.drawImageRect(
        image = image,
        src = Rect.makeXYWH(0f, 0f, image.width.toFloat(), image.height.toFloat()),
        dst = Rect.makeXYWH(0f, 0f, targetWidth.toFloat(), targetHeight.toFloat()),
        samplingMode = SamplingMode.LINEAR,
        paint = Paint().apply { isAntiAlias = true },
        strict = true,
    )
    surface.makeImageSnapshot().toComposeImageBitmap()
}.getOrNull()

actual fun platformLog(tag: String, message: String, throwable: Throwable?) {
    val suffix = throwable?.let { " | ${it.message}" }.orEmpty()
    NSLog("[$tag] $message$suffix")
}
