package com.mercury.yktwx.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import com.mercury.yktwx.data.PlatformIntent
import com.mercury.yktwx.data.life.LifePaymentLaunch
import platform.CoreLocation.CLLocationManager
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedAlways
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedWhenInUse
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSURL
import platform.UIKit.UIAlertAction
import platform.UIKit.UIAlertActionStyleDefault
import platform.UIKit.UIAlertController
import platform.UIKit.UIAlertControllerStyleAlert
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UIKit.UIApplicationUserDidTakeScreenshotNotification
import platform.UIKit.UIScreen

@Composable
actual fun platformBackHandler(enabled: Boolean, onBack: () -> Unit) = Unit

actual fun platformShowToast(context: PlatformContext, message: String) {
    val root = UIApplication.sharedApplication.keyWindow?.rootViewController ?: return
    val alert = UIAlertController.alertControllerWithTitle(
        title = null,
        message = message,
        preferredStyle = UIAlertControllerStyleAlert,
    )
    alert.addAction(UIAlertAction.actionWithTitle("确定", style = UIAlertActionStyleDefault, handler = null))
    root.presentViewController(alert, animated = true, completion = null)
}

actual fun platformOpenUrl(context: PlatformContext, url: String): Boolean {
    val nsUrl = NSURL.URLWithString(url) ?: return false
    if (!UIApplication.sharedApplication.canOpenURL(nsUrl)) {
        UIApplication.sharedApplication.openURL(nsUrl, options = emptyMap<Any?, Any>(), completionHandler = null)
        return false
    }
    UIApplication.sharedApplication.openURL(nsUrl, options = emptyMap<Any?, Any>(), completionHandler = null)
    return true
}

@Composable
actual fun platformScreenBrightness(boost: Boolean) {
    DisposableEffect(boost) {
        val screen = UIScreen.mainScreen
        val previous = screen.brightness
        if (boost) {
            screen.brightness = 0.85
        }
        onDispose {
            if (boost) {
                screen.brightness = previous
            }
        }
    }
}

@Composable
actual fun platformScreenshotReminder(active: Boolean, onScreenshot: () -> Unit) {
    val currentCallback = rememberUpdatedState(onScreenshot)
    DisposableEffect(active) {
        if (!active) return@DisposableEffect onDispose {}
        val observer = NSNotificationCenter.defaultCenter.addObserverForName(
            name = UIApplicationUserDidTakeScreenshotNotification,
            `object` = null,
            queue = null,
        ) { _ ->
            currentCallback.value()
        }
        onDispose {
            NSNotificationCenter.defaultCenter.removeObserver(observer)
        }
    }
}

@Composable
actual fun platformRememberPhotoPicker(onPicked: (String?) -> Unit): () -> Boolean {
    return { false }
}

@Composable
actual fun platformRememberLocationPermission(onResult: (Boolean) -> Unit): () -> Unit {
    val cb = rememberUpdatedState(onResult)
    return {
        val manager = CLLocationManager()
        manager.requestWhenInUseAuthorization()
        val status = CLLocationManager.authorizationStatus()
        cb.value(status == kCLAuthorizationStatusAuthorizedWhenInUse || status == kCLAuthorizationStatusAuthorizedAlways)
    }
}

actual fun platformHasLocationPermission(context: PlatformContext): Boolean {
    val status = CLLocationManager.authorizationStatus()
    return status == kCLAuthorizationStatusAuthorizedWhenInUse || status == kCLAuthorizationStatusAuthorizedAlways
}

actual fun platformOpenAppSettings(context: PlatformContext): Boolean {
    return platformOpenUrl(context, UIApplicationOpenSettingsURLString)
}

@Composable
actual fun platformRememberUpdateLauncher(
    onAuthReturned: () -> Unit,
    onInstallReturned: (Int) -> Unit,
): Pair<(PlatformIntent) -> Unit, (PlatformIntent) -> Unit> {
    return ({ intent: PlatformIntent -> platformOpenUrl(PlatformContext(), intent.url) }) to
        ({ intent: PlatformIntent -> platformOpenUrl(PlatformContext(), intent.url) })
}

@Composable
actual fun platformRememberExternalPaymentLauncher(
    onResult: (Long, String?) -> Unit,
): (LifePaymentLaunch) -> Boolean {
    return { request ->
        val url = when {
            request.payload.startsWith("http://") || request.payload.startsWith("https://") || request.payload.contains("://") -> request.payload
            request.method == "13" && request.payload.isNotBlank() ->
                "alipay://alipayclient/?${urlEncode("{\"fromAppUrlScheme\":\"yktwx\",\"requestType\":\"SafePay\",\"dataString\":\"${request.payload}\"}")}"
            else -> null
        }
        if (url != null) platformOpenUrl(PlatformContext(), url) else false
    }
}

@Composable
actual fun platformRememberScannerLauncher(
    transitionStyle: Int,
    appearance: Any?,
    onScanned: (String?) -> Unit,
): (() -> Unit)? = null
