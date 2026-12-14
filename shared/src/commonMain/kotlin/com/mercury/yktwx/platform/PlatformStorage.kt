package com.mercury.yktwx.platform

import androidx.compose.ui.graphics.ImageBitmap
import okio.FileSystem
import okio.Path

expect class PlatformContext

interface SecureKeyValueStore {
    fun contains(key: String): Boolean
    fun readString(key: String): String?
    fun writeStrings(values: Map<String, String>): Boolean
    fun remove(key: String)
    fun clear()
}

expect fun createSecureKeyValueStore(
    context: PlatformContext,
    storageName: String,
    keyAlias: String,
): SecureKeyValueStore

interface AppDirectories {
    val filesDir: Path
    val cacheDir: Path
    val fileSystem: FileSystem
}

expect fun createAppDirectories(context: PlatformContext): AppDirectories

fun AppDirectories.readBytesOrNull(path: Path): ByteArray? = runCatching {
    if (!fileSystem.exists(path)) return null
    fileSystem.read(path) { readByteArray() }
}.getOrNull()

fun AppDirectories.writeBytesAtomic(path: Path, bytes: ByteArray) {
    path.parent?.let { fileSystem.createDirectories(it) }
    val temp = path.parent?.resolve("${path.name}.${randomUuid()}.tmp")
        ?: Path.DIRECTORY_SEPARATOR.let { path }
    fileSystem.write(temp) { write(bytes) }
    fileSystem.atomicMove(temp, path)
}

fun AppDirectories.deleteQuietly(path: Path) {
    runCatching { fileSystem.delete(path, mustExist = false) }.getOrNull()
}

expect fun decodeImageBitmap(bytes: ByteArray, maxDimension: Int? = null): ImageBitmap?

expect fun platformLog(tag: String, message: String, throwable: Throwable? = null)
