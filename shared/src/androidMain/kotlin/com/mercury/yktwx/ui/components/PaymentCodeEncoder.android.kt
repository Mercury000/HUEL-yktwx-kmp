package com.mercury.yktwx.ui.components

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.oned.Code128Writer
import com.google.zxing.qrcode.QRCodeWriter

internal actual fun renderPaymentCodeBitmap(
    code: String,
    format: PaymentCodeFormat,
    width: Int,
    height: Int,
): ImageBitmap? = runCatching {
    val zxingFormat = when (format) {
        PaymentCodeFormat.QR_CODE -> BarcodeFormat.QR_CODE
        PaymentCodeFormat.CODE_128 -> BarcodeFormat.CODE_128
    }
    val hints = mapOf(EncodeHintType.MARGIN to if (format == PaymentCodeFormat.QR_CODE) 4 else 12)
    val matrix = when (format) {
        PaymentCodeFormat.QR_CODE -> QRCodeWriter().encode(code, zxingFormat, width, height, hints)
        PaymentCodeFormat.CODE_128 -> Code128Writer().encode(code, zxingFormat, width, height, hints)
    }
    val pixels = IntArray(width * height) { index ->
        if (matrix[index % width, index / width]) Color.BLACK else Color.TRANSPARENT
    }
    Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()
}.getOrNull()
