package com.nandu.harmonix.data.source

import android.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * On-device DES-ECB decryptor for JioSaavn `encrypted_media_url` → CDN URL.
 * Ported from `SaavnDes` in `lib/services/music_sources.dart`.
 *
 * The Flutter build hand-rolled DES; this uses the platform [Cipher]
 * ("DES/ECB/NoPadding") which is byte-for-byte equivalent. JioSaavn pads the
 * plaintext URL with control bytes (0x00..0x08); those survive decryption and
 * are removed by the `[\x00-\x1F\x7F]` strip, leaving a clean ASCII URL — exactly
 * as the Dart `utf8.decode(..., allowMalformed: true)` + regex strip did.
 */
object SaavnDes {
    private const val KEY = "38346591"
    private val CONTROL_CHARS = Regex("[\\x00-\\x1F\\x7F]")

    private val secretKey by lazy {
        SecretKeySpec(KEY.toByteArray(Charsets.UTF_8), "DES")
    }

    /**
     * Decrypts [encryptedMediaUrl] to the native CDN URL without altering the bitrate.
     * Returns null on any failure or if the result is not an http(s) URL.
     */
    fun decryptNative(encryptedMediaUrl: String): String? {
        return try {
            val cleanEnc = encryptedMediaUrl.trim()
            if (cleanEnc.isEmpty()) return null

            val cipherBytes = Base64.decode(cleanEnc, Base64.DEFAULT)
            val cipher = Cipher.getInstance("DES/ECB/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey)
            val plainBytes = cipher.doFinal(cipherBytes)

            val decrypted = String(plainBytes, Charsets.UTF_8)
                .replace(CONTROL_CHARS, "")
                .trim()

            if (decrypted.startsWith("http")) decrypted else null
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Decrypts [encryptedMediaUrl] and rewrites the CDN URL to the requested
     * [bitrate] ("320" | "160" | "96"). Returns null on any failure or if the
     * result is not an http(s) URL.
     */
    fun decrypt(encryptedMediaUrl: String, bitrate: String = "320"): String? {
        val native = decryptNative(encryptedMediaUrl) ?: return null
        return rewriteBitrate(native, bitrate)
    }

    /**
     * Rewrites an existing JioSaavn CDN audio URL to the target bitrate ("320" | "160" | "96").
     * Operates instantaneously on-device in 0ms without hitting the network.
     */
    fun rewriteBitrate(url: String, bitrate: String = "320"): String {
        return when (bitrate) {
            "320" -> url
                .replace("_96.mp4", "_320.mp4").replace("_160.mp4", "_320.mp4")
                .replace("_96.m4a", "_320.m4a").replace("_160.m4a", "_320.m4a")
            "160" -> url
                .replace("_320.mp4", "_160.mp4").replace("_96.mp4", "_160.mp4")
                .replace("_320.m4a", "_160.m4a").replace("_96.m4a", "_160.m4a")
            "96" -> url
                .replace("_320.mp4", "_96.mp4").replace("_160.mp4", "_96.mp4")
                .replace("_320.m4a", "_96.m4a").replace("_160.m4a", "_96.m4a")
            else -> url
        }
    }

    /**
     * Attempts to step down the bitrate of a JioSaavn stream URL (320 -> 160 -> 96).
     * Returns the downgraded URL, or null if the URL cannot be downgraded further.
     */
    fun downgradeBitrate(url: String): String? {
        return when {
            url.contains("_320.mp4") || url.contains("_320.m4a") -> rewriteBitrate(url, "160")
            url.contains("_160.mp4") || url.contains("_160.m4a") -> rewriteBitrate(url, "96")
            else -> null
        }
    }
}

