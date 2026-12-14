package com.mercury.yktwx.platform

import kotlin.time.TimeSource

private val bootMark = TimeSource.Monotonic.markNow()

actual fun monotonicMillis(): Long = bootMark.elapsedNow().inWholeMilliseconds
