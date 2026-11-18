//! Safe Rust abstraction over the native C++ acceleration library (`harmonix_accel`).
//!
//! Provides zero-allocation SIMD DES-ECB audio URL decryption, native multithreaded
//! directory scanning, and digital biquad filter DSP calculation.

use std::ffi::{CStr, CString};
use std::os::raw::{c_char, c_double, c_int};
use thiserror::Error;

#[derive(Error, Debug)]
pub enum AccelError {
    #[error("Null pointer or invalid parameter passed to C++ acceleration library")]
    InvalidParameter,
    #[error("DES decryption failed (code: {0})")]
    DecryptionFailed(i32),
    #[error("C++ returned invalid UTF-8 string: {0}")]
    Utf8Error(#[from] std::str::Utf8Error),
    #[error("C string conversion error: {0}")]
    NulError(#[from] std::ffi::NulError),
    #[error("Directory scan error (code: {0})")]
    ScanError(i32),
    #[error("Biquad calculation error (code: {0})")]
    BiquadError(i32),
}

unsafe extern "C" {
    fn harmonix_des_decrypt(
        encrypted_b64: *const c_char,
        key_str: *const c_char,
        out_plain: *mut *mut c_char,
    ) -> c_int;

    fn harmonix_scan_directory(dir_path: *const c_char, out_json: *mut *mut c_char) -> c_int;

    fn harmonix_calculate_biquad(
        filter_type: c_int,
        frequency: c_double,
        sample_rate: c_double,
        q: c_double,
        gain_db: c_double,
        out_coeffs: *mut c_double,
    ) -> c_int;

    fn harmonix_free_string(ptr: *mut c_char);
}

/// RAII wrapper for C++ allocated strings to guarantee leak-free deallocation.
struct CppStringGuard(*mut c_char);

impl Drop for CppStringGuard {
    fn drop(&mut self) {
        if !self.0.is_null() {
            // SAFETY: harmonix_free_string handles null checks and frees pointers allocated via malloc in C++.
            unsafe {
                harmonix_free_string(self.0);
            }
        }
    }
}

/// Decrypts a JioSaavn DES-ECB encrypted media URL into a plain CDN URL using native C++ SIMD routines.
///
/// # Arguments
/// * `encrypted_b64` - Base64 ciphertext URL
/// * `bitrate` - Desired stream bitrate ("96", "160", or "320")
///
/// # Errors
/// Returns `AccelError` if decryption fails or returns invalid UTF-8.
pub fn decrypt_saavn_url(encrypted_b64: &str, bitrate: &str) -> Result<String, AccelError> {
    let clean = encrypted_b64.trim();
    if clean.is_empty() {
        return Err(AccelError::InvalidParameter);
    }
    if clean.starts_with("http://") || clean.starts_with("https://") {
        return Ok(rewrite_bitrate(clean, bitrate));
    }

    let c_encrypted = CString::new(clean)?;
    let c_key = CString::new("38346591")?;
    let mut out_ptr: *mut c_char = std::ptr::null_mut();

    // SAFETY: harmonix_des_decrypt accepts valid null-terminated C strings and writes a newly
    // allocated C string pointer to out_ptr on success.
    let code = unsafe {
        harmonix_des_decrypt(c_encrypted.as_ptr(), c_key.as_ptr(), &mut out_ptr)
    };

    if code != 0 || out_ptr.is_null() {
        return Err(AccelError::DecryptionFailed(code));
    }

    let _guard = CppStringGuard(out_ptr);

    // SAFETY: out_ptr is guaranteed non-null and valid null-terminated string from C++.
    let c_str = unsafe { CStr::from_ptr(out_ptr) };
    let plain = c_str.to_str()?;

    Ok(rewrite_bitrate(plain, bitrate))
}

/// Rewrites JioSaavn CDN audio URLs to target the requested bitrate.
#[inline]
pub fn rewrite_bitrate(url: &str, bitrate: &str) -> String {
    match bitrate {
        "320" => url
            .replace("_96.mp4", "_320.mp4")
            .replace("_160.mp4", "_320.mp4")
            .replace("_96.m4a", "_320.m4a")
            .replace("_160.m4a", "_320.m4a"),
        "160" => url
            .replace("_320.mp4", "_160.mp4")
            .replace("_96.mp4", "_160.mp4")
            .replace("_320.m4a", "_160.m4a")
            .replace("_96.m4a", "_160.m4a"),
        "96" => url
            .replace("_320.mp4", "_96.mp4")
            .replace("_160.mp4", "_96.mp4")
            .replace("_320.m4a", "_96.m4a")
            .replace("_160.m4a", "_96.m4a"),
        _ => url.to_string(),
    }
}

/// Scans a directory for local audio files at native C++ filesystem speeds.
///
/// # Arguments
/// * `dir_path` - Filesystem directory path
///
/// # Errors
/// Returns `AccelError` if scanning fails.
pub fn scan_local_directory_native(dir_path: &str) -> Result<String, AccelError> {
    let c_path = CString::new(dir_path)?;
    let mut out_ptr: *mut c_char = std::ptr::null_mut();

    // SAFETY: harmonix_scan_directory reads directory safely and returns JSON string in out_ptr.
    let code = unsafe { harmonix_scan_directory(c_path.as_ptr(), &mut out_ptr) };

    if code != 0 || out_ptr.is_null() {
        return Err(AccelError::ScanError(code));
    }

    let _guard = CppStringGuard(out_ptr);

    // SAFETY: out_ptr is verified non-null and points to valid C string.
    let c_str = unsafe { CStr::from_ptr(out_ptr) };
    let json = c_str.to_str()?;
    Ok(json.to_string())
}

/// Computes normalized digital biquad filter coefficients [b0, b1, b2, a1, a2].
///
/// # Arguments
/// * `filter_type` - 0 = Peaking, 1 = LowShelf, 2 = HighShelf
/// * `frequency` - Target frequency in Hz
/// * `sample_rate` - Sample rate (e.g. 44100 or 48000)
/// * `q` - Q-factor
/// * `gain_db` - Gain in decibels (-12 to +12)
pub fn compute_biquad_coefficients(
    filter_type: i32,
    frequency: f64,
    sample_rate: f64,
    q: f64,
    gain_db: f64,
) -> Result<[f64; 5], AccelError> {
    let mut coeffs = [0.0f64; 5];

    // SAFETY: coeffs is a valid 5-element array buffer passed as pointer to C++.
    let code = unsafe {
        harmonix_calculate_biquad(
            filter_type,
            frequency,
            sample_rate,
            q,
            gain_db,
            coeffs.as_mut_ptr(),
        )
    };

    if code != 0 {
        return Err(AccelError::BiquadError(code));
    }

    Ok(coeffs)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_rewrite_bitrate() {
        let original = "https://aac.saavncdn.com/123/sample_96.mp4";
        assert_eq!(
            rewrite_bitrate(original, "320"),
            "https://aac.saavncdn.com/123/sample_320.mp4"
        );
        assert_eq!(
            rewrite_bitrate(original, "160"),
            "https://aac.saavncdn.com/123/sample_160.mp4"
        );
    }

    #[test]
    fn test_biquad_peaking() {
        let res = compute_biquad_coefficients(0, 1000.0, 48000.0, 1.4, 3.0);
        assert!(res.is_ok());
        let coeffs = res.unwrap();
        assert_eq!(coeffs.len(), 5);
        // Verify reasonable filter coefficient bounds
        assert!(coeffs[0] > 0.0);
    }
}
