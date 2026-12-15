package com.mercury.yktwx

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.ComposeUIViewController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mercury.yktwx.data.PreferencesLoadState
import com.mercury.yktwx.data.UsageNotice
import com.mercury.yktwx.di.AppContainer
import com.mercury.yktwx.platform.LocalAppContainer
import com.mercury.yktwx.platform.PlatformContext
import com.mercury.yktwx.platform.platformShowToast
import com.mercury.yktwx.ui.AppTheme
import com.mercury.yktwx.ui.PreferencesEntry
import com.mercury.yktwx.ui.UsageConsent
import com.mercury.yktwx.ui.YktApp
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import kotlin.concurrent.Volatile

private class IosAlipayAvailability {
    @Volatile
    var installed: Boolean = false
        private set

    fun refreshOnMain() {
        val app = UIApplication.sharedApplication
        val alipays = NSURL.URLWithString("alipays://")?.let { app.canOpenURL(it) } == true
        val alipay = NSURL.URLWithString("alipay://")?.let { app.canOpenURL(it) } == true
        installed = alipays || alipay
    }
}

private fun applyWindowInterfaceStyle(themeMode: Int) {
    val style = when (themeMode) {
        1 -> UIUserInterfaceStyle.UIUserInterfaceStyleLight
        2 -> UIUserInterfaceStyle.UIUserInterfaceStyleDark
        else -> UIUserInterfaceStyle.UIUserInterfaceStyleUnspecified
    }
    UIApplication.sharedApplication.connectedScenes.forEach { scene ->
        val windowScene = scene as? UIWindowScene ?: return@forEach
        windowScene.windows.forEach { window ->
            (window as? UIWindow)?.overrideUserInterfaceStyle = style
        }
    }
}

fun MainViewController(): UIViewController = ComposeUIViewController {
    val alipayAvailability = remember {
        IosAlipayAvailability().apply { refreshOnMain() }
    }
    val container = remember {
        AppContainer(
            context = PlatformContext(),
            alipayInstalled = { alipayAvailability.installed },
        )
    }
    val consent = remember(container) {
        UsageConsent(
            context = container.context,
            hash = UsageNotice.hash,
            previousLogin = container.vault.credentials() != null || container.vault.session() != null,
            onRevoked = { container.analytics.revoke() },
        ).also { created ->
            container.analytics.initialize(created.accepted)
        }
    }
    CompositionLocalProvider(LocalAppContainer provides container) {
        IosRootHost(
            container = container,
            consent = consent,
            alipayAvailability = alipayAvailability,
        )
    }
}

@Composable
private fun IosRootHost(
    container: AppContainer,
    consent: UsageConsent,
    alipayAvailability: IosAlipayAvailability,
) {
    val preferences = container.preferencesRepository
    val settings = container.themeSettings
    val analytics = container.analytics
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    val paymentModel: PaymentViewModel = viewModel { container.createPaymentViewModel(createSavedStateHandle()) }
    val billModel: BillViewModel = viewModel { container.createBillViewModel(createSavedStateHandle()) }
    val rechargeModel: RechargeViewModel = viewModel { container.createRechargeViewModel(createSavedStateHandle()) }
    val feeModel: FeeViewModel = viewModel { container.createFeeViewModel(createSavedStateHandle()) }
    val updateModel: AppUpdateViewModel = viewModel { container.createAppUpdateViewModel(createSavedStateHandle()) }

    var businessStarted by remember { mutableStateOf(false) }
    var modelsInitialized by remember { mutableStateOf(false) }

    fun businessAllowed(): Boolean =
        modelsInitialized &&
            preferences.readyOrNull() != null &&
            consent.accepted &&
            !consent.setupPending &&
            updateModel.state.value.ready &&
            !updateModel.state.value.required

    fun startBusiness() {
        if (businessStarted || !businessAllowed()) return
        businessStarted = true
        paymentModel.onForeground()
        rechargeModel.onForeground()
        feeModel.onForeground()
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            rechargeModel.onResumed(true)
            feeModel.onResumed(true)
        }
    }

    fun stopBusiness() {
        if (!businessStarted) return
        businessStarted = false
        feeModel.onBackground()
        rechargeModel.onBackground()
        paymentModel.onBackground()
    }

    DisposableEffect(lifecycle, container) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    applyWindowInterfaceStyle(settings.themeMode.value)
                    alipayAvailability.refreshOnMain()
                    if (businessAllowed()) startBusiness()
                }
                Lifecycle.Event.ON_RESUME -> {
                    analytics.resume(container.context, consent.accepted, false)
                    if (businessAllowed()) {
                        rechargeModel.onResumed(true)
                        feeModel.onResumed(true)
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    analytics.pause(container.context)
                    if (businessStarted) {
                        rechargeModel.onPaused()
                        feeModel.onPaused()
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    analytics.background()
                    stopBusiness()
                }
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            stopBusiness()
        }
    }

    val loaded by preferences.state.collectAsStateWithLifecycle()
    if (loaded !is PreferencesLoadState.Ready) {
        LaunchedEffect(loaded) { stopBusiness() }
        AppTheme(ColorSchemeMode.System, 0) {
            PreferencesEntry((loaded as? PreferencesLoadState.Failed)?.failure, preferences::retry)
        }
        return
    }

    val updateState by updateModel.state.collectAsStateWithLifecycle()
    if (!updateState.ready) {
        LaunchedEffect(updateState.ready) { stopBusiness() }
        AppTheme(ColorSchemeMode.System, 0) {
            PreferencesEntry(updateState.loadFailure, updateModel::retryLoading)
        }
        return
    }

    LaunchedEffect(consent.accepted, consent.setupPending, updateState.required) {
        paymentModel.initialize(false)
        modelsInitialized = true
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            analytics.resume(container.context, consent.accepted, false)
        }
        if (businessAllowed()) {
            billModel.initialize(false)
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                startBusiness()
            }
        } else {
            stopBusiness()
        }
    }

    LaunchedEffect(preferences) {
        preferences.failures.collect { failure ->
            platformShowToast(container.context, "设置保存失败：${failure.detail}")
        }
    }

    val themeMode = settings.themeMode.value
    DisposableEffect(themeMode) {
        applyWindowInterfaceStyle(themeMode)
        onDispose {}
    }

    YktApp(
        settings = settings,
        viewModel = paymentModel,
        billViewModel = billModel,
        consent = consent,
    )
}
