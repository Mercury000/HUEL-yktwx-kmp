package com.mercury.yktwx.ui.components

import androidx.compose.ui.graphics.ImageBitmap
import com.mercury.yktwx.platform.decodeImageBitmap
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import platform.CoreGraphics.CGAffineTransformMakeScale
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.CoreImage.CIFilter
import platform.CoreImage.filterWithName
import platform.Foundation.NSData
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.dataUsingEncoding
import platform.Foundation.setValue
import platform.UIKit.UIGraphicsBeginImageContextWithOptions
import platform.UIKit.UIGraphicsEndImageContext
import platform.UIKit.UIGraphicsGetImageFromCurrentImageContext
import platform.UIKit.UIImage
import platform.UIKit.UIImagePNGRepresentation
import platform.posix.memcpy

@OptIn(ExperimentalForeignApi::class)
internal actual fun renderPaymentCodeBitmap(
    code: String,
    format: PaymentCodeFormat,
    width: Int,
    height: Int,
): ImageBitmap? = runCatching {
    val filterName = when (format) {
        PaymentCodeFormat.QR_CODE -> "CIQRCodeGenerator"
        PaymentCodeFormat.CODE_128 -> "CICode128BarcodeGenerator"
    }
    val filter = CIFilter.filterWithName(filterName) ?: return null
    val data = (code as NSString).dataUsingEncoding(NSUTF8StringEncoding) ?: return null
    filter.setValue(data, forKey = "inputMessage")
    val output = filter.outputImage ?: return null
    val extentW = output.extent.useContents { size.width }.coerceAtLeast(1.0)
    val extentH = output.extent.useContents { size.height }.coerceAtLeast(1.0)
    val scaleX = width.toDouble() / extentW
    val scaleY = height.toDouble() / extentH
    val scaled = output.imageByApplyingTransform(CGAffineTransformMakeScale(scaleX, scaleY))
    val ciUiImage = UIImage.imageWithCIImage(scaled)
    UIGraphicsBeginImageContextWithOptions(CGSizeMake(width.toDouble(), height.toDouble()), false, 1.0)
    val rendered = try {
        ciUiImage.drawInRect(CGRectMake(0.0, 0.0, width.toDouble(), height.toDouble()))
        UIGraphicsGetImageFromCurrentImageContext()
    } finally {
        UIGraphicsEndImageContext()
    } ?: return null
    val pngData: NSData = UIImagePNGRepresentation(rendered) ?: return null
    val bytes = ByteArray(pngData.length.toInt())
    if (bytes.isNotEmpty()) {
        bytes.usePinned { pinned ->
            memcpy(pinned.addressOf(0), pngData.bytes, pngData.length)
        }
    }
    decodeImageBitmap(bytes)
}.getOrNull()
