package com.mercury.yktwx.ui.components

import androidx.compose.ui.graphics.ImageBitmap
import com.mercury.yktwx.platform.decodeImageBitmap
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import platform.CoreGraphics.CGContextSetInterpolationQuality
import platform.CoreGraphics.CGImageRelease
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.CoreGraphics.kCGInterpolationNone
import platform.CoreImage.CIContext
import platform.CoreImage.CIFilter
import platform.CoreImage.filterWithName
import platform.Foundation.NSData
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.dataUsingEncoding
import platform.Foundation.setValue
import platform.UIKit.UIColor
import platform.UIKit.UIGraphicsBeginImageContextWithOptions
import platform.UIKit.UIGraphicsEndImageContext
import platform.UIKit.UIGraphicsGetCurrentContext
import platform.UIKit.UIGraphicsGetImageFromCurrentImageContext
import platform.UIKit.UIImage
import platform.UIKit.UIImagePNGRepresentation
import platform.UIKit.UIRectFill
import platform.posix.memcpy
import kotlin.math.min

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
    when (format) {
        PaymentCodeFormat.QR_CODE -> filter.setValue("M", forKey = "inputCorrectionLevel")
        PaymentCodeFormat.CODE_128 -> filter.setValue(0.0, forKey = "inputQuietSpace")
    }
    val output = filter.outputImage ?: return null
    val ciContext = CIContext.contextWithOptions(null)
    val cgImage = ciContext.createCGImage(output, fromRect = output.extent) ?: return null
    val rendered = try {
        val targetW = width.toDouble().coerceAtLeast(1.0)
        val targetH = height.toDouble().coerceAtLeast(1.0)
        UIGraphicsBeginImageContextWithOptions(CGSizeMake(targetW, targetH), true, 1.0)
        try {
            val ctx = UIGraphicsGetCurrentContext()
            UIColor.whiteColor.setFill()
            UIRectFill(CGRectMake(0.0, 0.0, targetW, targetH))
            if (ctx != null) {
                CGContextSetInterpolationQuality(ctx, kCGInterpolationNone)
            }
            val uiImage = UIImage.imageWithCGImage(cgImage)
            val drawRect = when (format) {
                PaymentCodeFormat.QR_CODE -> {
                    val modules = output.extent.useContents { size.width }.coerceAtLeast(1.0)
                    val side = min(targetW, targetH)
                    val margin = (side * (4.0 / (modules + 8.0))).coerceAtLeast(0.0)
                    val inner = (side - margin * 2.0).coerceAtLeast(1.0)
                    CGRectMake((targetW - inner) / 2.0, (targetH - inner) / 2.0, inner, inner)
                }
                PaymentCodeFormat.CODE_128 -> {
                    val marginX = 12.0.coerceAtMost(targetW / 4.0)
                    CGRectMake(marginX, 0.0, (targetW - marginX * 2.0).coerceAtLeast(1.0), targetH)
                }
            }
            uiImage.drawInRect(drawRect)
            UIGraphicsGetImageFromCurrentImageContext()
        } finally {
            UIGraphicsEndImageContext()
        }
    } finally {
        CGImageRelease(cgImage)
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
