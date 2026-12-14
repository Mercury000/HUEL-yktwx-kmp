package com.mercury.yktwx.platform

import android.os.SystemClock

actual fun monotonicMillis(): Long = SystemClock.elapsedRealtime()
