package com.mercury.yktwx

import android.app.Application
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.camera2.Camera2Config
import androidx.camera.core.CameraXConfig
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityOptionsCompat
import com.mercury.yktwx.analytics.UmengAnalyticsBackend
import com.mercury.yktwx.data.UsageNotice
import com.mercury.yktwx.di.AppContainer
import com.mercury.yktwx.platform.AndroidPlatformUiHooks
import com.mercury.yktwx.platform.PlatformContext
import com.mercury.yktwx.ui.UsageConsent
import com.mercury.yktwx.ui.components.AndroidCameraDeviceScanner
import com.mercury.yktwx.ui.components.AndroidDeviceScannerHost
import com.mercury.yktwx.ui.components.CameraXDeviceCameraBackend
import java.util.concurrent.Executors

class YktApplication : Application(), CameraXConfig.Provider {
    lateinit var container: AppContainer
        private set
    lateinit var consent: UsageConsent
        private set

    override fun onCreate() {
        super.onCreate()
        AndroidDeviceScannerHost.content = { active, onScanned, modifier, immersive, onManualInput, recognitionStartAllowed ->
            val backendFactory = remember {
                { ctx: android.content.Context -> CameraXDeviceCameraBackend(ctx, PreviewView.ImplementationMode.PERFORMANCE) }
            }
            AndroidCameraDeviceScanner(
                active = active,
                onScanned = onScanned,
                modifier = modifier,
                immersive = immersive,
                onManualInput = onManualInput,
                recognitionStartAllowed = recognitionStartAllowed,
                cameraBackendFactory = backendFactory,
            )
        }
        AndroidPlatformUiHooks.scannerLauncherProvider = { transitionStyle, appearanceArg, onScanned ->
            val context = LocalContext.current
            val callback = rememberUpdatedState(onScanned)
            val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                val parsed = LifeScannerResult.read(result.resultCode, result.data)
                callback.value(parsed?.raw)
            }
            val launchScanner: () -> Unit = {
                runCatching { ProcessCameraProvider.getInstance(context) }
                val triple = appearanceArg as? Triple<*, *, *>
                val appearance = ScannerAppearance(
                    themeMode = (triple?.first as? Int) ?: 0,
                    accentMode = (triple?.second as? Int) ?: 0,
                    glassStyle = (triple?.third as? Boolean) ?: false,
                )
                val motion = ScannerWindowMotion.forStyle(transitionStyle)
                launcher.launch(
                    ScannerActivity.intent(context, transitionStyle, appearance),
                    ActivityOptionsCompat.makeCustomAnimation(context, motion.openEnter, motion.openExit),
                )
            }
            launchScanner
        }
        AndroidPlatformUiHooks.paymentLauncherProvider = { onResult ->
            val callback = rememberUpdatedState(onResult)
            val alipay = rememberLauncherForActivityResult(LifeAlipayContract()) { result ->
                if (result != null) callback.value(result.requestId, result.status)
            }
            val unionPay = rememberLauncherForActivityResult(LifeUnionPayContract()) { result ->
                if (result != null) callback.value(result.requestId, result.status)
            }
            val launchPayment: (com.mercury.yktwx.data.life.LifePaymentLaunch) -> Boolean = { launch ->
                runCatching {
                    when (launch.method) {
                        "13" -> { alipay.launch(launch); true }
                        "52" -> { unionPay.launch(launch); true }
                        else -> false
                    }
                }.getOrDefault(false)
            }
            launchPayment
        }
        val platformContext = PlatformContext(this)
        container = AppContainer(
            context = platformContext,
            analyticsBackend = UmengAnalyticsBackend(this),
            alipayInstalled = {
                runCatching { packageManager.getPackageInfo("com.eg.android.AlipayGphone", 0) != null }.getOrDefault(false)
            },
        )
        consent = UsageConsent(
            context = platformContext,
            hash = UsageNotice.hash,
            previousLogin = container.vault.credentials() != null || container.vault.session() != null,
            onRevoked = { container.analytics.revoke() },
        )
        container.analytics.initialize(consent.accepted)
    }

    // CameraX reads this config lazily when the provider is first requested. Keep capture-session
    // setup off the UI thread without adding camera work to application startup.
    override fun getCameraXConfig(): CameraXConfig = cameraConfig

    private companion object {
        val cameraConfig: CameraXConfig by lazy {
            CameraXConfig.Builder.fromConfig(Camera2Config.defaultConfig())
                .setCameraExecutor(Executors.newSingleThreadExecutor { task -> Thread(task, "camerax-core") })
                .build()
        }
    }
}
