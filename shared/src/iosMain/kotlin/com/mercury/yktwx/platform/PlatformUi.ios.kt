package com.mercury.yktwx.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.mercury.yktwx.data.PlatformIntent
import com.mercury.yktwx.data.life.LifePaymentLaunch
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.CoreLocation.CLLocationManager
import platform.CoreLocation.CLLocationManagerDelegateProtocol
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedAlways
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedWhenInUse
import platform.CoreLocation.kCLAuthorizationStatusNotDetermined
import platform.Foundation.NSData
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSThread
import platform.Foundation.NSURL
import platform.UIKit.NSTextAlignmentCenter
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UIKit.UIApplicationUserDidTakeScreenshotNotification
import platform.UIKit.UIApplicationWillResignActiveNotification
import platform.UIKit.UIColor
import platform.UIKit.UIFont
import platform.UIKit.UIGraphicsBeginImageContextWithOptions
import platform.UIKit.UIGraphicsEndImageContext
import platform.UIKit.UIGraphicsGetImageFromCurrentImageContext
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIImageOrientation
import platform.UIKit.UIImagePickerController
import platform.UIKit.UIImagePickerControllerDelegateProtocol
import platform.UIKit.UIImagePickerControllerOriginalImage
import platform.UIKit.UIImagePickerControllerSourceType
import platform.UIKit.UILabel
import platform.UIKit.UINavigationControllerDelegateProtocol
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UIScreen
import platform.UIKit.UIView
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.darwin.DISPATCH_TIME_NOW
import platform.darwin.NSObject
import platform.darwin.dispatch_after
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_time
import platform.posix.memcpy

private const val TOAST_VIEW_TAG = 918273L

private fun findKeyWindow(): UIWindow? {
    val windowScenes = UIApplication.sharedApplication.connectedScenes.mapNotNull { it as? UIWindowScene }
    val activeScene = windowScenes.firstOrNull { it.activationState == UISceneActivationStateForegroundActive }
        ?: windowScenes.firstOrNull()
    val windows = activeScene?.windows?.mapNotNull { it as? UIWindow }.orEmpty()
    return windows.firstOrNull { it.isKeyWindow() } ?: windows.firstOrNull()
}

private fun topViewController(): UIViewController? {
    var vc = findKeyWindow()?.rootViewController ?: return null
    while (true) {
        val next = vc.presentedViewController ?: break
        vc = next
    }
    return vc
}

@Composable
actual fun platformBackHandler(enabled: Boolean, onBack: () -> Unit) = Unit

@OptIn(ExperimentalForeignApi::class)
actual fun platformShowToast(context: PlatformContext, message: String) {
    if (message.isBlank()) return
    dispatch_async(dispatch_get_main_queue()) {
        val window = findKeyWindow() ?: return@dispatch_async
        window.viewWithTag(TOAST_VIEW_TAG)?.removeFromSuperview()
        val (windowW, windowH) = window.bounds.useContents { size.width to size.height }
        val bottomInset = window.safeAreaInsets.useContents { bottom }
        val maxLabelWidth = (windowW - 64.0).coerceAtLeast(120.0)
        val label = UILabel(frame = CGRectMake(0.0, 0.0, maxLabelWidth, 0.0)).apply {
            text = message
            textColor = UIColor.whiteColor
            font = UIFont.systemFontOfSize(14.0)
            numberOfLines = 0
            textAlignment = NSTextAlignmentCenter
        }
        val (textW, textH) = label.sizeThatFits(CGSizeMake(maxLabelWidth, 240.0)).useContents { width to height }
        val padH = 18.0
        val padV = 10.0
        val pillW = (textW + padH * 2.0).coerceAtMost(windowW - 32.0)
        val pillH = textH + padV * 2.0
        val originX = (windowW - pillW) / 2.0
        val originY = (windowH - bottomInset - pillH - 64.0).coerceAtLeast(64.0)
        label.setFrame(CGRectMake(padH, padV, pillW - padH * 2.0, textH))
        val pill = UIView(frame = CGRectMake(originX, originY, pillW, pillH)).apply {
            tag = TOAST_VIEW_TAG
            backgroundColor = UIColor.colorWithWhite(0.12, alpha = 0.88)
            layer.cornerRadius = (pillH / 2.0).coerceAtMost(20.0)
            clipsToBounds = true
            setUserInteractionEnabled(false)
            alpha = 0.0
            addSubview(label)
        }
        window.addSubview(pill)
        UIView.animateWithDuration(0.2, animations = { pill.alpha = 1.0 })
        dispatch_after(dispatch_time(DISPATCH_TIME_NOW, 2_200_000_000L), dispatch_get_main_queue()) {
            UIView.animateWithDuration(
                duration = 0.25,
                animations = { pill.alpha = 0.0 },
                completion = { _ -> pill.removeFromSuperview() },
            )
        }
    }
}

