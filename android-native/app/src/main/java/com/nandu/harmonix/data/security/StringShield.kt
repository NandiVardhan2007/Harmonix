package com.nandu.harmonix.data.security

/**
 * Multi-byte XOR string shield for Harmonix.
 * Encodes non-secret endpoints and platform paths used by the app.
 * This is not a secret store; API credentials are supplied at runtime.
 */
object StringShield {

    fun decrypt(hex: String, key: Long): String {
        val len = hex.length / 2
        val keyBytes = ByteArray(8) { i -> ((key ushr (i * 8)) and 0xFF).toByte() }
        val out = CharArray(len)
        for (i in 0 until len) {
            val high = Character.digit(hex[i * 2], 16)
            val low = Character.digit(hex[i * 2 + 1], 16)
            val b = (high shl 4) or low
            val mask = keyBytes[i % 8].toInt() and 0xFF
            out[i] = (b xor mask).toChar()
        }
        return String(out)
    }

    private const val TARGET_EMAIL_KEY = 0x2F589DC846685257L
    private const val TARGET_EMAIL_HEX = "3f331a2ba7f3315736221874fcdd3f42363b0468abf235"
    val TARGET_EMAIL: String get() = decrypt(TARGET_EMAIL_HEX, TARGET_EMAIL_KEY)

    private const val PROC_STATUS_KEY = 0x6ECE3359AD3C2D6DL
    private const val PROC_STATUS_HEX = "425d4ec23a1cbd0b014b13de2d52ba1b1e"
    val PROC_STATUS: String get() = decrypt(PROC_STATUS_HEX, PROC_STATUS_KEY)

    private const val PROC_MAPS_KEY = 0x55CE921AE465E150L
    private const val PROC_MAPS_HEX = "7f91178b79bdbd303c874a897be2bd"
    val PROC_MAPS: String get() = decrypt(PROC_MAPS_HEX, PROC_MAPS_KEY)

    private const val GROQ_API_URL_KEY = 0x5B95423416419F82L
    private const val GROQ_API_URL_HEX = "eaeb35664778ba74e3ef28385330fa2aacfc2e7b1b2de53eecfe28394273"
    val GROQ_API_URL: String get() = decrypt(GROQ_API_URL_HEX, GROQ_API_URL_KEY)

    private const val OPENROUTER_API_URL_KEY = 0x141174796C031199L
    private const val OPENROUTER_API_URL_HEX = "f165771c0a4e3e3bf66166020b1b6460fc632d0d105b7064f03e755d"
    val OPENROUTER_API_URL: String get() = decrypt(OPENROUTER_API_URL_HEX, OPENROUTER_API_URL_KEY)

    private const val NVIDIA_NIM_API_URL_KEY = 0x1BFE34AD07A0CA6EL
    private const val NVIDIA_NIM_API_URL_HEX = "06bed477de0ed13407a4d462ca469f6f0be4c177c41a906d07aec9668357917641bc91"
    val NVIDIA_NIM_API_URL: String get() = decrypt(NVIDIA_NIM_API_URL_HEX, NVIDIA_NIM_API_URL_KEY)

    private const val SAAVN_API_URL_KEY = 0x2DC7D50C37F8A88BL
    private const val SAAVN_API_URL_HEX = "e3dc8c477fefe802fcdf8f1966bca85eeac98e5922b6a840a4c9885e22a5af5d"
    val SAAVN_API_URL: String get() = decrypt(SAAVN_API_URL_HEX, SAAVN_API_URL_KEY)
}
