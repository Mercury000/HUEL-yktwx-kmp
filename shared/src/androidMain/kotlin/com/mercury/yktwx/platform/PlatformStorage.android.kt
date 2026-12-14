package com.mercury.yktwx.platform

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.BitmapFactory
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toOkioPath
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

actual class PlatformContext(val androidContext: Context)

private class AndroidSecureKeyValueStore(
    context: Context,
    storageName: String,
    private val keyAlias: String,
) : SecureKeyValueStore {
    private val prefs = context.getSharedPreferences(storageName, Context.MODE_PRIVATE)
    private val keyStore by lazy { KeyStore.getInstance("AndroidKeyStore").apply { load(null) } }
    private val encryptionKey: SecretKey by lazy {
        (keyStore.getKey(keyAlias, null) as? SecretKey)
            ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
                init(
                    KeyGenParameterSpec.Builder(
                        keyAlias,
                        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                    )
                        .setKeySize(256)
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setRandomizedEncryptionRequired(true)
                        .build(),
                )
            }.generateKey()
    }

    private fun encrypt(name: String, plain: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, encryptionKey)
            updateAAD(name.toByteArray())
        }
        val data = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(cipher.iv + data, Base64.NO_WRAP)
    }

    @Synchronized
    override fun contains(key: String): Boolean = prefs.contains(key)

    @Synchronized
    override fun readString(key: String): String? {
        val saved = prefs.getString(key, null) ?: return null
        return try {
            val bytes = Base64.decode(saved, Base64.NO_WRAP)
            require(bytes.size > 28)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.DECRYPT_MODE, encryptionKey, GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
                updateAAD(key.toByteArray())
            }
            String(cipher.doFinal(bytes.copyOfRange(12, bytes.size)), Charsets.UTF_8)
        } catch (_: Exception) {
            prefs.edit().remove(key).apply()
            null
        }
    }

    @SuppressLint("ApplySharedPref")
    @Synchronized
    override fun writeStrings(values: Map<String, String>): Boolean = try {
        val encrypted = values.mapValues { (name, plain) -> encrypt(name, plain) }
        val editor = prefs.edit()
        encrypted.forEach { (name, value) -> editor.putString(name, value) }
        editor.commit()
    } catch (_: Exception) {
        false
    }

    @Synchronized
    override fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }

    @Synchronized
    override fun clear() {
        prefs.edit().clear().apply()
    }
}

actual fun createSecureKeyValueStore(
    context: PlatformContext,
    storageName: String,
    keyAlias: String,
): SecureKeyValueStore = AndroidSecureKeyValueStore(context.androidContext, storageName, keyAlias)

actual fun createAppDirectories(context: PlatformContext): AppDirectories = object : AppDirectories {
    override val filesDir: Path = context.androidContext.filesDir.toOkioPath()
    override val cacheDir: Path = context.androidContext.cacheDir.toOkioPath()
    override val fileSystem: FileSystem = FileSystem.SYSTEM
}

actual fun decodeImageBitmap(bytes: ByteArray, maxDimension: Int?): ImageBitmap? = runCatching {
    if (bytes.isEmpty()) return null
    val options = BitmapFactory.Options()
    if (maxDimension != null && maxDimension > 0) {
        options.inJustDecodeBounds = true
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        var sample = 1
        while (options.outWidth / (sample * 2) >= maxDimension && options.outHeight / (sample * 2) >= maxDimension) {
            sample *= 2
        }
        options.inJustDecodeBounds = false
        options.inSampleSize = sample
    }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
}.getOrNull()

actual fun platformLog(tag: String, message: String, throwable: Throwable?) {
    if (throwable != null) Log.w(tag, message, throwable) else Log.d(tag, message)
}
