package com.mercury.yktwx.data

import android.content.Intent
import android.net.Uri
import com.mercury.yktwx.platform.HttpTransport
import com.mercury.yktwx.platform.PlatformContext

actual typealias PlatformIntent = Intent

internal object AndroidUpdateBridge {
    var factory: ((PlatformContext, HttpTransport) -> Pair<UpdateCheckClient, UpdateInstallerClient>)? = null
}

internal actual fun createUpdateClients(
    context: PlatformContext,
    transport: HttpTransport,
): Pair<UpdateCheckClient, UpdateInstallerClient> {
    AndroidUpdateBridge.factory?.let { return it(context, transport) }
    return NoOpUpdateCheckClient to NoOpUpdateInstallerClient
}

private object NoOpUpdateCheckClient : UpdateCheckClient {
    override suspend fun check(request: UpdateRequest, store: UpdateCheckStore): UpdateCheckResult =
        UpdateCheckResult(UpdateCheckReason.CurrentOrNewer)
    override fun verifyCached(body: String, channel: String): Pair<UpdateRelease, String>? = null
}

private object NoOpUpdateInstallerClient : UpdateInstallerClient {
    override fun hasCachedPackage(release: UpdateRelease): Boolean = false
    override suspend fun download(release: UpdateRelease, onProgress: (UpdateDownloadState) -> Unit) {
        throw UnsupportedOperationException("当前环境未注册更新安装器")
    }
    override fun verify(release: UpdateRelease) = Unit
    override fun authorized(): Boolean = false
    override fun authorizationIntent(): PlatformIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com"))
    override fun installIntent(release: UpdateRelease): PlatformIntent = Intent(Intent.ACTION_VIEW, Uri.parse(release.downloadPageUrl.ifBlank { "https://github.com" }))
}
