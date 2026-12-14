package com.mercury.yktwx

import com.mercury.yktwx.platform.PlatformContext

internal actual class PaymentMotionObserver actual constructor(
    context: PlatformContext,
    private val onEvent: (PaymentTurnDetector.Event) -> Unit,
) {
    actual fun start(): Boolean = false
    actual fun stop() = Unit
}
