package com.mercury.yktwx.data

import com.mercury.yktwx.platform.HttpTransport
import com.mercury.yktwx.platform.PlatformContext

actual class PlatformIntent(val url: String)

internal actual fun createUpdateClients(
    context: PlatformContext,
    transport: HttpTransport,
): Pair<UpdateCheckClient, UpdateInstallerClient> =
    IosUpdateCheckClient to IosUpdateInstallerClient

private object IosUpdateCheckClient : UpdateCheckClient {
    override suspend fun check(request: UpdateRequest, store: UpdateCheckStore): UpdateCheckResult =
        UpdateCheckResult(UpdateCheckReason.CurrentOrNewer)
    override fun verifyCached(body: String, channel: String): Pair<UpdateRelease, String>? = null
}

private object IosUpdateInstallerClient : UpdateInstallerClient {
    override fun hasCachedPackage(release: UpdateRelease): Boolean = false
    override suspend fun download(release: UpdateRelease, onProgress: (UpdateDownloadState) -> Unit) {
        throw UnsupportedOperationException("iOS 版本请通过发布页或 TestFlight 更新")
    }
    override fun verify(release: UpdateRelease) = Unit
    override fun authorized(): Boolean = true
    override fun authorizationIntent(): PlatformIntent = PlatformIntent("https://github.com")
    override fun installIntent(release: UpdateRelease): PlatformIntent = PlatformIntent(release.downloadPageUrl.ifBlank { "https://github.com" })
}
