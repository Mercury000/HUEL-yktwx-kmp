package com.mercury.yktwx.data.life

import com.mercury.yktwx.platform.PlatformContext
import com.mercury.yktwx.platform.createSecureKeyValueStore
import com.mercury.yktwx.platform.platformDefaultUserAgent
import com.mercury.yktwx.platform.randomUuid

/** Official 7.0.75 uses the device WebView UA and an independently persisted 32-character SSID. */
internal class HellobikeClientIdentity(private val context: PlatformContext) {
    private val agent by lazy { platformDefaultUserAgent(context) }
    private val store by lazy { createSecureKeyValueStore(context, "hellobike_client_identity", "yktwx.hellobike.id.v1") }
    private val sessionId by lazy {
        store.readString("ssid")?.takeIf { it.matches(Regex("[a-f0-9]{32}")) }
            ?: randomUuid().replace("-", "").also { generated ->
                store.writeStrings(mapOf("ssid" to generated))
            }
    }
    fun userAgent(): String = agent
    fun ssid(): String = sessionId
}