actual fun platformOpenUrl(context: PlatformContext, url: String): Boolean {
    val nsUrl = NSURL.URLWithString(url) ?: return false
    val scheme = nsUrl.scheme?.lowercase().orEmpty()
    val isStandard = scheme == "http" || scheme == "https" || scheme == "app-settings"
    val app = UIApplication.sharedApplication
    if (NSThread.isMainThread()) {
        if (!isStandard && !app.canOpenURL(nsUrl)) return false
        app.openURL(nsUrl, options = emptyMap<Any?, Any>(), completionHandler = null)
        return true
    }
    dispatch_async(dispatch_get_main_queue()) {
        if (isStandard || app.canOpenURL(nsUrl)) {
            app.openURL(nsUrl, options = emptyMap<Any?, Any>(), completionHandler = null)
        }
    }
    return true
}

@Composable
actual fun platformScreenBrightness(boost: Boolean) {
    DisposableEffect(boost) {
        val screen = UIScreen.mainScreen
        val previous = screen.brightness
        if (boost) {
            screen.brightness = maxOf(previous, 0.85)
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

@OptIn(ExperimentalForeignApi::class)
private fun normalizeImageOrientation(image: UIImage): UIImage {
    if (image.imageOrientation == UIImageOrientation.UIImageOrientationUp) return image
    val (w, h) = image.size.useContents { width to height }
    if (w <= 0.0 || h <= 0.0) return image
    UIGraphicsBeginImageContextWithOptions(CGSizeMake(w, h), false, image.scale)
    return try {
        image.drawInRect(CGRectMake(0.0, 0.0, w, h))
        UIGraphicsGetImageFromCurrentImageContext() ?: image
    } finally {
        UIGraphicsEndImageContext()
    }
}

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun platformRememberPhotoPicker(onPicked: (String?) -> Unit): () -> Boolean {
    val cb = rememberUpdatedState(onPicked)
    val dirs = remember { createAppDirectories(PlatformContext()) }
    val pickerDelegate = remember(dirs) {
        object : NSObject(), UIImagePickerControllerDelegateProtocol, UINavigationControllerDelegateProtocol {
            override fun imagePickerController(
                picker: UIImagePickerController,
                didFinishPickingMediaWithInfo: Map<Any?, *>,
            ) {
                val rawImage = didFinishPickingMediaWithInfo[UIImagePickerControllerOriginalImage] as? UIImage
                val savedUri = rawImage?.let { image ->
                    runCatching {
                        val normalized = normalizeImageOrientation(image)
                        val jpeg: NSData = UIImageJPEGRepresentation(normalized, 0.92) ?: return@runCatching null
                        val bytes = ByteArray(jpeg.length.toInt())
                        if (bytes.isNotEmpty()) {
                            bytes.usePinned { pinned ->
                                memcpy(pinned.addressOf(0), jpeg.bytes, jpeg.length)
                            }
                        }
                        val path = dirs.cacheDir.resolve("picked_avatar_${currentTimeMillis()}.jpg")
                        dirs.writeBytesAtomic(path, bytes)
                        "file://$path"
                    }.getOrNull()
                }
                picker.dismissViewControllerAnimated(true, completion = null)
                cb.value(savedUri)
            }

            override fun imagePickerControllerDidCancel(picker: UIImagePickerController) {
                picker.dismissViewControllerAnimated(true, completion = null)
                cb.value(null)
            }
        }
    }
    return {
        val presenter = topViewController()
        if (presenter == null || !UIImagePickerController.isSourceTypeAvailable(UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypePhotoLibrary)) {
            false
        } else {
            val picker = UIImagePickerController().apply {
                sourceType = UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypePhotoLibrary
                allowsEditing = false
                delegate = pickerDelegate
            }
            presenter.presentViewController(picker, animated = true, completion = null)
            true
        }
    }
}

@Composable
actual fun platformRememberLocationPermission(onResult: (Boolean) -> Unit): () -> Unit {
    val cb = rememberUpdatedState(onResult)
    val holder = remember {
        object {
            val manager = CLLocationManager()
            var waiting = false
            val delegate = object : NSObject(), CLLocationManagerDelegateProtocol {
                override fun locationManagerDidChangeAuthorization(manager: CLLocationManager) {
                    if (!waiting) return
                    val status = manager.authorizationStatus
                    if (status == kCLAuthorizationStatusNotDetermined) return
                    waiting = false
                    cb.value(
                        status == kCLAuthorizationStatusAuthorizedWhenInUse ||
                            status == kCLAuthorizationStatusAuthorizedAlways,
                    )
                }
            }

            init {
                manager.delegate = delegate
            }
        }
    }
    DisposableEffect(holder) {
        onDispose {
            holder.waiting = false
            holder.manager.delegate = null
        }
    }
    return {
        val status = holder.manager.authorizationStatus
        if (status == kCLAuthorizationStatusNotDetermined) {
            holder.waiting = true
            holder.manager.requestWhenInUseAuthorization()
        } else {
            cb.value(
                status == kCLAuthorizationStatusAuthorizedWhenInUse ||
                    status == kCLAuthorizationStatusAuthorizedAlways,
            )
        }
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
    val open: (PlatformIntent) -> Unit = { intent -> platformOpenUrl(PlatformContext(), intent.url) }
    return open to open
}

@Composable
actual fun platformRememberExternalPaymentLauncher(
    onResult: (Long, String?) -> Unit,
): (LifePaymentLaunch) -> Boolean {
    val cb = rememberUpdatedState(onResult)
    val pendingRequestId = remember { mutableStateOf<Long?>(null) }
    val leftApp = remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val center = NSNotificationCenter.defaultCenter
        val resignObserver = center.addObserverForName(
            name = UIApplicationWillResignActiveNotification,
            `object` = null,
            queue = null,
        ) { _ ->
            if (pendingRequestId.value != null) {
                leftApp.value = true
            }
        }
        val activeObserver = center.addObserverForName(
            name = UIApplicationDidBecomeActiveNotification,
            `object` = null,
            queue = null,
        ) { _ ->
            val id = pendingRequestId.value
            if (id != null && leftApp.value) {
                pendingRequestId.value = null
                leftApp.value = false
                cb.value(id, null)
            }
        }
        onDispose {
            center.removeObserver(resignObserver)
            center.removeObserver(activeObserver)
        }
    }
    return { request ->
        val ctx = PlatformContext()
        val candidates = when {
            request.payload.startsWith("http://") || request.payload.startsWith("https://") || request.payload.contains("://") ->
                listOf(request.payload)
            request.method == "13" && request.payload.isNotBlank() -> {
                val jsonPayload = buildJsonObject {
                    put("fromAppUrlScheme", "yktwx")
                    put("requestType", "SafePay")
                    put("dataString", request.payload)
                }.toString()
                val encoded = urlEncode(jsonPayload)
                listOf("alipays://alipayclient/?$encoded", "alipay://alipayclient/?$encoded")
            }
            request.method == "52" && request.payload.isNotBlank() -> {
                val payData = base64Encode("tn=${request.payload},resultURL=yktwx://uppayresult?result=,usetestmode=false".encodeToByteArray())
                listOf("uppaywallet://uppay?paydata=${urlEncode(payData)}")
            }
            else -> emptyList()
        }
        pendingRequestId.value = request.id
        leftApp.value = false
        val launched = candidates.any { candidate -> platformOpenUrl(ctx, candidate) }
        if (!launched) {
            pendingRequestId.value = null
            leftApp.value = false
        }
        launched
    }
}

@Composable
actual fun platformRememberScannerLauncher(
    transitionStyle: Int,
    appearance: Any?,
    onScanned: (String?) -> Unit,
): (() -> Unit)? = null
