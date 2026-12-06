package com.nandu.harmonix.security

import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts and decrypts sensitive preference values using an Android Keystore AES-256-GCM key.
 */
object SecurePrefs {
  private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
  private const val KEY_ALIAS = "harmonix_prefs_aes_key"
  private const val TRANSFORMATION = "AES/GCM/NoPadding"
  private const val PREFIX = "enc_v1:"
  private const val IV_SIZE = 12
  private const val TAG_BITS = 128

  private fun getOrCreateKey(): SecretKey {
    val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
    val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
    if (existing != null) return existing
    val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
    keyGen.init(
      KeyGenParameterSpec.Builder(
          KEY_ALIAS,
          KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .setKeySize(256)
        .build()
    )
    return keyGen.generateKey()
  }

  fun encrypt(plaintext: String): String {
    if (plaintext.isEmpty()) return ""
    val cipher = Cipher.getInstance(TRANSFORMATION)
    cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
    val iv = cipher.iv
    val ciphertext = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
    val combined = ByteArray(iv.size + ciphertext.size)
    System.arraycopy(iv, 0, combined, 0, iv.size)
    System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
    return PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP)
  }

  fun decrypt(stored: String?): String? {
    if (stored.isNullOrEmpty()) return stored
    if (!stored.startsWith(PREFIX)) return stored // Legacy plaintext fallback
    return try {
      val combined = Base64.decode(stored.removePrefix(PREFIX), Base64.NO_WRAP)
      if (combined.size <= IV_SIZE) return null
      val iv = combined.copyOfRange(0, IV_SIZE)
      val ciphertext = combined.copyOfRange(IV_SIZE, combined.size)
      val cipher = Cipher.getInstance(TRANSFORMATION)
      cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(TAG_BITS, iv))
      String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
    } catch (_: Exception) {
      null
    }
  }

  fun putEncrypted(editor: SharedPreferences.Editor, key: String, value: String?) {
    if (value == null) editor.remove(key) else editor.putString(key, encrypt(value))
  }

  fun getDecrypted(prefs: SharedPreferences, key: String): String? {
    return decrypt(prefs.getString(key, null))
  }
}
