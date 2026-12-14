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
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import org.jetbrains.skia.Image
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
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

actual class PlatformContext

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private class IosKeychainStore(
    private val serviceName: String,
) : SecureKeyValueStore {
    override fun contains(key: String): Boolean = readString(key) != null

    override fun readString(key: String): String? = memScoped {
        val query = CFDictionaryCreateMutable(null, 5, null, null) ?: return null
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

    override fun writeStrings(values: Map<String, String>): Boolean {
        for ((key, value) in values) {
            remove(key)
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
    Image.makeFromEncoded(bytes).toComposeImageBitmap()
}.getOrNull()

actual fun platformLog(tag: String, message: String, throwable: Throwable?) {
    val suffix = throwable?.let { " | ${it.message}" }.orEmpty()
    NSLog("[$tag] $message$suffix")
}
