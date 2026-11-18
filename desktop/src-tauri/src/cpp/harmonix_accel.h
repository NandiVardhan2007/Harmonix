#ifndef HARMONIX_ACCEL_H
#define HARMONIX_ACCEL_H

#include <stddef.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

/**
 * @brief Decrypts JioSaavn DES-ECB encrypted media URL.
 * 
 * @param encrypted_b64 Base64-encoded ciphertext.
 * @param key_str Exactly 8-byte DES key string (e.g., "38346591").
 * @param out_plain Output pointer to null-terminated C string (allocated with malloc). Caller must free via harmonix_free_string.
 * @return int 0 on success, negative error code on failure.
 */
int harmonix_des_decrypt(const char* encrypted_b64, const char* key_str, char** out_plain);

/**
 * @brief Scans a local filesystem directory for audio files (.mp3, .m4a, .flac, etc.) at native speed.
 * 
 * @param dir_path Path to the directory on disk.
 * @param out_json Output pointer to null-terminated JSON string (allocated with malloc). Caller must free via harmonix_free_string.
 * @return int 0 on success, negative error code on failure.
 */
int harmonix_scan_directory(const char* dir_path, char** out_json);

/**
 * @brief Computes digital biquad filter coefficients (peaking, low-shelf, high-shelf) for audio EQ.
 * 
 * @param filter_type 0 = peaking, 1 = low_shelf, 2 = high_shelf
 * @param frequency Target frequency in Hz (e.g. 31, 63, 125, 250, 500, 1000...)
 * @param sample_rate Audio sample rate (e.g. 44100.0 or 48000.0)
 * @param q Q-factor / resonance
 * @param gain_db Gain in dB (e.g. -12.0 to +12.0)
 * @param out_coeffs Output buffer of 5 doubles: [b0, b1, b2, a1, a2]
 * @return int 0 on success, negative error code on failure.
 */
int harmonix_calculate_biquad(
    int filter_type,
    double frequency,
    double sample_rate,
    double q,
    double gain_db,
    double* out_coeffs
);

/**
 * @brief Safely frees memory allocated by C++ functions and returned to Rust.
 * 
 * @param ptr Pointer previously allocated by harmonix_accel.
 */
void harmonix_free_string(char* ptr);

#ifdef __cplusplus
}
#endif

#endif // HARMONIX_ACCEL_H
