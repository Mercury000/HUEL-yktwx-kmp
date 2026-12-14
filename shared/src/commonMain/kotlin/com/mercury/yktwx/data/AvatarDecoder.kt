package com.mercury.yktwx.data

import com.mercury.yktwx.platform.PlatformContext

expect class AvatarDecoder(context: PlatformContext) {
    fun readBytes(uri: String): ByteArray
    fun retain(uri: String)
    fun release(uri: String)
}
