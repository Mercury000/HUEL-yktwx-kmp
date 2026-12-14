package com.mercury.yktwx.preview

internal object UiPreview {
    const val enabled = false

    fun requested(intent: Any? = null): Boolean = false
    fun lostRequested(intent: Any? = null): Boolean = false
}
