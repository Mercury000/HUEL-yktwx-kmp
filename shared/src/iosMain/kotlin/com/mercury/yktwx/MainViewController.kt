package com.mercury.yktwx

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.window.ComposeUIViewController
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mercury.yktwx.data.UsageNotice
import com.mercury.yktwx.di.AppContainer
import com.mercury.yktwx.platform.LocalAppContainer
import com.mercury.yktwx.platform.PlatformContext
import com.mercury.yktwx.ui.UsageConsent
import com.mercury.yktwx.ui.YktApp
import platform.UIKit.UIViewController

fun MainViewController(): UIViewController = ComposeUIViewController {
    val container = remember { AppContainer(PlatformContext()) }
    val consent = remember(container) {
        UsageConsent(
            context = container.context,
            hash = UsageNotice.hash,
            previousLogin = container.vault.credentials() != null || container.vault.session() != null,
        )
    }
    CompositionLocalProvider(LocalAppContainer provides container) {
        val paymentModel: PaymentViewModel = viewModel { container.createPaymentViewModel(createSavedStateHandle()) }
        val billModel: BillViewModel = viewModel { container.createBillViewModel(createSavedStateHandle()) }
        YktApp(
            settings = container.themeSettings,
            viewModel = paymentModel,
            billViewModel = billModel,
            consent = consent,
        )
    }
}
