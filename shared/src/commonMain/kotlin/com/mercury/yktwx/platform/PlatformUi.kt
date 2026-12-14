package com.mercury.yktwx.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.mercury.yktwx.data.PlatformIntent
import com.mercury.yktwx.data.life.LifePaymentLaunch
import com.mercury.yktwx.di.AppContainer
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong

val LocalAppContainer = staticCompositionLocalOf<AppContainer> {
    error("AppContainer not provided")
}

@Composable
expect fun platformBackHandler(enabled: Boolean = true, onBack: () -> Unit)

expect fun platformShowToast(context: PlatformContext, message: String)

expect fun platformOpenUrl(context: PlatformContext, url: String): Boolean

@Composable
expect fun platformScreenBrightness(boost: Boolean)

@Composable
expect fun platformScreenshotReminder(active: Boolean, onScreenshot: () -> Unit)

@Composable
expect fun platformRememberPhotoPicker(onPicked: (String?) -> Unit): () -> Boolean

@Composable
expect fun platformRememberLocationPermission(onResult: (Boolean) -> Unit): () -> Unit

expect fun platformHasLocationPermission(context: PlatformContext): Boolean

expect fun platformOpenAppSettings(context: PlatformContext): Boolean

@Composable
expect fun platformRememberUpdateLauncher(
    onAuthReturned: () -> Unit,
    onInstallReturned: (Int) -> Unit,
): Pair<(PlatformIntent) -> Unit, (PlatformIntent) -> Unit>

@Composable
expect fun platformRememberExternalPaymentLauncher(
    onResult: (Long, String?) -> Unit,
): (LifePaymentLaunch) -> Boolean

@Composable
expect fun platformRememberScannerLauncher(
    transitionStyle: Int,
    appearance: Any?,
    onScanned: (String?) -> Unit,
): (() -> Unit)?

fun platformFormatDecimal(value: Double, decimals: Int = 2): String {
    if (!value.isFinite()) return "0"
    val factor = 10.0.pow(decimals)
    val scaled = (abs(value) * factor).roundToLong()
    val sign = if (value < 0.0 && scaled != 0L) "-" else ""
    if (decimals <= 0) return "$sign$scaled"
    val digits = scaled.toString().padStart(decimals + 1, '0')
    val split = digits.length - decimals
    return "$sign${digits.substring(0, split)}.${digits.substring(split)}"
}

fun platformFormatInt2(value: Int): String = value.toString().padStart(2, '0')

fun platformParseCentsOrNull(raw: String): Long? {
    val text = raw.trim()
    if (text.isEmpty()) return null
    val negative = text.startsWith('-')
    val body = if (negative || text.startsWith('+')) text.substring(1) else text
    if (body.isEmpty()) return null
    val dot = body.indexOf('.')
    val intPart = if (dot >= 0) body.substring(0, dot) else body
    val fracPart = if (dot >= 0) body.substring(dot + 1) else ""
    if (dot >= 0 && fracPart.contains('.')) return null
    if (intPart.isEmpty() && fracPart.isEmpty()) return null
    if (!intPart.all { it.isDigit() } || !fracPart.all { it.isDigit() }) return null
    val whole = if (intPart.isEmpty()) 0L else intPart.toLongOrNull() ?: return null
    val d1 = fracPart.getOrNull(0)?.digitToInt() ?: 0
    val d2 = fracPart.getOrNull(1)?.digitToInt() ?: 0
    val roundUp = (fracPart.getOrNull(2)?.digitToInt() ?: 0) >= 5
    val cents = whole * 100L + d1 * 10L + d2 + if (roundUp) 1L else 0L
    return if (negative) -cents else cents
}

fun platformFormatYuanOrNull(raw: String): String? {
    val cents = platformParseCentsOrNull(raw) ?: return null
    val sign = if (cents < 0L) "-" else ""
    val absCents = abs(cents)
    return "$sign${absCents / 100L}.${(absCents % 100L).toString().padStart(2, '0')}"
}
