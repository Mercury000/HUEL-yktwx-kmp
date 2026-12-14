package com.mercury.yktwx.data

import kotlin.time.Instant

data class UpdateRelease(
    val packageName: String,
    val versionCode: Int,
    val versionName: String,
    val minSdk: Int = 34,
    val maxForcedVersionCode: Int = 0,
    val policyRevision: Long = 0,
    val channel: String = "stable",
    val publishedAt: Instant? = null,
    val notesMarkdown: String = "",
    val sha256: String = "",
    val sizeBytes: Long = 0,
    val downloadUrls: List<String> = emptyList(),
    val expiresAt: Instant? = null,
    val signedManifest: String = "",
    val signingCertSha256: String = "",
) {
    fun required(installedVersion: Int): Boolean =
        versionCode > installedVersion && installedVersion <= maxForcedVersionCode
}

enum class UpdateCheckReason { UpToDate, PartiallyChecked, Unavailable, Rejected }

data class UpdateCheckResult(
    val release: UpdateRelease? = null,
    val reason: UpdateCheckReason = UpdateCheckReason.UpToDate,
    val message: String? = null,
    val resolvedChannels: Set<String>? = null,
    val availableChannels: Set<String>? = null,
)

enum class UpdateMetadataRejection { InvalidSignature, Stale, Conflict, InvalidFormat }

class UpdateMetadataRejected(val reason: UpdateMetadataRejection, message: String) : Exception(message)
