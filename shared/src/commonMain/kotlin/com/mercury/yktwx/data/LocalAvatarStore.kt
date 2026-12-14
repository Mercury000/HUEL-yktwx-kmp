package com.mercury.yktwx.data

import com.mercury.yktwx.platform.AppDirectories
import com.mercury.yktwx.platform.PlatformContext
import com.mercury.yktwx.platform.PlatformLock
import com.mercury.yktwx.platform.createAppDirectories
import com.mercury.yktwx.platform.deleteQuietly
import com.mercury.yktwx.platform.readBytesOrNull
import com.mercury.yktwx.platform.sha256Hex
import com.mercury.yktwx.platform.validateStoredAvatarBytes
import com.mercury.yktwx.platform.withLock
import com.mercury.yktwx.platform.writeBytesAtomic
import okio.Path

/** User-chosen images are settings, separate from disposable network snapshots. */
internal class LocalAvatarStore(private val dirs: AppDirectories) {
    constructor(context: PlatformContext) : this(createAppDirectories(context))

    private val lock = PlatformLock()
    private val directory: Path get() = dirs.filesDir / "avatars-v1"

    private fun file(owner: String): Path {
        require(owner.isNotBlank())
        return directory / "${sha256Hex(owner)}.webp"
    }

    fun read(owner: String): ByteArray? = lock.withLock {
        val target = file(owner)
        val bytes = dirs.readBytesOrNull(target) ?: return@withLock null
        if (validateStoredAvatarBytes(bytes, MaxBytes)) {
            bytes
        } else {
            dirs.deleteQuietly(target)
            null
        }
    }

    fun write(owner: String, bytes: ByteArray, checkActive: () -> Unit = {}) = lock.withLock {
        require(bytes.isNotEmpty() && bytes.size <= MaxBytes)
        checkActive()
        dirs.writeBytesAtomic(file(owner), bytes)
    }

    fun remove(owner: String) = lock.withLock {
        val target = file(owner)
        dirs.deleteQuietly(target)
        check(!dirs.fileSystem.exists(target))
    }

    companion object { const val MaxBytes = 200 * 1024 }
}
