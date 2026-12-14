package com.mercury.yktwx.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.UIKitView
import kotlinx.cinterop.ExperimentalForeignApi
import platform.AVFoundation.AVCaptureConnection
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVCaptureDeviceInput
import platform.AVFoundation.AVCaptureMetadataOutput
import platform.AVFoundation.AVCaptureMetadataOutputObjectsDelegateProtocol
import platform.AVFoundation.AVCaptureOutput
import platform.AVFoundation.AVCaptureSession
import platform.AVFoundation.AVCaptureVideoPreviewLayer
import platform.AVFoundation.AVLayerVideoGravityResizeAspectFill
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.AVMetadataMachineReadableCodeObject
import platform.AVFoundation.AVMetadataObjectTypeCode128Code
import platform.AVFoundation.AVMetadataObjectTypeQRCode
import platform.QuartzCore.CATransaction
import platform.UIKit.UIColor
import platform.UIKit.UIView
import platform.darwin.NSObject
import platform.darwin.dispatch_get_main_queue
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Text

@OptIn(ExperimentalForeignApi::class)
@Composable
internal actual fun DeviceScanner(
    active: Boolean,
    onScanned: (String) -> Unit,
    modifier: Modifier,
    immersive: Boolean,
    onManualInput: (() -> Unit)?,
    recognitionStartAllowed: Boolean,
) {
    val currentOnScanned = rememberUpdatedState(onScanned)
    val currentAllowed = rememberUpdatedState(recognitionStartAllowed)
    val session = remember { AVCaptureSession() }
    val delegate = remember {
        object : NSObject(), AVCaptureMetadataOutputObjectsDelegateProtocol {
            override fun captureOutput(
                output: AVCaptureOutput,
                didOutputMetadataObjects: List<*>,
                fromConnection: AVCaptureConnection,
            ) {
                if (!currentAllowed.value) return
                val value = didOutputMetadataObjects
                    .filterIsInstance<AVMetadataMachineReadableCodeObject>()
                    .firstOrNull { !it.stringValue.isNullOrBlank() }
                    ?.stringValue
                if (value != null) {
                    currentOnScanned.value(value)
                }
            }
        }
    }

    val cameraAvailable = remember {
        runCatching {
            val device = AVCaptureDevice.defaultDeviceWithMediaType(AVMediaTypeVideo) ?: return@runCatching false
            val input = AVCaptureDeviceInput.deviceInputWithDevice(device, error = null) ?: return@runCatching false
            if (session.canAddInput(input)) session.addInput(input)
            val output = AVCaptureMetadataOutput()
            if (session.canAddOutput(output)) {
                session.addOutput(output)
                output.setMetadataObjectsDelegate(delegate, queue = dispatch_get_main_queue())
                output.metadataObjectTypes = listOf(AVMetadataObjectTypeQRCode, AVMetadataObjectTypeCode128Code)
            }
            true
        }.getOrDefault(false)
    }

    DisposableEffect(active, cameraAvailable) {
        if (active && cameraAvailable && !session.isRunning()) {
            session.startRunning()
        } else if (!active && session.isRunning()) {
            session.stopRunning()
        }
        onDispose {
            if (session.isRunning()) session.stopRunning()
        }
    }

    Box(modifier.fillMaxSize().background(Color.Black)) {
        if (cameraAvailable) {
            UIKitView(
                factory = {
                    val view = UIView()
                    view.backgroundColor = UIColor.blackColor
                    val previewLayer = AVCaptureVideoPreviewLayer(session = session)
                    previewLayer.videoGravity = AVLayerVideoGravityResizeAspectFill
                    view.layer.addSublayer(previewLayer)
                    view
                },
                update = { view ->
                    CATransaction.begin()
                    CATransaction.setDisableActions(true)
                    (view.layer.sublayers?.firstOrNull() as? AVCaptureVideoPreviewLayer)?.frame = view.bounds
                    CATransaction.commit()
                },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("当前设备未检测到可用摄像头", color = Color.White)
            }
        }
        if (onManualInput != null) {
            Button(
                onClick = onManualInput,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 48.dp),
            ) {
                Text("手动输入")
            }
        }
    }
}
