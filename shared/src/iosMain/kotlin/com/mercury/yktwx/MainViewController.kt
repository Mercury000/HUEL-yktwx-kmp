package com.mercury.yktwx

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIViewController
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

fun MainViewController(): UIViewController = ComposeUIViewController {
    MiuixTheme {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("财小通 iOS")
        }
    }
}
