package com.onevoice.app.settings

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Stores the OpenRouter API key on the device, encrypted with an AES-256-GCM key
 * that lives in the Android Keystore (hardware-backed where available).
 *
 * The plaintext key never goes into the APK, source code, logs or Git.
 * Only ciphertext + IV are written to app-private SharedPreferences, and the
 * Keystore key cannot be exported, so a backup of the prefs is useless elsewhere.
 */
class ApiKeyStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("onevoice_secure", Context.MODE_PRIVATE)

    @Volatile
    private var cached: String? = null

    @Volatile
    private var loaded = false

    /** The saved key, or null if none is saved (or it can no longer be decrypted). */
    fun get(): String? {
        if (!loaded) {
            cached = runCatching { decrypt() }.getOrNull()
            loaded = true
        }
        return cached
    }

    fun save(apiKey: String) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val ciphertext = cipher.doFinal(apiKey.toByteArray(Charsets.UTF_8))
        prefs.edit()
            .putString(PREF_IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString(PREF_CIPHERTEXT, Base64.encodeToString(ciphertext, Base64.NO_WRAP))
            .apply()
        cached = apiKey
        loaded = true
    }

    fun clear() {
        prefs.edit().remove(PREF_IV).remove(PREF_CIPHERTEXT).apply()
        cached = null
        loaded = true
    }

    private fun decrypt(): String? {
        val iv = prefs.getString(PREF_IV, null) ?: return null
        val ciphertext = prefs.getString(PREF_CIPHERTEXT, null) ?: return null
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            secretKey(),
            GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)),
        )
        return String(cipher.doFinal(Base64.decode(ciphertext, Base64.NO_WRAP)), Charsets.UTF_8)
    }

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "onevoice_openrouter_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val PREF_IV = "openrouter_iv"
        const val PREF_CIPHERTEXT = "openrouter_ciphertext"
    }
}
