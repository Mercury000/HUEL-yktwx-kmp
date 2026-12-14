package com.mercury.yktwx.platform

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.mercury.yktwx.data.PlatformIntent
import com.mercury.yktwx.data.life.LifePaymentLaunch

object AndroidPlatformUiHooks {
    var scannerLauncherProvider: (@Composable (Int, Any?, (String?) -> Unit) -> (() -> Unit)?)? = null
    var paymentLauncherProvider: (@Composable ((Long, String?) -> Unit) -> (LifePaymentLaunch) -> Boolean)? = null
}

@Composable
actual fun platformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = enabled, onBack = onBack)
}

actual fun platformShowToast(context: PlatformContext, message: String) {
    Toast.makeText(context.androidContext, message, Toast.LENGTH_SHORT).show()
}

actual fun platformOpenUrl(context: PlatformContext, url: String): Boolean {
    return runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.androidContext.startActivity(intent)
        true
    }.getOrDefault(false)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
actual fun platformScreenBrightness(boost: Boolean) {
    val context = LocalContext.current
    DisposableEffect(boost, context) {
        val activity = context.findActivity()
        val window = activity?.window
        val previous = window?.attributes?.screenBrightness
        if (boost && window != null) {
            val params = window.attributes
            params.screenBrightness = 0.85f
            window.attributes = params
        }
        onDispose {
            if (boost && window != null && previous != null) {
                val params = window.attributes
                params.screenBrightness = previous
                window.attributes = params
            }
        }
    }
}

@Composable
actual fun platformScreenshotReminder(active: Boolean, onScreenshot: () -> Unit) {
    val activity = LocalActivity.current
    val currentCallback = rememberUpdatedState(onScreenshot)
    DisposableEffect(active, activity) {
        if (!active || activity == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return@DisposableEffect onDispose {}
        }
        val listener = Activity.ScreenCaptureCallback { currentCallback.value() }
        runCatching { activity.registerScreenCaptureCallback(activity.mainExecutor, listener) }
        onDispose {
            runCatching { activity.unregisterScreenCaptureCallback(listener) }
        }
    }
}

@Composable
actual fun platformRememberPhotoPicker(onPicked: (String?) -> Unit): () -> Boolean {
    val currentCallback = rememberUpdatedState(onPicked)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        currentCallback.value(uri?.toString())
    }
    return {
        runCatching {
            launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            true
        }.getOrDefault(false)
    }
}

@Composable
actual fun platformRememberLocationPermission(onResult: (Boolean) -> Unit): () -> Unit {
    val currentCallback = rememberUpdatedState(onResult)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        currentCallback.value(granted)
    }
    return {
        launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }
}

actual fun platformHasLocationPermission(context: PlatformContext): Boolean {
    val ctx = context.androidContext
    return ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
}

actual fun platformOpenAppSettings(context: PlatformContext): Boolean {
    return runCatching {
        val ctx = context.androidContext
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(intent)
        true
    }.getOrDefault(false)
}

@Composable
actual fun platformRememberUpdateLauncher(
    onAuthReturned: () -> Unit,
    onInstallReturned: (Int) -> Unit,
): Pair<(PlatformIntent) -> Unit, (PlatformIntent) -> Unit> {
    val authCb = rememberUpdatedState(onAuthReturned)
    val installCb = rememberUpdatedState(onInstallReturned)
    val authLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        authCb.value()
    }
    val installLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        installCb.value(result.resultCode)
    }
    val dispatch: (PlatformIntent) -> Unit = { intent ->
        if (intent.action == Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES) authLauncher.launch(intent)
        else installLauncher.launch(intent)
    }
    return ({ intent: PlatformIntent -> authLauncher.launch(intent) }) to dispatch
}

@Composable
actual fun platformRememberExternalPaymentLauncher(
    onResult: (Long, String?) -> Unit,
): (LifePaymentLaunch) -> Boolean {
    AndroidPlatformUiHooks.paymentLauncherProvider?.let { return it(onResult) }
    val context = LocalContext.current
    return { request ->
        val url = request.payload.takeIf { it.startsWith("http://") || it.startsWith("https://") || it.contains("://") }
        if (url != null) {
            platformOpenUrl(PlatformContext(context), url)
        } else {
            false
        }
    }
}

@Composable
actual fun platformRememberScannerLauncher(
    transitionStyle: Int,
    appearance: Any?,
    onScanned: (String?) -> Unit,
): (() -> Unit)? {
    return AndroidPlatformUiHooks.scannerLauncherProvider?.invoke(transitionStyle, appearance, onScanned)
}
