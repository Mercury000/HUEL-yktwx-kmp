package com.mercury.yktwx.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mercury.yktwx.platform.PlatformContext
import com.mercury.yktwx.platform.createAppDirectories
import com.mercury.yktwx.platform.currentTimeMillis
import com.mercury.yktwx.platform.readBytesOrNull
import com.mercury.yktwx.platform.writeBytesAtomic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private data class UsageConsentRecord(
    val acceptedHash: String? = null,
    val knownHash: String? = null,
    val acceptedAt: Long = 0L,
    val setupPending: Boolean = false,
)

class UsageConsent(
    context: PlatformContext,
    private val hash: String,
    private val previousLogin: Boolean = false,
    private val onRevoked: () -> Unit = {},
) {
    private val dirs = createAppDirectories(context)
    private val path = dirs.filesDir.resolve("usage_consent.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun readRecord(): UsageConsentRecord = runCatching {
        val bytes = dirs.readBytesOrNull(path) ?: return UsageConsentRecord()
        json.decodeFromString(UsageConsentRecord.serializer(), bytes.decodeToString())
    }.getOrDefault(UsageConsentRecord())

    private fun writeRecord(record: UsageConsentRecord): Boolean = runCatching {
        val bytes = json.encodeToString(UsageConsentRecord.serializer(), record).encodeToByteArray()
        dirs.writeBytesAtomic(path, bytes)
        true
    }.getOrDefault(false)

    private val initial = readRecord()
    private var previousHash by mutableStateOf(initial.acceptedHash ?: initial.knownHash)
    internal val needsFirstRunNotice: Boolean
        get() = previousHash == null && !previousLogin
    internal var setupPending by mutableStateOf(initial.setupPending)
        private set
    val confirmationHint: String?
        get() = when {
            accepted -> null
            previousHash != null && previousHash != hash -> "使用须知已更新，请重新阅读并同意后使用。"
            previousHash == null && previousLogin -> "使用前需阅读并同意使用须知。"
            else -> null
        }
    var accepted by mutableStateOf(initial.acceptedHash == hash)
        private set

    suspend fun accept() = saveAgreement(startSetup = false)

    internal suspend fun acceptForSetup() = saveAgreement(startSetup = true)

    private suspend fun saveAgreement(startSetup: Boolean) = withContext(NonCancellable) {
        val saved = withContext(Dispatchers.IO) {
            val current = readRecord()
            writeRecord(
                current.copy(
                    acceptedHash = hash,
                    knownHash = hash,
                    acceptedAt = currentTimeMillis(),
                    setupPending = if (startSetup) true else current.setupPending,
                )
            )
        }
        check(saved) { "无法保存确认记录，请重试" }
        if (startSetup) setupPending = true
        previousHash = hash
        accepted = true
    }

    internal suspend fun finishSetup() = withContext(NonCancellable) {
        check(withContext(Dispatchers.IO) { writeRecord(readRecord().copy(setupPending = false)) })
        setupPending = false
    }

    fun revoke() {
        accepted = false
        onRevoked()
        writeRecord(readRecord().copy(acceptedHash = null, acceptedAt = 0L))
    }
}
